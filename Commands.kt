package com.example.jarvis

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.view.KeyEvent
import java.text.Normalizer
import java.util.Calendar
import java.util.Locale

fun nfc(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFC)

class Commands(
    private val ctx: Context,
    private val say: (String) -> Unit,
    private val stopAll: () -> Unit
) {
    private val dict = DictDb(ctx)
    private var torchOn = false

    private val dayNames = listOf("रविवार", "सोमवार", "मंगलवार", "बुधवार", "गुरुवार", "शुक्रवार", "शनिवार")
    private val monthNames = listOf(
        "जनवरी", "फ़रवरी", "मार्च", "अप्रैल", "मई", "जून",
        "जुलाई", "अगस्त", "सितंबर", "अक्टूबर", "नवंबर", "दिसंबर"
    )
    private val jokes = listOf(
        "टीचर ने पूछा, सबसे तेज़ क्या चलता है? बच्चा बोला, मेरा मोबाइल बिल. बस चलता ही जाता है.",
        "डॉक्टर साहब, मुझे भूलने की बीमारी है. डॉक्टर बोले, कब से? मरीज़ बोला, किससे?",
        "पत्नी बोली, मैं मायके जा रही हूँ. पति बोला, ठीक है, मैं भी अपने मायके यानी दफ़्तर चला जाता हूँ."
    )

    private val contactAliases = mapOf(
        "मम्मी" to listOf("mummy", "mommy", "mom", "maa", "मां", "माँ"),
        "माँ" to listOf("mummy", "mom", "maa", "मम्मी"),
        "पापा" to listOf("papa", "pappa", "dad", "daddy"),
        "भैया" to listOf("bhaiya", "bhai", "भाई"),
        "दीदी" to listOf("didi", "sister"),
        "mom" to listOf("mummy", "mommy", "maa", "मम्मी", "माँ"),
        "mother" to listOf("mummy", "mom", "माँ"),
        "dad" to listOf("papa", "daddy", "पापा"),
        "father" to listOf("papa", "dad", "पापा"),
        "brother" to listOf("bhai", "भैया", "भाई"),
        "sister" to listOf("didi", "दीदी")
    )

    private val appAliases = linkedMapOf(
        "व्हाट्सएप" to "whatsapp", "व्हाट्सऐप" to "whatsapp", "वाट्सएप" to "whatsapp",
        "इंस्टाग्राम" to "instagram", "फेसबुक" to "facebook", "यूट्यूब" to "youtube",
        "क्रोम" to "chrome", "जीमेल" to "gmail", "गूगल मैप" to "maps", "मैप्स" to "maps",
        "गैलरी" to "gallery", "फोटोज" to "photos", "कैलकुलेटर" to "calculator",
        "घड़ी" to "clock", "क्लॉक" to "clock", "स्नैपचैट" to "snapchat",
        "टेलीग्राम" to "telegram", "प्ले स्टोर" to "play store", "स्पॉटिफाई" to "spotify",
        "नेटफ्लिक्स" to "netflix", "अमेज़न" to "amazon", "फ्लिपकार्ट" to "flipkart",
        "फोन पे" to "phonepe", "फोनपे" to "phonepe", "पेटीएम" to "paytm",
        "गूगल पे" to "google pay", "कॉन्टैक्ट" to "contacts", "संपर्क" to "contacts",
        "मैसेज" to "messages", "फाइल" to "files", "नोट" to "notes",
        "कैलेंडर" to "calendar", "ट्विटर" to "x", "लिंक्डइन" to "linkedin",
        "ज़ूम" to "zoom", "मीट" to "meet", "ड्राइव" to "drive"
    )
    private val appAliasesN: Map<String, String> = appAliases.mapKeys { nfc(it.key) }

    private fun rx(s: String) = Regex(nfc(s))

    private fun has(t: String, vararg w: String): Boolean = w.any { t.contains(nfc(it)) }

    private fun launch(i: Intent): Boolean {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            ctx.startActivity(i)
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun google(q: String) {
        launch(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(q))))
    }

    // ---------------------------------------------------------------
    fun handle(raw: String, explicit: Boolean): Boolean {
        val t = nfc(raw.lowercase(Locale.getDefault()))
            .replace("।", " ").replace("?", " ").replace(",", " ")
            .replace(Regex("\\s+"), " ").trim()
        if (t.isEmpty()) return false
        return stopCmd(t) || smallTalk(t) || timeDate(t) || battery(t) || dictionary(t) ||
                alarmTimer(t) || messaging(t) || phoneCall(t) || camera(t) || torch(t) ||
                volume(t) || media(t) || ytSearch(t) || settingsCmd(t) || maps(t) ||
                webSearch(t) || math(t) || installApp(t) || openApp(t) || (explicit && questionFallback(t))
    }

    // ---------------------------------------------------------------
    private fun stopCmd(t: String): Boolean {
        if (!has(t, "बंद हो जाओ", "सो जाओ", "स्लीप मोड", "stop listening")) return false
        say("ठीक है सर. दोबारा चालू करने के लिए ऐप खोलिए.")
        stopAll()
        return true
    }

    private fun smallTalk(t: String): Boolean {
        val reply: String? = when {
            has(t, "तुम कौन", "आप कौन", "तुम्हारा नाम", "आपका नाम", "who are you") ->
                "मैं जारविस हूँ सर. आपका निजी सहायक."
            has(t, "कैसे हो", "कैसे हैं", "how are you") -> "सब बढ़िया सर. आप बताइए."
            has(t, "धन्यवाद", "शुक्रिया", "थैंक") -> "आपका स्वागत है सर."
            has(t, "गुड मॉर्निंग", "सुप्रभात") -> "सुप्रभात सर."
            has(t, "गुड नाइट", "शुभ रात्रि") -> "शुभ रात्रि सर."
            has(t, "चुटकुला", "जोक") -> jokes.random()
            else -> null
        }
        if (reply == null) return false
        say(reply)
        return true
    }

    private fun spokenTime(h: Int, m: Int): String {
        val h12 = if (h % 12 == 0) 12 else h % 12
        val part = when {
            h < 4 -> "रात"
            h < 12 -> "सुबह"
            h < 16 -> "दोपहर"
            h < 20 -> "शाम"
            else -> "रात"
        }
        return if (m == 0) "$part के $h12 बजे" else "$part के $h12 बजकर $m मिनट"
    }

    private fun timeDate(t: String): Boolean {
        if (has(t, "कितने बजे", "कितना बजा", "टाइम क्या", "समय क्या", "टाइम बताओ", "समय बताओ", "what time")) {
            val c = Calendar.getInstance()
            say("अभी " + spokenTime(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE)) + " हुए हैं")
            return true
        }
        if (has(t, "तारीख", "डेट क्या", "आज कौन सा दिन", "आज का दिन", "आज क्या दिन")) {
            val c = Calendar.getInstance()
            val d = dayNames[c.get(Calendar.DAY_OF_WEEK) - 1]
            val m = monthNames[c.get(Calendar.MONTH)]
            say("आज $d है, ${c.get(Calendar.DAY_OF_MONTH)} $m ${c.get(Calendar.YEAR)}")
            return true
        }
        return false
    }

    private fun battery(t: String): Boolean {
        if (!has(t, "बैटरी", "battery")) return false
        val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val p = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        say("बैटरी $p प्रतिशत है")
        return true
    }

    // ---------------- शब्दकोश ----------------
    private fun extractWord(t: String): String? {
        val patterns = listOf(
            rx("^(.+?)\\s+(?:का|की|के|को)\\s+(?:मतलब|अर्थ|मीनिंग|हिंदी|हिन्दी|अंग्रेजी|अंग्रेज़ी|इंग्लिश)"),
            rx("^(.+?)\\s+(?:मतलब|अर्थ|मीनिंग|meaning)"),
            rx("(?:meaning of|मीनिंग ऑफ|definition of)\\s+(.+)"),
            rx("(?:मतलब|अर्थ)\\s+(?:बताओ|बताइए)\\s+(.+)")
        )
        for (p in patterns) {
            val m = p.find(t)
            if (m != null) return m.groupValues[1].trim()
        }
        return null
    }

    private fun dictionary(t: String): Boolean {
        if (!has(t, "मतलब", "अर्थ", "मीनिंग", "meaning", "हिंदी में", "हिन्दी में",
                "अंग्रेजी में", "अंग्रेज़ी में", "इंग्लिश में", "definition")) return false
        val word = extractWord(t) ?: return false
        val stop = setOf(
            "क्या", "है", "होता", "होती", "होते", "हैं", "बताओ", "बताइए", "बोलो",
            "the", "a", "an", "in", "hindi", "english", "का", "की", "के", "को", "से", "what", "is"
        )
        val words = word.split(" ").filter { it.isNotBlank() && it !in stop }
        if (words.isEmpty()) return false
        val candidates = listOf(words.joinToString(" "), words.last(), words.first()).distinct()
        for (c in candidates) {
            val r = dict.meaning(c)
            if (r != null) {
                say("$c का मतलब: " + r.take(160))
                return true
            }
        }
        say(if (dict.available()) "${words.joinToString(" ")} मेरे शब्दकोश में नहीं मिला" else "शब्दकोश अभी उपलब्ध नहीं है")
        return true
    }

    // ---------------- अलार्म / टाइमर ----------------
    private fun alarmTimer(t: String): Boolean {
        if (has(t, "टाइमर", "timer")) {
            val num = Regex("\\d+").find(t)?.value?.toIntOrNull()
            if (num == null) {
                say("कितने मिनट का टाइमर लगाऊँ?")
                return true
            }
            val secs = when {
                has(t, "घंटे", "घंटा", "hour") -> num * 3600
                has(t, "सेकंड", "सेकेंड", "second") -> num
                else -> num * 60
            }
            val i = Intent(AlarmClock.ACTION_SET_TIMER)
                .putExtra(AlarmClock.EXTRA_LENGTH, secs)
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            say(if (launch(i)) "टाइमर लगा दिया" else "टाइमर नहीं लगा पाया")
            return true
        }
        if (!has(t, "अलार्म", "alarm")) return false
        if (has(t, "दिखाओ", "देखो", "खोलो", "show")) {
            launch(Intent(AlarmClock.ACTION_SHOW_ALARMS))
            return true
        }
        val nums = Regex("\\d+").findAll(t).map { it.value.toInt() }.toList()
        if (nums.isEmpty()) {
            say("कितने बजे का अलार्म लगाऊँ?")
            return true
        }
        var h = nums[0]
        var m = if (nums.size > 1) nums[1] else 0
        if (has(t, "साढ़े", "साढे")) m = 30
        if (has(t, "सवा")) m = 15
        if (has(t, "पौने")) { h -= 1; m = 45 }
        if (has(t, "शाम", "रात", "दोपहर") && h < 12) h += 12
        if (has(t, "रात") && h == 24) h = 0
        if (has(t, "सुबह") && h == 12) h = 0
        if (h < 0 || h > 23 || m < 0 || m > 59) {
            say("यह समय समझ नहीं आया")
            return true
        }
        val i = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, h)
            .putExtra(AlarmClock.EXTRA_MINUTES, m)
            .putExtra(AlarmClock.EXTRA_MESSAGE, "Jarvis")
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        say(if (launch(i)) spokenTime(h, m) + " का अलार्म लगा दिया" else "अलार्म नहीं लगा पाया")
        return true
    }

    // ---------------- कॉन्टैक्ट / कॉल / मैसेज ----------------
    private fun findContact(name: String): Pair<String, String>? {
        if (ctx.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
        val tries = mutableListOf(name)
        for ((k, v) in contactAliases) {
            if (name.contains(nfc(k))) tries.addAll(v)
        }
        for (q in tries) {
            val c = ctx.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?",
                arrayOf("%$q%"), null
            )
            c?.use {
                var best: Pair<String, String>? = null
                while (it.moveToNext()) {
                    val nm = it.getString(0) ?: continue
                    val num = it.getString(1) ?: continue
                    if (best == null || nm.length < best.first.length) best = Pair(nm, num)
                }
                if (best != null) return best
            }
        }
        return null
    }

    private fun intl(number: String): String {
        val d = number.filter { it.isDigit() }
        return if (d.length == 10) "91$d" else d
    }

    private fun messaging(t: String): Boolean {
        val hindi = rx(
            "^(.+?)\\s+को\\s+(व्हाट्सएप|व्हाट्सऐप|वाट्सएप|whatsapp|मैसेज|मेसेज|एसएमएस|sms|message|text)" +
                    "(?:\\s+पर)?(?:\\s+(?:मैसेज|मेसेज|message))?\\s*(?:भेजो|भेज दो|करो|लिखो|बोलो|कहो|send)?\\s*(.*)$"
        ).find(t)
        val englishTo = rx(
            "^(?:send|message|text)\\s+(?:a\\s+)?(?:(?:whatsapp|wa)\\s+)?(?:message\\s+)?to\\s+(.+?)\\s+(?:on\\s+whatsapp\\s+)?(?:saying|that|with text)\\s+(.+)$"
        ).find(t)
        val englishReverse = rx(
            "^(?:send|message|text)\\s+(.+?)\\s+to\\s+(.+?)\\s+(?:on\\s+whatsapp|via\\s+whatsapp)$"
        ).find(t)
        val name: String
        val body: String
        val rawKind: String
        when {
            hindi != null -> {
                name = hindi.groupValues[1].trim()
                rawKind = hindi.groupValues[2]
                body = rx("^(कि|की|that|saying)\\s+").replace(hindi.groupValues[3].trim(), "")
            }
            englishTo != null -> {
                name = englishTo.groupValues[1].trim()
                body = englishTo.groupValues[2].trim()
                rawKind = "whatsapp"
            }
            englishReverse != null -> {
                body = englishReverse.groupValues[1].trim()
                name = englishReverse.groupValues[2].trim()
                rawKind = "whatsapp"
            }
            else -> return false
        }
        val c = findContact(name)
        if (c == null) {
            say("$name नाम का contact नहीं मिला")
            return true
        }
        val isWa = has(rawKind, "व्हाट्सएप", "व्हाट्सऐप", "वाट्सएप", "whatsapp", "wa") || englishTo != null || englishReverse != null
        if (isWa) {
            val uri = Uri.parse("https://wa.me/" + intl(c.second) + if (body.isNotBlank()) "?text=" + Uri.encode(body) else "")
            val wa = Intent(Intent.ACTION_VIEW, uri).setPackage("com.whatsapp")
            if (!launch(wa)) launch(Intent(Intent.ACTION_VIEW, uri))
            say(if (body.isBlank()) "${c.first} की WhatsApp chat खोल दी है" else "${c.first} के लिए message तैयार है. जाँचकर Send दबाइए")
        } else {
            val i = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + c.second)).putExtra("sms_body", body)
            launch(i)
            say("Message तैयार है. जाँचकर Send दबाइए")
        }
        return true
    }

    private fun phoneCall(t: String): Boolean {
        if (!has(t, "कॉल", "फोन", "फ़ोन", "phone", "call", "डायल", "dial")) return false
        val digits = t.filter { it.isDigit() }
        val number: String
        if (digits.length >= 7) {
            number = digits
        } else {
            val name = rx("कॉल|फोन|फ़ोन|phone|call|डायल|dial|करो|कर दो|को|लगाओ|मिलाओ|जल्दी|प्लीज|please|my|now")
                .replace(t, " ").replace(Regex("\\s+"), " ").trim()
            if (name.isEmpty()) {
                say("किसको कॉल करूँ?")
                return true
            }
            val c = findContact(name)
            if (c == null) {
                say("$name नाम का नंबर नहीं मिला")
                return true
            }
            number = c.second
        }
        val action = if (ctx.checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED)
            Intent.ACTION_CALL else Intent.ACTION_DIAL
        launch(Intent(action, Uri.fromParts("tel", number, null)))
        return true
    }

    // ---------------- कैमरा / टॉर्च ----------------
    private fun camera(t: String): Boolean {
        if (has(t, "गैलरी", "gallery", "photos", "फोटोज")) return false
        return when {
            has(t, "वीडियो बना", "वीडियो रिकॉर्ड", "वीडियो शूट", "video record") -> {
                launch(Intent(MediaStore.ACTION_VIDEO_CAPTURE)); true
            }
            has(t, "वॉइस रिकॉर्डर", "वॉयस रिकॉर्डर", "रिकॉर्डिंग", "आवाज रिकॉर्ड") -> {
                launch(Intent(MediaStore.Audio.Media.RECORD_SOUND_ACTION)); true
            }
            has(t, "कैमरा", "camera", "सेल्फी", "selfie", "फोटो खींच", "फोटो ले", "फोटो लो") -> {
                launch(Intent(MediaStore.ACTION_IMAGE_CAPTURE)); true
            }
            else -> false
        }
    }

    private fun torch(t: String): Boolean {
        if (!has(t, "टॉर्च", "टार्च", "फ्लैशलाइट", "फ्लैश लाइट", "torch", "flashlight")) return false
        val want = when {
            has(t, "बंद", "ऑफ", "off", "बुझा") -> false
            has(t, "चालू", "ऑन", "जला", " on") -> true
            else -> !torchOn
        }
        val cm = ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        try {
            val id = cm.cameraIdList.firstOrNull {
                cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: cm.cameraIdList[0]
            cm.setTorchMode(id, want)
            torchOn = want
            say(if (want) "टॉर्च चालू" else "टॉर्च बंद")
        } catch (e: Exception) {
            say("टॉर्च नहीं चल पाई")
        }
        return true
    }

    // ---------------- आवाज़ / मीडिया ----------------
    private fun volume(t: String): Boolean {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (has(t, "साइलेंट", "silent", "वाइब्रेट", "vibrate")) {
            try {
                am.ringerMode = AudioManager.RINGER_MODE_VIBRATE
                say("फ़ोन वाइब्रेट पर है")
            } catch (e: Exception) {
                say("यह मैं नहीं कर पाया")
            }
            return true
        }
        if (has(t, "नॉर्मल मोड", "रिंगर चालू", "रिंग चालू")) {
            try {
                am.ringerMode = AudioManager.RINGER_MODE_NORMAL
                say("रिंगर चालू है")
            } catch (e: Exception) {
                say("यह मैं नहीं कर पाया")
            }
            return true
        }
        if (!has(t, "आवाज", "वॉल्यूम", "volume", "साउंड")) return false
        val full = has(t, "फुल", "पूरी", "मैक्स", "max")
        val up = has(t, "बढ़ा", "बढा", "ज्यादा", "ज़्यादा", "तेज", "up")
        val down = has(t, "कम", "घटा", "धीमा", "धीरे", "हल्का", "down")
        val mute = has(t, "म्यूट", "mute", "बंद")
        val flag = AudioManager.FLAG_SHOW_UI
        when {
            mute -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, flag)
            full -> am.setStreamVolume(AudioManager.STREAM_MUSIC, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC), flag)
            up -> repeat(3) { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, flag) }
            down -> repeat(3) { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, flag) }
            else -> return false
        }
        return true
    }

    private fun mediaKey(code: Int) {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    private fun media(t: String): Boolean {
        when {
            has(t, "अगला गाना", "नेक्स्ट", "next song", "अगला") -> mediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
            has(t, "पिछला गाना", "पिछला", "previous") -> mediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            has(t, "पॉज", "रोको", "रुक जाओ", "गाना बंद", "संगीत बंद", "pause") -> mediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE)
            rx("^(गाना|संगीत|म्यूजिक|music)\\s*(चलाओ|चालू करो|बजाओ|प्ले करो)$").containsMatchIn(t) ||
                    has(t, "प्ले करो", "play music", "resume") -> mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY)
            else -> return false
        }
        return true
    }

    private fun ytSearch(t: String): Boolean {
        val patterns = listOf(
            rx("(?:यूट्यूब|youtube)\\s+पर\\s+(.+)"),
            rx("(?:गाना|गाने|सॉन्ग|song)\\s+(?:चलाओ|बजाओ|लगाओ|सुनाओ)\\s+(.+)"),
            rx("^(.+?)\\s+(?:गाना|गाने|सॉन्ग|song)\\s+(?:चलाओ|बजाओ|लगाओ|सुनाओ)"),
            rx("^play\\s+(.+?)\\s+(?:on\\s+)?youtube$"),
            rx("^youtube\\s+(?:पर\\s+)?(.+?)\\s+(?:play|चलाओ|बजाओ)$")
        )
        var q: String? = null
        for (p in patterns) {
            val m = p.find(t)
            if (m != null) {
                q = m.groupValues[1]
                break
            }
        }
        val raw = q ?: return false
        val query = rx("\\s*(चलाओ|बजाओ|लगाओ|सर्च करो|सर्च|खोजो|दिखाओ|देखो|सुनाओ|चला दो|करो|play|on youtube)\\s*$").replace(raw, "").trim()
        if (query.isEmpty()) return false
        val uri = Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(query))
        val yt = Intent(Intent.ACTION_VIEW, uri).setPackage("com.google.android.youtube")
        if (!launch(yt)) launch(Intent(Intent.ACTION_VIEW, uri))
        return true
    }

    // ---------------- सेटिंग / नक्शा / खोज ----------------
    private fun settingsCmd(t: String): Boolean {
        val action: String? = when {
            has(t, "वाईफाई", "वाई फाई", "वायफाय", "wifi", "wi-fi") -> Settings.ACTION_WIFI_SETTINGS
            has(t, "ब्लूटूथ", "bluetooth") -> Settings.ACTION_BLUETOOTH_SETTINGS
            has(t, "एयरप्लेन", "हवाई जहाज", "airplane", "फ्लाइट मोड") -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
            has(t, "लोकेशन", "जीपीएस", "gps") -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            has(t, "ब्राइटनेस", "brightness") -> Settings.ACTION_DISPLAY_SETTINGS
            has(t, "हॉटस्पॉट", "hotspot", "मोबाइल डेटा") -> Settings.ACTION_WIRELESS_SETTINGS
            has(t, "सेटिंग", "settings") -> Settings.ACTION_SETTINGS
            else -> null
        }
        if (action == null) return false
        launch(Intent(action))
        if (!has(t, "सेटिंग", "settings")) say("सेटिंग खोल दी है, बदलाव आप कर दीजिए")
        return true
    }

    private fun maps(t: String): Boolean {
        val nav = has(t, "रास्ता", "नेविगेट", "navigate", "directions", "ले चलो")
        val near = has(t, "कहाँ है", "कहां है", "के पास", "आसपास", "नज़दीक", "नजदीक", "nearby")
        if (!nav && !near) return false
        val q = rx("रास्ता बताओ|का रास्ता|तक का|रास्ता|नेविगेट करो|नेविगेट|navigate to|navigate|directions to|कहाँ है|कहां है|ले चलो|बताओ|का रूट|दिखाओ|करो")
            .replace(t, " ").replace(Regex("\\s+"), " ").trim()
        if (q.isEmpty()) return false
        val uri = if (nav) Uri.parse("google.navigation:q=" + Uri.encode(q)) else Uri.parse("geo:0,0?q=" + Uri.encode(q))
        val i = Intent(Intent.ACTION_VIEW, uri).setPackage("com.google.android.apps.maps")
        if (!launch(i)) launch(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/" + Uri.encode(q))))
        return true
    }

    private fun webSearch(t: String): Boolean {
        var q: String? = null
        if (has(t, "मौसम", "weather")) {
            q = "मौसम आज"
        } else if (has(t, "गूगल पर", "google पर", "सर्च करो", "सर्च कर", "खोजो", "गूगल करो", "search for", "search")) {
            q = rx("गूगल पर|google पर|सर्च करो|सर्च कर दो|सर्च|खोजो|गूगल करो|search for|search|करो|के बारे में बताओ")
                .replace(t, " ").replace(Regex("\\s+"), " ").trim()
        }
        val query = q ?: return false
        if (query.isEmpty()) return false
        google(query)
        return true
    }

    // ---------------- गणित ----------------
    private class Parser(private val s: String) {
        private var p = 0
        fun parse(): Double? = try {
            val v = expr()
            if (p == s.length) v else null
        } catch (e: Exception) {
            null
        }

        private fun expr(): Double {
            var v = term()
            while (p < s.length && (s[p] == '+' || s[p] == '-')) {
                val op = s[p++]
                val r = term()
                v = if (op == '+') v + r else v - r
            }
            return v
        }

        private fun term(): Double {
            var v = factor()
            while (p < s.length && (s[p] == '*' || s[p] == '/')) {
                val op = s[p++]
                val r = factor()
                v = if (op == '*') v * r else v / r
            }
            return v
        }

        private fun factor(): Double {
            if (p < s.length && s[p] == '-') {
                p++
                return -factor()
            }
            if (p < s.length && s[p] == '(') {
                p++
                val v = expr()
                if (p < s.length && s[p] == ')') p++
                return v
            }
            val st = p
            while (p < s.length && (s[p].isDigit() || s[p] == '.')) p++
            if (st == p) throw IllegalArgumentException()
            return s.substring(st, p).toDouble()
        }
    }

    private fun math(t: String): Boolean {
        if (Regex("\\d+").findAll(t).count() < 2) return false
        if (!rx("जमा|प्लस|plus|घटा|माइनस|minus|गुणा|इनटू|into|times|भाग|बटा|divided|[+*/×÷x-]").containsMatchIn(t)) return false
        var e = t
        e = rx("जमा|प्लस|plus").replace(e, "+")
        e = rx("घटा|माइनस|minus").replace(e, "-")
        e = rx("गुणा|इनटू|into|times|multiplied by|×|x").replace(e, "*")
        e = rx("भाग|बटा|divided by|÷").replace(e, "/")
        e = e.replace(Regex("[^0-9+\\-*/.()]"), "")
        val v = Parser(e).parse() ?: return false
        if (v.isNaN() || v.isInfinite()) {
            say("इसका उत्तर नहीं निकल सकता")
            return true
        }
        val text = if (v == Math.floor(v) && Math.abs(v) < 1e15) v.toLong().toString()
        else String.format(Locale.US, "%.2f", v)
        say("उत्तर $text है")
        return true
    }

    // ---------------- कोई भी ऐप खोलना ----------------
    private fun installApp(t: String): Boolean {
        val m = rx("^(?:install|इंस्टॉल|इंस्टाल)\\s+(.+)$").find(t) ?: return false
        val name = m.groupValues[1].trim().removeSuffix(" app").trim()
        if (name.isBlank()) return false
        val uri = Uri.parse("market://search?q=" + Uri.encode(name))
        if (!launch(Intent(Intent.ACTION_VIEW, uri))) {
            launch(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/search?q=" + Uri.encode(name) + "&c=apps")))
        }
        say("Play Store में $name खोज दिया है. Install आप confirm कर दीजिए")
        return true
    }

    private fun openApp(t: String): Boolean {
        val verb = rx("खोलो|खोल दो|खोलिए|खोलना|ओपन करो|ओपन|open|launch|start|run|चालू करो|स्टार्ट करो|लॉन्च करो|चला दो|चलाओ|ऑन करो|चलाइए")
        if (!verb.containsMatchIn(t)) return false
        var name = verb.replace(t, " ").replace(Regex("\\s+"), " ").trim()
        name = rx("^(मेरा|मेरी|मेरे|please|the)\\s+").replace(name, "")
        name = rx("\\s+(ऐप|एप|app|एप्लीकेशन)$").replace(name, "").trim()
        if (name.isEmpty()) return false
        var target = name
        for ((k, v) in appAliasesN) {
            if (name.contains(k)) {
                target = v
                break
            }
        }
        val pm = ctx.packageManager
        val list = pm.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0
        )
        val exact = list.firstOrNull { it.loadLabel(pm).toString().trim().equals(target, true) }
        val best = exact ?: list
            .map { it to it.loadLabel(pm).toString().lowercase(Locale.ROOT) }
            .filter { (ri, label) -> label.contains(target) || target.contains(label) && label.length >= 3 }
            .minByOrNull { (_, label) -> kotlin.math.abs(label.length - target.length) }
            ?.first
        if (best == null) {
            say("$name नाम का app installed नहीं मिला. चाहें तो install $name बोलिए")
            return true
        }
        val li = pm.getLaunchIntentForPackage(best.activityInfo.packageName)
        if (li == null || !launch(li)) say("$name को open नहीं कर पाया")
        else say("${best.loadLabel(pm)} खोल रहा हूँ")
        return true
    }

    private fun questionFallback(t: String): Boolean {
        if (!has(t, "क्या", "कौन", "कब", "कहाँ", "कहां", "कैसे", "क्यों", "कितना", "कितनी",
                "कितने", "किसने", "what", "who", "when", "where", "how", "why", "बताओ", "बताइए")) return false
        say("यह मुझे नहीं पता सर. इंटरनेट पर खोज रहा हूँ.")
        google(t)
        return true
    }
}
