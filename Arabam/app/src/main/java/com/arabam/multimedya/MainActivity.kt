package com.arabam.multimedya

import android.app.AlertDialog
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.location.Location
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import org.mapsforge.core.model.LatLong
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.android.util.AndroidUtil
import org.mapsforge.map.android.view.MapView
import org.mapsforge.map.layer.overlay.Marker
import org.mapsforge.map.layer.renderer.TileRendererLayer
import org.mapsforge.map.reader.MapFile
import org.mapsforge.map.rendertheme.InternalRenderTheme
import java.io.File
import kotlin.math.roundToInt

class MainActivity : BaseActivity() {
    private lateinit var pa: PowerampPanel
    private lateinit var map: MapPanel

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val c = setup("ARABAM MULTİMEDYA", back = false)
        bar.addView(Ui.btn(this, "⚙", 4f) { showSettings() }.apply { (layoutParams as? LinearLayout.LayoutParams)?.setMargins(Ui.u(2f), 0, 0, 0) })

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        pa = PowerampPanel(this)
        map = MapPanel(this)
        row.addView(pa, Ui.lp(0, -1, 4f, 0.6f))
        row.addView(map, Ui.lp(0, -1, 6f, 0.6f))
        c.addView(row, Ui.lp(-1, 0, 1f))

        val dock = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun d(label: String, cls: Class<*>) = Ui.btn(this, label, 3.6f, true) { startActivity(Intent(this, cls)) }
        dock.addView(d("RADYO", RadioActivity::class.java), Ui.lp(0, Ui.u(11f), 1f, 0.6f))
        dock.addView(d("IPTV", IptvActivity::class.java), Ui.lp(0, Ui.u(11f), 1f, 0.6f))
        dock.addView(d("VİDEO KLİP", ClipsActivity::class.java), Ui.lp(0, Ui.u(11f), 1f, 0.6f))
        dock.addView(d("DOSYA AKTARIMI", TransferActivity::class.java), Ui.lp(0, Ui.u(11f), 1f, 0.6f))
        c.addView(dock, Ui.lp(-1, -2))
    }

    override fun onPermsDone() { map.reload() }

    override fun onResume() { super.onResume(); pa.start(); map.resume() }
    override fun onPause() { pa.stop(); map.pause(); super.onPause() }
    override fun onDestroy() { map.destroy(); super.onDestroy() }

    private fun showSettings() {
        val items = arrayOf("Hareket halinde video izlemeye izin ver")
        val checked = booleanArrayOf(Prefs.videoWhileMoving)
        val dlg = AlertDialog.Builder(this).setTitle("Ayarlar")
            .setMultiChoiceItems(items, checked) { _, _, v ->
                Prefs.videoWhileMoving = v
                if (v) Ui.toast(this, "Dikkat: sürücü videoya bakmamalı. Sürüş güvenliği sizin sorumluluğunuzdadır.")
            }
            .setPositiveButton("Tamam", null)
            .setNeutralButton("Haritayı indir") { _, _ -> map.download() }
            .setNegativeButton("Haritayı yenile") { _, _ -> map.reload() }
            .create()
        dlg.show()
    }
}

/** Poweramp'ı yayınlarını (STATUS_CHANGED) dinleyip medya tuşlarıyla kumanda eder. */
class PowerampPanel(private val a: BaseActivity) : LinearLayout(a) {
    private val title = Ui.txt(a, "Poweramp", 3.8f, Ui.WHITE, true).apply { maxLines = 2; gravity = Gravity.CENTER }
    private val artist = Ui.txt(a, "Müzik çalmak için Poweramp'ı aç", 2.8f, Ui.DIM).apply { maxLines = 2; gravity = Gravity.CENTER }
    private val album = Ui.txt(a, "", 2.4f, Ui.DIM).apply { maxLines = 1; gravity = Gravity.CENTER }
    private val playBtn: TextView
    private val rec = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) { if (i != null) apply(i) }
    }

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        background = Ui.glass()
        setPadding(Ui.u(2f), Ui.u(2f), Ui.u(2f), Ui.u(2f))
        addView(Ui.txt(a, "POWERAMP", 2.6f, Ui.ACCENT, true))
        val disc = Ui.txt(a, "♪", 16f, Ui.ACCENT, true).apply { gravity = Gravity.CENTER; background = Ui.glass(30f, 0x1AFFFFFF) }
        addView(disc, Ui.lp(Ui.u(26f), Ui.u(26f), 0f, 1.5f))
        addView(title, Ui.lp(-1, -2))
        addView(artist, Ui.lp(-1, -2))
        addView(album, Ui.lp(-1, -2))
        addView(View(a), Ui.lp(1, 0, 1f))
        val r = LinearLayout(a).apply { orientation = HORIZONTAL }
        r.addView(Ui.btn(a, "⏮", 5f) { key(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }, Ui.lp(0, Ui.u(11f), 1f, 0.5f))
        playBtn = Ui.btn(a, "▶❚❚", 4.4f, true) { key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }
        r.addView(playBtn, Ui.lp(0, Ui.u(11f), 1.3f, 0.5f))
        r.addView(Ui.btn(a, "⏭", 5f) { key(KeyEvent.KEYCODE_MEDIA_NEXT) }, Ui.lp(0, Ui.u(11f), 1f, 0.5f))
        addView(r, Ui.lp(-1, -2))
        addView(Ui.btn(a, "Poweramp'ı Aç", 3f) {
            val i = a.packageManager.getLaunchIntentForPackage("com.maxmpz.audioplayer")
            if (i != null) a.startActivity(i) else Ui.toast(a, "Poweramp yüklü değil")
        }, Ui.lp(-1, -2, 0f, 0.5f))
    }

    private fun key(code: Int) {
        val am = a.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    private fun apply(i: Intent) {
        val t = i.getBundleExtra("track")
        val ti = i.getStringExtra("title") ?: t?.getString("title")
        val ar = i.getStringExtra("artist") ?: t?.getString("artist")
        val al = i.getStringExtra("album") ?: t?.getString("album")
        if (!ti.isNullOrEmpty()) title.text = ti
        if (!ar.isNullOrEmpty()) artist.text = ar
        if (al != null) album.text = al
        if (i.hasExtra("paused")) playBtn.text = if (i.getBooleanExtra("paused", true)) "▶" else "❚❚"
    }

    fun start() {
        val f = IntentFilter("com.maxmpz.audioplayer.STATUS_CHANGED").apply { addAction("com.maxmpz.audioplayer.TRACK_CHANGED") }
        try { a.registerReceiver(rec, f)?.let { apply(it) } } catch (e: Exception) { }
    }
    fun stop() { try { a.unregisterReceiver(rec) } catch (e: Exception) { } }
}

/** Mapsforge ile tamamen çevrimdışı harita + konum işareti + hız. (Rota için Organic Maps/OsmAnd başlatılır.) */
class MapPanel(private val a: BaseActivity) : FrameLayout(a) {
    private var mv: MapView? = null
    private var marker: Marker? = null
    private var follow = true
    private var lastZoom = -1
    private val msg = Ui.txt(a, "", 3f, Ui.WHITE).apply { gravity = Gravity.CENTER; setPadding(Ui.u(4f), 0, Ui.u(4f), 0) }
    private val speed = Ui.txt(a, "0", 11f, Ui.WHITE, true)
    private val listener: (Location?, Float) -> Unit = { l, k -> onLoc(l, k) }

    init {
        background = Ui.glass(2f, 0xFF0D1426.toInt())
        addView(msg, LayoutParams(-1, -1))
        val sb = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setPadding(Ui.u(2.5f), Ui.u(0.5f), Ui.u(2.5f), Ui.u(1f)); background = Ui.glass(2f, 0xCC101830.toInt())
        }
        sb.addView(speed); sb.addView(Ui.txt(a, "km/h", 2.8f, Ui.DIM))
        addView(sb, LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.START).also { it.setMargins(Ui.u(2f), 0, 0, Ui.u(2f)) })
        val col = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        col.addView(Ui.btn(a, "+", 4.5f) { zoom(1) }, Ui.lp(Ui.u(10f), Ui.u(10f), 0f, 0.5f))
        col.addView(Ui.btn(a, "−", 4.5f) { zoom(-1) }, Ui.lp(Ui.u(10f), Ui.u(10f), 0f, 0.5f))
        col.addView(Ui.btn(a, "◎", 4.5f, true) { follow = true; lastZoom = -1; SpeedHub.last?.let { onLoc(it, SpeedHub.kmh) } }, Ui.lp(Ui.u(10f), Ui.u(10f), 0f, 0.5f))
        col.addView(Ui.btn(a, "ROTA", 2.4f) { launchNav() }, Ui.lp(Ui.u(10f), Ui.u(10f), 0f, 0.5f))
        addView(col, LayoutParams(-2, -2, Gravity.END or Gravity.CENTER_VERTICAL).also { it.setMargins(0, 0, Ui.u(1.5f), 0) })
        reload()
    }

    private fun zoom(d: Int) {
        val v = mv ?: return
        follow = false
        v.setZoomLevel((v.model.mapViewPosition.zoomLevel + d).coerceIn(5, 19).toByte())
    }

    private fun launchNav() {
        for (p in listOf("app.organicmaps", "net.osmand.plus", "net.osmand", "com.mapswithme.maps.pro")) {
            val i = a.packageManager.getLaunchIntentForPackage(p)
            if (i != null) { a.startActivity(i); return }
        }
        Ui.toast(a, "Rota için Organic Maps veya OsmAnd kurulu değil")
    }

    private fun findMap(): File? {
        val e = Environment.getExternalStorageDirectory()
        val dirs = listOf("ArabamMap", "Download/ArabamMap", "Download/Multimedya", "Download", "Maps", "maps", "").map { File(e, it) }
        return dirs.flatMap { d -> (d.listFiles() ?: emptyArray()).filter { it.isFile && it.extension == "map" } }.maxByOrNull { it.length() }
    }

    fun reload() {
        mv?.let { try { it.destroyAll() } catch (e: Exception) { }; removeView(it) }
        mv = null; marker = null
        val f = findMap()
        if (f == null) {
            msg.text = "Çevrimdışı harita dosyası (.map) bulunamadı.\n\nturkey.map dosyasını Download/ArabamMap klasörüne koy\n(⚙ Ayarlar → Haritayı indir, ya da telefondan Dosya Aktarımı ile gönder)"
            msg.visibility = View.VISIBLE; return
        }
        msg.visibility = View.GONE
        try {
            val v = MapView(a)
            v.isClickable = true
            v.mapScaleBar.isVisible = false
            v.setBuiltInZoomControls(false)
            val tc = AndroidUtil.createTileCache(a, "tiles", v.model.displayModel.tileSize, 1f, v.model.frameBufferModel.overdrawFactor)
            val store = MapFile(f)
            val layer = TileRendererLayer(tc, store, v.model.mapViewPosition, AndroidGraphicFactory.INSTANCE)
            layer.setXmlRenderTheme(InternalRenderTheme.DEFAULT)
            v.layerManager.layers.add(layer)
            val start = SpeedHub.last?.let { LatLong(it.latitude, it.longitude) } ?: store.boundingBox().centerPoint
            v.model.mapViewPosition.setCenter(start)
            v.setZoomLevel(15.toByte())
            val dot = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFF29B6F6.toInt()); setStroke(Ui.u(0.6f), Color.WHITE); setSize(Ui.u(4.5f), Ui.u(4.5f)) }
            val m = Marker(start, AndroidGraphicFactory.convertToBitmap(dot), 0, 0)
            v.layerManager.layers.add(m)
            v.setOnTouchListener { _, ev -> if (ev.action == MotionEvent.ACTION_MOVE) follow = false; false }
            marker = m; mv = v
            addView(v, 0, LayoutParams(-1, -1))
        } catch (t: Throwable) {
            msg.text = "Harita açılamadı: ${t.message}"; msg.visibility = View.VISIBLE
        }
    }

    private fun onLoc(l: Location?, k: Float) {
        speed.text = k.roundToInt().toString()
        val v = mv ?: return
        val loc = l ?: return
        val ll = LatLong(loc.latitude, loc.longitude)
        marker?.let { it.latLong = ll; it.requestRedraw() }
        if (follow) {
            v.model.mapViewPosition.setCenter(ll)
            val z = when { k < 25 -> 17; k < 60 -> 16; k < 100 -> 15; else -> 14 }
            if (z != lastZoom) { v.setZoomLevel(z.toByte()); lastZoom = z }
        }
    }

    fun download() {
        try {
            val dm = a.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val r = DownloadManager.Request(Uri.parse("https://download.mapsforge.org/maps/v5/europe/turkey.map"))
                .setTitle("Türkiye çevrimdışı harita")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "ArabamMap/turkey.map")
            dm.enqueue(r)
            Ui.toast(a, "İndirme başladı (yaklaşık yüzlerce MB). Bitince ⚙ → Haritayı yenile.")
        } catch (e: Exception) { Ui.toast(a, "İndirme başlatılamadı: ${e.message}") }
    }

    fun resume() { SpeedHub.add(listener); onLoc(SpeedHub.last, SpeedHub.kmh) }
    fun pause() { SpeedHub.remove(listener) }
    fun destroy() {
        try { mv?.destroyAll(); AndroidGraphicFactory.clearResourceMemoryCache() } catch (e: Exception) { }
    }
}
