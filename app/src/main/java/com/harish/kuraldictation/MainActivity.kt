package com.harish.kuraldictation
import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*

/** Premium liquid-glass UI: deep navy gradient, frosted glass cards, teal accent, waveform logo. */
class MainActivity : ComponentActivity() {
    override fun onCreate(s: Bundle?) { super.onCreate(s); setContent { KuralApp() } }
}
@Composable fun Glass(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
        .background(Color.White.copy(alpha = 0.08f))
        .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(28.dp)).padding(20.dp), content = content)
}
@Composable fun KuralApp() {
    val ctx = LocalContext.current
    var enabled by remember { mutableStateOf(Prefs.enabled(ctx)) }
    var lang by remember { mutableStateOf(Prefs.language(ctx)) }
    val micPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
        listOf(Color(0xFF0B1020), Color(0xFF12203F), Color(0xFF0E2A2E))))) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Spacer(Modifier.height(24.dp))
            Text("▂▄▆█▆▄▂", color = Color(0xFF2DD4BF), fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text("Kural Dictation", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
            Text("Pesunga. Text varum. Endha app-layum.", color = Color.White.copy(alpha = .7f), fontSize = 16.sp)
            Glass {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Dictation ON / OFF", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(if (enabled) "Background-la ready. Volume 3 times press pannunga."
                             else "OFF-na background-la edhuvum run aagaadhu.",
                             color = Color.White.copy(alpha = .7f), fontSize = 14.sp)
                    }
                    Switch(checked = enabled, onCheckedChange = { v ->
                        enabled = v; Prefs.setEnabled(ctx, v)
                        if (v) { micPerm.launch(Manifest.permission.RECORD_AUDIO)
                                 notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
                                 DictationForegroundService.start(ctx) }
                        else DictationForegroundService.stop(ctx)
                    }, colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Color(0xFF2DD4BF)))
                }
            }
            Glass {
                Text("Language", color = Color.White, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf("ta-IN" to "தமிழ்", "en-IN" to "English (India)").forEach { (code, label) ->
                        FilterChip(selected = lang == code, onClick = { lang = code; Prefs.setLanguage(ctx, code) },
                            label = { Text(label) })
                    }
                }
                Text("Tanglish pesina Tamil mode best. English words konjam maaralam.",
                    color = Color.White.copy(alpha = .6f), fontSize = 13.sp)
            }
            Glass {
                Text("Setup — 3 steps", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(Modifier.height(10.dp))
                Button(onClick = { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                    Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2DD4BF))) {
                    Text("1. Accessibility ON pannunga", color = Color(0xFF06231F)) }
                Spacer(Modifier.height(8.dp))
                Button(onClick = { ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${ctx.packageName}"))) }, Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = .15f))) {
                    Text("2. Floating bubble permission", color = Color.White) }
                Spacer(Modifier.height(8.dp))
                Text("3. Endha app-layum text box tap pannunga → Volume button 3 times press → pesunga → text type aagum. Bubble tap panna stop.",
                    color = Color.White.copy(alpha = .8f), fontSize = 14.sp)
            }
            Text("Ungal voice mattum. Vera yaar pesuradhayum record pannaadhu. Audio save aagaadhu.",
                color = Color.White.copy(alpha = .5f), fontSize = 13.sp)
        }
    }
}
