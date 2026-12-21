p = "app/src/main/java/com/raisnova/ai/MainActivity.kt"
s = open(p).read()
if "android.media.MediaPlayer" not in s:
    s = s.replace("import android.speech.tts.TextToSpeech", "import android.media.MediaPlayer\nimport android.net.Uri\nimport android.speech.tts.TextToSpeech")

start_idx = s.find("    fun speakOut(")
end_idx = s.find("    fun sharePostToSocial")

new_block = """    var mediaPlayer: MediaPlayer? = null
    fun speakOut(text: String) {
        if (!voiceEnabled) return
        val clean = text.replace("*", "").replace("#", "").take(190).trim()
        if (clean.isEmpty()) return
        speakingText = clean
        isSpeaking = true
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
            val url = "https://google.com" + Uri.encode(clean) + "&tl=fa&client=tw-ob"
            mediaPlayer = MediaPlayer().apply {
                setDataSource(url)
                setOnPreparedListener { start() }
                setOnCompletionListener { isSpeaking = false }
                setOnErrorListener { _, _, _ -> isSpeaking = false; true }
                prepareAsync()
            }
        } catch (e: Exception) {
            isSpeaking = false
        }
    }
    fun stopSpeaking() {
        try { mediaPlayer?.stop() } catch (_: Exception) {}
        isSpeaking = false
    }

"""
s = s[:start_idx] + new_block + s[end_idx:]
open(p, "w").write(s)
print("DONE")
