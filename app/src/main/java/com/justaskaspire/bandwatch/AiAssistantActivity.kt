package com.justaskaspire.bandwatch
import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.os.Build
import android.view.View
import android.widget.*
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class AiAssistantActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private val prefs by lazy { getSharedPreferences("bandwatch", MODE_PRIVATE) }
    private lateinit var keyInput: EditText
    private lateinit var question: EditText
    private lateinit var status: TextView
    private lateinit var answer: TextView
    private lateinit var askButton: Button
    private val bg = Color.rgb(7,12,25); private val panel = Color.rgb(16,25,45)
    private val cyan = Color.rgb(62,220,255); private val muted = Color.rgb(151,169,196)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Keep the system status bar visible and use the assistant's dark surface behind it.
        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN)
        window.statusBarColor = bg
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
        buildUi()
        updateKeyStatus()
    }
    override fun onDestroy() { worker.shutdownNow(); super.onDestroy() }

    private fun buildUi() {
        val root = LinearLayout(this).apply { orientation=1; setPadding(dp(18),dp(18),dp(18),dp(18)); setBackgroundColor(bg) }
        root.addView(txt("BANDWATCH / OPTIONAL ONLINE AI",11f,cyan,true))
        root.addView(txt("AI Network Assistant",25f,Color.WHITE,true).apply { setPadding(0,dp(6),0,dp(5)) })
        root.addView(txt("Groq is contacted only when you tap Ask. No paid fallback. Offline intelligence remains available without a key.",11f,muted,false).apply { setPadding(0,0,0,dp(14)) })
        val keyCard=card(); keyCard.addView(txt("GROQ API KEY",11f,cyan,true))
        keyInput=EditText(this).apply { setTextColor(Color.WHITE);setHintTextColor(muted);textSize=13f;isSingleLine=true;inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD;setPadding(dp(10),dp(8),dp(10),dp(8));background=rounded(Color.rgb(24,36,57),10) }
        keyCard.addView(keyInput,LinearLayout.LayoutParams(-1,dp(48)).apply { topMargin=dp(8) })
        val row=LinearLayout(this).apply { orientation=0 }
        row.addView(btn("SAVE KEY"){ saveKey() },LinearLayout.LayoutParams(0,dp(42),1f));row.addView(gapH(8))
        row.addView(btn("DELETE KEY"){ AiKeyVault.clear(this);keyInput.setText("");updateKeyStatus();answer.text="AI key deleted." },LinearLayout.LayoutParams(0,dp(42),1f))
        keyCard.addView(row,LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(8) })
        status=txt("",10f,muted,false).apply { setPadding(0,dp(8),0,0) };keyCard.addView(status);root.addView(keyCard);root.addView(gap(10))
        val askCard=card();askCard.addView(txt("ASK ABOUT YOUR NETWORK",11f,cyan,true))
        question=EditText(this).apply { setTextColor(Color.WHITE);setHintTextColor(muted);textSize=13f;minLines=3;maxLines=5;gravity=android.view.Gravity.TOP;hint="Why might Band 7 be slower than Band 3?";setPadding(dp(10),dp(9),dp(10),dp(9));background=rounded(Color.rgb(24,36,57),10) }
        askCard.addView(question,LinearLayout.LayoutParams(-1,dp(112)).apply { topMargin=dp(8) })
        askCard.addView(txt("Only aggregate signal and band-performance readings are sent. Cell IDs, exact location, SIM details and app-usage data are excluded.",9f,muted,false).apply { setPadding(0,dp(8),0,dp(8)) })
        askButton=btn("ASK GROQ AI"){ ask() };askCard.addView(askButton,LinearLayout.LayoutParams(-1,dp(44)));root.addView(askCard);root.addView(gap(10))
        val responseCard=card();responseCard.addView(txt("RESPONSE",11f,cyan,true))
        answer=txt("Your answer appears here. No chat history is stored.",12f,Color.WHITE,false).apply { setPadding(0,dp(9),0,0);setLineSpacing(dp(3).toFloat(),1f) }
        responseCard.addView(answer);root.addView(responseCard);root.addView(gap(10))
        root.addView(txt("Free-tier access and quotas are controlled by Groq and may change. Local cap: 10 requests/day. On rate limits the app stops; it never switches to paid service.",9f,muted,false))
        val scroll=ScrollView(this).apply {
            isFillViewport=true
            setBackgroundColor(bg)
            // targetSdk 35 draws edge-to-edge on Android 15: inset the content below
            // the status bar (including display cutouts) instead of letting it overlap.
            setOnApplyWindowInsetsListener { view, insets ->
                val topInset = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    insets.getInsets(android.view.WindowInsets.Type.statusBars()).top
                } else {
                    @Suppress("DEPRECATION")
                    insets.systemWindowInsetTop
                }
                view.setPadding(0, topInset, 0, 0)
                insets
            }
            addView(root)
        }
        setContentView(scroll)
        scroll.requestApplyInsets()
    }
    private fun saveKey() {
        val value=keyInput.text.toString().trim()
        if(value.isBlank()){Toast.makeText(this,"Enter your API key first.",Toast.LENGTH_SHORT).show();return}
        try { AiKeyVault.save(this,value);keyInput.setText("");updateKeyStatus();Toast.makeText(this,"Key saved securely.",Toast.LENGTH_SHORT).show() }
        catch(e:Exception){status.text="Secure storage failed: ${e.message}"}
    }
    private fun updateKeyStatus(){status.text=if(AiKeyVault.read(this)==null) "Not configured. Offline intelligence is active." else "Key encrypted with Android Keystore. Requests are manual." ;keyInput.hint=if(AiKeyVault.read(this)==null)"Paste Groq API key" else "Saved key • enter a new one to replace"}
    private fun ask() {
        val key=AiKeyVault.read(this)
        if(key.isNullOrBlank()){status.text="Save your Groq API key first.";return}
        val prompt=question.text.toString().trim()
        if(prompt.isBlank()){question.error="Enter a question";return}
        if(prompt.length>800){question.error="Maximum 800 characters";return}
        if(!DailyAiLimit.consume(this)){status.text="Local daily limit reached (10). Try tomorrow.";return}
        askButton.isEnabled=false;askButton.text="ASKING…";answer.text="Waiting for Groq…";status.text="Sending one request…"
        val context=aggregateContext()
        worker.execute {
            try {
                val result=GroqNetworkAssistant.ask(key,prompt,context)
                runOnUiThread { answer.text=result;status.text="Done • ${DailyAiLimit.remaining(this)} local requests left today." }
            } catch(e:Exception) {
                runOnUiThread { status.text=e.message ?: "Request failed";answer.text="No response. Check connection, key and free-tier quota." }
            } finally { runOnUiThread { askButton.isEnabled=true;askButton.text="ASK GROQ AI" } }
        }
    }
    /** Explicit whitelist: only radio values and aggregate throughput; never IDs/location/SIM. */
    private fun aggregateContext():String {
        val lines=mutableListOf<String>()
        try {
            val a=JSONArray(prefs.getString("signal_samples","[]")?:"[]")
            val item=(a.length()-1 downTo 0).firstNotNullOfOrNull { i -> a.optJSONObject(i)?.takeIf { it.optString("band")=="Band 3"||it.optString("band")=="Band 7" } }
            if(item!=null) lines += "Latest radio: ${item.optString("band")}; RSRP ${metric(item.optInt("rsrp",Int.MAX_VALUE))} dBm; RSRQ ${metric(item.optInt("rsrq",Int.MAX_VALUE))} dB; SINR ${metric(item.optInt("sinr",Int.MAX_VALUE))} dB."
        } catch(_:Exception){}
        try {
            val a=JSONArray(prefs.getString("band_performance_history_json","[]")?:"[]")
            for(band in listOf("Band 3","Band 7")) {
                var down=0.0;var up=0.0;var count=0;var minutes=0
                for(i in 0 until a.length()){val x=a.optJSONObject(i)?:continue;if(x.optString("band")!=band)continue
                    val n=x.optInt("samples",0).coerceAtLeast(0);if(n==0)continue
                    down+=x.optLong("download_avg",0).coerceAtLeast(0)*n.toDouble()
                    up+=x.optLong("upload_avg",0).coerceAtLeast(0)*n.toDouble();count+=n;minutes++}
                if(count>0) lines += "$band history: $minutes recorded minutes; avg download ${(down/count).toLong()} B/s; avg upload ${(up/count).toLong()} B/s."
            }
        } catch(_:Exception){}
        if(lines.isEmpty()) lines += "No aggregate LTE readings recorded yet."
        return lines.joinToString("\n").take(1800)
    }
    private fun metric(v:Int)=if(v==Int.MAX_VALUE)"not available" else v.toString()
    private fun card()=LinearLayout(this).apply{orientation=1;setPadding(dp(14),dp(13),dp(14),dp(13));background=rounded(panel,15)}
    private fun txt(s:String,size:Float,color:Int,bold:Boolean)=TextView(this).apply{text=s;textSize=size;setTextColor(color);if(bold)typeface=Typeface.DEFAULT_BOLD}
    private fun btn(s:String,action:()->Unit)=Button(this).apply{text=s;isAllCaps=false;textSize=11f;setTextColor(Color.WHITE);background=rounded(Color.rgb(35,112,190),12);setOnClickListener{action()}}
    private fun rounded(c:Int,r:Int)=android.graphics.drawable.GradientDrawable().apply{setColor(c);cornerRadius=dp(r).toFloat()}
    private fun gap(h:Int)=View(this).apply{layoutParams=LinearLayout.LayoutParams(1,dp(h))}
    private fun gapH(w:Int)=View(this).apply{layoutParams=LinearLayout.LayoutParams(dp(w),1)}
    private fun dp(v:Int)=(v*resources.displayMetrics.density).toInt()
}
private object DailyAiLimit {
    private const val MAX=10
    @Synchronized fun consume(c:android.content.Context):Boolean {
        val p=c.getSharedPreferences("bandwatch_ai_usage",0);val today=SimpleDateFormat("yyyyMMdd",Locale.US).format(Date())
        val n=if(p.getString("day","")==today)p.getInt("count",0) else 0
        if(n>=MAX)return false
        p.edit().putString("day",today).putInt("count",n+1).apply();return true
    }
    fun remaining(c:android.content.Context):Int {
        val p=c.getSharedPreferences("bandwatch_ai_usage",0);val today=SimpleDateFormat("yyyyMMdd",Locale.US).format(Date())
        return (MAX-(if(p.getString("day","")==today)p.getInt("count",0) else 0)).coerceAtLeast(0)
    }
}