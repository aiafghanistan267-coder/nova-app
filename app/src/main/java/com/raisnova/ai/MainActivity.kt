package com.raisnova.ai

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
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

    var serverUrl by remember {
        mutableStateOf(prefs.getString("server_url", "https://workers.dev") ?: "")
    }
    var accessToken by remember {
        mutableStateOf(prefs.getString("access_token", "NOVA511") ?: "")
    }
    var showSettings by remember { mutableStateOf(false) }
    var voiceEnabled by remember { mutableStateOf(true) }
    var isSpeaking by remember { mutableStateOf(false) }
    var speakingText by remember { mutableStateOf("") }

    var inputText by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    val messages = remember {
        mutableStateListOf(
            ChatMessage("سلام! من ریس نوا هستم، دستیار هوشمند چندزبانه شما. چطور می‌توانم کمکتان کنم؟", false)
        )
    }

    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    // موتور صوتی هوشمند (TTS)
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(Unit) {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val faRes = engine?.setLanguage(Locale("fa", "IR"))
                if (faRes == TextToSpeech.LANG_MISSING_DATA || faRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                    engine?.setLanguage(Locale.US)
                }
                engine?.setPitch(1.05f)
                engine?.setSpeechRate(0.98f)
                engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) { isSpeaking = true }
                    override fun onDone(utteranceId: String?) { isSpeaking = false }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) { isSpeaking = false }
                })
            }
        }
        tts = engine
        onDispose {
            engine?.stop()
            engine?.shutdown()
        }
    }

    fun speakOut(text: String) {
        if (!voiceEnabled) return
        speakingText = text
        isSpeaking = true
        val params = Bundle()
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, params, "NOVA_TTS_ID")
    }

    fun stopSpeaking() {
        tts?.stop()
        isSpeaking = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF090D16))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding() // بالا آوردن خودکار کادر هنگام باز شدن کیبورد
        ) {
            // هدر برنامه با لوگوی متا و دکمه‌های تنظیمات و صدا
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0F172A))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MetaInfinityLogo(modifier = Modifier.size(38.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "RAIS NOVA",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "MADE IN AFGHANISTAN • نسخه 0.3.0",
                            color = Color(0xFF38BDF8),
                            fontSize = 11.sp
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = {
                            voiceEnabled = !voiceEnabled
                            if (!voiceEnabled) stopSpeaking()
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(if (voiceEnabled) "صدا: روشن" else "صدا: خاموش", fontSize = 12.sp)
                    }

                    FilledTonalButton(
                        onClick = { showSettings = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text("سرور ⚙", fontSize = 12.sp)
                    }
                }
            }

            // لیست پیام‌ها
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 14.dp)
            ) {
                items(messages) { msg ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (msg.fromUser) Arrangement.End else Arrangement.Start
                    ) {
                        Box(
                            modifier = Modifier
                                .widthIn(max = 290.dp)
                                .clip(
                                    RoundedCornerShape(
                                        topStart = 18.dp,
                                        topEnd = 18.dp,
                                        bottomStart = if (msg.fromUser) 18.dp else 4.dp,
                                        bottomEnd = if (msg.fromUser) 4.dp else 18.dp
                                    )
                                )
                                .background(
                                    if (msg.fromUser) Color(0xFF0284C7) else Color(0xFF1E293B)
                                )
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = msg.text,
                                color = Color.White,
                                fontSize = 15.sp,
                                lineHeight = 22.sp
                            )
                        }
                    }
                }

                if (isLoading) {
                    item {
                        Text(
                            text = "ریس نوا در حال فکر کردن...",
                            color = Color(0xFF94A3B8),
                            fontSize = 13.sp,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }
            }

            // کادر تایپ و دکمه ارسال (کاملاً بالاتر از دکمه‌های گوشی)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0F172A))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("پیام خود را بنویسید...", color = Color(0xFF94A3B8)) },
cat << 'EOF' >> app/src/main/java/com/raisnova/ai/MainActivity.kt
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0F172A))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("پیام خود را بنویسید...", color = Color(0xFF94A3B8)) },
                    shape = RoundedCornerShape(24.dp),
                    maxLines = 3,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF38BDF8),
                        unfocusedBorderColor = Color(0xFF334155),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    )
                )

                Spacer(modifier = Modifier.width(8.dp))

                Button(
                    onClick = {
                        val prompt = inputText.trim()
                        if (prompt.isNotEmpty() && !isLoading) {
                            messages.add(ChatMessage(prompt, true))
                            inputText = ""
                            isLoading = true
                            coroutineScope.launch {
                                listState.animateScrollToItem(messages.size - 1)
                                val reply = sendMessageToWorker(serverUrl, accessToken, messages.toList(), prompt)
                                isLoading = false
                                messages.add(ChatMessage(reply, false))
                                listState.animateScrollToItem(messages.size - 1)
                                speakOut(reply)
                            }
                        }
                    },
                    modifier = Modifier.height(52.dp),
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                ) {
                    Text("ارسال", fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }

        AnimatedVisibility(visible = isSpeaking, enter = fadeIn(), exit = fadeOut()) {
            FullScreenAiAvatarOverlay(speakingText = speakingText, onStopClick = { stopSpeaking() })
        }

        if (showSettings) {
            AlertDialog(
                onDismissRequest = { showSettings = false },
                title = { Text("تنظیمات سرور امن") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = serverUrl,
                            onValueChange = { serverUrl = it },
                            label = { Text("نشانی سرور (Worker URL)") },
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = accessToken,
                            onValueChange = { accessToken = it },
                            label = { Text("رمز دسترسی سرور") },
                            singleLine = true
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        prefs.edit()
                            .putString("server_url", serverUrl.trim())
                            .putString("access_token", accessToken.trim())
                            .apply()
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
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.5f, h * 0.5f)
            cubicTo(w * 0.22f, h * 0.08f, w * 0.02f, h * 0.85f, w * 0.5f, h * 0.5f)
            cubicTo(w * 0.78f, h * 0.08f, w * 0.98f, h * 0.85f, w * 0.5f, h * 0.5f)
        }
        drawPath(
            path = path,
            brush = Brush.linearGradient(listOf(Color(0xFF0081FB), Color(0xFF38BDF8), Color(0xFFA855F7))),
            style = Stroke(width = w * 0.13f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
fun FullScreenAiAvatarOverlay(speakingText: String, onStopClick: () -> Unit) {
    val infiniteTransition = rememberInfiniteTransition(label = "talking")
    val mouthOpen by infiniteTransition.animateFloat(
        initialValue = 4f, targetValue = 26f,
        animationSpec = infiniteRepeatable(tween(220, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "mouth"
    )
    val glowPulse by infiniteTransition.animateFloat(
        initialValue = 0.85f, targetValue = 1.12f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "glow"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.radialGradient(listOf(Color(0xFF1E293B), Color(0xFF060911))))
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxSize().padding(24.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MetaInfinityLogo(modifier = Modifier.size(32.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("RAIS NOVA LIVE", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }

            Canvas(modifier = Modifier.size(280.dp)) {
                val center = Offset(size.width / 2f, size.height / 2f)
                drawCircle(
                    brush = Brush.radialGradient(listOf(Color(0x5538BDF8), Color.Transparent), center, (size.minDimension / 2f) * glowPulse),
                    radius = (size.minDimension / 2f) * glowPulse
                )
                drawCircle(
                    brush = Brush.sweepGradient(listOf(Color(0xFF0081FB), Color(0xFFA855F7), Color(0xFF38BDF8), Color(0xFF0081FB))),
                    radius = size.minDimension * 0.42f,
                    style = Stroke(width = 8f)
                )
                drawOval(color = Color(0xFFE2C6B0), topLeft = Offset(center.x - 95f, center.y - 125f), size = Size(190f, 245f))
                drawArc(color = Color(0xFF1E1B2E), startAngle = 180f, sweepAngle = 180f, useCenter = true, topLeft = Offset(center.x - 102f, center.y - 138f), size = Size(204f, 150f))
                drawCircle(color = Color(0xFF0F172A), radius = 14f, center = Offset(center.x - 38f, center.y - 25f))
                drawCircle(color = Color(0xFF38BDF8), radius = 5f, center = Offset(center.x - 36f, center.y - 27f))
                drawCircle(color = Color(0xFF0F172A), radius = 14f, center = Offset(center.x + 38f, center.y - 25f))
                drawCircle(color = Color(0xFF38BDF8), radius = 5f, center = Offset(center.x + 40f, center.y - 27f))
                drawLine(Color(0xFF1E1B2E), Offset(center.x - 58f, center.y - 48f), Offset(center.x - 18f, center.y - 50f), strokeWidth = 7f, cap = StrokeCap.Round)
                drawLine(Color(0xFF1E1B2E), Offset(center.x + 18f, center.y - 50f), Offset(center.x + 58f, center.y - 48f), strokeWidth = 7f, cap = StrokeCap.Round)
                drawLine(Color(0xFFC5A38B), Offset(center.x, center.y - 20f), Offset(center.x - 6f, center.y + 18f), strokeWidth = 5f, cap = StrokeCap.Round)
                drawOval(color = Color(0xFF9F1239), topLeft = Offset(center.x - 28f, center.y + 42f - (mouthOpen / 2f)), size = Size(56f, mouthOpen + 6f))
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = speakingText.take(120) + if (speakingText.length > 120) "..." else "",
                    color = Color(0xFFE2E8F0), fontSize = 15.sp, maxLines = 3, modifier = Modifier.padding(horizontal = 16.dp)
                )
                Spacer(modifier = Modifier.height(24.dp))
                Button(
                    onClick = onStopClick,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.height(50.dp)
                ) {
                    Text("توقف صحبت و بازگشت به چت", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

suspend fun sendMessageToWorker(serverUrl: String, token: String, history: List<ChatMessage>, prompt: String): String = withContext(Dispatchers.IO) {
    try {
        val cleanUrl = serverUrl.trim().trimEnd('/')
        if (cleanUrl.isBlank()) return@withContext "لطفاً ابتدا نشانی سرور را در تنظیمات وارد کنید."
        val url = URL(cleanUrl)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20000
            readTimeout = 60000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            if (token.isNotBlank()) setRequestProperty("Authorization", "Bearer ${token.trim()}")
        }
        val arr = JSONArray()
arr.put(JSONObject().put("role", "system").put("content", "You are RAIS NOVA, an advanced multilingual AI assistant made in Afghanistan. Reply in the user's language, especially Dari Persian. Be helpful, natural, and concise."))
history.takeLast(12).forEach { arr.put(JSONObject().put("role", if (it.fromUser) "user" else "assistant").put("content", it.text)) }
arr.put(JSONObject().put("role", "user").put("content", prompt))
val body = JSONObject().put("messages", arr).toString()
conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
val code = conn.responseCode
val stream = if (code in 200..299) conn.inputStream else conn.errorStream
val response = stream.bufferedReader().use { it.readText() }
conn.disconnect()
val json = JSONObject(response)
if (code !in 200..299) "خطای سرور ($code): " + json.optString("error").ifBlank { response.take(300) }
else json.optString("reply").ifBlank { "پاسخی از سرور دریافت نشد." }
} catch (e: Exception) {
"خطا در اتصال به سرور: ${e.localizedMessage ?: "اینترنت را بررسی کنید"}"
}
}
