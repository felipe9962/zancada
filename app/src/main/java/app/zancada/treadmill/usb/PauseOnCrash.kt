package app.zancada.treadmill.usb

/**
 * The board keeps the belt going without the app, so a crash pauses it on the way out, then
 * hands the crash on to [previous] as if nothing had been in between.
 */
class PauseOnCrash(
    private val previous: Thread.UncaughtExceptionHandler?,
    private val pause: () -> Unit,
) : Thread.UncaughtExceptionHandler {
    override fun uncaughtException(thread: Thread, error: Throwable) {
        runCatching(pause)
        previous?.uncaughtException(thread, error)
    }

    companion object {
        /** Installs [pause] for every thread, replacing a guard installed before rather than adding to it. */
        fun install(pause: () -> Unit) {
            val current = Thread.getDefaultUncaughtExceptionHandler()
            val previous = if (current is PauseOnCrash) current.previous else current
            Thread.setDefaultUncaughtExceptionHandler(PauseOnCrash(previous, pause))
        }
    }
}
