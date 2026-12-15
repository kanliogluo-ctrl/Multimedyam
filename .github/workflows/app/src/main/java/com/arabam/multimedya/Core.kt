package com.arabam.multimedya

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.*
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.UUID
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager
import kotlin.math.roundToInt

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        Ui.init(this)
        Net.relaxOldAndroid()
        AndroidGraphicFactory.createInstance(this)
    }
}

/** Ekran çözünürlüğünden bağımsız ölçü birimi: 1 birim = kısa kenarın %1'i. */
object Ui {
    var unit = 7f
    val ACCENT = 0xFF4FC3F7.toInt()
    val WHITE = Color.WHITE
    val DIM = 0xFFB0BEC5.toInt()

    fun init(c: Context) {
        val m = c.resources.displayMetrics
        unit = minOf(m.widthPixels, m.heightPixels) / 100f
    }
    fun u(v: Float) = (v * unit).toInt()
    fun bg() = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF070B18.toInt(), 0xFF152447.toInt(), 0xFF0A1226.toInt()))
    fun glass(r: Float = 2f, fill: Int = 0x26FFFFFF, stroke: Int = 0x40FFFFFF) = GradientDrawable().apply {
        cornerRadius = u(r).toFloat(); setColor(fill); setStroke(maxOf(1, u(0.15f)), stroke)
    }
    fun txt(c: Context, s: String, size: Float = 3f, color: Int = WHITE, bold: Boolean = false) = TextView(c).apply {
        text = s; setTextSize(TypedValue.COMPLEX_UNIT_PX, u(size).toFloat()); setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }
    fun btn(c: Context, label: String, size: Float = 3.2f, accent: Boolean = false, onClick: (TextView) -> Unit): TextView {
        val t = txt(c, label, size, WHITE, true)
        t.gravity = Gravity.CENTER
        t.setPadding(u(2.2f), u(1.4f), u(2.2f), u(1.4f))
        t.isClickable = true
        val n = glass(2f, if (accent) 0x664FC3F7 else 0x26FFFFFF)
        val p = glass(2f, 0xAA4FC3F7.toInt(), 0xFFFFFFFF.toInt())
        t.background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), p)
            addState(intArrayOf(), n)
        }
        t.setOnClickListener { onClick(t) }
        return t
    }
    fun lp(w: Int, h: Int, wt: Float = 0f, m: Float = 0f) = LinearLayout.LayoutParams(w, h, wt).also { it.setMargins(u(m), u(m), u(m), u(m)) }
    fun toast(c: Context, s: String) = Toast.makeText(c, s, Toast.LENGTH_LONG).show()

    fun <T> work(a: Activity, job: () -> T, done: (T?, Exception?) -> Unit) {
        Thread {
            var r: T? = null
            var ex: Exception? = null
            try { r = job() } catch (e: Exception) { ex = e }
            a.runOnUiThread { if (!a.isDestroyed) done(r, ex) }
        }.start()
    }

    fun input(a: Activity, title: String, hint: String, def: String, ok: (String) -> Unit) {
        val et = EditText(a).apply { setText(def); this.hint = hint; setSingleLine(true); setTextSize(TypedValue.COMPLEX_UNIT_PX, u(3f).toFloat()) }
        AlertDialog.Builder(a).setTitle(title).setView(et)
            .setPositiveButton("Tamam") { _, _ -> ok(et.text.toString().trim()) }
            .setNegativeButton("İptal", null).show()
    }

    fun layoutDialog(a: Activity, d: AlertDialog) {
        val m = a.resources.displayMetrics
        d.window?.setLayout((m.widthPixels * 0.7).toInt(), (m.heightPixels * 0.88).toInt())
    }

    fun styleList(lv: ListView) {
        lv.divider = null; lv.setSelector(ColorDrawable(0x22FFFFFF)); lv.cacheColorHint = 0
    }
}

class ItemAdapter<T>(
    val c: Context, var items: List<T>,
    val label: (T) -> String, val sub: (T) -> String? = { null }, val marked: (T) -> Boolean = { false }
) : BaseAdapter() {
    override fun getCount() = items.size
    override fun getItem(p: Int): Any = items[p] as Any
    override fun getItemId(p: Int) = p.toLong()
    override fun getView(p: Int, v: View?, g: ViewGroup?): View {
        val item = items[p]
        val row = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.u(2f), Ui.u(1.4f), Ui.u(2f), Ui.u(1.4f))
            if (marked(item)) background = Ui.glass(1.2f, 0x554FC3F7, 0x884FC3F7.toInt())
        }
        row.addView(Ui.txt(c, label(item), 3.2f, Ui.WHITE, true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
        val s = sub(item)
        if (!s.isNullOrEmpty()) row.addView(Ui.txt(c, s, 2.3f, Ui.DIM).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
        return row
    }
}

object Prefs {
    lateinit var sp: SharedPreferences
    fun init(c: Context) { sp = c.getSharedPreferences("arabam", 0) }
    var videoWhileMoving: Boolean
        get() = sp.getBoolean("vwm", true)
        set(v) { sp.edit().putBoolean("vwm", v).apply() }
    fun deviceId(): String = sp.getString("id", null) ?: UUID.randomUUID().toString().also { sp.edit().putString("id", it).apply() }
    fun favs(): List<Item> = (sp.getStringSet("favs", emptySet()) ?: emptySet()).mapNotNull {
        val i = it.indexOf('\t'); if (i > 0) Item(it.substring(0, i), it.substring(i + 1)) else null
    }.sortedBy { it.name.lowercase() }
    fun isFav(url: String) = favs().any { it.url == url }
    fun toggleFav(item: Item): Boolean {
        val s = HashSet(sp.getStringSet("favs", emptySet()) ?: emptySet())
        val key = item.name + "\t" + item.url
        val added = if (s.contains(key)) { s.remove(key); false } else { s.add(key); true }
        sp.edit().putStringSet("favs", s).apply()
        return added
    }
}

data class Item(val name: String, val url: String, val group: String = "")

object Net {
    private val trustAll: Array<TrustManager> = arrayOf(object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
        override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
    })
    val factory: SSLSocketFactory by lazy {
        SSLContext.getInstance("TLS").apply { init(null, trustAll, SecureRandom()) }.socketFactory
    }
    /** Android 7.1'den eski sürümlerde güncel (Let's Encrypt ISRG) kök sertifika yok; radyo/IPTV https adresleri açılsın diye. */
    fun relaxOldAndroid() {
        if (Build.VERSION.SDK_INT < 25) HttpsURLConnection.setDefaultSSLSocketFactory(factory)
    }
}

object M3u {
    private val grp = Regex("group-title=\"([^\"]*)\"")
    fun parse(text: String): List<Item> {
        val out = ArrayList<Item>()
        var name: String? = null
        var group = ""
        for (raw in text.lineSequence()) {
            val l = raw.trim()
            if (l.isEmpty()) continue
            if (l.startsWith("#EXTINF")) {
                name = l.substringAfterLast(',', "").trim().ifEmpty { null }
                group = grp.find(l)?.groupValues?.get(1) ?: ""
            } else if (!l.startsWith("#")) {
                out.add(Item(name ?: l.substringAfterLast('/'), l, group))
                name = null; group = ""
            }
        }
        return out
    }
    fun fetch(url: String): String {
        var u = url
        for (i in 0 until 6) {
            val c = URL(u).openConnection() as HttpURLConnection
            c.connectTimeout = 15000; c.readTimeout = 25000; c.instanceFollowRedirects = false
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 6.0) ArabamMultimedya")
            val code = c.responseCode
            if (code in 300..399) {
                val loc = c.getHeaderField("Location") ?: throw IOException("Yönlendirme hatası")
                u = URL(URL(u), loc).toString(); c.disconnect(); continue
            }
            if (code != 200) throw IOException("HTTP $code")
            return c.inputStream.bufferedReader().use { it.readText() }
        }
        throw IOException("Çok fazla yönlendirme")
    }
}

object SpeedHub {
    var kmh = 0f
    var last: Location? = null
    private var lastTime = 0L
    private val ls = ArrayList<(Location?, Float) -> Unit>()
    private var started = false
    private val h = Handler(Looper.getMainLooper())

    fun add(l: (Location?, Float) -> Unit) { if (!ls.contains(l)) ls.add(l) }
    fun remove(l: (Location?, Float) -> Unit) { ls.remove(l) }
    private fun fire(l: Location?) { ls.toList().forEach { it(l, kmh) } }

    private val listener = object : LocationListener {
        override fun onLocationChanged(l: Location) {
            last = l; lastTime = System.currentTimeMillis()
            kmh = if (l.hasSpeed()) l.speed * 3.6f else 0f
            if (kmh < 2f) kmh = 0f
            fire(l)
        }
        override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}
        override fun onProviderEnabled(p: String) {}
        override fun onProviderDisabled(p: String) {}
    }

    fun start(c: Context) {
        if (started) return
        if (Build.VERSION.SDK_INT >= 23 && c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return
        try {
            val lm = c.applicationContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 500L, 0f, listener, Looper.getMainLooper())
            last = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            started = true
            h.post(object : Runnable {
                override fun run() {
                    if (kmh > 0f && System.currentTimeMillis() - lastTime > 5000) { kmh = 0f; fire(null) }
                    h.postDelayed(this, 2000)
                }
            })
        } catch (e: Exception) { }
    }
}

abstract class BaseActivity : Activity() {
    lateinit var content: LinearLayout
    lateinit var bar: LinearLayout
    var speedTv: TextView? = null
    private val sl: (Location?, Float) -> Unit = { _, k -> speedTv?.text = "${k.roundToInt()} km/h" }

    companion object { private var asked = false }

    open fun onPermsDone() {}

    fun setup(title: String, back: Boolean = true, bar: Boolean = true, pad: Boolean = true): LinearLayout {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = Ui.bg() }
        this.bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.u(2f), Ui.u(1f), Ui.u(2f), Ui.u(1f))
        }
        if (bar) {
            if (back) this.bar.addView(Ui.btn(this, "◀  Geri", 3f) { finish() })
            this.bar.addView(Ui.txt(this, title, 4f, Ui.WHITE, true).apply { setPadding(Ui.u(2f), 0, 0, 0) }, Ui.lp(0, -2, 1f))
            this.bar.addView(TextClock(this).apply {
                format24Hour = "HH:mm"; format12Hour = "HH:mm"
                setTextSize(TypedValue.COMPLEX_UNIT_PX, Ui.u(4f).toFloat()); setTextColor(Ui.WHITE); setPadding(0, 0, Ui.u(3f), 0)
            })
            speedTv = Ui.txt(this, "0 km/h", 4f, Ui.ACCENT, true)
            this.bar.addView(speedTv)
            root.addView(this.bar, Ui.lp(-1, -2))
        }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            if (pad) setPadding(Ui.u(1.5f), Ui.u(0.5f), Ui.u(1.5f), Ui.u(1.5f))
        }
        root.addView(content, Ui.lp(-1, 0, 1f))
        setContentView(root)
        requestPerms()
        return content
    }

    private fun requestPerms() {
        if (Build.VERSION.SDK_INT < 23 || asked) return
        val need = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
            .filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (need.isNotEmpty()) { asked = true; requestPermissions(need.toTypedArray(), 77) }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        SpeedHub.start(this); onPermsDone()
    }

    override fun onResume() {
        super.onResume()
        SpeedHub.add(sl); SpeedHub.start(this); sl(null, SpeedHub.kmh)
    }
    override fun onPause() { SpeedHub.remove(sl); super.onPause() }

    @Suppress("DEPRECATION")
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
    }
}

object FilePicker {
    fun show(a: Activity, title: String, exts: Set<String>?, onPick: (File) -> Unit) {
        val ext = Environment.getExternalStorageDirectory()
        var dir = File(ext, "Download").let { if (it.isDirectory) it else ext }
        var entries: List<File> = emptyList()
        val labels = ArrayList<String>()
        val ad = object : ArrayAdapter<String>(a, android.R.layout.simple_list_item_1, labels) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View =
                (super.getView(position, convertView, parent) as TextView).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, Ui.u(3.2f).toFloat()); setPadding(Ui.u(2f), Ui.u(1.6f), Ui.u(2f), Ui.u(1.6f))
                }
        }
        val lv = ListView(a); lv.adapter = ad
        val dlg = AlertDialog.Builder(a).setTitle(title).setView(lv).setNegativeButton("Kapat", null).create()
        fun load() {
            entries = (dir.listFiles() ?: emptyArray()).filter {
                !it.name.startsWith(".") && (it.isDirectory || exts == null || it.extension.lowercase() in exts)
            }.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
            labels.clear(); labels.add("⬆  Üst klasör    ${dir.path}")
            entries.forEach { labels.add(if (it.isDirectory) "▸  ${it.name}" else it.name) }
            ad.notifyDataSetChanged()
        }
        lv.setOnItemClickListener { _, _, pos, _ ->
            if (pos == 0) { dir.parentFile?.let { dir = it; load() } }
            else {
                val f = entries[pos - 1]
                if (f.isDirectory) { dir = f; load() } else { dlg.dismiss(); onPick(f) }
            }
        }
        load(); dlg.show(); Ui.layoutDialog(a, dlg)
    }
}
