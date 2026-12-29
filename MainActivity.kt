package com.typereel

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.*

val Violet = Color(0xFF8B3DFF)
val Cyan = Color(0xFF12E5F0)
val ACCENTS = listOf(0xFF8B3DFF.toInt(), 0xFF12E5F0.toInt(), 0xFFFFAE00.toInt(), 0xFFE040FB.toInt())

val TEMPLATES = listOf(
    Reel("Stay Bold", "Kinetic Pop", ACCENTS[0]),
    Reel("Create Bold Stories", "Slide Up", ACCENTS[1]),
    Reel("Make a Statement", "Bounce", ACCENTS[3]),
    Reel("Unleash Your Voice", "Fade Word", ACCENTS[2]),
    Reel("Move Fast", "Glitch", ACCENTS[1]),
    Reel("Neon Rhythm", "Typewriter", ACCENTS[2]),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Violet, secondary = Cyan, background = Color(0xFF101017))) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    var open by remember { mutableStateOf<Reel?>(null) }
                    val current = open
                    if (current == null) Home { open = it } else Editor(current) { open = null }
                }
            }
        }
    }
}

@Composable
fun Preview(reel: Reel, time: Float, modifier: Modifier) {
    Canvas(modifier.clipToBounds()) {
        drawIntoCanvas { drawReel(it.nativeCanvas, size.width.toInt(), size.height.toInt(), reel, time) }
    }
}

@Composable
fun Home(onOpen: (Reel) -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("TypeReel", color = Violet, fontSize = 32.sp)
        Spacer(Modifier.height(12.dp))
        Button({ onOpen(Reel("Your text here", "Kinetic Pop", ACCENTS[0])) }) { Text("+ New Reel") }
        Spacer(Modifier.height(12.dp))
        LazyVerticalGrid(GridCells.Fixed(2), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(TEMPLATES) { t -> Preview(t, SECONDS, Modifier.fillMaxWidth().aspectRatio(9f / 16f).clickable { onOpen(t) }) }
        }
    }
}

@Composable
fun Editor(start: Reel, onBack: () -> Unit) {
    var reel by remember { mutableStateOf(start) }
    var time by remember { mutableFloatStateOf(0f) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var full by remember { mutableStateOf(true) }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    BackHandler(enabled = !busy) { onBack() }
    LaunchedEffect(Unit) {
        val begin = withFrameNanos { it }
        while (true) withFrameNanos { time = ((it - begin) / 1e9f) % SECONDS }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onBack, enabled = !busy) { Text("← Back") }
            Button(enabled = !busy, onClick = {
                busy = true
                status = "Video बन रहा है..."
                val snapshot = reel
                val (w, h) = if (full) 1080 to 1920 else 720 to 1280
                scope.launch {
                    try {
                        val uri = withContext(Dispatchers.Default) { exportReel(ctx.applicationContext, snapshot, w, h) }
                        status = "Movies/TypeReel में save हो गया"
                        val send = Intent(Intent.ACTION_SEND).setType("video/mp4").putExtra(Intent.EXTRA_STREAM, uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        ctx.startActivity(Intent.createChooser(send, "Share"))
                    } catch (e: Exception) {
                        status = "Export नहीं हुआ: ${e.message}. 720p आज़माइए।"
                    }
                    busy = false
                }
            }) { Text("Export MP4") }
        }
        Text(status)
        Preview(reel, time, Modifier.height(360.dp).aspectRatio(9f / 16f))
        OutlinedTextField(reel.text, { reel = reel.copy(text = it) }, Modifier.fillMaxWidth(), label = { Text("Text") })
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ANIMS.forEach { a -> FilterChip(reel.anim == a, { reel = reel.copy(anim = a) }, { Text(a) }) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ACCENTS.forEach { col ->
                Button({ reel = reel.copy(accent = col) }, Modifier.size(44.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(col))) {}
            }
        }
        Text("Speed ${"%.1f".format(reel.speed)}x")
        Slider(reel.speed, { reel = reel.copy(speed = it) }, valueRange = 0.5f..2f)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!full, { full = false }, { Text("720p") })
            FilterChip(full, { full = true }, { Text("1080p") })
        }
    }
}
