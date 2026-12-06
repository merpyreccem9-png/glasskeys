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

    private val ids = mapOf(
        SoundPack.IOS to listOf(R.raw.click_ios_tap, R.raw.click_ios_space, R.raw.click_ios_delete),
        SoundPack.SOFT to listOf(R.raw.click_soft_tap, R.raw.click_soft_space, R.raw.click_soft_delete),
        SoundPack.MECH to listOf(R.raw.click_mech_tap, R.raw.click_mech_space, R.raw.click_mech_delete),
    ).mapValues { (_, list) -> list.map { pool.load(ctx, it, 1) } }

    fun play(pack: SoundPack, kind: ClickKind, volume: Float) {
        val list = ids[pack] ?: return
        val id = when (kind) {
            ClickKind.TAP -> list[0]
            ClickKind.SPACE -> list[1]
            ClickKind.DELETE -> list[2]
        }
        pool.play(id, volume, volume, 1, 0, 1f)
    }

    fun release() = pool.release()
}
