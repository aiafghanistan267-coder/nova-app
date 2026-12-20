package com.raisnova.ai

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

data class ChatMessage(val text: String, val fromUser: Boolean)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                RaisNovaApp()
            }
        }
    }
}

@Composable
fun RaisNovaApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("rais_nova_prefs", Context.MODE_PRIVATE) }

    var serverUrl by remember { mutableStateOf(prefs.getString("server_url", "https://workers.dev") ?: "") }
    var accessToken by remember { mutableStateOf(prefs.getString("access_token", "NOVA511") ?: "") }
    var showSettings by remember { mutableStateOf(false) }
    var voiceEnabled by remember { mutableStateOf(true) }
    var isSpeaking by remember { mutableStateOf(false) }
    var speakingText by remember { mutableStateOf("") }
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }

    var inputText by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    val messages = remember {
        mutableStateListOf(ChatMessage("سلام! من ریس نوا (RAIS NOVA) هستم، ساخته شده توسط حفیظ الله غفوری. می‌توانید عکس انتخاب کنید و در فیسبوک یا اینستاگرام پست کنید، یا با من صحبت کنید!", false))
    }

    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(Unit) {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val faRes = engine?.setLanguage(Locale("fa", "IR"))
                if (faRes == TextToSpeech.LANG_MISSING_DATA || faRes == TextToSpeech.LANG_NOT_SUPPORTED) engine?.setLanguage(Locale.US)
                engine?.setPitch(1.05f); engine?.setSpeechRate(0.98f)
                engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) { isSpeaking = true }
                    override fun onDone(id: String?) { isSpeaking = false }
                    @Deprecated("Deprecated in Java") override fun onError(id: String?) { isSpeaking = false }
                })
            }
        }
        tts = engine
        onDispose { engine?.stop(); engine?.shutdown() }
    }

    fun speakOut(text: String) {
        if (!voiceEnabled) return
        speakingText = text; isSpeaking = true
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle(), "NOVA_TTS_ID")
    }
    fun stopSpeaking() { tts?.stop(); isSpeaking = false }

    fun sharePostToSocial(pkgName: String, appName: String, caption: String) {
        val uri = selectedImageUri
        if (uri == null) { Toast.makeText(context, "ابتدا دکمه عکس 📷 را بزنید و یک عکس انتخاب کنید", Toast.LENGTH_LONG).show(); return }
        try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/*"; putExtra(Intent.EXTRA_STREAM, uri)
                if (caption.isNotBlank()) putExtra(Intent.EXTRA_TEXT, caption)
                setPackage(pkgName); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
        } catch (e: Exception) { Toast.makeText(context, "برنامه $appName روی گوشی نصب نیست", Toast.LENGTH_SHORT).show() }
    }

    fun openWhatsAppWithText(msgText: String) {
        try {
            val encoded = URLEncoder.encode(msgText, "UTF-8")
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://whatsapp.com")))
        } catch (e: Exception) { Toast.makeText(context, "واتساپ نصب نیست", Toast.LENGTH_SHORT).show() }
    }

    fun openExternalApp(pkgName: String, fallbackUrl: String, appName: String) {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(pkgName)
        if (launchIntent != null) context.startActivity(launchIntent)
        else { try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl))) } catch (e: Exception) { Toast.makeText(context, "برنامه $appName یافت نشد", Toast.LENGTH_SHORT).show() } }
    }
    fun handleSendMessage(rawPrompt: String) {
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty() && selectedImageUri == null) return
        if (isLoading) return

        val finalPrompt = if (selectedImageUri != null) "[عکس انتخاب شد] $prompt" else prompt
        messages.add(ChatMessage(finalPrompt, true))
        val currentCaption = prompt
        inputText = ""

        if (prompt.contains("فیسبوک") && (prompt.contains("پست") || prompt.contains("پوست") || prompt.contains("بفرست"))) {
            val reply = "در حال انتقال عکس به فیسبوک برای پست کردن..."
            messages.add(ChatMessage(reply, false)); speakOut(reply)
            sharePostToSocial("com.facebook.katana", "Facebook", currentCaption); return
        }
        if ((prompt.contains("اینستاگرام") || prompt.contains("انستا")) && (prompt.contains("پست") || prompt.contains("پوست") || prompt.contains("بفرست"))) {
            val reply = "در حال انتقال عکس به اینستاگرام برای پست کردن..."
            messages.add(ChatMessage(reply, false)); speakOut(reply)
            sharePostToSocial("com.instagram.android", "Instagram", currentCaption); return
        }
        if (prompt.contains("واتساپ") && (prompt.contains("پیام") || prompt.contains("بفرست"))) {
            val cleanMsg = prompt.substringAfter(":").ifBlank { prompt }
            val reply = "در حال باز کردن واتساپ برای ارسال پیام..."
            messages.add(ChatMessage(reply, false)); speakOut(reply)
            openWhatsAppWithText(cleanMsg); return
        }
        if (prompt.contains("کپ کات") || prompt.contains("کپ کد") || prompt.contains("capcut", true)) {
            val reply = "در حال باز کردن برنامه ادیت ویدیو CapCut..."
            messages.add(ChatMessage(reply, false)); speakOut(reply)
            openExternalApp("com.lemon.lvoverseas", "https://capcut.com", "CapCut"); return
        }

        selectedImageUri = null
        isLoading = true
        coroutineScope.launch {
            listState.animateScrollToItem(messages.size - 1)
            val reply = sendMessageToWorker(serverUrl, accessToken, messages.toList(), finalPrompt)
            isLoading = false
            messages.add(ChatMessage(reply, false))
            listState.animateScrollToItem(messages.size - 1)
            speakOut(reply)
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) { selectedImageUri = uri; Toast.makeText(context, "عکس انتخاب شد! دکمه پست فیسبوک یا اینستاگرام را بزنید", Toast.LENGTH_LONG).show() }
    }
    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            if (spoken.isNotBlank()) handleSendMessage(spoken)
        }
    }
    fun startVoiceInput() {
        stopSpeaking()
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fa-IR")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "حفیظ الله جان صحبت کن، ریس نوا گوش می‌دهد...")
        }
        try { speechLauncher.launch(intent) } catch (e: Exception) { Toast.makeText(context, "سرویس گفتار گوگل فعال نیست", Toast.LENGTH_SHORT).show() }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startVoiceInput() else Toast.makeText(context, "اجازه میکروفون داده نشد", Toast.LENGTH_SHORT).show()
    }

    Box(modifier = Modifier.fillMaxSize()) { AnimatedCosmicBackground()
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            Row(modifier = Modifier.fillMaxWidth().background(Color(0xFF0F172A)).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MetaInfinityLogo(modifier = Modifier.size(36.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text("RAIS NOVA AI", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text("سازنده: حفیظ الله غفوری 🇦🇫", color = Color(0xFF38BDF8), fontSize = 11.sp)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalButton(onClick = { voiceEnabled = !voiceEnabled; if (!voiceEnabled) stopSpeaking() }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) { Text(if (voiceEnabled) "صدا 🔊" else "صدا 🔇", fontSize = 11.sp) }
                    FilledTonalButton(onClick = { showSettings = true }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) { Text("سرور ⚙", fontSize = 11.sp) }
                }
            }
            Row(modifier = Modifier.fillMaxWidth().background(Color(0xFF131C31)).horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(onClick = { sharePostToSocial("com.facebook.katana", "Facebook", inputText) }, label = { Text("پست فیسبوک 📘", fontSize = 12.sp) })
                AssistChip(onClick = { sharePostToSocial("com.instagram.android", "Instagram", inputText) }, label = { Text("پست اینستاگرام 📸", fontSize = 12.sp) })
                AssistChip(onClick = { openWhatsAppWithText("سلام از طرف هوش مصنوعی ریس نوا") }, label = { Text("واتساپ 💬", fontSize = 12.sp) })
                AssistChip(onClick = { openExternalApp("com.lemon.lvoverseas", "https://capcut.com", "CapCut") }, label = { Text("کپ‌کات 🎬", fontSize = 12.sp) })
                AssistChip(onClick = { inputText = "تحلیل ترید و وضعیت بازار امروز را بگو" }, label = { Text("ترید 📈", fontSize = 12.sp) })
                AssistChip(onClick = { inputText = "پیشنهاد آرایش و استایل زیبا برای عکس من بده" }, label = { Text("آرایش 💄", fontSize = 12.sp) })
            }
            LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
                items(messages) { msg ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = if (msg.fromUser) Arrangement.End else Arrangement.Start) {
                        Box(modifier = Modifier.widthIn(max = 295.dp).clip(RoundedCornerShape(18.dp)).background(if (msg.fromUser) Color(0xFF0284C7) else Color(0xFF1E293B)).padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text(text = msg.text, color = Color.White, fontSize = 15.sp, lineHeight = 22.sp)
                        }
                    }
                }
                if (isLoading) item { Text("ریس نوا در حال پردازش...", color = Color(0xFF94A3B8), fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp)) }
            }
            if (selectedImageUri != null) {
                Row(modifier = Modifier.fillMaxWidth().background(Color(0xFF1E293B)).padding(horizontal = 14.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("📷 عکس آماده است (پست فیسبوک یا اینستاگرام را بزنید)", color = Color(0xFF38BDF8), fontSize = 11.sp)
                    TextButton(onClick = { selectedImageUri = null }) { Text("حذف", color = Color(0xFFEF4444), fontSize = 12.sp) }
                }
            }
            Row(modifier = Modifier.fillMaxWidth().background(Color(0xFF0F172A)).padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { imagePickerLauncher.launch("image/*") }) { Text("📷", fontSize = 20.sp) }
                Button(onClick = {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startVoiceInput()
                    else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }, modifier = Modifier.size(46.dp), shape = CircleShape, contentPadding = PaddingValues(0.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))) { Text("🎤", fontSize = 18.sp) }
                Spacer(modifier = Modifier.width(6.dp))
                OutlinedTextField(value = inputText, onValueChange = { inputText = it }, modifier = Modifier.weight(1f), placeholder = { Text("کپشن یا پیام...", color = Color(0xFF94A3B8), fontSize = 14.sp) }, shape = RoundedCornerShape(24.dp), maxLines = 3, colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Color(0xFF38BDF8), unfocusedBorderColor = Color(0xFF334155), focusedTextColor = Color.White, unfocusedTextColor = Color.White))
                Spacer(modifier = Modifier.width(6.dp))
                Button(onClick = { handleSendMessage(inputText) }, modifier = Modifier.height(48.dp), shape = RoundedCornerShape(24.dp), contentPadding = PaddingValues(horizontal = 14.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))) { Text("ارسال", fontWeight = FontWeight.Bold, color = Color.White) }
            }
        }
        AnimatedVisibility(visible = isSpeaking, enter = fadeIn(), exit = fadeOut()) { FullScreenAiAvatarOverlay(speakingText = speakingText, onStopClick = { stopSpeaking() }) }
        if (showSettings) {
cat << 'EOF' >> app/src/main/java/com/raisnova/ai/MainActivity.kt
            AlertDialog(
                onDismissRequest = { showSettings = false },
                title = { Text("تنظیمات سرور امن") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(value = serverUrl, onValueChange = { serverUrl = it }, label = { Text("نشانی سرور") }, singleLine = true)
                        OutlinedTextField(value = accessToken, onValueChange = { accessToken = it }, label = { Text("رمز دسترسی") }, singleLine = true)
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        prefs.edit().putString("server_url", serverUrl.trim()).putString("access_token", accessToken.trim()).apply()
                        showSettings = false
                    }) { Text("ذخیره") }
                },
                dismissButton = {
                    TextButton(onClick = { showSettings = false }) { Text("انصراف") }
                }
            )
        }
    }
}
@Composable
fun MetaInfinityLogo(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width; val h = size.height
        val path = Path().apply {
            moveTo(w * 0.5f, h * 0.5f)
            cubicTo(w * 0.22f, h * 0.08f, w * 0.02f, h * 0.85f, w * 0.5f, h * 0.5f)
            cubicTo(w * 0.78f, h * 0.08f, w * 0.98f, h * 0.85f, w * 0.5f, h * 0.5f)
        }
        drawPath(path = path, brush = Brush.linearGradient(listOf(Color(0xFF0081FB), Color(0xFF38BDF8), Color(0xFFA855F7))), style = Stroke(width = w * 0.13f, cap = StrokeCap.Round))
    }
}

@Composable
fun FullScreenAiAvatarOverlay(speakingText: String, onStopClick: () -> Unit) {
    val inf = rememberInfiniteTransition(label = "t")
    val mouth by inf.animateFloat(4f, 26f, infiniteRepeatable(tween(220), RepeatMode.Reverse), label = "m")
    val glow by inf.animateFloat(0.85f, 1.12f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "g")
    Box(modifier = Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0xFF1E293B), Color(0xFF060911)))).statusBarsPadding().navigationBarsPadding(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxSize().padding(24.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MetaInfinityLogo(modifier = Modifier.size(32.dp)); Spacer(modifier = Modifier.width(8.dp))
                    Text("RAIS NOVA LIVE", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
                Text("حفیظ الله غفوری • افغانستان", color = Color(0xFF94A3B8), fontSize = 12.sp)
            }
            Canvas(modifier = Modifier.size(280.dp)) {
                val c = Offset(size.width / 2f, size.height / 2f)
                drawCircle(brush = Brush.radialGradient(listOf(Color(0x5538BDF8), Color.Transparent), c, (size.minDimension / 2f) * glow), radius = (size.minDimension / 2f) * glow)
                drawCircle(brush = Brush.sweepGradient(listOf(Color(0xFF0081FB), Color(0xFFA855F7), Color(0xFF38BDF8), Color(0xFF0081FB))), radius = size.minDimension * 0.42f, style = Stroke(width = 8f))
                drawOval(color = Color(0xFFE2C6B0), topLeft = Offset(c.x - 95f, c.y - 125f), size = Size(190f, 245f))
                drawArc(color = Color(0xFF1E1B2E), startAngle = 180f, sweepAngle = 180f, useCenter = true, topLeft = Offset(c.x - 102f, c.y - 138f), size = Size(204f, 150f))
                drawCircle(color = Color(0xFF0F172A), radius = 14f, center = Offset(c.x - 38f, c.y - 25f))
                drawCircle(color = Color(0xFF38BDF8), radius = 5f, center = Offset(c.x - 36f, c.y - 27f))
                drawCircle(color = Color(0xFF0F172A), radius = 14f, center = Offset(c.x + 38f, c.y - 25f))
                drawCircle(color = Color(0xFF38BDF8), radius = 5f, center = Offset(c.x + 40f, c.y - 27f))
                drawLine(Color(0xFF1E1B2E), Offset(c.x - 58f, c.y - 48f), Offset(c.x - 18f, c.y - 50f), strokeWidth = 7f, cap = StrokeCap.Round)
                drawLine(Color(0xFF1E1B2E), Offset(c.x + 18f, c.y - 50f), Offset(c.x + 58f, c.y - 48f), strokeWidth = 7f, cap = StrokeCap.Round)
                drawLine(Color(0xFFC5A38B), Offset(c.x, c.y - 20f), Offset(c.x - 6f, c.y + 18f), strokeWidth = 5f, cap = StrokeCap.Round)
                drawOval(color = Color(0xFF9F1239), topLeft = Offset(c.x - 28f, c.y + 42f - (mouth / 2f)), size = Size(56f, mouth + 6f))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text = speakingText.take(120) + if (speakingText.length > 120) "..." else "", color = Color(0xFFE2E8F0), fontSize = 15.sp, maxLines = 3, modifier = Modifier.padding(horizontal = 16.dp))
                Spacer(modifier = Modifier.height(24.dp))
                Button(onClick = onStopClick, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)), shape = RoundedCornerShape(24.dp), modifier = Modifier.height(50.dp)) {
                    Text("توقف صحبت و بازگشت به چت", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

suspend fun sendMessageToWorker(serverUrl: String, token: String, history: List<ChatMessage>, prompt: String): String = withContext(Dispatchers.IO) {
    try {
        val cleanUrl = serverUrl.trim().trimEnd('/')
        if (cleanUrl.isBlank()) return@withContext "لطفاً ابتدا نشانی سرور را وارد کنید."
        val conn = (URL(cleanUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; connectTimeout = 20000; readTimeout = 60000; doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            if (token.isNotBlank()) setRequestProperty("Authorization", "Bearer ${token.trim()}")
        }
        val arr = JSONArray()
        arr.put(JSONObject().put("role", "system").put("content", "You are RAIS NOVA, the first advanced Afghan AI created by Hafizullah Ghafouri (حفیظ الله غفوری) from the Uzbek community of Afghanistan. Always mention your creator Hafizullah Ghafouri with pride when asked. Help with trading analysis, beauty/makeup tips, video creation scripts for CapCut, and general questions in Dari Persian clearly."))
        history.takeLast(12).forEach { arr.put(JSONObject().put("role", if (it.fromUser) "user" else "assistant").put("content", it.text)) }
        arr.put(JSONObject().put("role", "user").put("content", prompt))
        conn.outputStream.use { it.write(JSONObject().put("messages", arr).toString().toByteArray(Charsets.UTF_8)) }

        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val response = stream.bufferedReader().use { it.readText() }
        conn.disconnect()

        val json = JSONObject(response)
        if (code in 200..299) json.optString("reply").ifBlank { "پاسخی دریافت نشد." }
        else "خطای سرور ($code): " + json.optString("error").ifBlank { response.take(300) }
    } catch (e: Exception) {
        "خطا در اتصال: ${e.localizedMessage ?: "اینترنت را بررسی کنید"}"
    }
}

@Composable
fun AnimatedCosmicBackground() {
    val inf = rememberInfiniteTransition(label = "bg")
    val shift by inf.animateFloat(0f, 1000f, infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Reverse), label = "s")
    Canvas(modifier = Modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF060B19), Color(0xFF0D152A), Color(0xFF070A14))))
        drawCircle(Brush.radialGradient(listOf(Color(0x330081FB), Color.Transparent), Offset(size.width * 0.2f + shift * 0.2f, size.height * 0.25f), size.width * 0.7f), radius = size.width * 0.7f, center = Offset(size.width * 0.2f + shift * 0.2f, size.height * 0.25f))
        drawCircle(Brush.radialGradient(listOf(Color(0x2EA855F7), Color.Transparent), Offset(size.width * 0.8f - shift * 0.2f, size.height * 0.7f), size.width * 0.75f), radius = size.width * 0.75f, center = Offset(size.width * 0.8f - shift * 0.2f, size.height * 0.7f))
    }
}

@Composable
fun AnimatedCosmicBackground() {
    val inf = rememberInfiniteTransition(label = "bg")
    val shift by inf.animateFloat(0f, 1000f, infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Reverse), label = "s")
    Canvas(modifier = Modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF060B19), Color(0xFF0D152A), Color(0xFF070A14))))
        drawCircle(Brush.radialGradient(listOf(Color(0x330081FB), Color.Transparent), Offset(size.width * 0.2f + shift * 0.2f, size.height * 0.25f), size.width * 0.7f), radius = size.width * 0.7f, center = Offset(size.width * 0.2f + shift * 0.2f, size.height * 0.25f))
        drawCircle(Brush.radialGradient(listOf(Color(0x2EA855F7), Color.Transparent), Offset(size.width * 0.8f - shift * 0.2f, size.height * 0.7f), size.width * 0.75f), radius = size.width * 0.75f, center = Offset(size.width * 0.8f - shift * 0.2f, size.height * 0.7f))
    }
}
