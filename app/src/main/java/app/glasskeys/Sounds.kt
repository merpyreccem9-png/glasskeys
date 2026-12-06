package app.glasskeys

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool

enum class ClickKind { TAP, SPACE, DELETE }

/** Short synthesized click sounds played through the system "sonification" stream. */
class KeySounds(ctx: Context) {
    private val pool: SoundPool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()

    private val tap = pool.load(ctx, R.raw.click_tap, 1)
    private val space = pool.load(ctx, R.raw.click_space, 1)
    private val delete = pool.load(ctx, R.raw.click_delete, 1)

    fun play(kind: ClickKind, volume: Float) {
        val id = when (kind) {
            ClickKind.TAP -> tap
            ClickKind.SPACE -> space
            ClickKind.DELETE -> delete
        }
        pool.play(id, volume, volume, 1, 0, 1f)
    }

    fun release() = pool.release()
}
