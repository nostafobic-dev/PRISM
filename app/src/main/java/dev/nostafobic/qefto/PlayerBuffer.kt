package dev.nostafobic.qefto

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.trackselection.ExoTrackSelection

/**
 * The checkup's part 1 (N-365): how much of a video is kept ready in memory. Media3 holds up to 50 seconds or about
 * 144 MB of anything that isn't a file on the phone, the cloud's and the hub's videos included, all of it in Qefto's own
 * memory; a phone with little of it runs out on a film with a high bitrate. This keeps Media3's rules with a ceiling
 * that suits the phone. Files on the phone stop near 33 MB by themselves.
 */
@OptIn(UnstableApi::class)
internal class PlayerBuffer(private val most: Int) : DefaultLoadControl() {
    override fun calculateTargetBufferBytes(parameters: LoadControl.Parameters, trackSelectionArray: Array<out ExoTrackSelection?>): Int =
        minOf(super.calculateTargetBufferBytes(parameters, trackSelectionArray), most)

    companion object {
        private const val MB = 1024 * 1024

        /** The most, for a phone with [totalMemMb] of memory and [heapBytes] for Qefto: 32 MB is about 25 seconds of a 10 Mbit/s film. */
        fun most(totalMemMb: Long, lowRam: Boolean, heapBytes: Long): Int {
            val phone = when {
                lowRam || totalMemMb in 1 until 3_300 -> 32
                totalMemMb < 6_500 -> 56
                else -> 96
            }
            // Never more than a quarter of what Qefto may use at all.
            return minOf(phone.toLong() * MB, heapBytes / 4).coerceAtLeast(16L * MB).toInt()
        }

        fun of(context: Context) = DeviceSignals.read(context).let { PlayerBuffer(most(it.totalMemMb, it.lowRam, Runtime.getRuntime().maxMemory())) }
    }
}
