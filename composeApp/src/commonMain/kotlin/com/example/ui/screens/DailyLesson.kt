package com.example.ui.screens

import com.example.platform.*

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.audio.SoundEffectsHelper
import com.example.ui.data.ActivityTracker
import com.example.ui.data.LearnerName

private val DlInk = Color(0xFF26215C)
private val DlSoft = Color(0xFF534AB7)
private val DlGreen = Color(0xFF1D9E75)
private val DlGreenBg = Color(0xFFE1F5EE)
private val DlGreenInk = Color(0xFF085041)

/** The one-time welcome for a brand-new learner (name, age, then straight into the first lesson). */
object FirstRun {
    private fun prefs() = getSharedPreferences("AppProgress")
    private fun user() = prefs().getString("last_active_user", "guest") ?: "guest"
    private fun key() = "${user()}_first_run_done"

    /** Show the welcome only once, and only to someone who hasn't finished any lesson yet. */
    fun needed(): Boolean = !prefs().getBoolean(key(), false) && ActivityTracker.nothingLearnedYet()

    fun done(age: Int?) {
        val e = prefs().edit().putBoolean(key(), true)
        if (age != null) e.putInt("${user()}_learner_age", age)
        e.apply()
    }
}

/**
 * Welcome card shown over Home the first time: the child's name, age, and whether they know any letters.
 * "Not yet" goes straight to the first lesson (ಅ); "A few" goes to Home.
 */
@Composable
fun FirstRunWelcome(onFirstLesson: () -> Unit, onExplore: () -> Unit) {
    var name by remember { mutableStateOf(LearnerName.load()) }
    var age by remember { mutableStateOf<Int?>(null) }
    var knowsSome by remember { mutableStateOf(false) }

    fun finish(firstLesson: Boolean) {
        SoundEffectsHelper.playButtonTap()
        if (name.isNotBlank()) LearnerName.set(name)
        FirstRun.done(age)
        if (firstLesson) onFirstLesson() else onExplore()
    }

    Box(
        Modifier.fillMaxSize().background(Color(0xCC1E2250))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .safeDrawingPadding().padding(18.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.widthIn(max = 460.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Color.White)
                .verticalScroll(rememberScrollState()).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("👋", fontSize = 40.sp)
            Text("Welcome to Kannada ABC!", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = DlInk, textAlign = TextAlign.Center)
            Text("Let's set up for your child", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = DlSoft)

            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Child's name", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = DlSoft)
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= LearnerName.MAX_LENGTH) name = it },
                    singleLine = true,
                    placeholder = { Text("e.g. Anvi") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth().testTag("first_run_name")
                )
            }

            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Age", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = DlSoft)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(3 to "3", 4 to "4", 5 to "5", 6 to "6+").forEach { (v, label) ->
                        DlChip(label, age == v, Modifier.weight(1f).testTag("first_run_age_$v")) { age = v }
                    }
                }
            }

            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Does ${name.trim().ifBlank { "your child" }} know any Kannada letters?", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = DlSoft)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DlChip("Not yet", !knowsSome, Modifier.weight(1f).testTag("first_run_new")) { knowsSome = false }
                    DlChip("A few", knowsSome, Modifier.weight(1f).testTag("first_run_some")) { knowsSome = true }
                }
            }

            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(DlGreen)
                    .clickable { finish(firstLesson = !knowsSome) }
                    .padding(vertical = 14.dp).testTag("first_run_start"),
                contentAlignment = Alignment.Center
            ) {
                Text(if (knowsSome) "Let's explore ▶" else "Start the first lesson: ಅ ▶", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
            }
            Text(
                if (knowsSome) "Pick any letter, video or game on Home" else "Takes about 3 minutes · trace, colour and play ಅ",
                fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF888780), textAlign = TextAlign.Center
            )
            Text(
                "Skip", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = DlSoft,
                modifier = Modifier.clip(RoundedCornerShape(50)).clickable { finish(firstLesson = false) }.padding(horizontal = 14.dp, vertical = 6.dp).testTag("first_run_skip")
            )
        }
    }
}

@Composable
private fun DlChip(label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(50))
            .background(if (on) DlGreenBg else Color.White)
            .border(if (on) 2.dp else 1.dp, if (on) DlGreen else Color(0xFFD3D1C7), RoundedCornerShape(50))
            .clickable { SoundEffectsHelper.playButtonTap(); onClick() }
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = if (on) DlGreenInk else DlInk) }
}

/**
 * "Today's letter" strip at the top of Home: the next letter to learn, its picture word, and one button to
 * start the lesson. After a letter is finished today it says so (and still lets the child carry on).
 */
@Composable
fun TodaysLetterCard(glyph: String, locked: Boolean, onStart: () -> Unit, modifier: Modifier = Modifier) {
    val version by ActivityTracker.version.collectAsState()
    val doneToday = remember(version) { ActivityTracker.learnedToday() }
    val word = remember(glyph) { gamePicture(glyph)?.word }
    Row(
        modifier.clip(RoundedCornerShape(20.dp)).background(if (doneToday > 0) Color(0xFFEAF3DE) else DlGreenBg)
            .clickable { onStart() }.padding(horizontal = 10.dp, vertical = 8.dp).testTag("todays_letter"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(Modifier.size(50.dp).clip(RoundedCornerShape(14.dp)).background(Color.White), contentAlignment = Alignment.Center) {
            Text(glyph, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = DlGreenInk, maxLines = 1)
        }
        Column(Modifier.weight(1f)) {
            Text(
                if (doneToday > 0) "✅ Today's letter done! Next one:" else "Today's letter",
                fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F6E56), maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(
                if (word != null) "$glyph for $word" else glyph,
                fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = DlGreenInk, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text("✏️ Trace · 🎨 Colour · 🎮 Play", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F6E56), maxLines = 1)
        }
        Box(
            Modifier.clip(RoundedCornerShape(50)).background(if (locked) Color(0xFFFFC93C) else DlGreen).padding(horizontal = 14.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                when { locked -> "👑"; doneToday > 0 -> "More ▶"; else -> "Start ▶" },
                fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = if (locked) DlInk else Color.White
            )
        }
    }
}
