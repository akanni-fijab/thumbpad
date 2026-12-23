package com.example.injector;

/**
 * Privileged touch injection service, implemented by TouchInjectorService
 * running in a Shizuku UserService process (shell/root identity).
 * Actions are raw MotionEvent action codes (including pointer-index
 * shifts for multi-touch), forwarded verbatim to InputManager.
 */
interface ITouchInjector {
    boolean ping();

    boolean inject(int action, in float[] xs, in float[] ys, in float[] pressures,
            long downTimeMs, long eventTimeMs);

    void destroy();
}
