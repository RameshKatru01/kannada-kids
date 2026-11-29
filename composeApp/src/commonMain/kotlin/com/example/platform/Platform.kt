package com.example.platform

import io.ktor.client.HttpClient

/** Plays short sound effects and audio clips. */
expect object PlatformAudio {
    /** Plays mono 16-bit PCM samples (used for the synthesised pop / chime / fanfare sounds). */
    fun playPcm16(samples: ShortArray, sampleRate: Int)

    /**
     * Plays an encoded audio clip (wav / mp3) held in memory. When [exclusive] is true, the
     * previous exclusive clip (e.g. the last spoken letter) is stopped first.
     */
    fun playBytes(bytes: ByteArray, fileExtension: String, exclusive: Boolean = false)

    /** Plays a short notification-style beep (replacement for ToneGenerator). */
    fun playBeep(triumphant: Boolean)

    /** Starts looping mono 16-bit PCM (background music). Returns a handle for [stopLoop]. */
    fun startLoop(samples: ShortArray, sampleRate: Int): Any?

    /** Stops a loop started with [startLoop]. */
    fun stopLoop(handle: Any?)
}

/** App / system media volume used by the pause menu slider. */
expect object SystemVolume {
    fun getMaxVolume(): Int
    fun getVolume(): Int
    fun setVolume(volume: Int)
}

/** HTTP client with the right engine for the platform (OkHttp on Android, NSURLSession on iOS). */
expect fun createHttpClient(): HttpClient

/** Milliseconds since the Unix epoch. */
expect fun currentTimeMillis(): Long

/**
 * Formats an amount of money (price × 1,000,000) in the given currency for the phone's language,
 * e.g. "$3.33" or "₹75". Whole numbers are shown without decimals for amounts of 20 or more.
 */
expect fun formatMoney(micros: Long, currencyCode: String): String

/** Formats a timestamp in the device time zone using a pattern such as "dd MMM yyyy" (US English month names). */
expect fun formatDate(millis: Long, pattern: String = "dd MMM yyyy"): String

/** Adds calendar years / months / days to a timestamp in the device time zone (like java.util.Calendar.add). */
expect fun addToDate(millis: Long, years: Int = 0, months: Int = 0, days: Int = 0): Long

/** "Android" or "iOS" */
expect val platformName: String

/** App version and phone model, e.g. "App 1.1 (2) · Pixel 7 · Android 15" (for support emails). */
expect fun supportDeviceInfo(): String

/** Keeps the screen from turning off while this is shown (car-ride listening). */
@androidx.compose.runtime.Composable
expect fun KeepScreenOn()

/**
 * Where the back of the phone points, in degrees: [yaw] turning left/right (grows to the right),
 * [pitch] up (+) / down (-). Used by the 360° fruit market.
 */
data class LookDirection(val yaw: Float, val pitch: Float)

/** Live direction from the phone's motion sensor, or null when there is none (then the scene is dragged). */
@androidx.compose.runtime.Composable
expect fun rememberLookDirection(): androidx.compose.runtime.State<LookDirection?>
