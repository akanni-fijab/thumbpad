package com.example.injector

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.view.MotionEvent
import com.example.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import rikka.shizuku.Shizuku

/**
 * App-side client for the Shizuku real-touch backend.
 *
 * Lifecycle: [init] registers binder/permission listeners (idempotent, safe
 * to call from every entry point), permission is requested on demand via
 * [requestPermission], and the privileged [TouchInjectorService] is bound
 * through Shizuku's UserService mechanism once permission is granted.
 * All Shizuku calls are guarded: when Shizuku is absent or its binder is
 * dead, every function degrades to `false` and callers fall back to the
 * accessibility backend.
 */
object TouchInjectorClient {

    const val REQUEST_PERMISSION_CODE = 4407

    @Volatile
    private var initialized = false

    @Volatile
    private var service: ITouchInjector? = null

    private var appContext: Context? = null
    private var userServiceArgs: Shizuku.UserServiceArgs? = null

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _isPermissionGranted = MutableStateFlow(false)
    val isPermissionGranted: StateFlow<Boolean> = _isPermissionGranted.asStateFlow()

    /** Invoked when the injector dies mid-session (binder/service loss). */
    @Volatile
    var onServiceDisconnected: (() -> Unit)? = null

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshPermissionState()
        if (hasPermission()) bindService()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        service = null
        _isConnected.value = false
        _isPermissionGranted.value = false
    }

    private val permissionResultListener = Shizuku.OnRequestPermissionResultListener { _, result ->
        val granted = result == PackageManager.PERMISSION_GRANTED
        _isPermissionGranted.value = granted
        if (granted) bindService()
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            service = binder?.let { ITouchInjector.Stub.asInterface(it) }
            _isConnected.value = service != null
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            _isConnected.value = false
            onServiceDisconnected?.invoke()
        }
    }

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        initialized = true
        appContext = context.applicationContext
        runCatching { Shizuku.addBinderReceivedListener(binderReceivedListener) }
        runCatching { Shizuku.addBinderDeadListener(binderDeadListener) }
        runCatching { Shizuku.addRequestPermissionResultListener(permissionResultListener) }
        refreshPermissionState()
        if (hasPermission()) bindService()
    }

    fun isBinderAlive(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun hasPermission(): Boolean {
        val granted = isBinderAlive() &&
            runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }
                .getOrDefault(false)
        _isPermissionGranted.value = granted
        return granted
    }

    private fun refreshPermissionState() {
        _isPermissionGranted.value = isBinderAlive() &&
            runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }
                .getOrDefault(false)
    }

    /** Returns true when permission was already granted. */
    fun requestPermission(): Boolean {
        if (!isBinderAlive()) return false
        if (hasPermission()) {
            bindService()
            return true
        }
        val rationale = runCatching { Shizuku.shouldShowRequestPermissionRationale() }
            .getOrDefault(false)
        if (rationale) return false
        runCatching { Shizuku.requestPermission(REQUEST_PERMISSION_CODE) }
        return false
    }

    @Synchronized
    private fun bindService() {
        if (service != null) return
        val context = appContext ?: return
        val args = Shizuku.UserServiceArgs(
            ComponentName(context, TouchInjectorService::class.java),
        )
            .daemon(false)
            .processNameSuffix("touch_injector")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
        userServiceArgs = args
        runCatching { Shizuku.bindUserService(args, connection) }
    }

    /** Kick off binding if permitted but not yet connected (async). */
    fun ensureBound() {
        if (service == null && hasPermission()) bindService()
    }

    fun isReady(): Boolean = service != null

    fun inject(
        action: Int,
        xs: FloatArray,
        ys: FloatArray,
        pressures: FloatArray,
        downTimeMs: Long,
        eventTimeMs: Long,
    ): Boolean {
        val target = service ?: return false
        return runCatching {
            target.inject(action, xs, ys, pressures, downTimeMs, eventTimeMs)
        }.getOrDefault(false)
    }

    fun injectSingle(
        action: Int,
        x: Float,
        y: Float,
        downTimeMs: Long,
        eventTimeMs: Long,
    ): Boolean {
        val pressure = if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            0f
        } else {
            1f
        }
        return inject(
            action,
            floatArrayOf(x),
            floatArrayOf(y),
            floatArrayOf(pressure),
            downTimeMs,
            eventTimeMs,
        )
    }

    fun unbind() {
        val args = userServiceArgs ?: return
        runCatching { Shizuku.unbindUserService(args, connection, false) }
        service = null
        _isConnected.value = false
    }
}
