package dev.sakura.mobile

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun DashboardScreen(
    status: JSONObject?,
    art: ByteArray?,
    online: Boolean,
    onCommand: (String, JSONObject) -> Unit,
    onExit: () -> Unit,
) {
    val media = status?.optJSONObject("media")
    val title = media?.optString("title")?.ifBlank { "Nothing playing" } ?: "Nothing playing"
    val artist = media?.optString("artist").orEmpty()
    val playing = status?.optBoolean("playing", false) ?: false
    val sync = status?.optJSONObject("sync")
    val mobileControl = status?.optJSONObject("mobile_control")
    val controlledDevices = mobileControl?.optJSONObject("devices")
    val game = sync?.optString("detected_game", "Desktop") ?: "Desktop"
    val channel = sync?.optString("channel").orEmpty()
    val bars = remember(status) {
        val array = status?.optJSONArray("bars")
        (0 until (array?.length() ?: 0)).map { array?.optDouble(it, 0.0)?.toFloat() ?: 0f }
    }
    var clock by remember { mutableStateOf(currentClock()) }
    LaunchedEffect(Unit) {
        while (true) {
            clock = currentClock()
            delay(1000)
        }
    }
    val bitmap = remember(art) {
        art?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull() }
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xff100b20), Color(0xff32132e))))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("桜 / SAKURA", color = Color(0xfff478d7), fontSize = 22.sp, fontWeight = FontWeight.Medium)
            Text(clock, color = Color(0xfff5d9ef), fontSize = 30.sp)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xff39253e)),
            contentAlignment = Alignment.Center,
        ) {
            if (bitmap != null) {
                Image(
                    bitmap.asImageBitmap(),
                    contentDescription = "Album art",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Text("✿", fontSize = 64.sp, color = Color(0xfff478d7))
            }
        }
        Text(title, color = Color(0xfff5d9ef), fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
        if (artist.isNotBlank()) Text(artist, color = Color(0xffc393cc), fontSize = 20.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DashboardTransport("‹", !online) { onCommand("previous", JSONObject()) }
            DashboardTransport(if (playing) "Ⅱ" else "▶", !online) { onCommand("play_pause", JSONObject()) }
            DashboardTransport("›", !online) { onCommand("next", JSONObject()) }
        }
        ResourceStats(status?.optJSONObject("stats"))
        Visualizer(bars, Modifier.fillMaxWidth().height(150.dp))
        if (mobileControl?.optString("owner") == "mobile") {
            val names = mutableListOf<String>()
            controlledDevices?.keys()?.forEach { names += when (it) {
                "keyboard" -> "K55 Core RGB"
                "ram" -> "Vengeance RGB Pro"
                "mouse" -> "Harpoon RGB"
                else -> it
            } }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    if (names.isEmpty()) "Sakura Mobile is controlling RGB" else "Sakura Mobile is controlling \${names.joinToString(", ")}",
                    color = Color(0xffc393cc),
                    fontSize = 13.sp,
                )
                Button(
                    enabled = online,
                    onClick = { onCommand("end_control", JSONObject()) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("End RGB control · Return to Sakura") }
            }
        }
        Text(
            listOfNotNull(
                if (game != "Desktop") "Game: $game" else null,
                if (channel.isNotBlank()) "Voice: $channel" else null,
            ).joinToString("  •  "),
            color = Color(0xffa982b5),
            fontSize = 12.sp,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Music" to "music", "Media" to "media", "Discord" to "discord").forEach { (label, action) ->
                OutlinedButton(
                    onClick = { onCommand(action, JSONObject()) },
                    modifier = Modifier.weight(1f),
                ) { Text(label, fontSize = 12.sp) }
            }
        }
        TextButton(onClick = onExit) { Text("Back to controls") }
    }
}

@Composable
private fun DashboardTransport(label: String, disabled: Boolean, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        enabled = !disabled,
        modifier = Modifier.size(56.dp),
        contentPadding = PaddingValues(0.dp),
    ) { Text(label, fontSize = 22.sp) }
}

@Composable
private fun ResourceStats(stats: JSONObject?) {
    val entries = listOf(
        "CPU" to stats?.optDouble("cpu", Double.NaN),
        "GPU" to stats?.optDouble("gpu", Double.NaN),
        "MEMORY" to stats?.optDouble("memory", Double.NaN),
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        entries.forEach { (label, value) ->
            val level = value?.takeIf { it.isFinite() }?.coerceIn(0.0, 100.0)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(label, color = Color(0xffc393cc), fontSize = 12.sp)
                Text(if (level == null) "—" else "${level.toInt()}%", color = Color(0xfff5d9ef), fontSize = 15.sp)
            }
            LinearProgressIndicator(
                progress = { (level ?: 0.0).toFloat() / 100f },
                modifier = Modifier.fillMaxWidth().height(2.dp).clip(RoundedCornerShape(2.dp)),
                color = Color(0xfff478d7),
                trackColor = Color(0xff352b40),
            )
        }
    }
}

@Composable
private fun Visualizer(bars: List<Float>, modifier: Modifier) {
    Canvas(modifier) {
        if (bars.isEmpty()) return@Canvas
        val step = size.width / 80f
        bars.take(80).forEachIndexed { index, value ->
            val height = (size.height * value.coerceIn(0f, 1f)).coerceAtLeast(2f)
            drawRoundRect(
                color = Color(0xfff478d7).copy(alpha = 0.72f),
                topLeft = Offset(index * step, size.height - height),
                size = Size(step * 0.38f, height),
                cornerRadius = CornerRadius(2f, 2f),
            )
        }
    }
}

private fun currentClock(): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
