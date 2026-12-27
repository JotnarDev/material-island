package dev.jotnar.materialisland.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadata
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Handler
import androidx.core.graphics.drawable.toBitmap
import dev.jotnar.materialisland.model.MediaLike
import java.util.concurrent.Executors

/**
 * Lo que Skald añade a su sesión multimedia: el logo del artista y el «me gusta».
 * [onLogo] avisa en [handler] cuando un logo termina de cargar.
 */
class Skald(private val ctx: Context, private val handler: Handler, private val onLogo: () -> Unit) {
    private val loader = Executors.newSingleThreadExecutor()
    private var logoUri: String? = null
    private var logo: Bitmap? = null
    private var iconId = 0
    private var icon: Bitmap? = null
    private var iconOn = false

    /** El logo de la canción, o null mientras carga o si el artista no tiene. */
    fun logo(md: MediaMetadata): Bitmap? {
        val uri = md.getString(LOGO)
        if (uri != logoUri) {
            logoUri = uri
            logo = null
            if (uri != null) load(uri)
        }
        return logo
    }

    /** El proveedor de Skald puede tener que descargar la imagen: nunca en el hilo principal. */
    private fun load(uri: String) {
        loader.execute {
            val loaded = runCatching {
                val parsed = Uri.parse(uri)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                ctx.contentResolver.openInputStream(parsed)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                while (bounds.outWidth / (sample * 2) >= MAX_WIDTH) sample *= 2
                val options = BitmapFactory.Options().apply { inSampleSize = sample }
                ctx.contentResolver.openInputStream(parsed)?.use { BitmapFactory.decodeStream(it, null, options) }
            }.getOrNull()
            handler.post {
                // Si mientras tanto cambió la canción, este logo ya no vale.
                if (uri == logoUri && loaded != null) {
                    logo = loaded
                    onLogo()
                }
            }
        }
    }

    /** El «me gusta», con el icono sacado de los recursos de Skald. Solo lo ofrece con música del servidor. */
    fun like(state: PlaybackState?): MediaLike? {
        val action = state?.customActions?.firstOrNull { it.action == LIKE } ?: return null
        if (action.icon != iconId) {
            iconId = action.icon
            icon = runCatching {
                val res = ctx.packageManager.getResourcesForApplication(PACKAGE)
                iconOn = res.getResourceEntryName(action.icon).endsWith("heart_filled")
                res.getDrawable(action.icon, null).toBitmap(96, 96)
            }.getOrNull()
        }
        return icon?.let { MediaLike(it, action.name.toString(), iconOn) }
    }

    fun close() {
        loader.shutdownNow()
    }

    companion object {
        const val PACKAGE = "dev.jotnar.skald"
        const val LIKE = "dev.jotnar.skald.LIKE"
        private const val LOGO = "dev.jotnar.skald.ARTIST_LOGO"
        private const val MAX_WIDTH = 480
    }
}
