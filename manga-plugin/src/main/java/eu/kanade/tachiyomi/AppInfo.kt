// Mihon (f0c8cca, Apache-2.0) dosyasından uyarlandı: değerler bu eklentinin; 1.7 yöntemi yok.
package eu.kanade.tachiyomi

import android.os.Build
import io.github.tekno5005.ecreader.plugin.manga.BuildConfig

/**
 * Used by extensions.
 */
@Suppress("UNUSED")
object AppInfo {
    /**
     * Version code of the host application. May be useful for sharing as User-Agent information.
     * Note that this value differs between forks so logic should not rely on it.
     *
     * @since extension-lib 1.3
     */
    fun getVersionCode(): Int = BuildConfig.VERSION_CODE

    /**
     * Version name of the host application. May be useful for sharing as User-Agent information.
     * Note that this value differs between forks so logic should not rely on it.
     *
     * @since extension-lib 1.3
     */
    fun getVersionName(): String = BuildConfig.VERSION_NAME

    /**
     * A list of supported image MIME types by the reader.
     * e.g. ["image/jpeg", "image/png", ...]
     *
     * @since extension-lib 1.5
     */
    fun getSupportedImageMimeTypes(): List<String> = buildList {
        add("image/jpeg")
        add("image/png")
        add("image/webp")
        add("image/gif")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) add("image/heif")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add("image/avif")
    }
}
