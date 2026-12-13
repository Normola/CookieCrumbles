package uk.co.undergroundbunker.cookiecrumbles

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import uk.co.undergroundbunker.cookiecrumbles.plan.Alert
import uk.co.undergroundbunker.cookiecrumbles.plan.AlertKind
import uk.co.undergroundbunker.cookiecrumbles.ui.AlertOutput
import uk.co.undergroundbunker.cookiecrumbles.ui.AlertText

/**
 * Plays alerts while the app is open: a distinct tone and vibration per alert kind, then speech.
 * Tones use the alarm stream so they're heard even with media volume down.
 */
class AndroidAlertOutput(context: Context) : AlertOutput {
    private var ttsReady = false
    private val tts = TextToSpeech(context.applicationContext) { status ->
        ttsReady = status == TextToSpeech.SUCCESS
    }.apply {
        setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
    }
    private val tones: ToneGenerator? = try {
        ToneGenerator(AudioManager.STREAM_ALARM, 90)
    } catch (e: RuntimeException) {
        null // some devices refuse; alerts still speak and vibrate
    }
    private val vibrator: Vibrator =
        if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java).defaultVibrator
        else @Suppress("DEPRECATION") context.getSystemService(Vibrator::class.java)

    override fun deliver(alert: Alert, text: AlertText) {
        val (tone, ms) = when (alert.kind) {
            AlertKind.PREP -> ToneGenerator.TONE_PROP_PROMPT to 400
            AlertKind.NEXT -> if (alert.prepMissing) ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD to 600 else ToneGenerator.TONE_PROP_BEEP2 to 300
            AlertKind.NOW -> ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD to 800
            AlertKind.HOLD, AlertKind.WAIT -> ToneGenerator.TONE_CDMA_ABBR_ALERT to 800
            AlertKind.SERVE -> ToneGenerator.TONE_CDMA_CONFIRM to 1000
            AlertKind.REPLAN -> ToneGenerator.TONE_PROP_ACK to 200
        }
        tones?.startTone(tone, ms)

        val pattern = when (alert.kind) {
            AlertKind.PREP -> longArrayOf(0, 80)
            AlertKind.NEXT -> longArrayOf(0, 80, 60, 80)
            AlertKind.NOW -> longArrayOf(0, 300, 100, 300)
            AlertKind.HOLD, AlertKind.WAIT -> longArrayOf(0, 150, 80, 150, 80, 150)
            AlertKind.SERVE -> longArrayOf(0, 200, 100, 200, 100, 400)
            AlertKind.REPLAN -> null
        }
        if (pattern != null && vibrator.hasVibrator()) vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))

        val speech = text.speech
        if (speech != null && ttsReady) tts.speak(speech, TextToSpeech.QUEUE_ADD, null, "${alert.kind}-${alert.atSec}")
    }

    fun shutdown() {
        tts.shutdown()
        tones?.release()
    }
}
