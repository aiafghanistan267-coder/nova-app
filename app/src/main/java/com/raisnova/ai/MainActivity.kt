package com.raisnova.ai

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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

private val Bg = Color(0xFF080D18)
private val Panel = Color(0xFF111A2B)
private val Accent = Color(0xFF54D6C8)
private val MainText = Color(0xFFF3F6FC)
private val Muted = Color(0xFF9BAAC0)
private enum class AppLanguage { DARI, ENGLISH, PASHTO, ARABIC }
private data class ChatMessage(val text: String, val fromUser: Boolean)
private data class Words(val greeting:String,val subtitle:String,val placeholder:String,val send:String,val welcome:String,val language:String,val settings:String)
private fun words(l: AppLanguage) = when(l) {
 AppLanguage.DARI -> Words("سلام، من ریس نوا هستم","دستیار هوشمند چندزبانه تو","پیام خود را بنویس...","ارسال","سلام! من آماده‌ام. برای پاسخ هوشمند، نشانی سرور را در تنظیمات وارد کن.","زبان","سرور")
 AppLanguage.ENGLISH -> Words("Hello, I'm RAIS NOVA","Your multilingual AI assistant","Write a message...","Send","Hello! Add your secure AI server URL in Settings to start.","Language","Server")
 AppLanguage.PASHTO -> Words("سلام، زه ریس نوا یم","ستا څو ژبنی هوښیار مرستیال","خپل پیغام ولیکئ...","لېږل","سلام! د AI لپاره د سرور پته په امستنو کې ولیکئ.","ژبه","سرور")
 AppLanguage.ARABIC -> Words("مرحباً، أنا ريس نوفا","مساعدك الذكي متعدد اللغات","اكتب رسالتك...","إرسال","مرحباً! أضف رابط خادم الذكاء الاصطناعي من الإعدادات.","اللغة","الخادم")
}
class MainActivity : ComponentActivity() {
 override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { RaisNovaApp(this) } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun RaisNovaApp(context: Context) {
 val prefs = remember { context.getSharedPreferences("rais_nova", Context.MODE_PRIVATE) }
 var language by remember { mutableStateOf(AppLanguage.DARI) }
 var input by remember { mutableStateOf("") }
 var serverUrl by remember { mutableStateOf(prefs.getString("server_url", "") ?: "") }
 var accessToken by remember { mutableStateOf(prefs.getString("access_token", "") ?: "") }
 var showLanguage by remember { mutableStateOf(false) }
 var showSettings by remember { mutableStateOf(false) }
 var busy by remember { mutableStateOf(false) }
 val scope = rememberCoroutineScope()
 var messages by remember { mutableStateOf(listOf(ChatMessage(words(AppLanguage.DARI).welcome,false))) }
 val w = words(language)

 MaterialTheme(colorScheme = darkColorScheme(background=Bg,surface=Panel,primary=Accent,onBackground=MainText,onSurface=MainText)) {
  Scaffold(containerColor=Bg, topBar={ TopAppBar(title={ Column { Text("RAIS NOVA",color=MainText,fontWeight=FontWeight.Bold); Text(w.subtitle,color=Muted,fontSize=11.sp) } }, actions={
   TextButton(onClick={showSettings=true}) { Text("⚙ ${w.settings}",color=Accent) }
   TextButton(onClick={showLanguage=true}) { Text("🌐 ${w.language}",color=MainText) }
  },colors=TopAppBarDefaults.topAppBarColors(containerColor=Bg)) }, bottomBar={
   Row(Modifier.fillMaxWidth().background(Panel).padding(10.dp),verticalAlignment=Alignment.CenterVertically) {
    OutlinedTextField(value=input,onValueChange={input=it},modifier=Modifier.weight(1f),placeholder={Text(w.placeholder,color=Muted)},shape=RoundedCornerShape(18.dp),singleLine=true,enabled=!busy,colors=OutlinedTextFieldDefaults.colors(focusedTextColor=MainText,unfocusedTextColor=MainText,focusedBorderColor=Accent,unfocusedBorderColor=Muted))
    Spacer(Modifier.width(8.dp)); Button(enabled=!busy && input.isNotBlank(),onClick={
     val prompt=input.trim(); input=""; messages=messages+ChatMessage(prompt,true); busy=true
     scope.launch {
      val answer=withContext(Dispatchers.IO) { requestNova(serverUrl,accessToken,prompt,messages.dropLast(1).filter{it.fromUser || it.text != w.welcome}) }
      messages=messages+ChatMessage(answer,false); busy=false
     }
    },colors=ButtonDefaults.buttonColors(containerColor=Accent),shape=CircleShape,contentPadding=PaddingValues(horizontal=16.dp,vertical=14.dp)) { Text(if(busy) "…" else w.send,color=Bg,fontWeight=FontWeight.Bold) }
   }
  }) { padding ->
   Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
    Surface(color=Panel,shape=RoundedCornerShape(22.dp),modifier=Modifier.fillMaxWidth()) { Column(Modifier.padding(18.dp)) {
     Text("✦",color=Accent,fontSize=28.sp); Text(w.greeting,color=MainText,fontSize=20.sp,fontWeight=FontWeight.Bold)
     Text("MADE IN AFGHANISTAN 🇦🇫",color=Accent,fontSize=11.sp,fontWeight=FontWeight.Bold)
     Text(if(serverUrl.isBlank()) "سرور هوش مصنوعی تنظیم نشده" else "سرور تنظیم شده • اتصال هنگام ارسال آزمایش می‌شود",color=Muted,fontSize=10.sp)
    } }
    Spacer(Modifier.height(14.dp)); LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(10.dp)) {
     items(messages) { m -> Row(Modifier.fillMaxWidth(),horizontalArrangement=if(m.fromUser) Arrangement.End else Arrangement.Start) {
      Surface(color=if(m.fromUser) Color(0xFF173B43) else Panel,shape=RoundedCornerShape(16.dp),modifier=Modifier.widthIn(max=310.dp)) { Text(m.text,color=MainText,modifier=Modifier.padding(13.dp),fontSize=14.sp) }
     } }
     if(busy) item { Text("ریس نوا در حال فکر کردن است…",color=Accent,fontSize=12.sp) }
    }
    Text("نسخه 0.2.0 • اتصال از طریق سرور امن",color=Muted,fontSize=10.sp,modifier=Modifier.align(Alignment.CenterHorizontally).padding(top=8.dp))
   }
  }
  if(showSettings) AlertDialog(onDismissRequest={showSettings=false},containerColor=Panel,title={Text("تنظیم اتصال هوش مصنوعی",color=MainText)},text={ Column {
   Text("نشانی سرور و رمز دسترسی را وارد کن. کلید اصلی API فقط در سرور نگهداری می‌شود.",color=Muted,fontSize=13.sp)
   Spacer(Modifier.height(10.dp)); OutlinedTextField(value=serverUrl,onValueChange={serverUrl=it},singleLine=true,placeholder={Text("https://your-worker.workers.dev")},colors=OutlinedTextFieldDefaults.colors(focusedTextColor=MainText,unfocusedTextColor=MainText,focusedBorderColor=Accent,unfocusedBorderColor=Muted))
   Spacer(Modifier.height(8.dp)); OutlinedTextField(value=accessToken,onValueChange={accessToken=it},singleLine=true,placeholder={Text("رمز دسترسی سرور")},colors=OutlinedTextFieldDefaults.colors(focusedTextColor=MainText,unfocusedTextColor=MainText,focusedBorderColor=Accent,unfocusedBorderColor=Muted))
  } },confirmButton={TextButton(onClick={ serverUrl=serverUrl.trim().trimEnd('/'); prefs.edit().putString("server_url",serverUrl).putString("access_token",accessToken.trim()).apply(); showSettings=false }) { Text("ذخیره",color=Accent) }},dismissButton={TextButton(onClick={showSettings=false}) { Text("لغو",color=Muted) }})
  if(showLanguage) AlertDialog(onDismissRequest={showLanguage=false},containerColor=Panel,title={Text("انتخاب زبان",color=MainText)},text={Column { AppLanguage.values().forEach { lang -> TextButton(onClick={language=lang;showLanguage=false}) { Text(when(lang){AppLanguage.DARI->"دری / فارسی";AppLanguage.ENGLISH->"English";AppLanguage.PASHTO->"پښتو";AppLanguage.ARABIC->"العربية"},color=MainText) } } }},confirmButton={TextButton(onClick={showLanguage=false}) { Text("بستن",color=Accent) }})
 }
}

private fun requestNova(baseUrl: String, token: String, prompt: String, history: List<ChatMessage>): String {
 if(baseUrl.isBlank()) return "اول روی تنظیمات بزن و نشانی سرور امن را وارد کن. راهنمای ساخت سرور در پوشه backend پروژه است."
 return try {
  val url=URL(baseUrl.trimEnd('/')+"/chat"); val conn=(url.openConnection() as HttpURLConnection)
  conn.requestMethod="POST"; conn.connectTimeout=20000; conn.readTimeout=60000; conn.doOutput=true
  conn.setRequestProperty("Content-Type","application/json; charset=utf-8")
  if(token.isNotBlank()) conn.setRequestProperty("Authorization","Bearer $token")
  val arr=JSONArray(); arr.put(JSONObject().put("role","system").put("content","You are RAIS NOVA, a helpful multilingual personal assistant. Reply in the user's language, especially Dari Persian. Be concise and clear."))
  history.takeLast(16).forEach { arr.put(JSONObject().put("role",if(it.fromUser) "user" else "assistant").put("content",it.text)) }
  arr.put(JSONObject().put("role","user").put("content",prompt))
  val body=JSONObject().put("messages",arr).toString()
  conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
  val code=conn.responseCode; val stream=if(code in 200..299) conn.inputStream else conn.errorStream
  val response=stream.bufferedReader().use{it.readText()}; conn.disconnect()
  val json=JSONObject(response)
  if(code !in 200..299) "خطای سرور ($code): "+(json.optString("error").ifBlank{response.take(300)})
  else json.optString("reply").ifBlank{"پاسخ از سرور دریافت نشد."}
 } catch(e: Exception) { "اتصال انجام نشد. اینترنت و نشانی سرور را بررسی کن. جزئیات: ${e.localizedMessage ?: "خطای نامشخص"}" }
}
