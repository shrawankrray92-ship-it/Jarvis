package com.example.jarvis

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.ContactsContract
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import java.util.Locale

class JarvisService : Service(), TextToSpeech.OnInitListener {

    private val handler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var recognizer: SpeechRecognizer? = null
    private var commands: Commands? = null
    private var audio: AudioManager? = null
    private var wakeLock: PowerManager.WakeLock? = null

    private var speaking = false
    private var awakeUntil = 0L
    private var lastInteraction = 0L
    private var mutedMusic = false

    private var ringing = false
    private var ringAnnounced = false
    private var ringNumber: String? = null
    private var callDecisionUntil = 0L
    private var receiverRegistered = false

    private val wakeRegex = Regex(
        nfc("jarvis|jarwis|जारविस|जार्विस|जर्विस|जारवीस|जार्वीस|जरविस|जारबिस|जार विस|जारविश|जार्विश|जार्वी|जारव")
    )
    private val fillerRegex = Regex("\\b(hey|hi|hello|ok|okay)\\b|हे |हेय|हैलो|हेलो|ओके")

    // ------------------------------------------------------------
    override fun onCreate() {
        super.onCreate()
        try {
            startAsForeground()
        } catch (e: Exception) {
            stopSelf()
            return
        }
        audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        commands = Commands(this, { msg -> speak(msg) }, { handler.postDelayed({ stopSelf() }, 3000) })
        tts = TextToSpeech(this, this)
        createRecognizer()
        registerCallReceiver()
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "jarvis:listen")
            wakeLock?.acquire()
        } catch (e: Exception) {
        }
        listen()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        unmuteNow()
        try {
            if (receiverRegistered) unregisterReceiver(callReceiver)
        } catch (e: Exception) {
        }
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (e: Exception) {
        }
        recognizer?.destroy()
        tts?.shutdown()
        super.onDestroy()
    }

    private fun startAsForeground() {
        val channelId = "jarvis"
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(channelId, "Jarvis", NotificationManager.IMPORTANCE_LOW)
        )
        val n = Notification.Builder(this, channelId)
            .setContentTitle("Jarvis चालू है")
            .setContentText("\"जारविस\" बोलकर कमांड दीजिए")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 30)
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        else startForeground(1, n)
    }

    // ------------------------------------------------------------
    // बोलना
    override fun onInit(status: Int) {
        val t = tts ?: return
        if (status != TextToSpeech.SUCCESS) return
        t.language = Locale("hi", "IN")
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onError(id: String?) { handler.post { finishSpeaking() } }
            override fun onDone(id: String?) { handler.post { finishSpeaking() } }
        })
        ttsReady = true
    }

    private val speakTimeout = Runnable { finishSpeaking() }

    private fun finishSpeaking() {
        handler.removeCallbacks(speakTimeout)
        speaking = false
        if (System.currentTimeMillis() - lastInteraction < 30000) {
            awakeUntil = System.currentTimeMillis() + 7000
        }
        listen()
    }

    private fun speak(msg: String) {
        val t = tts
        if (t == null || !ttsReady) return
        unmuteNow()
        speaking = true
        handler.removeCallbacks(startRunnable)
        try {
            recognizer?.cancel()
        } catch (e: Exception) {
        }
        t.speak(msg, TextToSpeech.QUEUE_FLUSH, null, "jarvis")
        handler.removeCallbacks(speakTimeout)
        handler.postDelayed(speakTimeout, 20000)
    }

    // ------------------------------------------------------------
    // बीप की आवाज़ कम करना (सिर्फ़ तब, जब संगीत न बज रहा हो)
    private val unmuteRunnable = Runnable { unmuteNow() }

    private fun muteFor(ms: Long) {
        val a = audio ?: return
        if (speaking) return
        try {
            if (!mutedMusic && !a.isMusicActive) {
                a.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0)
                mutedMusic = true
            }
        } catch (e: Exception) {
        }
        handler.removeCallbacks(unmuteRunnable)
        handler.postDelayed(unmuteRunnable, ms)
    }

    private fun unmuteNow() {
        handler.removeCallbacks(unmuteRunnable)
        if (!mutedMusic) return
        mutedMusic = false
        try {
            audio?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
        } catch (e: Exception) {
        }
    }

    // ------------------------------------------------------------
    // लगातार सुनना
    private fun createRecognizer() {
        try {
            recognizer?.destroy()
        } catch (e: Exception) {
        }
        recognizer = SpeechRecognizer.createSpeechRecognizer(this)
        recognizer?.setRecognitionListener(listener)
    }

    private fun listen(delay: Long = 500) {
        if (speaking) return
        handler.removeCallbacks(startRunnable)
        handler.postDelayed(startRunnable, delay)
    }

    private val startRunnable = Runnable {
        if (speaking) return@Runnable
        muteFor(1200)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
        }
        try {
            recognizer?.startListening(intent)
        } catch (e: Exception) {
            createRecognizer()
            listen(1500)
        }
    }

    private val listener = object : RecognitionListener {
        override fun onResults(results: Bundle?) {
            val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            if (!list.isNullOrEmpty()) {
                val pick = list.firstOrNull { wakeRegex.containsMatchIn(nfc(it.lowercase(Locale.getDefault()))) }
                    ?: list[0]
                process(pick)
            }
            listen()
        }

        override fun onError(error: Int) {
            muteFor(900)
            if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                listen(400)
            } else if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) {
                try {
                    recognizer?.cancel()
                } catch (e: Exception) {
                }
                listen(1000)
            } else {
                createRecognizer()
                listen(2000)
            }
        }

        override fun onEndOfSpeech() { muteFor(900) }
        override fun onReadyForSpeech(p: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rms: Float) {}
        override fun onBufferReceived(b: ByteArray?) {}
        override fun onPartialResults(p: Bundle?) {}
        override fun onEvent(t: Int, p: Bundle?) {}
    }

    // ------------------------------------------------------------
    // वेक-वर्ड और कमांड
    private fun process(raw: String) {
        val now = System.currentTimeMillis()
        val text = nfc(raw.lowercase(Locale.getDefault())).trim()

        if (ringing && now < callDecisionUntil) {
            if (callDecision(text)) return
        }

        val m = wakeRegex.find(text)
        val awake = now < awakeUntil
        if (m == null && !awake) return

        var cmd = if (m != null) wakeRegex.replace(text, " ") else text
        cmd = fillerRegex.replace(cmd, " ").replace(Regex("\\s+"), " ").trim()
        lastInteraction = now
        awakeUntil = now + 8000

        if (cmd.isEmpty()) {
            speak("जी सर?")
            return
        }
        val handled = commands?.handle(cmd, m != null) ?: false
        if (!handled && m != null) speak("समझ नहीं आया")
    }

    // ------------------------------------------------------------
    // आने वाला कॉल
    private val callReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            val state = i?.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
            if (state == TelephonyManager.EXTRA_STATE_RINGING) {
                val n = i.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
                if (n != null) ringNumber = n
                if (!ringing) {
                    ringing = true
                    ringAnnounced = false
                    handler.postDelayed({ announceCall() }, 900)
                }
            } else {
                ringing = false
                ringAnnounced = false
                ringNumber = null
                callDecisionUntil = 0
            }
        }
    }

    private fun registerCallReceiver() {
        try {
            val f = IntentFilter(TelephonyManager.ACTION_PHONE_STATE_CHANGED)
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(callReceiver, f, Context.RECEIVER_EXPORTED)
            else registerReceiver(callReceiver, f)
            receiverRegistered = true
        } catch (e: Exception) {
        }
    }

    private fun lookupName(number: String?): String? {
        if (number == null) return null
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
        return try {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
            contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun announceCall() {
        if (!ringing || ringAnnounced) return
        ringAnnounced = true
        val name = lookupName(ringNumber)
        val who = name ?: "किसी अनजान नंबर"
        callDecisionUntil = System.currentTimeMillis() + 25000
        speak("$who का कॉल आ रहा है. उठाऊँ या काटूँ?")
    }

    private fun callDecision(text: String): Boolean {
        val rej = listOf("मत उठा", "नहीं", "काट", "कट", "रिजेक्ट", "reject", "decline", "cut", "disconnect")
        val acc = listOf("उठा", "रिसीव", "हाँ", "हां", "पिक", "answer", "pick", "receive", "yes")
        if (rej.any { text.contains(nfc(it)) }) {
            try {
                if (Build.VERSION.SDK_INT >= 28) {
                    (getSystemService(Context.TELECOM_SERVICE) as TelecomManager).endCall()
                }
            } catch (e: Exception) {
            }
            callDecisionUntil = 0
            return true
        }
        if (acc.any { text.contains(nfc(it)) }) {
            try {
                (getSystemService(Context.TELECOM_SERVICE) as TelecomManager).acceptRingingCall()
            } catch (e: Exception) {
            }
            callDecisionUntil = 0
            return true
        }
        return false
    }
}
