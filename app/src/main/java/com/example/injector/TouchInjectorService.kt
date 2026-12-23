package com.example.injector

import android.os.IBinder
import android.view.InputDevice
import android.view.InputEvent
import android.view.MotionEvent

/**
 * Runs in a Shizuku UserService process with shell/root identity, where
 * non-SDK APIs are unrestricted (per the Shizuku-API guide). Injects real
 * touchscreen MotionEvents via the hidden IInputManager, so target apps
 * receive events indistinguishable from a physical finger: correct tool
 * type, source, multi-pointer support, and no accessibility flags.
 *
 * Must keep only the implicit no-argument constructor: Shizuku instantiates
 * it reflectively in its own process.
 */
class TouchInjectorService : ITouchInjector.Stub() {

    private val inputManager: Any? by lazy { lookupInputManager() }

    override fun ping(): Boolean = inputManager != null

    override fun inject(
        action: Int,
        xs: FloatArray,
        ys: FloatArray,
        pressures: FloatArray,
        downTimeMs: Long,
        eventTimeMs: Long,
    ): Boolean {
        val manager = inputManager ?: return false
        val count = xs.size
        if (count < 1 || ys.size < count) return false

        val properties = Array(count) { index ->
            MotionEvent.PointerProperties().apply {
                id = index
                toolType = MotionEvent.TOOL_TYPE_FINGER
            }
        }
        val coords = Array(count) { index ->
            MotionEvent.PointerCoords().apply {
                x = xs[index]
                y = ys[index]
                pressure = pressures.getOrElse(index) { 1f }
                size = 0.15f
                touchMajor = 12f
                touchMinor = 12f
            }
        }
        val event = MotionEvent.obtain(
            downTimeMs,
            eventTimeMs,
            action,
            count,
            properties,
            coords,
            0,
            0,
            1f,
            1f,
            -1,
            0,
            InputDevice.SOURCE_TOUCHSCREEN,
            0,
        )
        return runCatching {
            manager.javaClass
                .getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
                .invoke(manager, event, INJECT_INPUT_EVENT_MODE_ASYNC)
            true
        }.also {
            event.recycle()
        }.getOrDefault(false)
    }

    override fun destroy() {
        System.exit(0)
    }

    private fun lookupInputManager(): Any? = runCatching {
        val serviceManager = Class.forName("android.os.ServiceManager")
        val binder = serviceManager
            .getMethod("getService", String::class.java)
            .invoke(null, "input") as? IBinder ?: return null
        val stub = Class.forName("android.os.IInputManager\$Stub")
        stub.getMethod("asInterface", IBinder::class.java).invoke(null, binder)
    }.getOrNull()

    private companion object {
        // InputManager.INJECT_INPUT_EVENT_MODE_ASYNC
        const val INJECT_INPUT_EVENT_MODE_ASYNC = 0
    }
}
