package com.arabam.multimedya

import android.app.AlertDialog
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import java.io.File

class IptvActivity : BaseActivity() {
    private lateinit var exo: ExoPlayer
    private var all: List<Item> = emptyList()
    private var shown: List<Item> = emptyList()
    private var group: String? = null
    private var current: Item? = null
    private lateinit var adapter: ItemAdapter<Item>
    private lateinit var panel: LinearLayout
    private lateinit var status: TextView
    private lateinit var moveBtn: TextView
    private lateinit var guard: MoveGuard
    private val defaultUrl = "https://iptv-org.github.io/iptv/countries/tr.m3u"
    private val cache get() = File(filesDir, "iptv.m3u")

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val c = setup("", back = false, bar = false, pad = false)
        exo = VideoKit.player(this)
        val frame = FrameLayout(this)
        c.addView(frame, Ui.lp(-1, -1))
        val pv = PlayerView(this).apply { player = exo; setBackgroundColor(Color.BLACK) }
        frame.addView(pv, FrameLayout.LayoutParams(-1, -1))

        val lockTv = Ui.txt(this, "Araç hareket halinde — video durduruldu\n(Liste → \"Hareket halinde video\" ayarını aç)", 3.6f, Ui.WHITE, true).apply {
            gravity = Gravity.CENTER; setBackgroundColor(0xF0000000.toInt()); visibility = View.GONE; isClickable = true
        }
        frame.addView(lockTv, FrameLayout.LayoutParams(-1, -1))
        guard = MoveGuard({ exo }, lockTv)

        // Kanal paneli
        val w = (resources.displayMetrics.widthPixels * 0.42f).toInt()
        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = Ui.glass(0f, 0xEE0E1630.toInt()); setPadding(Ui.u(1.5f), Ui.u(1.5f), Ui.u(1.5f), Ui.u(1.5f))
        }
        val r1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        r1.addView(Ui.btn(this, "✕ Çık", 2.8f) { finish() }, Ui.lp(0, -2, 1f, 0.3f))
        r1.addView(Ui.btn(this, "TR Varsayılan", 2.6f, true) { loadUrl(defaultUrl) }, Ui.lp(0, -2, 1.5f, 0.3f))
        r1.addView(Ui.btn(this, "Grup", 2.8f) { pickGroup() }, Ui.lp(0, -2, 1f, 0.3f))
        panel.addView(r1, Ui.lp(-1, -2))
        val r2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        r2.addView(Ui.btn(this, "M3U URL", 2.8f) { Ui.input(this@IptvActivity, "M3U adresi", "https://…/liste.m3u", "") { if (it.isNotEmpty()) loadUrl(it) } }, Ui.lp(0, -2, 1f, 0.3f))
        r2.addView(Ui.btn(this, "M3U Dosya", 2.8f) { FilePicker.show(this@IptvActivity, "M3U dosyası seç", setOf("m3u", "m3u8")) { f -> loadFile(f) } }, Ui.lp(0, -2, 1f, 0.3f))
        panel.addView(r2, Ui.lp(-1, -2))
        status = Ui.txt(this, "", 2.5f, Ui.ACCENT).apply { setPadding(Ui.u(1f), Ui.u(1f), 0, Ui.u(0.5f)) }
        panel.addView(status)
        val lv = ListView(this); Ui.styleList(lv)
        adapter = ItemAdapter(this, shown, { it.name }, { it.group }, { it.url == current?.url })
        lv.adapter = adapter
        lv.setOnItemClickListener { _, _, pos, _ -> play(shown[pos]) }
        panel.addView(lv, Ui.lp(-1, 0, 1f))
        moveBtn = Ui.btn(this, "", 2.6f) {
            Prefs.videoWhileMoving = !Prefs.videoWhileMoving; updMove(); guard.recheck()
            if (Prefs.videoWhileMoving) Ui.toast(this, "Dikkat: sürücü videoya bakmamalı.")
        }
        updMove()
        panel.addView(moveBtn, Ui.lp(-1, -2, 0f, 0.3f))
        frame.addView(panel, FrameLayout.LayoutParams(w, -1, Gravity.START))

        // Sağ üst: liste düğmesi + hız
        val chip = Ui.txt(this, "0 km/h", 3.2f, Ui.ACCENT, true).apply { background = Ui.glass(2f, 0xAA101830.toInt()); setPadding(Ui.u(2f), Ui.u(1f), Ui.u(2f), Ui.u(1f)) }
        speedTv = chip
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(Ui.btn(this, "☰ Liste", 2.8f) { panel.visibility = if (panel.visibility == View.VISIBLE) View.GONE else View.VISIBLE })
        top.addView(chip, Ui.lp(-2, -2, 0f, 0.5f))
        frame.addView(top, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).also { it.setMargins(0, Ui.u(1.5f), Ui.u(1.5f), 0) })

        exo.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) { status.text = "Oynatma hatası: ${error.errorCodeName}"; panel.visibility = View.VISIBLE }
        })

        if (cache.exists()) { setItems(M3u.parse(cache.readText())); status.text = "Kayıtlı liste (${all.size} kanal)" }
        else loadUrl(defaultUrl)
    }

    private fun updMove() { moveBtn.text = "Hareket halinde video: " + if (Prefs.videoWhileMoving) "AÇIK" else "KAPALI" }

    override fun onResume() { super.onResume(); guard.start() }
    override fun onPause() { guard.stop(); super.onPause() }
    override fun onStop() { exo.pause(); super.onStop() }
    override fun onDestroy() { exo.release(); super.onDestroy() }

    private fun setItems(l: List<Item>) { all = l; group = null; applyGroup(); status.text = "${all.size} kanal" }
    private fun applyGroup() { shown = all.filter { group == null || it.group == group }; adapter.items = shown; adapter.notifyDataSetChanged() }

    private fun pickGroup() {
        val g = listOf("Tümü") + all.map { it.group }.filter { it.isNotEmpty() }.distinct().sorted()
        AlertDialog.Builder(this).setTitle("Grup seç").setItems(g.toTypedArray()) { _, i ->
            group = if (i == 0) null else g[i]; applyGroup()
        }.show()
    }

    private fun loadUrl(u: String) {
        status.text = "Liste indiriliyor…"
        Ui.work(this, { M3u.fetch(u) }) { t, e ->
            if (t != null) { try { cache.writeText(t) } catch (x: Exception) { }; setItems(M3u.parse(t)) }
            else status.text = "Hata: ${e?.message}"
        }
    }

    private fun loadFile(f: File) {
        try { val t = f.readText(); cache.writeText(t); setItems(M3u.parse(t)) } catch (e: Exception) { status.text = "Dosya okunamadı: ${e.message}" }
    }

    private fun play(i: Item) {
        current = i
        exo.setMediaItem(MediaItem.fromUri(i.url)); exo.prepare(); exo.play()
        status.text = i.name; adapter.notifyDataSetChanged()
        panel.visibility = View.GONE
        guard.recheck()
    }
}
