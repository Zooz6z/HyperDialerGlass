package com.zeyad.hyperdialerglass

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.util.Base64
import de.robv.android.xposed.XSharedPreferences

object GlassPrefsKeys {
    const val PKG = "com.zeyad.hyperdialerglass"
    const val PREFS_NAME = "glass_prefs"

    const val KEY_FROST_LEVEL = "frost_level"         // 0=Subtle, 1=Balanced, 2=Strong
    const val KEY_FONT_STYLE = "font_style"           // 0=Default, 1=Bold iOS, 2=Serif, 3=Monospace
    const val KEY_FONT_SCALE = "font_scale"           // 0=Small, 1=Medium, 2=Large
    const val KEY_HAPTICS = "haptics_enabled"         // Boolean
    const val KEY_SLIDE_ANSWER = "slide_to_answer"    // Boolean
    const val KEY_POSTER_BLUR = "poster_blur"         // Boolean
    const val KEY_GLOBAL_POSTER = "poster_global_b64" // Base64 JPEG
    const val KEY_CONTACT_LIST = "poster_contact_keys" // Comma-separated keys
    const val PREFIX_CONTACT_POSTER = "poster_c_"
}

data class RuntimeGlassConfig(
    val frostLevel: Int = 1,
    val fontStyle: Int = 1,
    val fontScaleIndex: Int = 1,
    val hapticsEnabled: Boolean = true,
    val slideToAnswer: Boolean = true,
    val posterBlur: Boolean = true
) {
    val fontScaleMultiplier: Float
        get() = when (fontScaleIndex) {
            0 -> 0.90f
            2 -> 1.15f
            else -> 1.0f
        }

    fun resolveTypeface(): Typeface {
        return when (fontStyle) {
            1 -> Typeface.create("sans-serif-medium", Typeface.BOLD)
            2 -> Typeface.SERIF
            3 -> Typeface.MONOSPACE
            else -> Typeface.create("sans-serif", Typeface.NORMAL)
        }
    }
}

object HookConfigReader {
    private val xPrefs: XSharedPreferences by lazy {
        XSharedPreferences(GlassPrefsKeys.PKG, GlassPrefsKeys.PREFS_NAME).apply {
            makeWorldReadable()
        }
    }

    fun read(): RuntimeGlassConfig {
        return runCatching {
            xPrefs.reload()
            RuntimeGlassConfig(
                frostLevel = xPrefs.getInt(GlassPrefsKeys.KEY_FROST_LEVEL, 1),
                fontStyle = xPrefs.getInt(GlassPrefsKeys.KEY_FONT_STYLE, 1),
                fontScaleIndex = xPrefs.getInt(GlassPrefsKeys.KEY_FONT_SCALE, 1),
                hapticsEnabled = xPrefs.getBoolean(GlassPrefsKeys.KEY_HAPTICS, true),
                slideToAnswer = xPrefs.getBoolean(GlassPrefsKeys.KEY_SLIDE_ANSWER, true),
                posterBlur = xPrefs.getBoolean(GlassPrefsKeys.KEY_POSTER_BLUR, true)
            )
        }.getOrDefault(RuntimeGlassConfig())
    }

    fun loadPosterBitmap(callerNameOrNumber: String?): Bitmap? {
        return runCatching {
            xPrefs.reload()
            val query = callerNameOrNumber.orEmpty().trim().lowercase()
            var b64: String? = null

            if (query.isNotEmpty()) {
                val keys = xPrefs.getString(GlassPrefsKeys.KEY_CONTACT_LIST, "").orEmpty()
                    .split(",")
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }

                val matchedKey = keys.firstOrNull { k ->
                    val normK = k.lowercase()
                    query.contains(normK) || normK.contains(query)
                }
                if (matchedKey != null) {
                    b64 = xPrefs.getString(GlassPrefsKeys.PREFIX_CONTACT_POSTER + matchedKey, null)
                }
            }

            if (b64.isNullOrBlank()) {
                b64 = xPrefs.getString(GlassPrefsKeys.KEY_GLOBAL_POSTER, null)
            }

            if (b64.isNullOrBlank()) return null
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }
}
