package com.example.ui.screens

import com.example.platform.*

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.audio.NativeAudioPlayer
import com.example.ui.audio.SoundEffectsHelper
import com.example.ui.data.ScoreManager
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.painterResource
import kotlin.math.abs
import kotlin.math.roundToInt

/** Game id of the 360° fruit market (see GameRegistry). */
const val FRUIT_MARKET_VR_GAME_ID = 30

private const val FINDS_PER_ROUND = 8
private const val GAZE_MS = 1300L
private const val VIEWER_MINUTES = 5

/** A fruit placed in the round market: [yaw] around the child (0–360°), [pitch] up/down. */
private data class MarketFruit(val word: TapWord, val yaw: Float, val pitch: Float)

/** One stall: centre angle and awning colours. */
private data class Stall(val yaw: Float, val awning: Color, val stripe: Color)

private val stalls = listOf(
    Stall(0f, Color(0xFFFF6B6B), Color.White),
    Stall(72f, Color(0xFF4DA8FF), Color.White),
    Stall(144f, Color(0xFFFFB627), Color.White),
    Stall(216f, Color(0xFF59C173), Color.White),
    Stall(288f, Color(0xFFB46BFF), Color.White)
)

private const val STALL_HALF_WIDTH = 24f
private const val FRUIT_SIZE = 15f   // degrees

/** Two fruits on each stall's table. */
private fun placeFruits(words: List<TapWord>): List<MarketFruit> =
    words.take(stalls.size * 2).mapIndexed { i, w ->
        val st = stalls[i / 2]
        MarketFruit(w, st.yaw + if (i % 2 == 0) -11f else 11f, -4f)
    }

/** -180..180 */
private fun wrap(d: Float): Float {
    var x = d % 360f
    if (x > 180f) x -= 360f
    if (x < -180f) x += 360f
    return x
}

/** Spoken phrases of this game (voice clips are made for them). */
fun fruitMarketVrPhrases(): List<String> =
    fruitMarketWords().map { "${it.kannada} ಎಲ್ಲಿದೆ?" } + listOf("ಭೇಷ್!", "ಹಣ್ಣಿನ ಮಾರುಕಟ್ಟೆ")

private enum class MarketMode { Choose, Explore, Find }

@Composable
fun FruitMarketVrScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    KeepScreenOn()

    val fruits = remember { placeFruits(fruitMarketWords()) }
    val look by rememberLookDirection()
    val hasSensor = look != null

    // Where "straight ahead" is (set when the sensor first reports, and by "Look ahead")
    var baseYaw by remember { mutableStateOf<Float?>(null) }
    var dragYaw by remember { mutableStateOf(0f) }
    var dragPitch by remember { mutableStateOf(0f) }
    LaunchedEffect(hasSensor) { if (hasSensor && baseYaw == null) baseYaw = look?.yaw }
    val viewYaw = wrap((look?.yaw ?: 0f) - (baseYaw ?: 0f) + dragYaw)
    val viewPitch = ((look?.pitch ?: 0f) + dragPitch).coerceIn(-45f, 45f)

    var mode by remember { mutableStateOf(MarketMode.Choose) }
    var viewer by remember { mutableStateOf(false) }
    var breakMessage by remember { mutableStateOf(false) }

    // Explore
    var picked by remember { mutableStateOf<Int?>(null) }
    // Find
    var targets by remember { mutableStateOf(listOf<Int>()) }
    var round by remember { mutableStateOf(0) }
    var found by remember { mutableStateOf(0) }
    var mistakes by remember { mutableStateOf(0) }
    var finished by remember { mutableStateOf(false) }
    var flash by remember { mutableStateOf<Pair<Int, Boolean>?>(null) }
    val target = targets.getOrNull(round)

    fun say(text: String) = NativeAudioPlayer.playPhonics(context, text)

    fun askTarget() {
        val t = targets.getOrNull(round) ?: return
        say("${fruits[t].word.kannada} ಎಲ್ಲಿದೆ?")
    }

    fun startFind() {
        targets = fruits.indices.shuffled().take(FINDS_PER_ROUND)
        round = 0; found = 0; mistakes = 0; finished = false; flash = null
        mode = MarketMode.Find
    }

    LaunchedEffect(mode, round, targets) {
        if (mode == MarketMode.Find && !finished) { delay(400); askTarget() }
    }

    fun select(i: Int) {
        val w = fruits[i].word
        when (mode) {
            MarketMode.Explore, MarketMode.Choose -> {
                picked = i
                SoundEffectsHelper.playPop(context)
                say(w.sentence)
            }
            MarketMode.Find -> {
                if (finished || target == null) return
                if (i == target) {
                    flash = i to true
                    found += 1
                    SoundEffectsHelper.playSuccess(context)
                    say("ಭೇಷ್!")
                    if (round + 1 >= targets.size) {
                        finished = true
                        SoundEffectsHelper.playApplause()
                        val stars = if (mistakes <= 1) 3 else if (mistakes <= 4) 2 else 1
                        try { ScoreManager.addCoins(context, "fruit_market_vr", FINDS_PER_ROUND + stars * 2) } catch (e: Exception) {}
                    } else round += 1
                } else {
                    flash = i to false
                    mistakes += 1
                    SoundEffectsHelper.playOops(context)
                    say(w.sentence)
                }
            }
        }
    }

    // Gaze: the fruit under the dot in the middle is chosen after looking at it for a moment
    val gazed = fruits.indices
        .map { it to (abs(wrap(fruits[it].yaw - viewYaw)) + abs(fruits[it].pitch - viewPitch)) }
        .filter { it.second < 8f }
        .minByOrNull { it.second }?.first
    var gazeProgress by remember { mutableStateOf(0f) }
    var cooldown by remember { mutableStateOf<Int?>(null) }
    if (gazed != cooldown && cooldown != null) cooldown = null
    LaunchedEffect(gazed, mode, round, cooldown) {
        gazeProgress = 0f
        val g = gazed ?: return@LaunchedEffect
        if (g == cooldown || mode == MarketMode.Choose || finished) return@LaunchedEffect
        val start = currentTimeMillis()
        while (gazeProgress < 1f) {
            delay(16)
            gazeProgress = ((currentTimeMillis() - start).toFloat() / GAZE_MS).coerceAtMost(1f)
        }
        cooldown = g
        gazeProgress = 0f
        select(g)
    }

    LaunchedEffect(flash) { if (flash != null) { delay(700); flash = null } }

    // Short sessions in the viewer: back to the phone view after a few minutes
    LaunchedEffect(viewer) {
        if (viewer) {
            delay(VIEWER_MINUTES * 60_000L)
            viewer = false
            breakMessage = true
        }
    }

    val dragModifier = Modifier.pointerInput(Unit) {
        detectDragGestures { change, amount ->
            change.consume()
            val ppd = size.width / 70f
            dragYaw -= amount.x / ppd
            dragPitch = (dragPitch + amount.y / ppd).coerceIn(-45f, 45f)
        }
    }

    if (viewer) {
        // Split screen for a Cardboard-style viewer: one picture per eye, chosen by looking only
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            Row(Modifier.fillMaxSize()) {
                listOf(-1.5f, 1.5f).forEach { eye ->
                    MarketView(
                        viewYaw + eye, viewPitch, 80f, fruits, gazed, gazeProgress,
                        highlight = if (mode == MarketMode.Find) null else picked,
                        flash = flash, showNames = mode == MarketMode.Explore,
                        onTap = null,
                        modifier = Modifier.weight(1f).fillMaxHeight().padding(horizontal = 2.dp)
                    )
                }
            }
            // Prompt for both eyes
            val prompt = if (mode == MarketMode.Find) target?.let { "${fruits[it].word.kannada} ಎಲ್ಲಿದೆ?" } else picked?.let { fruits[it].word.kannada }
            if (prompt != null) Row(Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(top = 10.dp)) {
                repeat(2) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text(prompt, Modifier.background(Color(0xCC0B3B66), RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 4.dp),
                            color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
            Text(
                "✕", Modifier.align(Alignment.BottomCenter).padding(10.dp).clip(CircleShape).background(Color(0x99FFFFFF))
                    .clickable { viewer = false }.padding(horizontal = 14.dp, vertical = 6.dp),
                fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Color.Black
            )
        }
        return
    }

    Box(Modifier.fillMaxSize().background(Color(0xFFBFE6FF))) {
        MarketView(
            viewYaw, viewPitch, 70f, fruits, gazed, gazeProgress,
            highlight = if (mode == MarketMode.Find) null else picked,
            flash = flash, showNames = mode == MarketMode.Explore,
            onTap = { i -> if (mode != MarketMode.Choose) { cooldown = i; select(i) } },
            modifier = Modifier.fillMaxSize().then(dragModifier)
        )

        // Turn hint towards the fruit to find
        if (mode == MarketMode.Find && target != null && !finished) {
            val d = wrap(fruits[target].yaw - viewYaw)
            if (abs(d) > 32f) {
                Text(
                    if (d < 0) "←  Turn" else "Turn  →",
                    Modifier.align(if (d < 0) Alignment.CenterStart else Alignment.CenterEnd).padding(12.dp)
                        .background(Color(0xE6FFFFFF), RoundedCornerShape(999.dp)).padding(horizontal = 14.dp, vertical = 8.dp),
                    fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0B3B66)
                )
            }
        }

        // Top bar
        Row(
            Modifier.fillMaxWidth().safeDrawingPadding().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(Modifier.size(42.dp).clip(CircleShape).background(Color.White).clickable { onBack() }, contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color(0xFF0B3B66))
            }
            Column(Modifier.weight(1f)) {
                Text("Fruit market 360°", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0B3B66))
                Text("ಹಣ್ಣಿನ ಮಾರುಕಟ್ಟೆ", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2A5A86))
            }
            if (mode == MarketMode.Find) {
                Text("🧺 $found/$FINDS_PER_ROUND", Modifier.background(Color.White, RoundedCornerShape(999.dp)).padding(horizontal = 12.dp, vertical = 6.dp),
                    fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0B3B66))
            }
            if (mode != MarketMode.Choose) {
                Chip("🥽 Viewer") { viewer = true }
                Chip("⟳") { baseYaw = look?.yaw ?: 0f; dragYaw = 0f; dragPitch = 0f }
            }
        }

        // Bottom card
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().safeDrawingPadding().padding(12.dp)
                .widthIn(max = 520.dp)
                .background(Color.White, RoundedCornerShape(22.dp)).padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            when {
                mode == MarketMode.Choose -> {
                    Text("Welcome to the fruit market!", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0B3B66))
                    Text(
                        if (hasSensor) "Turn around with the phone to look at the stalls." else "Drag the picture to look around the stalls.",
                        fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2A5A86), textAlign = TextAlign.Center
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        BigChoice("👀 Look around", Color(0xFF4DA8FF), Modifier.weight(1f)) { mode = MarketMode.Explore; say("ಹಣ್ಣಿನ ಮಾರುಕಟ್ಟೆ") }
                        BigChoice("🔍 Find the fruit", Color(0xFFFF6B6B), Modifier.weight(1f)) { startFind() }
                    }
                }
                mode == MarketMode.Find && finished -> {
                    val stars = if (mistakes <= 1) 3 else if (mistakes <= 4) 2 else 1
                    Text("Basket full!", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0B3B66))
                    Text("⭐".repeat(stars) + "☆".repeat(3 - stars), fontSize = 28.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        BigChoice("Play again", Color(0xFFFF6B6B), Modifier.weight(1f)) { startFind() }
                        BigChoice("Look around", Color(0xFF4DA8FF), Modifier.weight(1f)) { mode = MarketMode.Explore; picked = null }
                    }
                }
                mode == MarketMode.Find && target != null -> {
                    val w = fruits[target].word
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("Find the ${w.english.lowercase()}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2A5A86))
                            Text("${w.kannada} ಎಲ್ಲಿದೆ?", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0B3B66))
                        }
                        Box(Modifier.size(48.dp).clip(CircleShape).background(Color(0xFFFFE1E1)).clickable { askTarget() }, contentAlignment = Alignment.Center) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, "Say it again", tint = Color(0xFFFF6B6B))
                        }
                    }
                    Text(if (hasSensor) "Look at it, or tap it" else "Drag to look, then tap it", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF6A8BAA))
                }
                else -> {
                    val p = picked
                    if (p == null) {
                        Text("Look at a fruit, or tap it", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0B3B66))
                        Text("Hold the dot on a fruit to hear its name", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2A5A86))
                    } else {
                        val w = fruits[p].word
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Image(painterResource(w.image), null, Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop)
                            Column(Modifier.weight(1f)) {
                                Text(w.kannada, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0B3B66))
                                Text(w.english, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2A5A86))
                            }
                            Box(Modifier.size(48.dp).clip(CircleShape).background(Color(0xFFE6F2FF)).clickable { say(w.sentence) }, contentAlignment = Alignment.Center) {
                                Icon(Icons.AutoMirrored.Filled.VolumeUp, "Say it again", tint = Color(0xFF4DA8FF))
                            }
                        }
                    }
                    Text("🔍 Find the fruit game", Modifier.clip(RoundedCornerShape(999.dp)).clickable { startFind() }.padding(6.dp),
                        fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFFF6B6B))
                }
            }
        }

        if (breakMessage) {
            Box(Modifier.fillMaxSize().background(Color(0xAA0B3B66)).clickable { breakMessage = false }, contentAlignment = Alignment.Center) {
                Column(
                    Modifier.padding(24.dp).background(Color.White, RoundedCornerShape(24.dp)).padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Time for an eye break! 👀", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0B3B66))
                    Text("Take the phone out of the viewer and look far away for a minute.", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2A5A86), textAlign = TextAlign.Center)
                    BigChoice("OK", Color(0xFF59C173), Modifier.fillMaxWidth()) { breakMessage = false }
                }
            }
        }
    }
}

@Composable
private fun Chip(text: String, onClick: () -> Unit) {
    Text(
        text, Modifier.clip(RoundedCornerShape(999.dp)).background(Color.White).clickable { onClick() }.padding(horizontal = 12.dp, vertical = 8.dp),
        fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0B3B66)
    )
}

@Composable
private fun BigChoice(text: String, color: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(18.dp)).background(color).clickable { onClick() }.padding(vertical = 14.dp, horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
    }
}

/** Draws the round market as seen when looking at [yaw]/[pitch] with a [fov]-degree wide view. */
@Composable
private fun MarketView(
    yaw: Float,
    pitch: Float,
    fov: Float,
    fruits: List<MarketFruit>,
    gazed: Int?,
    gazeProgress: Float,
    highlight: Int?,
    flash: Pair<Int, Boolean>?,
    showNames: Boolean,
    onTap: ((Int) -> Unit)?,
    modifier: Modifier
) {
    BoxWithConstraints(modifier.clipToBounds()) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val ppd = w / fov
        val density = LocalDensity.current
        fun sx(a: Float) = w / 2f + wrap(a - yaw) * ppd
        fun sy(p: Float) = h / 2f - (p - pitch) * ppd

        Canvas(Modifier.fillMaxSize()) {
            val horizon = sy(0f).coerceIn(0f, h)
            drawRect(Color(0xFF9ED8FF), size = Size(w, horizon))
            drawRect(Color(0xFFE9D3A8), topLeft = Offset(0f, horizon), size = Size(w, h - horizon))
            // Sun and clouds
            val sunX = sx(40f); val sunY = sy(38f)
            drawCircle(Color(0xFFFFD84D), radius = 6f * ppd, center = Offset(sunX, sunY))
            listOf(110f to 30f, 200f to 34f, 320f to 28f).forEach { (cy, cp) ->
                val cx = sx(cy); val cyy = sy(cp)
                drawCircle(Color.White, 4f * ppd, Offset(cx, cyy))
                drawCircle(Color.White, 3f * ppd, Offset(cx - 4f * ppd, cyy + 1f * ppd))
                drawCircle(Color.White, 3f * ppd, Offset(cx + 4f * ppd, cyy + 1f * ppd))
            }
            // Ground tiles for a sense of turning
            for (a in 0 until 360 step 15) {
                val x = sx(a.toFloat())
                drawLine(Color(0x22000000), Offset(x, sy(-25f)), Offset(x, h), strokeWidth = 2f)
            }
            // Stalls
            stalls.forEach { st ->
                val left = sx(st.yaw - STALL_HALF_WIDTH)
                val right = sx(st.yaw + STALL_HALF_WIDTH)
                if (right < left || right < -50f || left > w + 50f) return@forEach
                val tableTop = sy(-10f); val tableBottom = sy(-20f)
                val awningTop = sy(22f); val awningBottom = sy(14f)
                // posts
                drawRect(Color(0xFF8B5A2B), Offset(left + 1f * ppd, awningBottom), Size(1.2f * ppd, tableBottom - awningBottom))
                drawRect(Color(0xFF8B5A2B), Offset(right - 2.2f * ppd, awningBottom), Size(1.2f * ppd, tableBottom - awningBottom))
                // table
                drawRect(Color(0xFFB9783F), Offset(left, tableTop), Size(right - left, tableBottom - tableTop))
                drawRect(Color(0xFF9A6232), Offset(left, tableTop), Size(right - left, 1.2f * ppd))
                // striped awning
                val stripes = 8
                val sw = (right - left) / stripes
                for (k in 0 until stripes) {
                    drawRect(if (k % 2 == 0) st.awning else st.stripe, Offset(left + k * sw, awningTop), Size(sw, awningBottom - awningTop))
                }
                // scalloped edge
                for (k in 0 until stripes) {
                    drawCircle(if (k % 2 == 0) st.awning else st.stripe, sw / 2f, Offset(left + k * sw + sw / 2f, awningBottom))
                }
            }
            // Gaze dot and progress ring
            val c = Offset(w / 2f, h / 2f)
            drawCircle(Color.White, 7f, c)
            drawCircle(Color(0xFF0B3B66), 7f, c, style = Stroke(2f))
            if (gazeProgress > 0f) {
                drawArc(
                    Color(0xFFFF6B6B), -90f, 360f * gazeProgress, false,
                    topLeft = Offset(c.x - 22f, c.y - 22f), size = Size(44f, 44f), style = Stroke(6f)
                )
            }
        }

        // Fruits on the tables
        fruits.forEachIndexed { i, f ->
            val sizePx = FRUIT_SIZE * ppd
            val x = sx(f.yaw)
            val y = sy(f.pitch)
            if (x < -sizePx || x > w + sizePx || y < -sizePx || y > h + sizePx) return@forEachIndexed
            val isGazed = i == gazed
            val fl = flash?.takeIf { it.first == i }
            val ring = when {
                fl?.second == true -> Color(0xFF59C173)
                fl?.second == false -> Color(0xFFFF6B6B)
                i == highlight -> Color(0xFFFFB627)
                isGazed -> Color(0xFF4DA8FF)
                else -> Color.White
            }
            val sizeDp = with(density) { sizePx.toDp() }
            Column(
                Modifier.offset { IntOffset((x - sizePx / 2f).roundToInt(), (y - sizePx / 2f).roundToInt()) }
                    .width(sizeDp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Image(
                    painterResource(f.word.image), f.word.english,
                    Modifier.size(sizeDp)
                        .graphicsLayer { val s = if (isGazed || fl != null) 1.12f else 1f; scaleX = s; scaleY = s }
                        .clip(RoundedCornerShape(18.dp))
                        .border(3.dp, ring, RoundedCornerShape(18.dp))
                        .then(if (onTap != null) Modifier.clickable { onTap(i) } else Modifier),
                    contentScale = ContentScale.Crop
                )
                if (showNames) {
                    Text(
                        f.word.kannada,
                        Modifier.padding(top = 2.dp).background(Color(0xE6FFFFFF), RoundedCornerShape(8.dp)).padding(horizontal = 6.dp, vertical = 1.dp),
                        fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0B3B66), maxLines = 1
                    )
                }
            }
        }
    }
}
