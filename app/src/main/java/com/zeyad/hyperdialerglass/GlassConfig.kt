package com.zeyad.hyperdialerglass

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.net.Uri
import android.util.Base64
import de.robv.android.xposed.XSharedPreferences

object GlassPrefsKeys {
    const val PKG = "com.zeyad.hyperdialerglass"
    const val PREFS_NAME = "glass_prefs"
    val PROVIDER_URI: Uri = Uri.parse("content://com.zeyad.hyperdialerglass.provider/config")

    const val KEY_FROST_LEVEL = "frost_level"
    const val KEY_FONT_STYLE = "font_style"
    const val KEY_FONT_SCALE = "font_scale"
    const val KEY_HAPTICS = "haptics_enabled"
    const val KEY_SLIDE_ANSWER = "slide_to_answer"
    const val KEY_POSTER_BLUR = "poster_blur"
    const val KEY_GLOBAL_POSTER = "poster_global_b64"
    const val KEY_CONTACT_LIST = "poster_contact_keys"
    const val PREFIX_CONTACT_POSTER = "poster_c_"
}

data class RuntimeGlassConfig(
    val frostLevel: Int = 1,
    val fontStyle: Int = 1,
    val fontScaleIndex: Int = 1,
    val hapticsEnabled: Boolean = true,
    val slideToAnswer: Boolean = true,
    val posterBlur: Boolean = false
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

class GlassConfigProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor {
        val ctx = context ?: return MatrixCursor(arrayOf("k", "v"))
        val prefs = try {
            @Suppress("DEPRECATION")
            ctx.getSharedPreferences(GlassPrefsKeys.PREFS_NAME, Context.MODE_WORLD_READABLE)
        } catch (_: SecurityException) {
            ctx.getSharedPreferences(GlassPrefsKeys.PREFS_NAME, Context.MODE_PRIVATE)
        }

        val cursor = MatrixCursor(arrayOf("k", "v"))
        cursor.addRow(arrayOf(GlassPrefsKeys.KEY_FROST_LEVEL, prefs.getInt(GlassPrefsKeys.KEY_FROST_LEVEL, 1).toString()))
        cursor.addRow(arrayOf(GlassPrefsKeys.KEY_FONT_STYLE, prefs.getInt(GlassPrefsKeys.KEY_FONT_STYLE, 1).toString()))
        cursor.addRow(arrayOf(GlassPrefsKeys.KEY_FONT_SCALE, prefs.getInt(GlassPrefsKeys.KEY_FONT_SCALE, 1).toString()))
        cursor.addRow(arrayOf(GlassPrefsKeys.KEY_HAPTICS, prefs.getBoolean(GlassPrefsKeys.KEY_HAPTICS, true).toString()))
        cursor.addRow(arrayOf(GlassPrefsKeys.KEY_SLIDE_ANSWER, prefs.getBoolean(GlassPrefsKeys.KEY_SLIDE_ANSWER, true).toString()))
        cursor.addRow(arrayOf(GlassPrefsKeys.KEY_POSTER_BLUR, prefs.getBoolean(GlassPrefsKeys.KEY_POSTER_BLUR, false).toString()))

        val caller = uri.getQueryParameter("caller")?.trim()?.lowercase().orEmpty()
        var b64: String? = null
        if (caller.isNotEmpty()) {
            val keys = prefs.getString(GlassPrefsKeys.KEY_CONTACT_LIST, "").orEmpty()
                .split(",").map { it.trim() }.filter { it.isNotEmpty() }
            val matched = keys.firstOrNull { k ->
                val nk = k.lowercase()
                caller.contains(nk) || nk.contains(caller)
            }
            if (matched != null) {
                b64 = prefs.getString(GlassPrefsKeys.PREFIX_CONTACT_POSTER + matched, null)
            }
        }
        if (b64.isNullOrBlank()) {
            b64 = prefs.getString(GlassPrefsKeys.KEY_GLOBAL_POSTER, null)
        }
        if (!b64.isNullOrBlank()) {
            cursor.addRow(arrayOf("poster_b64", b64))
        }
        return cursor
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}

object HookConfigReader {
    private val xPrefs: XSharedPreferences by lazy {
        XSharedPreferences(GlassPrefsKeys.PKG, GlassPrefsKeys.PREFS_NAME).apply {
            makeWorldReadable()
        }
    }

    fun read(context: Context? = null): RuntimeGlassConfig {
        if (context != null) {
            val fromProvider = runCatching {
                val map = HashMap<String, String>()
                context.contentResolver.query(GlassPrefsKeys.PROVIDER_URI, null, null, null, null)?.use { c ->
                    while (c.moveToNext()) {
                        map[c.getString(0)] = c.getString(1)
                    }
                }
                if (map.isNotEmpty()) {
                    RuntimeGlassConfig(
                        frostLevel = map[GlassPrefsKeys.KEY_FROST_LEVEL]?.toIntOrNull() ?: 1,
                        fontStyle = map[GlassPrefsKeys.KEY_FONT_STYLE]?.toIntOrNull() ?: 1,
                        fontScaleIndex = map[GlassPrefsKeys.KEY_FONT_SCALE]?.toIntOrNull() ?: 1,
                        hapticsEnabled = map[GlassPrefsKeys.KEY_HAPTICS]?.toBooleanStrictOrNull() ?: true,
                        slideToAnswer = map[GlassPrefsKeys.KEY_SLIDE_ANSWER]?.toBooleanStrictOrNull() ?: true,
                        posterBlur = map[GlassPrefsKeys.KEY_POSTER_BLUR]?.toBooleanStrictOrNull() ?: false
                    )
                } else null
            }.getOrNull()
            if (fromProvider != null) return fromProvider
        }

        return runCatching {
            xPrefs.reload()
            RuntimeGlassConfig(
                frostLevel = xPrefs.getInt(GlassPrefsKeys.KEY_FROST_LEVEL, 1),
                fontStyle = xPrefs.getInt(GlassPrefsKeys.KEY_FONT_STYLE, 1),
                fontScaleIndex = xPrefs.getInt(GlassPrefsKeys.KEY_FONT_SCALE, 1),
                hapticsEnabled = xPrefs.getBoolean(GlassPrefsKeys.KEY_HAPTICS, true),
                slideToAnswer = xPrefs.getBoolean(GlassPrefsKeys.KEY_SLIDE_ANSWER, true),
                posterBlur = xPrefs.getBoolean(GlassPrefsKeys.KEY_POSTER_BLUR, false)
            )
        }.getOrDefault(RuntimeGlassConfig())
    }

    fun loadPosterBitmap(context: Context?, callerNameOrNumber: String?): Bitmap? {
        if (context != null) {
            val fromProvider = runCatching {
                val uri = GlassPrefsKeys.PROVIDER_URI.buildUpon()
                    .appendQueryParameter("caller", callerNameOrNumber.orEmpty())
                    .build()
                var b64: String? = null
                context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                    while (c.moveToNext()) {
                        if (c.getString(0) == "poster_b64") {
                            b64 = c.getString(1)
                            break
                        }
                    }
                }
                if (!b64.isNullOrBlank()) {
                    val bytes = Base64.decode(b64, Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                } else null
            }.getOrNull()
            if (fromProvider != null) return fromProvider
        }

        return runCatching {
            xPrefs.reload()
            val query = callerNameOrNumber.orEmpty().trim().lowercase()
            var b64: String? = null
            if (query.isNotEmpty()) {
                val keys = xPrefs.getString(GlassPrefsKeys.KEY_CONTACT_LIST, "").orEmpty()
                    .split(",").map { it.trim() }.filter { it.isNotEmpty() }
                val matched = keys.firstOrNull { k ->
                    val nk = k.lowercase()
                    query.contains(nk) || nk.contains(query)
                }
                if (matched != null) {
                    b64 = xPrefs.getString(GlassPrefsKeys.PREFIX_CONTACT_POSTER + matched, null)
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
