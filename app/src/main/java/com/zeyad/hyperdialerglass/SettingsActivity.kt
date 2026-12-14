package com.zeyad.hyperdialerglass

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import java.io.ByteArrayOutputStream

class SettingsActivity : ComponentActivity() {

    @SuppressLint("WorldReadableFiles")
    private fun openWorldReadablePrefs() = try {
        @Suppress("DEPRECATION")
        getSharedPreferences(GlassPrefsKeys.PREFS_NAME, Context.MODE_WORLD_READABLE)
    } catch (_: SecurityException) {
        getSharedPreferences(GlassPrefsKeys.PREFS_NAME, Context.MODE_PRIVATE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val prefs = openWorldReadablePrefs()

        setContent {
            val isDark = isSystemInDarkTheme()
            MaterialTheme(colorScheme = if (isDark) darkColorScheme() else lightColorScheme()) {
                SettingsScreen(
                    isDark = isDark,
                    prefs = prefs,
                    encodeUriToB64 = { uri -> encodePosterUri(uri) }
                )
            }
        }
    }

    private fun encodePosterUri(uri: Uri): String? {
        return runCatching {
            contentResolver.openInputStream(uri)?.use { stream ->
                val raw = BitmapFactory.decodeStream(stream) ?: return null
                val maxDim = 960
                val scale = minOf(maxDim.toFloat() / raw.width, maxDim.toFloat() / raw.height, 1f)
                val scaled = Bitmap.createScaledBitmap(
                    raw,
                    (raw.width * scale).toInt().coerceAtLeast(1),
                    (raw.height * scale).toInt().coerceAtLeast(1),
                    true
                )
                val baos = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 76, baos)
                Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            }
        }.getOrNull()
    }
}

@Composable
private fun SettingsScreen(
    isDark: Boolean,
    prefs: android.content.SharedPreferences,
    encodeUriToB64: (Uri) -> String?
) {
    val context = LocalContext.current
    val hazeState = remember { HazeState() }

    var frostLevel by remember { mutableIntStateOf(prefs.getInt(GlassPrefsKeys.KEY_FROST_LEVEL, 1)) }
    var fontStyle by remember { mutableIntStateOf(prefs.getInt(GlassPrefsKeys.KEY_FONT_STYLE, 1)) }
    var fontScale by remember { mutableIntStateOf(prefs.getInt(GlassPrefsKeys.KEY_FONT_SCALE, 1)) }
    var haptics by remember { mutableStateOf(prefs.getBoolean(GlassPrefsKeys.KEY_HAPTICS, true)) }
    var slideAnswer by remember { mutableStateOf(prefs.getBoolean(GlassPrefsKeys.KEY_SLIDE_ANSWER, true)) }
    var posterBlur by remember { mutableStateOf(prefs.getBoolean(GlassPrefsKeys.KEY_POSTER_BLUR, false)) }
    var hasGlobalPoster by remember { mutableStateOf(!prefs.getString(GlassPrefsKeys.KEY_GLOBAL_POSTER, null).isNullOrBlank()) }

    var contactKeyInput by remember { mutableStateOf("") }
    var savedContactKeys by remember {
        mutableStateOf(
            prefs.getString(GlassPrefsKeys.KEY_CONTACT_LIST, "").orEmpty()
                .split(",").map { it.trim() }.filter { it.isNotEmpty() }
        )
    }

    val globalPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val b64 = encodeUriToB64(uri)
            if (b64 != null) {
                prefs.edit().putString(GlassPrefsKeys.KEY_GLOBAL_POSTER, b64).apply()
                hasGlobalPoster = true
                Toast.makeText(context, "Global Call Poster saved!", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val contactPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val key = contactKeyInput.trim()
        if (uri != null && key.isNotEmpty()) {
            val b64 = encodeUriToB64(uri)
            if (b64 != null) {
                val updated = (savedContactKeys + key).distinct()
                prefs.edit()
                    .putString(GlassPrefsKeys.PREFIX_CONTACT_POSTER + key, b64)
                    .putString(GlassPrefsKeys.KEY_CONTACT_LIST, updated.joinToString(","))
                    .apply()
                savedContactKeys = updated
                contactKeyInput = ""
                Toast.makeText(context, "Poster saved for $key!", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val bgBrush = if (isDark) {
        Brush.verticalGradient(listOf(Color(0xFF0E131D), Color(0xFF080A0F)))
    } else {
        Brush.verticalGradient(listOf(Color(0xFFEAF0FA), Color(0xFFF7F9FC)))
    }
    val fg = if (isDark) Color.White else Color(0xFF11141C)
    val sub = if (isDark) Color.White.copy(alpha = 0.62f) else Color(0xFF5D6577)

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(hazeState)
                .background(bgBrush)
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text("HyperDialer Liquid Glass", color = fg, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text("v3.1 — Posters, Fonts, Glass, Blur & One-Tap Apply", color = sub, fontSize = 13.sp)
            }

            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFF007AFF))
                        .clickable {
                            val ok = runCatching {
                                val p = Runtime.getRuntime().exec(arrayOf("su", "-c", "am force-stop com.android.contacts; am force-stop com.android.incallui"))
                                p.waitFor() == 0
                            }.getOrDefault(false)
                            Toast.makeText(context, if (ok) "Applied! Dialer restarted." else "Grant Root to auto-restart.", Toast.LENGTH_SHORT).show()
                        }
                        .padding(vertical = 13.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Apply & Force Stop Dialer Now", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }

            item {
                GlassSettingsCard(hazeState, isDark) {
                    Text("Liquid Glass & Motion", color = fg, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))

                    ChoiceRow("Frosted Glass", listOf("Subtle", "Balanced", "Strong"), frostLevel, fg, isDark) {
                        frostLevel = it
                        prefs.edit().putInt(GlassPrefsKeys.KEY_FROST_LEVEL, it).apply()
                    }
                    ToggleRow("Slide to Answer", slideAnswer, fg) {
                        slideAnswer = it
                        prefs.edit().putBoolean(GlassPrefsKeys.KEY_SLIDE_ANSWER, it).apply()
                    }
                    ToggleRow("Haptic Vibration", haptics, fg) {
                        haptics = it
                        prefs.edit().putBoolean(GlassPrefsKeys.KEY_HAPTICS, it).apply()
                    }
                    ToggleRow("Poster Background Blur", posterBlur, fg) {
                        posterBlur = it
                        prefs.edit().putBoolean(GlassPrefsKeys.KEY_POSTER_BLUR, it).apply()
                    }
                }
            }

            item {
                GlassSettingsCard(hazeState, isDark) {
                    Text("Contacts & Caller Name Font", color = fg, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))

                    ChoiceRow("Font Style", listOf("Default", "iOS Bold", "Serif", "Mono"), fontStyle, fg, isDark) {
                        fontStyle = it
                        prefs.edit().putInt(GlassPrefsKeys.KEY_FONT_STYLE, it).apply()
                    }
                    Spacer(Modifier.height(8.dp))
                    ChoiceRow("Font Size", listOf("Small", "Medium", "Large"), fontScale, fg, isDark) {
                        fontScale = it
                        prefs.edit().putInt(GlassPrefsKeys.KEY_FONT_SCALE, it).apply()
                    }
                }
            }

            item {
                GlassSettingsCard(hazeState, isDark) {
                    Text("Global Call Poster (All Callers)", color = fg, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text("Applies a single custom photo background to every call.", color = sub, fontSize = 12.sp)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0xFF007AFF))
                                .clickable { globalPicker.launch("image/*") }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (hasGlobalPoster) "Change Photo" else "Pick Photo", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (hasGlobalPoster) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(0xFFFF3B30).copy(alpha = 0.85f))
                                    .clickable {
                                        prefs.edit().remove(GlassPrefsKeys.KEY_GLOBAL_POSTER).apply()
                                        hasGlobalPoster = false
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Text("Remove", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            item {
                GlassSettingsCard(hazeState, isDark) {
                    Text("Per-Contact Call Poster", color = fg, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text("Type a contact name or phone number, then pick their own photo.", color = sub, fontSize = 12.sp)
                    Spacer(Modifier.height(10.dp))

                    OutlinedTextField(
                        value = contactKeyInput,
                        onValueChange = { contactKeyInput = it },
                        label = { Text("Contact name or number") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (contactKeyInput.isNotBlank()) Color(0xFF34C759) else Color.Gray.copy(alpha = 0.4f))
                            .clickable(enabled = contactKeyInput.isNotBlank()) { contactPicker.launch("image/*") }
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Assign Photo to Contact", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            items(savedContactKeys) { key ->
                GlassSettingsCard(hazeState, isDark) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Custom Poster: $key", color = fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Icon(
                            Icons.Rounded.Delete,
                            contentDescription = "Delete",
                            tint = Color(0xFFFF3B30),
                            modifier = Modifier
                                .size(22.dp)
                                .clickable {
                                    val updated = savedContactKeys.filterNot { it == key }
                                    prefs.edit()
                                        .remove(GlassPrefsKeys.PREFIX_CONTACT_POSTER + key)
                                        .putString(GlassPrefsKeys.KEY_CONTACT_LIST, updated.joinToString(","))
                                        .apply()
                                    savedContactKeys = updated
                                }
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun GlassSettingsCard(
    hazeState: HazeState,
    isDark: Boolean,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(24.dp)
    val tint = if (isDark) Color(0xFF1A202E).copy(alpha = 0.62f) else Color.White.copy(alpha = 0.76f)
    val rim = Brush.linearGradient(
        if (isDark) listOf(Color.White.copy(alpha = 0.38f), Color.White.copy(alpha = 0.08f))
        else listOf(Color.White, Color(0xFFCBD5E1).copy(alpha = 0.55f))
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .hazeEffect(
                state = hazeState,
                style = HazeStyle(
                    backgroundColor = tint,
                    tints = listOf(HazeTint(tint)),
                    blurRadius = 22.dp
                )
            )
            .border(1.dp, rim, shape)
            .padding(16.dp)
    ) {
        content()
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, fg: Color, onChecked: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = fg, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Switch(
            checked = checked,
            onCheckedChange = onChecked,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Color(0xFF34C759))
        )
    }
}

@Composable
private fun ChoiceRow(
    label: String,
    options: List<String>,
    selected: Int,
    fg: Color,
    isDark: Boolean,
    onSelect: (Int) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(label, color = fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEachIndexed { idx, title ->
                val active = idx == selected
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            when {
                                active -> Color(0xFF007AFF)
                                isDark -> Color.White.copy(alpha = 0.10f)
                                else -> Color(0xFFE4E8F0)
                            }
                        )
                        .clickable { onSelect(idx) }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = title,
                        color = if (active) Color.White else fg,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }
    }
}
