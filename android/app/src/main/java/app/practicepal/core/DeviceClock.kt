package app.practicepal.core

import android.content.Context
import android.os.SystemClock
import android.provider.Settings

/** Time sources. Monotonic time cannot be changed by the user, unlike the wall clock. */
interface DeviceClock {
    /** Milliseconds since boot, including deep sleep; unaffected by changing the system time. */
    fun elapsedRealtime(): Long

    /** Wall-clock time, used only for display and for event timestamps. */
    fun wallMillis(): Long

    /** Increments on every boot, so monotonic readings from different boots are never compared. */
    fun bootCount(): Int
}

class AndroidDeviceClock(private val context: Context) : DeviceClock {
    override fun elapsedRealtime(): Long = SystemClock.elapsedRealtime()
    override fun wallMillis(): Long = System.currentTimeMillis()
    override fun bootCount(): Int = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
}
