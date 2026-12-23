package com.example.ui.screens

import com.example.platform.*

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.KannadaLetter
import com.example.data.LetterData
import com.example.ui.audio.NativeAudioPlayer
import com.example.ui.audio.SoundEffectsHelper
import com.example.ui.data.ScoreManager
import com.example.ui.reference.ReferenceInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Game ids (see GameRegistry). Both are 2-player games for one phone. */
const val TUG_OF_WAR_GAME_ID = 30
const val MEMORY_MATCH_2P_GAME_ID = 31

// Player colours: player 1 blue, player 2 orange
private val P1 = Color(0xFF378ADD)
private val P1Bg = Color(0xFFE6F1FB)
private val P1Ink = Color(0xFF0C447C)
private val P2 = Color(0xFFD85A30)
private val P2Bg = Color(0xFFFAECE7)
private val P2Ink = Color(0xFF712B13)
private val TwoInk = Color(0xFF26215C)
private val TwoSoft = Color(0xFF534AB7)
private val TwoBg = Color(0xFFF6F4EC)
private val TwoGreen = Color(0xFF1D9E75)
private val Rope = Color(0xFFBA7517)

/** Names are kept on the phone so families don't type them every time. */
private object TwoPlayerNames {
    private val prefs get() = getSharedPreferences("GamePrefs")
    fun load(i: Int, fallback: String) = prefs.getString("two_player_name_$i", fallback)?.ifBlank { fallback } ?: fallback
    fun save(a: String, b: String) { prefs.edit().putString("two_player_name_1", a.trim()).putString("two_player_name_2", b.trim()).apply() }
}

private enum class LetterSet(val label: String) { Vowels("Vowels"), Consonants("Consonants"), Mixed("Mixed") }

private fun lettersFor(set: LetterSet): List<KannadaLetter> = when (set) {
    LetterSet.Vowels -> LetterData.vowels
    LetterSet.Consonants -> LetterData.consonants
    LetterSet.Mixed -> LetterData.vowels + LetterData.consonants
}

// ---------------------------------------------------------------- shared pieces

@Composable
private fun TwoTopBar(title: String, subtitle: String, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(Color.White).clickable { onBack() },
            contentAlignment = Alignment.Center
        ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TwoInk) }
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = TwoInk)
            Text(subtitle, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TwoSoft)
        }
        TwoPlayerTag()
    }
}

/** The small "👥 2 Players" label used on game cards and in the games. */
@Composable
fun TwoPlayerTag(modifier: Modifier = Modifier, small: Boolean = false) {
    Row(
        modifier.clip(RoundedCornerShape(50)).background(Color(0xFF26215C)).padding(horizontal = if (small) 6.dp else 8.dp, vertical = if (small) 2.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("👥 2 Players", fontSize = if (small) 10.sp else 12.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 1)
    }
}

@Composable
private fun PlayerNameField(value: String, onChange: (String) -> Unit, bg: Color, ink: Color, accent: Color, initial: String, hint: String, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(bg).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(accent), contentAlignment = Alignment.Center) {
            Text(value.trim().take(1).uppercase().ifBlank { initial }, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
        }
        OutlinedTextField(
            value = value,
            onValueChange = { if (it.length <= 12) onChange(it) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold, color = ink, textAlign = TextAlign.Center),
            modifier = Modifier.fillMaxWidth()
        )
        Text(hint, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ink.copy(alpha = 0.7f))
    }
}

@Composable
private fun ChoiceChips(label: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TwoSoft)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEachIndexed { i, o ->
                val on = i == selected
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(50))
                        .background(if (on) Color(0xFFE1F5EE) else Color.White)
                        .border(if (on) 2.dp else 1.dp, if (on) TwoGreen else Color(0xFFD3D1C7), RoundedCornerShape(50))
                        .clickable { SoundEffectsHelper.playButtonTap(); onSelect(i) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) { Text(o, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = if (on) Color(0xFF085041) else TwoInk, maxLines = 1) }
            }
        }
    }
}

@Composable
private fun BigButton(label: String, color: Color, modifier: Modifier = Modifier, textColor: Color = Color.White, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(50)).background(color).clickable { SoundEffectsHelper.playButtonTap(); onClick() }.padding(vertical = 14.dp, horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = textColor, textAlign = TextAlign.Center) }
}

@Composable
private fun WinnerCard(
    title: String,
    line: String,
    accent: Color,
    accentBg: Color,
    content: @Composable ColumnScope.() -> Unit,
    onAgain: () -> Unit,
    onChange: () -> Unit,
    changeLabel: String
) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Color.White).padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.size(90.dp).clip(CircleShape).background(accentBg), contentAlignment = Alignment.Center) { Text("🏆", fontSize = 46.sp) }
        Text(title, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = accent, textAlign = TextAlign.Center)
        Text(line, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TwoSoft, textAlign = TextAlign.Center)
        content()
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            BigButton("🔁 Rematch", TwoGreen, Modifier.weight(1f), onClick = onAgain)
            BigButton(changeLabel, Color(0xFFEEEDFE), Modifier.weight(1f), textColor = TwoInk, onClick = onChange)
        }
    }
}

// ---------------------------------------------------------------- Letter Tug-of-War

private const val PULLS_TO_WIN = 5

/** One side's choices: 3 letters, one of them the letter that was said. */
private fun choicesFor(target: KannadaLetter, pool: List<KannadaLetter>, hard: Boolean): List<KannadaLetter> {
    val others = pool.filter { it.character != target.character }
    val wrong = if (hard) {
        // Look-alike / sound-alike: the letters next to it in the alphabet (ಕ ಖ ಗ)
        val i = pool.indexOfFirst { it.character == target.character }
        val near = listOf(i - 1, i + 1, i - 2, i + 2).mapNotNull { pool.getOrNull(it) }.filter { it.character != target.character }
        (near.take(2) + others.shuffled()).distinctBy { it.character }.take(2)
    } else others.shuffled().take(2)
    return (wrong + target).shuffled()
}

/**
 * Letter Tug-of-War: the phone lies flat between two players, the top half turned round for the second
 * player. A letter is said; the first to tap it on their side pulls the rope one step. A wrong tap freezes
 * that side for a second. First to [PULLS_TO_WIN] pulls wins. "Grown-up plays harder" gives player 2
 * look-alike letters so a child can beat a parent.
 */
@Composable
fun TugOfWarScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var name1 by remember { mutableStateOf(TwoPlayerNames.load(1, "Child")) }
    var name2 by remember { mutableStateOf(TwoPlayerNames.load(2, "Grown-up")) }
    var setIndex by remember { mutableIntStateOf(0) }
    var grownUpHarder by remember { mutableStateOf(true) }
    var playing by remember { mutableStateOf(false) }
    var game by remember { mutableIntStateOf(0) }

    if (!playing) {
        Column(
            Modifier.fillMaxSize().background(TwoBg).safeDrawingPadding().padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TwoTopBar("Letter Tug-of-War", "Hear the letter, tap it first!", onBack)
            Text("Put the phone flat on a table between you.", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TwoSoft, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PlayerNameField(name1, { name1 = it }, P1Bg, P1Ink, P1, "1", "Blue · bottom side", Modifier.weight(1f))
                PlayerNameField(name2, { name2 = it }, P2Bg, P2Ink, P2, "2", "Orange · top side", Modifier.weight(1f))
            }
            ChoiceChips("Letters", LetterSet.entries.map { it.label }, setIndex) { setIndex = it }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("${name2.ifBlank { "Player 2" }} plays harder", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = TwoInk)
                    Text("Look-alike letters on the orange side, so little ones can win", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TwoSoft)
                }
                Switch(checked = grownUpHarder, onCheckedChange = { grownUpHarder = it }, colors = SwitchDefaults.colors(checkedTrackColor = TwoGreen))
            }
            BigButton("Start · first to $PULLS_TO_WIN pulls", TwoGreen, Modifier.fillMaxWidth().testTag("tug_start")) {
                TwoPlayerNames.save(name1, name2)
                game++
                playing = true
            }
            Spacer(Modifier.height(12.dp))
        }
        return
    }

    val pool = remember(setIndex) { lettersFor(LetterSet.entries[setIndex]) }
    val n1 = name1.ifBlank { "Player 1" }
    val n2 = name2.ifBlank { "Player 2" }

    var pulls1 by remember(game) { mutableIntStateOf(0) }
    var pulls2 by remember(game) { mutableIntStateOf(0) }
    var target by remember(game) { mutableStateOf(pool.random()) }
    var choices1 by remember(game) { mutableStateOf(choicesFor(target, pool, false)) }
    var choices2 by remember(game) { mutableStateOf(choicesFor(target, pool, grownUpHarder)) }
    var frozen1 by remember(game) { mutableStateOf(false) }
    var frozen2 by remember(game) { mutableStateOf(false) }
    var roundWinner by remember(game) { mutableIntStateOf(0) }   // 0 = open, 1 or 2 = who got it
    var wrong1 by remember(game) { mutableStateOf<String?>(null) }
    var wrong2 by remember(game) { mutableStateOf<String?>(null) }
    val played = remember(game) { mutableStateListOf<String>() }
    val missed1 = remember(game) { mutableStateListOf<String>() }
    var winner by remember(game) { mutableIntStateOf(0) }
    var lastPuller by remember(game) { mutableIntStateOf(0) }
    var showCard by remember(game) { mutableStateOf(false) }
    // Let the loser tumble into the mud before the winner card comes up
    LaunchedEffect(winner) { if (winner != 0) { delay(2200); showCard = true } }

    fun say() = NativeAudioPlayer.playPhonics(context, target.character)

    fun nextRound() {
        var t = pool.random()
        if (pool.size > 1) while (t.character == target.character) t = pool.random()
        target = t
        choices1 = choicesFor(t, pool, false)
        choices2 = choicesFor(t, pool, grownUpHarder)
        roundWinner = 0; wrong1 = null; wrong2 = null; frozen1 = false; frozen2 = false
        played.add(t.character)
        scope.launch { delay(250); say() }
    }

    LaunchedEffect(game) { played.add(target.character); delay(600); say() }

    fun tap(player: Int, letter: KannadaLetter) {
        if (roundWinner != 0 || winner != 0) return
        if (player == 1 && frozen1 || player == 2 && frozen2) return
        if (letter.character == target.character) {
            roundWinner = player
            SoundEffectsHelper.playSuccess()
            lastPuller = player
            if (player == 1) pulls1++ else pulls2++
            scope.launch {
                delay(900)
                if (pulls1 >= PULLS_TO_WIN || pulls2 >= PULLS_TO_WIN) {
                    winner = if (pulls1 >= PULLS_TO_WIN) 1 else 2
                    SoundEffectsHelper.playApplause()
                    try { ScoreManager.addCoins(context, "tug_of_war", 5) } catch (e: Exception) {}
                } else nextRound()
            }
        } else {
            SoundEffectsHelper.playOops()
            if (player == 1) {
                frozen1 = true; wrong1 = letter.character
                if (target.character !in missed1) missed1.add(target.character)
                scope.launch { delay(1000); frozen1 = false; wrong1 = null }
            } else {
                frozen2 = true; wrong2 = letter.character
                scope.launch { delay(1000); frozen2 = false; wrong2 = null }
            }
        }
    }

    Box(Modifier.fillMaxSize().background(TwoBg).safeDrawingPadding()) {
        Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Player 2: turned round so it reads the right way from the other side of the table
            TugSide(
                name = n2, pulls = pulls2, choices = choices2, bg = P2Bg, ink = P2Ink, border = Color(0xFFF0997B),
                frozen = frozen2, wrong = wrong2, right = if (roundWinner == 2) target.character else null,
                modifier = Modifier.weight(1f).rotate(180f), tagPrefix = "tug_p2"
            ) { tap(2, it) }

            TugScene(
                pulls1 = pulls1, pulls2 = pulls2, lastPuller = lastPuller, winner = winner, letter = target.character, puller1 = n1, puller2 = n2,
                onBack = onBack, onRepeat = { say() }, modifier = Modifier.weight(0.95f)
            )

            TugSide(
                name = n1, pulls = pulls1, choices = choices1, bg = P1Bg, ink = P1Ink, border = Color(0xFF85B7EB),
                frozen = frozen1, wrong = wrong1, right = if (roundWinner == 1) target.character else null,
                modifier = Modifier.weight(1f), tagPrefix = "tug_p1"
            ) { tap(1, it) }
        }

        if (winner != 0 && showCard) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)).padding(20.dp), contentAlignment = Alignment.Center) {
                // Turn the card toward the winner
                Box(Modifier.rotate(if (winner == 2) 180f else 0f)) {
                    val wName = if (winner == 1) n1 else n2
                    WinnerCard(
                        title = "$wName wins!",
                        line = "${maxOf(pulls1, pulls2)} pulls to ${minOf(pulls1, pulls2)} · Great listening!",
                        accent = if (winner == 1) P1 else P2,
                        accentBg = if (winner == 1) P1Bg else P2Bg,
                        content = {
                            Column(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(TwoBg).padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("Letters this round", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TwoSoft)
                                Text(played.joinToString("  "), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = TwoInk)
                                if (missed1.isNotEmpty()) {
                                    Text("$n1's tricky ones: ${missed1.joinToString(" ")}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = P2Ink)
                                }
                            }
                        },
                        onAgain = { game++ },
                        onChange = { playing = false },
                        changeLabel = "Change players"
                    )
                }
            }
        }
    }
}

@Composable
private fun TugSide(
    name: String, pulls: Int, choices: List<KannadaLetter>, bg: Color, ink: Color, border: Color,
    frozen: Boolean, wrong: String?, right: String?, modifier: Modifier, tagPrefix: String,
    onTap: (KannadaLetter) -> Unit
) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(bg).padding(12.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val size: Dp = minOf((maxWidth - 24.dp) / 3, maxHeight * 0.9f, 130.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                choices.forEachIndexed { i, l ->
                    val isRight = right == l.character
                    val isWrong = wrong == l.character
                    val scale by animateFloatAsState(if (isRight) 1.12f else 1f, spring(), label = "pick")
                    Box(
                        Modifier.size(size).graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (frozen && !isWrong) 0.45f else 1f }
                            .clip(RoundedCornerShape(20.dp))
                            .background(when { isRight -> Color(0xFFC0DD97); isWrong -> Color(0xFFF7C1C1); else -> Color.White })
                            .border(2.dp, when { isRight -> Color(0xFF639922); isWrong -> Color(0xFFE24B4A); else -> border }, RoundedCornerShape(20.dp))
                            .clickable { onTap(l) }
                            .testTag("${tagPrefix}_choice_$i"),
                        contentAlignment = Alignment.Center
                    ) { Text(l.character, fontSize = (size.value * 0.48f).sp, fontWeight = FontWeight.ExtraBold, color = if (isRight) Color(0xFF173404) else ink) }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(name, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = ink, modifier = Modifier.weight(1f), maxLines = 1)
            if (frozen) Text("Oops! wait…  ", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFFA32D2D))
            Text("$pulls / $PULLS_TO_WIN pulls", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = ink)
        }
    }
}


private enum class KidPose { Pull, Stumble, Cheer, Fall }

private val KidSkin = Color(0xFFE8B07A)
private val KidHair = Color(0xFF3B2414)
private val KidLeg = Color(0xFF444441)
private val KidInk = Color(0xFF2C2C2A)

/** A line through the points (x0, y0, x1, y1, …) with round ends. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.seg(c: Color, w: Float, vararg p: Float) {
    val path = androidx.compose.ui.graphics.Path().apply {
        moveTo(p[0], p[1])
        var i = 2
        while (i + 1 < p.size) { lineTo(p[i], p[i + 1]); i += 2 }
    }
    drawPath(path, c, style = androidx.compose.ui.graphics.drawscope.Stroke(width = w, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.hair(vararg p: Float) {
    // p: start, then two quadratic curves (control, end) x2, back to start
    val path = androidx.compose.ui.graphics.Path().apply {
        moveTo(p[0], p[1]); quadraticTo(p[2], p[3], p[4], p[5]); quadraticTo(p[6], p[7], p[8], p[9]); quadraticTo(p[10], p[11], p[0], p[1]); close()
    }
    drawPath(path, KidHair)
}

/** One kid, drawn in a 60 × 80 box facing right (feet on y = 78). */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawKid(pose: KidPose, shirt: Color) {
    fun O(x: Float, y: Float) = androidx.compose.ui.geometry.Offset(x, y)
    when (pose) {
        KidPose.Pull -> {
            seg(KidLeg, 5f, 28f, 52f, 18f, 66f, 10f, 77f); seg(KidLeg, 5f, 28f, 52f, 40f, 64f, 45f, 77f)
            drawOval(KidInk, O(3f, 75.5f), androidx.compose.ui.geometry.Size(10f, 5f)); drawOval(KidInk, O(42f, 75.5f), androidx.compose.ui.geometry.Size(10f, 5f))
            seg(shirt, 13f, 28f, 54f, 20f, 31f)
            seg(KidSkin, 5f, 22f, 33f, 46f, 40f); drawCircle(KidSkin, 3.2f, O(47f, 40f))
            drawCircle(KidSkin, 10f, O(16f, 19f))
            hair(6f, 18f, 8f, 6f, 20f, 8f, 27f, 10f, 26f, 16f, 18f, 12f)
            drawCircle(KidInk, 1.5f, O(21f, 18f)); seg(KidInk, 1.4f, 19f, 24f, 24f, 23f)
        }
        KidPose.Stumble, KidPose.Fall -> {
            seg(KidLeg, 5f, 28f, 52f, 20f, 66f, 16f, 77f); seg(KidLeg, 5f, 28f, 52f, 40f, 58f, 48f, 66f)
            drawOval(KidInk, O(9f, 75.5f), androidx.compose.ui.geometry.Size(10f, 5f)); drawCircle(KidInk, 3f, O(50f, 67f))
            seg(shirt, 13f, 28f, 54f, 38f, 32f)
            seg(KidSkin, 5f, 39f, 35f, 54f, 42f); drawCircle(KidSkin, 3.2f, O(55f, 42f))
            drawCircle(KidSkin, 10f, O(42f, 20f))
            hair(32f, 18f, 34f, 7f, 46f, 9f, 53f, 11f, 52f, 17f, 44f, 13f)
            drawCircle(KidInk, 1.5f, O(47f, 19f)); drawOval(KidInk, O(44f, 22.6f), androidx.compose.ui.geometry.Size(4f, 4.8f))
            drawCircle(Color(0xFF85B7EB), 1.8f, O(33f, 13f))
        }
        KidPose.Cheer -> {
            seg(KidLeg, 5f, 30f, 52f, 24f, 77f); seg(KidLeg, 5f, 30f, 52f, 38f, 77f)
            drawOval(KidInk, O(17f, 75.5f), androidx.compose.ui.geometry.Size(10f, 5f)); drawOval(KidInk, O(35f, 75.5f), androidx.compose.ui.geometry.Size(10f, 5f))
            seg(shirt, 13f, 30f, 53f, 30f, 31f)
            seg(KidSkin, 5f, 28f, 33f, 16f, 12f); seg(KidSkin, 5f, 32f, 33f, 44f, 12f)
            drawCircle(KidSkin, 3.2f, O(15f, 11f)); drawCircle(KidSkin, 3.2f, O(45f, 11f))
            drawCircle(KidSkin, 10f, O(30f, 18f))
            hair(20f, 16f, 22f, 5f, 34f, 7f, 41f, 9f, 40f, 15f, 32f, 11f)
            drawCircle(KidInk, 1.4f, O(26f, 18f)); drawCircle(KidInk, 1.4f, O(34f, 18f))
            val smile = androidx.compose.ui.graphics.Path().apply { moveTo(25f, 22f); quadraticTo(30f, 27f, 35f, 22f) }
            drawPath(smile, KidInk, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5f, cap = androidx.compose.ui.graphics.StrokeCap.Round))
        }
    }
}

/**
 * The tug-of-war scene between the two answer areas: the blue kid (player 1, left) and the orange kid
 * (player 2, right) pull a rope over a mud puddle. Each pull jerks the rope and makes the other kid stumble;
 * at the end the loser tumbles into the mud and the winner jumps and cheers. Faces player 1.
 */
@Composable
private fun TugScene(
    pulls1: Int, pulls2: Int, lastPuller: Int, winner: Int, letter: String, puller1: String, puller2: String,
    onBack: () -> Unit, onRepeat: () -> Unit, modifier: Modifier
) {
    val lead = (pulls1 - pulls2).toFloat() / PULLS_TO_WIN
    val shift by animateFloatAsState(lead, spring(dampingRatio = 0.45f, stiffness = 260f), label = "shift")
    val wave = androidx.compose.animation.core.rememberInfiniteTransition(label = "tug")
    val wobble by wave.animateFloat(-1f, 1f, androidx.compose.animation.core.infiniteRepeatable(tween(420), androidx.compose.animation.core.RepeatMode.Reverse), label = "wobble")
    val bounce by wave.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(tween(380), androidx.compose.animation.core.RepeatMode.Reverse), label = "bounce")
    val fall by animateFloatAsState(if (winner != 0) 1f else 0f, tween(650, delayMillis = 120), label = "fall")
    // Who is stumbling right now (the one who was just out-pulled)
    var stumbling by remember { mutableIntStateOf(0) }
    LaunchedEffect(pulls1 + pulls2) {
        if (pulls1 + pulls2 > 0 && winner == 0) { stumbling = 3 - lastPuller; delay(650); stumbling = 0 }
    }

    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            fun O(x: Float, y: Float) = androidx.compose.ui.geometry.Offset(x, y)
            val W = size.width; val H = size.height
            val u = minOf(H / 150f, W / 240f)
            val gy = H * 0.88f
            // Sky, sun, grass, mud and the middle line
            drawRect(Color(0xFFE6F1FB))
            drawCircle(Color(0xFFFAC775), 14f * u, O(W - 26f * u, 24f * u))
            drawRect(Color(0xFF97C459), O(0f, gy), androidx.compose.ui.geometry.Size(W, H - gy))
            drawOval(Color(0xFF854F0B), O(W / 2 - 30f * u, gy - 4f * u), androidx.compose.ui.geometry.Size(60f * u, 13f * u))
            for (k in 0 until 4) drawLine(Color.White, O(W / 2, gy - 22f * u + k * 6f * u), O(W / 2, gy - 19f * u + k * 6f * u), strokeWidth = 2f * u)

            val cx = W / 2 - shift * W * 0.13f
            val top = gy - 78f * u
            val blueX = cx - 96f * u            // left edge of the blue kid's box
            val orangeX = cx + 96f * u          // right edge of the orange kid's box (drawn mirrored)
            fun pose(p: Int) = when {
                winner == p -> KidPose.Cheer
                winner != 0 -> KidPose.Fall
                stumbling == p -> KidPose.Stumble
                else -> KidPose.Pull
            }
            val pose1 = pose(1); val pose2 = pose(2)

            // The rope (tight while pulling, dropped on the grass at the end)
            val rope = Color(0xFFBA7517)
            if (winner == 0) {
                val ry = top + 40f * u
                drawLine(rope, O(blueX + 8f * u, ry), O(orangeX - 8f * u, ry), strokeWidth = 4f * u, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                val flag = androidx.compose.ui.graphics.Path().apply { moveTo(cx, ry); lineTo(cx - 6f * u, ry + 14f * u); lineTo(cx + 6f * u, ry + 14f * u); close() }
                drawPath(flag, Color(0xFFE24B4A))
            } else {
                drawLine(rope, O(W * 0.12f, gy - 2f * u), O(W * 0.88f, gy - 2f * u), strokeWidth = 4f * u, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }

            fun kid(p: Int, pose: KidPose, shirt: Color) {
                val mirrored = p == 2
                // At the end, the loser is pulled toward the middle as they fall
                val slide = if (pose == KidPose.Fall) fall * 30f * u else 0f
                val ox = if (mirrored) orangeX - slide else blueX + slide
                withTransform({
                    translate(ox, top - if (pose == KidPose.Cheer) bounce * 12f * u else 0f)
                    scale(if (mirrored) -u else u, u, pivot = androidx.compose.ui.geometry.Offset.Zero)
                }) {
                    when (pose) {
                        KidPose.Pull -> rotate(-3f - wobble * 2.5f, pivot = O(28f, 78f)) { drawKid(pose, shirt) }
                        KidPose.Fall -> rotate(fall * 82f, pivot = O(18f, 78f)) { drawKid(pose, shirt) }
                        else -> drawKid(pose, shirt)
                    }
                }
            }
            kid(1, pose1, P1)
            kid(2, pose2, P2)

            // Mud splash and dizzy stars once the loser lands
            if (winner != 0 && fall > 0.85f) {
                val sx = W / 2 + (if (winner == 1) 12f else -12f) * u
                val mud = Color(0xFF854F0B)
                listOf(-26f to -14f, 22f to -18f, -12f to -26f, 10f to -30f).forEach { (dx, dy) -> drawCircle(mud, 3f * u, O(sx + dx * u, gy + dy * u)) }
                for (k in 0 until 3) {
                    val a = (bounce * 2f + k * 2.1f)
                    drawCircle(Color(0xFFFAC775), 3.2f * u, O(sx + kotlin.math.cos(a) * 14f * u, gy - 34f * u + kotlin.math.sin(a) * 5f * u))
                }
            }
        }

        // Back, and the letter to find (tap to hear again)
        Box(
            Modifier.align(Alignment.TopStart).padding(6.dp).size(36.dp).clip(CircleShape).background(Color.White).clickable { onBack() },
            contentAlignment = Alignment.Center
        ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TwoInk) }
        if (winner == 0) {
            Row(
                Modifier.align(Alignment.TopCenter).padding(top = 6.dp).clip(RoundedCornerShape(50)).background(Color(0xFFEEEDFE))
                    .clickable { onRepeat() }.padding(horizontal = 14.dp, vertical = 4.dp).testTag("tug_repeat"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("🔊 Find", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF3C3489))
                Text(letter, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF3C3489))
            }
        }
        // "Pull!" bubble over the kid who just pulled
        if (stumbling != 0) {
            val p = 3 - stumbling
            Text(
                "${if (p == 1) puller1 else puller2} pulls! 💪", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF173404),
                modifier = Modifier.align(if (p == 1) Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal = 8.dp)
                    .clip(RoundedCornerShape(50)).background(Color(0xFFC0DD97)).padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
        if (winner != 0) {
            Text(
                "🏆 ${if (winner == 1) puller1 else puller2} wins!", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Color.White,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp).clip(RoundedCornerShape(50))
                    .background(if (winner == 1) P1 else P2).padding(horizontal = 14.dp, vertical = 5.dp)
            )
        }
    }
}

// ---------------------------------------------------------------- Memory Match for 2

/** One card. Cards with the same [pair] match. [owner] is set when a player wins the pair. */
private data class DuoCard(
    val id: Int, val pair: String, val isLetter: Boolean, val face: String, val caption: String, val speak: String,
    val image: org.jetbrains.compose.resources.DrawableResource? = null
)

private data class DuoBoard(val label: String, val pairs: Int, val perRow: Int)

private val duoBoards = listOf(DuoBoard("Easy 3×4", 6, 3), DuoBoard("4×4", 8, 4), DuoBoard("4×5", 10, 4))

private fun dealDuo(pairs: Int, sameLetter: Boolean): List<DuoCard> {
    val pool = LetterData.vowels + LetterData.consonants
    var id = 0
    if (sameLetter) {
        return pool.shuffled().take(pairs).flatMap { l ->
            listOf(
                DuoCard(id++, l.character, true, l.character, "", l.character),
                DuoCard(id++, l.character, true, l.character, "", l.character)
            )
        }.shuffled()
    }
    val withPictures = pool.mapNotNull { l -> gamePicture(l.character)?.let { l to it } }.distinctBy { it.second.word }
    val picked: List<Triple<KannadaLetter, String, org.jetbrains.compose.resources.DrawableResource?>> =
        if (withPictures.size >= pairs) withPictures.shuffled().take(pairs).map { (l, p) -> Triple(l, p.word, p.image) }
        else pool.mapNotNull { l -> ReferenceInfo.word(l)?.let { l to it } }.distinctBy { it.second.picture }
            .shuffled().take(pairs).map { (l, w) -> Triple(l, w.kannada, null) }
    return picked.flatMap { (letter, word, image) ->
        val emoji = if (image == null) ReferenceInfo.word(letter)?.picture ?: "" else ""
        listOf(
            DuoCard(id++, letter.character, true, letter.character, "", letter.character),
            DuoCard(id++, letter.character, false, emoji, word, word, image)
        )
    }.shuffled()
}

/**
 * Memory Match for 2: players take turns turning over two cards. A letter and its picture (ಆ + 🐘 ಆನೆ)
 * is a pair; the player who finds it keeps it and goes again, otherwise the turn passes. Most pairs wins.
 */
@Composable
fun MemoryMatch2PScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var name1 by remember { mutableStateOf(TwoPlayerNames.load(1, "Child")) }
    var name2 by remember { mutableStateOf(TwoPlayerNames.load(2, "Grown-up")) }
    var boardIndex by remember { mutableIntStateOf(0) }
    var modeIndex by remember { mutableIntStateOf(0) }   // 0 letter ↔ picture, 1 same letter
    var playing by remember { mutableStateOf(false) }
    var game by remember { mutableIntStateOf(0) }

    if (!playing) {
        Column(
            Modifier.fillMaxSize().background(TwoBg).safeDrawingPadding().padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TwoTopBar("Memory Match for 2", "Take turns · find the pairs", onBack)
            Text("Pass the phone, or sit side by side.", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TwoSoft, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PlayerNameField(name1, { name1 = it }, P1Bg, P1Ink, P1, "1", "Blue · goes first", Modifier.weight(1f))
                PlayerNameField(name2, { name2 = it }, P2Bg, P2Ink, P2, "2", "Orange", Modifier.weight(1f))
            }
            ChoiceChips("Match", listOf("Letter ↔ Picture", "Same letter"), modeIndex) { modeIndex = it }
            ChoiceChips("Board size", duoBoards.map { it.label }, boardIndex) { boardIndex = it }
            BigButton("Start", TwoGreen, Modifier.fillMaxWidth().testTag("duo_start")) {
                TwoPlayerNames.save(name1, name2)
                game++
                playing = true
            }
            Spacer(Modifier.height(12.dp))
        }
        return
    }

    val board = duoBoards[boardIndex]
    val n1 = name1.ifBlank { "Player 1" }
    val n2 = name2.ifBlank { "Player 2" }
    val cards = remember(game) { dealDuo(board.pairs, modeIndex == 1) }
    var faceUp by remember(game) { mutableStateOf(setOf<Int>()) }
    var owner by remember(game) { mutableStateOf(mapOf<Int, Int>()) }   // card id -> player
    var first by remember(game) { mutableStateOf<Int?>(null) }
    var busy by remember(game) { mutableStateOf(false) }
    var turn by remember(game) { mutableIntStateOf(1) }
    var hint by remember(game) { mutableStateOf("$n1's turn · find a pair!") }
    var done by remember(game) { mutableStateOf(false) }
    val score1 = owner.count { it.value == 1 } / 2
    val score2 = owner.count { it.value == 2 } / 2

    fun say(text: String) = NativeAudioPlayer.playPhonics(context, text)
    fun nameOf(p: Int) = if (p == 1) n1 else n2

    fun onTap(i: Int) {
        val card = cards[i]
        if (busy || done || card.id in owner || card.id in faceUp) return
        SoundEffectsHelper.playPop()
        faceUp = faceUp + card.id
        say(card.speak)
        val f = first
        if (f == null) { first = i; return }
        first = null
        val other = cards[f]
        busy = true
        if (other.pair == card.pair) {
            scope.launch {
                delay(550)
                owner = owner + (other.id to turn) + (card.id to turn)
                SoundEffectsHelper.playSuccess()
                val word = if (!card.isLetter) card.caption else if (!other.isLetter) other.caption else ""
                if (word.isNotEmpty()) { delay(350); say(word) }
                hint = "Match! ${card.pair}${if (word.isNotEmpty()) " for $word" else ""} · ${nameOf(turn)} goes again"
                busy = false
                if (owner.size == cards.size) {
                    delay(700)
                    done = true
                    SoundEffectsHelper.playApplause()
                    try { ScoreManager.addCoins(context, "memory_match_2p", board.pairs) } catch (e: Exception) {}
                }
            }
        } else {
            hint = "Not a pair!"
            scope.launch {
                delay(1200)
                faceUp = faceUp - other.id - card.id
                turn = if (turn == 1) 2 else 1
                hint = "${nameOf(turn)}'s turn"
                busy = false
            }
        }
    }

    Box(Modifier.fillMaxSize().background(TwoBg).safeDrawingPadding()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(Color.White).clickable { onBack() },
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TwoInk) }
                ScoreBox(n1, score1, turn == 1 && !done, P1, P1Bg, P1Ink, Modifier.weight(1f).testTag("duo_score_1"))
                ScoreBox(n2, score2, turn == 2 && !done, P2, P2Bg, P2Ink, Modifier.weight(1f).testTag("duo_score_2"))
            }
            Text(
                hint, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = if (turn == 1) P1Ink else P2Ink, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
            )
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).padding(bottom = 12.dp)) {
                val perRow = board.perRow
                val rows = (cards.size + perRow - 1) / perRow
                val gap = 8.dp
                val cardW = minOf((maxWidth - gap * (perRow - 1)) / perRow, ((maxHeight - gap * (rows - 1)) / rows) * 0.82f)
                Column(Modifier.align(Alignment.Center), verticalArrangement = Arrangement.spacedBy(gap)) {
                    cards.indices.chunked(perRow).forEach { rowIdx ->
                        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                            rowIdx.forEach { i ->
                                val c = cards[i]
                                DuoFlipCard(
                                    card = c,
                                    up = c.id in faceUp || c.id in owner,
                                    owner = owner[c.id] ?: 0,
                                    modifier = Modifier.width(cardW).height(cardW / 0.82f).testTag("duo_card_$i")
                                ) { onTap(i) }
                            }
                        }
                    }
                }
            }
        }

        if (done) {
            val w = when { score1 > score2 -> 1; score2 > score1 -> 2; else -> 0 }
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)).padding(20.dp), contentAlignment = Alignment.Center) {
                WinnerCard(
                    title = if (w == 0) "It's a draw! 🤝" else "${nameOf(w)} wins!",
                    line = "${maxOf(score1, score2)} pairs to ${minOf(score1, score2)} · Super memory!",
                    accent = when (w) { 1 -> P1; 2 -> P2; else -> TwoGreen },
                    accentBg = when (w) { 1 -> P1Bg; 2 -> P2Bg; else -> Color(0xFFE1F5EE) },
                    content = {
                        val words = cards.filter { !it.isLetter }
                        if (words.isNotEmpty()) {
                            Column(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(TwoBg).padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("Words you matched · tap to hear", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TwoSoft)
                                words.chunked(3).forEach { row ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        row.forEach { c ->
                                            Text(
                                                "${c.pair} · ${c.caption}",
                                                fontSize = 14.sp, fontWeight = FontWeight.ExtraBold,
                                                color = if (owner[c.id] == 2) P2Ink else P1Ink,
                                                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (owner[c.id] == 2) P2Bg else P1Bg)
                                                    .clickable { say(c.caption) }.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    },
                    onAgain = { game++ },
                    onChange = { playing = false },
                    changeLabel = "New board"
                )
            }
        }
    }
}

@Composable
private fun ScoreBox(name: String, score: Int, active: Boolean, accent: Color, bg: Color, ink: Color, modifier: Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(14.dp)).background(if (active) bg else Color.White)
            .border(if (active) 2.dp else 1.dp, if (active) accent else Color(0xFFD3D1C7), RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(name, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = ink.copy(alpha = if (active) 1f else 0.6f), modifier = Modifier.weight(1f), maxLines = 1)
        Text("$score", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = ink)
    }
}

@Composable
private fun DuoFlipCard(card: DuoCard, up: Boolean, owner: Int, modifier: Modifier, onClick: () -> Unit) {
    val turn by animateFloatAsState(if (up) 180f else 0f, tween(260), label = "flip")
    val showFace = turn > 90f
    val ownerBg = when (owner) { 1 -> P1Bg; 2 -> P2Bg; else -> Color.White }
    val ownerLine = when (owner) { 1 -> P1; 2 -> P2; else -> Color.Transparent }
    val ink = when (owner) { 1 -> P1Ink; 2 -> P2Ink; else -> TwoInk }
    Box(
        modifier
            .graphicsLayer { rotationY = turn; cameraDistance = 12f * density }
            .clip(RoundedCornerShape(12.dp))
            .background(if (!showFace) Color(0xFF7F77DD) else ownerBg)
            .border(2.dp, if (showFace) ownerLine else Color.Transparent, RoundedCornerShape(12.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        if (!showFace) {
            Text("?", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFEEEDFE))
        } else {
            Column(Modifier.graphicsLayer { rotationY = 180f }, horizontalAlignment = Alignment.CenterHorizontally) {
                if (card.isLetter) {
                    Text(card.face, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = ink)
                } else {
                    if (card.image != null) {
                        androidx.compose.foundation.Image(
                            org.jetbrains.compose.resources.painterResource(card.image), contentDescription = card.caption,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth(0.86f).aspectRatio(1f).clip(RoundedCornerShape(8.dp))
                        )
                    } else {
                        Text(card.face, fontSize = 26.sp)
                    }
                    Text(card.caption, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = ink, maxLines = 1)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- "Play with a friend" for existing games

/** The result of one player's turn. Higher [rank] wins; equal ranks are a draw. */
data class DuelResult(val rank: Long, val headline: String, val detail: String)

/**
 * Given to a game when it is played in "Play with a friend" mode. The game plays as usual, but when the
 * turn ends it calls [finish] instead of showing its own end card. [shared] keeps choices (like the level)
 * the same for both players.
 */
class DuelTurn(
    val player: Int,
    val name: String,
    val otherName: String,
    val shared: MutableMap<String, Int>,
    val finish: (DuelResult) -> Unit
)

/** Games that can be played in turns with a friend (shown with the 2 Players tag too). */
val FRIEND_MODE_GAMES = setOf(28, 6, 23, 12)   // Mouse Pop, Letter Runner, Letter Dash, Musical Balloon Pop

/** Shown by a game in place of its end card while "Play with a friend" moves to the next screen. */
@Composable
fun DuelTurnDoneCard(duel: DuelTurn, headline: String, modifier: Modifier = Modifier) {
    val accent = if (duel.player == 1) P1 else P2
    Column(
        modifier.padding(24.dp).clip(RoundedCornerShape(26.dp)).background(Color.White).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("🎉", fontSize = 44.sp)
        Text("Well done, ${duel.name}!", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = accent, textAlign = TextAlign.Center)
        Text(headline, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = TwoInk, textAlign = TextAlign.Center)
    }
}

private enum class DuelPhase { Choose, Play1, Pass, Play2, Result }

/**
 * Wraps a game with a first screen: "Play alone" or "Play with a friend". With a friend, player 1 plays a
 * turn, passes the phone, player 2 plays the same game, and the higher score wins.
 */
@Composable
fun FriendMode(
    title: String,
    emoji: String,
    howToWin: String,
    onBack: () -> Unit,
    game: @Composable (duel: DuelTurn?, onBack: () -> Unit) -> Unit
) {
    var phase by remember { mutableStateOf(DuelPhase.Choose) }
    var alone by remember { mutableStateOf(false) }
    var name1 by remember { mutableStateOf(TwoPlayerNames.load(1, "Child")) }
    var name2 by remember { mutableStateOf(TwoPlayerNames.load(2, "Grown-up")) }
    var result1 by remember { mutableStateOf<DuelResult?>(null) }
    var result2 by remember { mutableStateOf<DuelResult?>(null) }
    var match by remember { mutableIntStateOf(0) }
    val shared = remember { mutableMapOf<String, Int>() }
    val n1 = name1.ifBlank { "Player 1" }
    val n2 = name2.ifBlank { "Player 2" }

    if (alone) { game(null, onBack); return }

    when (phase) {
        DuelPhase.Choose -> Column(
            Modifier.fillMaxSize().background(TwoBg).safeDrawingPadding().padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(Color.White).clickable { onBack() }, contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TwoInk)
                }
                Text("$emoji  $title", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = TwoInk, modifier = Modifier.weight(1f))
            }
            // Play alone
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White)
                    .clickable { SoundEffectsHelper.playButtonTap(); alone = true }
                    .padding(16.dp).testTag("friend_mode_alone"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("👤", fontSize = 36.sp)
                Column(Modifier.weight(1f)) {
                    Text("Play alone", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = TwoInk)
                    Text("Beat your best score", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TwoSoft)
                }
                Text("▶", fontSize = 22.sp, color = TwoGreen)
            }
            // Play with a friend
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("👥", fontSize = 36.sp)
                    Column(Modifier.weight(1f)) {
                        Text("Play with a friend", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = TwoInk)
                        Text("Take turns · $howToWin", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TwoSoft)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PlayerNameField(name1, { name1 = it }, P1Bg, P1Ink, P1, "1", "Goes first", Modifier.weight(1f))
                    PlayerNameField(name2, { name2 = it }, P2Bg, P2Ink, P2, "2", "Goes second", Modifier.weight(1f))
                }
                BigButton("Start · ${n1} goes first", TwoGreen, Modifier.fillMaxWidth().testTag("friend_mode_start")) {
                    TwoPlayerNames.save(name1, name2)
                    result1 = null; result2 = null; match++
                    phase = DuelPhase.Play1
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        DuelPhase.Play1, DuelPhase.Play2 -> {
            val p = if (phase == DuelPhase.Play1) 1 else 2
            val turn = remember(match, p) {
                DuelTurn(p, if (p == 1) n1 else n2, if (p == 1) n2 else n1, shared) { r ->
                    if (p == 1) { result1 = r; phase = DuelPhase.Pass } else { result2 = r; phase = DuelPhase.Result }
                }
            }
            Box(Modifier.fillMaxSize()) {
                key(match, p) { game(turn) { phase = DuelPhase.Choose } }
                // Whose turn it is, at the bottom of the screen
                Row(
                    Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(bottom = 10.dp)
                        .clip(RoundedCornerShape(50)).background(if (p == 1) P1 else P2).padding(horizontal = 16.dp, vertical = 6.dp)
                ) { Text("${if (p == 1) "🔵" else "🟠"} ${turn.name}'s turn", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Color.White) }
            }
        }

        DuelPhase.Pass -> Column(
            Modifier.fillMaxSize().background(P2Bg).safeDrawingPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
        ) {
            Text("$n1 scored", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = P1Ink)
            Text(result1?.headline ?: "", fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = P1Ink, textAlign = TextAlign.Center)
            Text(result1?.detail ?: "", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = P1Ink.copy(alpha = 0.75f))
            Spacer(Modifier.height(10.dp))
            Text("📱", fontSize = 64.sp)
            Text("Pass the phone to $n2", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = P2Ink, textAlign = TextAlign.Center)
            Text("Can you beat ${n1}?", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = P2Ink.copy(alpha = 0.8f))
            BigButton("$n2, I'm ready! ▶", P2, Modifier.fillMaxWidth().testTag("friend_mode_ready")) { phase = DuelPhase.Play2 }
        }

        DuelPhase.Result -> {
            val r1 = result1; val r2 = result2
            val w = when {
                r1 == null || r2 == null -> 0
                r1.rank > r2.rank -> 1
                r2.rank > r1.rank -> 2
                else -> 0
            }
            LaunchedEffect(Unit) { SoundEffectsHelper.playApplause() }
            Box(Modifier.fillMaxSize().background(TwoBg).safeDrawingPadding().padding(20.dp), contentAlignment = Alignment.Center) {
                WinnerCard(
                    title = if (w == 0) "It's a draw! 🤝" else "${if (w == 1) n1 else n2} wins!",
                    line = title,
                    accent = when (w) { 1 -> P1; 2 -> P2; else -> TwoGreen },
                    accentBg = when (w) { 1 -> P1Bg; 2 -> P2Bg; else -> Color(0xFFE1F5EE) },
                    content = {
                        DuelScoreRow(n1, r1, w == 1, P1, P1Bg, P1Ink)
                        DuelScoreRow(n2, r2, w == 2, P2, P2Bg, P2Ink)
                    },
                    onAgain = { result1 = null; result2 = null; match++; phase = DuelPhase.Play1 },
                    onChange = { phase = DuelPhase.Choose },
                    changeLabel = "Change players"
                )
            }
        }
    }
}

@Composable
private fun DuelScoreRow(name: String, r: DuelResult?, won: Boolean, accent: Color, bg: Color, ink: Color) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(bg)
            .border(if (won) 2.dp else 0.dp, if (won) accent else Color.Transparent, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text((if (won) "🏆 " else "") + name, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = ink)
            Text(r?.detail ?: "", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ink.copy(alpha = 0.75f))
        }
        Text(r?.headline ?: "", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = ink)
    }
}

// ---------------------------------------------------------------- Letter Snakes & Ladders

const val SNAKES_LADDERS_GAME_ID = 32

private const val SL_SIZE = 6
private const val SL_LAST = 36
/** Ladder bottom -> top, snake head -> tail. */
private val slLadders = mapOf(3 to 16, 10 to 27, 20 to 33)
private val slSnakes = mapOf(35 to 12, 31 to 19, 23 to 8)
private val slSquareColours = listOf(
    Color(0xFFFBEAF0), Color(0xFFE6F1FB), Color(0xFFFAEEDA), Color(0xFFE1F5EE), Color(0xFFEEEDFE), Color(0xFFEAF3DE)
)
private val slSnakeColours = listOf(Color(0xFFE24B4A), Color(0xFF7F77DD), Color(0xFF1D9E75))

/** A picture word for the ladder questions: "ಮೀನು 🐟 starts with…". */
private data class SlWord(val letter: String, val word: String, val image: org.jetbrains.compose.resources.DrawableResource?, val emoji: String)

private enum class SlKind { Ladder, Snake }

private data class SlQuestion(
    val kind: SlKind,
    val from: Int,
    val to: Int,
    val answer: String,
    val word: SlWord?,
    val options: List<String>,
    val picked: String? = null
)

private enum class SlPhase { Roll, Busy, Question, Done }

/** Column and row (from the top) of a square: square 1 is bottom-left and the rows snake upward. */
private fun slCell(n: Int): Pair<Int, Int> {
    val r = (n - 1) / SL_SIZE
    val k = (n - 1) % SL_SIZE
    val c = if (r % 2 == 0) k else SL_SIZE - 1 - k
    return c to (SL_SIZE - 1 - r)
}

/**
 * Letter Snakes & Ladders for 2 players: roll the dice and move. Landing on a ladder asks which letter a
 * picture word starts with (right = climb, wrong = stay). Landing on a snake says a letter to find (right =
 * escape, wrong = slide down). Every square says its letter. First to square 36 wins.
 */
@Composable
fun SnakesLaddersScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var name1 by remember { mutableStateOf(TwoPlayerNames.load(1, "Child")) }
    var name2 by remember { mutableStateOf(TwoPlayerNames.load(2, "Grown-up")) }
    var playing by remember { mutableStateOf(false) }
    var game by remember { mutableIntStateOf(0) }

    if (!playing) {
        Column(
            Modifier.fillMaxSize().background(TwoBg).safeDrawingPadding().padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TwoTopBar("Snakes & Ladders", "Climb with Kannada letters!", onBack)
            Text("Take turns to roll the dice. Answer on ladders to climb, and on snakes to escape!", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TwoSoft, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PlayerNameField(name1, { name1 = it }, P1Bg, P1Ink, P1, "1", "Blue · goes first", Modifier.weight(1f))
                PlayerNameField(name2, { name2 = it }, P2Bg, P2Ink, P2, "2", "Orange", Modifier.weight(1f))
            }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White).padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically
            ) {
                Text("🪜", fontSize = 26.sp)
                Text("Ladder: which letter does the picture start with?", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TwoInk, modifier = Modifier.weight(1f))
            }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White).padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically
            ) {
                Text("🐍", fontSize = 26.sp)
                Text("Snake: hear a letter and tap it to escape!", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TwoInk, modifier = Modifier.weight(1f))
            }
            BigButton("Start", TwoGreen, Modifier.fillMaxWidth().testTag("sl_start")) {
                TwoPlayerNames.save(name1, name2)
                game++
                playing = true
            }
            Spacer(Modifier.height(12.dp))
        }
        return
    }

    val names = listOf(name1.ifBlank { "Player 1" }, name2.ifBlank { "Player 2" })
    val pool = remember { LetterData.vowels + LetterData.consonants }
    // Letters on squares 2..35
    val squareLetters = remember { pool.map { it.character }.take(SL_LAST - 2) }
    val words = remember {
        pool.mapNotNull { l ->
            gamePicture(l.character)?.let { SlWord(l.character, it.word, it.image, "") }
                ?: ReferenceInfo.word(l)?.let { SlWord(l.character, it.kannada, null, it.picture) }
        }.distinctBy { it.word }
    }

    val pos = remember(game) { mutableStateListOf(1, 1) }
    var turn by remember(game) { mutableIntStateOf(0) }
    var dice by remember(game) { mutableIntStateOf(1) }
    var phase by remember(game) { mutableStateOf(SlPhase.Roll) }
    var question by remember(game) { mutableStateOf<SlQuestion?>(null) }
    var hint by remember(game) { mutableStateOf("${names[0]}, tap the dice!") }
    val ladders = remember(game) { mutableStateListOf(0, 0) }
    val escapes = remember(game) { mutableStateListOf(0, 0) }
    val learned = remember(game) { mutableStateListOf<SlWord>() }
    var winner by remember(game) { mutableIntStateOf(-1) }

    fun say(text: String) = NativeAudioPlayer.playPhonics(context, text)
    fun letterAt(n: Int): String? = if (n in 2 until SL_LAST) squareLetters.getOrNull(n - 2) else null

    fun endTurn() {
        scope.launch {
            delay(500)
            turn = 1 - turn
            phase = SlPhase.Roll
            hint = "${names[turn]}, tap the dice!"
        }
    }

    fun win(p: Int) {
        winner = p
        phase = SlPhase.Done
        SoundEffectsHelper.playApplause()
        try { ScoreManager.addCoins(context, "snakes_ladders", 10) } catch (e: Exception) {}
    }

    fun roll() {
        if (phase != SlPhase.Roll) return
        phase = SlPhase.Busy
        val p = turn
        scope.launch {
            repeat(8) { dice = (1..6).random(); SoundEffectsHelper.playClick(); delay(70) }
            val value = (1..6).random()
            dice = value
            hint = "${names[p]} rolled $value"
            delay(400)
            repeat(value) {
                if (pos[p] < SL_LAST) { pos[p] = pos[p] + 1; SoundEffectsHelper.playPop(); delay(260) }
            }
            val at = pos[p]
            letterAt(at)?.let { say(it) }
            delay(500)
            when {
                at >= SL_LAST -> win(p)
                at in slLadders -> {
                    val w = words.random()
                    val others = words.map { it.letter }.distinct().filter { it != w.letter }.shuffled().take(2)
                    question = SlQuestion(SlKind.Ladder, at, slLadders.getValue(at), w.letter, w, (others + w.letter).shuffled())
                    phase = SlPhase.Question
                    hint = "🪜 Ladder! Answer to climb"
                    delay(300); say(w.word)
                }
                at in slSnakes -> {
                    val target = pool.random()
                    val opts = choicesFor(target, pool, hard = false).map { it.character }
                    question = SlQuestion(SlKind.Snake, at, slSnakes.getValue(at), target.character, null, opts)
                    phase = SlPhase.Question
                    hint = "🐍 Snake! Find the letter to escape"
                    delay(300); say(target.character)
                }
                else -> endTurn()
            }
        }
    }

    fun answer(opt: String) {
        val q = question ?: return
        if (q.picked != null) return
        question = q.copy(picked = opt)
        val p = turn
        val right = opt == q.answer
        scope.launch {
            if (right) SoundEffectsHelper.playSuccess() else { SoundEffectsHelper.playOops(); delay(300); say(q.answer) }
            delay(1100)
            question = null
            when (q.kind) {
                SlKind.Ladder -> if (right) {
                    pos[p] = q.to; ladders[p] = ladders[p] + 1
                    q.word?.let { if (learned.none { l -> l.word == it.word }) learned.add(it) }
                    hint = "${names[p]} climbs to ${q.to}! 🎉"
                    SoundEffectsHelper.playSparkle()
                } else hint = "${names[p]} stays on ${q.from}"
                SlKind.Snake -> if (right) {
                    escapes[p] = escapes[p] + 1
                    hint = "${names[p]} escaped the snake! 💪"
                } else {
                    pos[p] = q.to
                    hint = "Oh no! ${names[p]} slides to ${q.to} 🐍"
                }
            }
            delay(600)
            if (pos[p] >= SL_LAST) win(p) else endTurn()
        }
    }

    Box(Modifier.fillMaxSize().background(TwoBg).safeDrawingPadding()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(Color.White).clickable { playing = false },
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TwoInk) }
                ScoreBox(names[0], pos[0], turn == 0 && winner < 0, P1, P1Bg, P1Ink, Modifier.weight(1f).testTag("sl_player_1"))
                ScoreBox(names[1], pos[1], turn == 1 && winner < 0, P2, P2Bg, P2Ink, Modifier.weight(1f).testTag("sl_player_2"))
            }

            // The board
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                val side = minOf(maxWidth, maxHeight)
                val cell = side / SL_SIZE
                Box(Modifier.size(side).clip(RoundedCornerShape(14.dp)).background(Color.White)) {
                    for (n in 1..SL_LAST) {
                        val (c, r) = slCell(n)
                        Box(
                            Modifier.offset(x = cell * c, y = cell * r).size(cell).padding(1.5.dp).clip(RoundedCornerShape(8.dp))
                                .background(
                                    when (n) {
                                        1 -> Color(0xFFD3D1C7)
                                        SL_LAST -> Color(0xFFFAC775)
                                        else -> slSquareColours[(n * 5) % slSquareColours.size]
                                    }
                                )
                        ) {
                            Text("$n", fontSize = (cell.value * 0.16f).sp, color = Color(0xFF888780), modifier = Modifier.padding(start = 3.dp, top = 1.dp))
                            Text(
                                when (n) { 1 -> "START"; SL_LAST -> "🏁"; else -> letterAt(n) ?: "" },
                                fontSize = if (n == 1) (cell.value * 0.17f).sp else (cell.value * 0.40f).sp,
                                fontWeight = FontWeight.Bold, color = Color(0xFF2C2C2A),
                                modifier = Modifier.align(Alignment.Center).padding(top = 4.dp)
                            )
                        }
                    }
                    SlLaddersAndSnakes(Modifier.matchParentSize())
                    // Tokens (side by side when they share a square)
                    for (p in 0..1) {
                        val (c, r) = slCell(pos[p].coerceIn(1, SL_LAST))
                        val share = pos[0] == pos[1]
                        val dx = if (share) (if (p == 0) -0.18f else 0.18f) else 0f
                        val token = cell * 0.42f
                        val x by androidx.compose.animation.core.animateDpAsState(cell * (c + 0.5f + dx) - token / 2, tween(320), label = "tx$p")
                        val y by androidx.compose.animation.core.animateDpAsState(cell * (r + 0.62f) - token / 2, tween(320), label = "ty$p")
                        Box(
                            Modifier.offset(x = x, y = y).size(token).clip(CircleShape).background(if (p == 0) P1 else P2)
                                .border(2.5.dp, Color.White, CircleShape),
                            contentAlignment = Alignment.Center
                        ) { Text(names[p].take(1).uppercase(), fontSize = (token.value * 0.45f).sp, fontWeight = FontWeight.ExtraBold, color = Color.White) }
                    }
                }
            }

            Text(hint, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = if (turn == 0) P1Ink else P2Ink, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())

            Row(
                Modifier.fillMaxWidth().padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SlDice(dice, Modifier.size(64.dp).clickable { roll() }.testTag("sl_dice"))
                BigButton(
                    if (phase == SlPhase.Roll) "${names[turn]} · tap to roll" else "…",
                    if (turn == 0) P1 else P2,
                    Modifier.weight(1f).testTag("sl_roll")
                ) { roll() }
            }
        }

        // Ladder / snake question
        question?.let { q ->
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.3f)).padding(16.dp), contentAlignment = Alignment.BottomCenter) {
                SlQuestionCard(q, names[turn], onRepeat = { say(q.word?.word ?: q.answer) }, onPick = { answer(it) })
            }
        }

        if (winner >= 0) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)).padding(20.dp), contentAlignment = Alignment.Center) {
                WinnerCard(
                    title = "${names[winner]} wins! 🏁",
                    line = "${names[winner]} reached square $SL_LAST · ${names[1 - winner]} was on ${pos[1 - winner]}",
                    accent = if (winner == 0) P1 else P2,
                    accentBg = if (winner == 0) P1Bg else P2Bg,
                    content = {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Color(0xFFEAF3DE)).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("${ladders[0] + ladders[1]}", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF27500A))
                                Text("ladders climbed", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF3B6D11))
                            }
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Color(0xFFFCEBEB)).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("${escapes[0] + escapes[1]}", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF791F1F))
                                Text("snakes escaped", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFA32D2D))
                            }
                        }
                        if (learned.isNotEmpty()) {
                            Column(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(TwoBg).padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("Words this game · tap to hear", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TwoSoft)
                                learned.chunked(3).forEach { row ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        row.forEach { w ->
                                            Text(
                                                "${w.emoji} ${w.word}".trim(), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = TwoInk,
                                                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White).clickable { say(w.word) }.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    },
                    onAgain = { game++ },
                    onChange = { playing = false },
                    changeLabel = "Change players"
                )
            }
        }
    }
}

/** Ladders (wood) and snakes (curvy, with eyes), drawn over the squares. */
@Composable
private fun SlLaddersAndSnakes(modifier: Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val cell = size.width / SL_SIZE
        fun centre(n: Int): androidx.compose.ui.geometry.Offset {
            val (c, r) = slCell(n)
            return androidx.compose.ui.geometry.Offset((c + 0.5f) * cell, (r + 0.5f) * cell)
        }
        val wood = Color(0xFF854F0B)
        slLadders.forEach { (from, to) ->
            val a = centre(from); val b = centre(to)
            val d = b - a
            val len = d.getDistance()
            val nx = -d.y / len * cell * 0.15f
            val ny = d.x / len * cell * 0.15f
            val off = androidx.compose.ui.geometry.Offset(nx, ny)
            drawLine(wood, a + off, b + off, strokeWidth = cell * 0.07f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawLine(wood, a - off, b - off, strokeWidth = cell * 0.07f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            val rungs = (len / (cell * 0.35f)).toInt().coerceAtLeast(2)
            for (i in 1 until rungs) {
                val p = a + d * (i.toFloat() / rungs)
                drawLine(wood, p + off, p - off, strokeWidth = cell * 0.06f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }
        }
        slSnakes.entries.forEachIndexed { i, (head, tail) ->
            val h = centre(head); val t = centre(tail)
            val d = t - h
            val len = d.getDistance()
            val perp = androidx.compose.ui.geometry.Offset(-d.y / len, d.x / len) * (cell * 0.8f)
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(h.x, h.y)
                val c1 = h + d * 0.33f + perp
                val c2 = h + d * 0.66f - perp
                cubicTo(c1.x, c1.y, c2.x, c2.y, t.x, t.y)
            }
            val colour = slSnakeColours[i % slSnakeColours.size]
            drawPath(path, colour, style = androidx.compose.ui.graphics.drawscope.Stroke(width = cell * 0.17f, cap = androidx.compose.ui.graphics.StrokeCap.Round))
            drawCircle(colour, radius = cell * 0.17f, center = h)
            drawCircle(Color.White, radius = cell * 0.045f, center = h + androidx.compose.ui.geometry.Offset(-cell * 0.07f, -cell * 0.04f))
            drawCircle(Color.White, radius = cell * 0.045f, center = h + androidx.compose.ui.geometry.Offset(cell * 0.07f, -cell * 0.04f))
            drawCircle(Color(0xFF2C2C2A), radius = cell * 0.02f, center = h + androidx.compose.ui.geometry.Offset(-cell * 0.07f, -cell * 0.04f))
            drawCircle(Color(0xFF2C2C2A), radius = cell * 0.02f, center = h + androidx.compose.ui.geometry.Offset(cell * 0.07f, -cell * 0.04f))
        }
    }
}

/** A dice face with dots. */
@Composable
private fun SlDice(value: Int, modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(Color.White).border(2.dp, Color(0xFF888780), RoundedCornerShape(14.dp))) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize().padding(10.dp)) {
            val w = size.width; val h = size.height
            val r = w * 0.1f
            val spots = when (value) {
                1 -> listOf(0.5f to 0.5f)
                2 -> listOf(0.2f to 0.2f, 0.8f to 0.8f)
                3 -> listOf(0.2f to 0.2f, 0.5f to 0.5f, 0.8f to 0.8f)
                4 -> listOf(0.2f to 0.2f, 0.8f to 0.2f, 0.2f to 0.8f, 0.8f to 0.8f)
                5 -> listOf(0.2f to 0.2f, 0.8f to 0.2f, 0.5f to 0.5f, 0.2f to 0.8f, 0.8f to 0.8f)
                else -> listOf(0.2f to 0.2f, 0.8f to 0.2f, 0.2f to 0.5f, 0.8f to 0.5f, 0.2f to 0.8f, 0.8f to 0.8f)
            }
            spots.forEach { (x, y) -> drawCircle(Color(0xFF2C2C2A), r, androidx.compose.ui.geometry.Offset(x * w, y * h)) }
        }
    }
}

@Composable
private fun SlQuestionCard(q: SlQuestion, player: String, onRepeat: () -> Unit, onPick: (String) -> Unit) {
    val ladder = q.kind == SlKind.Ladder
    val ink = if (ladder) Color(0xFF27500A) else Color(0xFF791F1F)
    val soft = if (ladder) Color(0xFFEAF3DE) else Color(0xFFFCEBEB)
    val line = if (ladder) Color(0xFF97C459) else Color(0xFFF09595)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.White).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (ladder) "🪜" else "🐍", fontSize = 30.sp)
            Column {
                Text(if (ladder) "Ladder! Answer to climb" else "Snake! Escape it", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = ink)
                Text("$player · square ${q.from} → ${q.to}" + if (ladder) "" else " if wrong", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TwoSoft)
            }
        }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(soft).clickable { onRepeat() }.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (ladder && q.word != null) {
                if (q.word.image != null) {
                    androidx.compose.foundation.Image(
                        org.jetbrains.compose.resources.painterResource(q.word.image), contentDescription = q.word.word,
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = Modifier.size(96.dp).clip(RoundedCornerShape(14.dp))
                    )
                } else Text(q.word.emoji, fontSize = 56.sp)
                Text("🔊 ${q.word.word} starts with…", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = ink)
            } else {
                Text("🔊 Tap the letter  ${q.answer}", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = ink)
            }
            Text("Tap here to hear it again", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ink.copy(alpha = 0.7f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            q.options.forEachIndexed { i, o ->
                val picked = q.picked
                val bg = when {
                    picked == null -> Color.White
                    o == q.answer -> Color(0xFFC0DD97)
                    o == picked -> Color(0xFFF7C1C1)
                    else -> Color.White
                }
                Box(
                    Modifier.size(76.dp).clip(RoundedCornerShape(18.dp)).background(bg)
                        .border(2.dp, if (picked != null && o == q.answer) Color(0xFF639922) else line, RoundedCornerShape(18.dp))
                        .clickable { onPick(o) }.testTag("sl_option_$i"),
                    contentAlignment = Alignment.Center
                ) { Text(o, fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, color = TwoInk) }
            }
        }
        q.picked?.let {
            Text(
                if (it == q.answer) (if (ladder) "✓ Right! Climb up! 🎉" else "✓ Right! You escaped! 💪") else (if (ladder) "Not quite. It's ${q.answer}." else "Oops! It's ${q.answer}. Slide down…"),
                fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = if (it == q.answer) Color(0xFF27500A) else Color(0xFFA32D2D)
            )
        }
    }
}
