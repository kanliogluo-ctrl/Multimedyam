package com.arabam.multimedya

import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import org.json.JSONArray
import java.io.File
import java.io.IOException
import java.net.URLEncoder

class RadioActivity : BaseActivity() {
    private var items: List<Item> = emptyList()
    private lateinit var adapter: ItemAdapter<Item>
    private lateinit var heading: TextView
    private lateinit var nowName: TextView
    private lateinit var nowSong: TextView
    private lateinit var status: TextView
    private lateinit var playBtn: TextView
    private val api = listOf("https://de1.api.radio-browser.info", "https://nl1.api.radio-browser.info", "https://at1.api.radio-browser.info")

    private val pl = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) { refresh() }
        override fun onPlaybackStateChanged(playbackState: Int) { refresh() }
        override fun onPlayerError(error: PlaybackException) { status.text = "Hata: ${error.errorCodeName}" }
        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) { nowSong.text = mediaMetadata.title?.toString() ?: "" }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val c = setup("İnternet Radyo")
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        c.addView(row, Ui.lp(-1, 0, 1f))

        // sol: liste
        val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = Ui.glass(); setPadding(Ui.u(1.5f), Ui.u(1.5f), Ui.u(1.5f), Ui.u(1.5f)) }
        val r1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        r1.addView(Ui.btn(this, "Türkiye", 2.8f, true) { loadPath("/json/stations/search?countrycode=TR&order=clickcount&reverse=true&limit=300&hidebroken=true", "Türkiye'nin popüler radyoları") }, Ui.lp(0, -2, 1f, 0.3f))
        r1.addView(Ui.btn(this, "Ara", 2.8f) { search() }, Ui.lp(0, -2, 1f, 0.3f))
        r1.addView(Ui.btn(this, "★ Favoriler", 2.8f) { showFavs() }, Ui.lp(0, -2, 1.2f, 0.3f))
        r1.addView(Ui.btn(this, "M3U URL", 2.8f) { m3uUrl() }, Ui.lp(0, -2, 1f, 0.3f))
        r1.addView(Ui.btn(this, "M3U Dosya", 2.8f) { m3uFile() }, Ui.lp(0, -2, 1.1f, 0.3f))
        left.addView(r1, Ui.lp(-1, -2))
        heading = Ui.txt(this, "", 2.6f, Ui.ACCENT).apply { setPadding(Ui.u(1f), Ui.u(1f), 0, Ui.u(0.5f)) }
        left.addView(heading)
        val lv = ListView(this); Ui.styleList(lv)
        adapter = ItemAdapter(this, items, { (if (Prefs.isFav(it.url)) "★ " else "") + it.name }, { it.group.take(50) }, { it.url == RadioHub.current?.url })
        lv.adapter = adapter
        lv.setOnItemClickListener { _, _, pos, _ -> play(items[pos]) }
        lv.setOnItemLongClickListener { _, _, pos, _ ->
            val added = Prefs.toggleFav(items[pos]); adapter.notifyDataSetChanged()
            Ui.toast(this, if (added) "Favorilere eklendi" else "Favorilerden çıkarıldı"); true
        }
        left.addView(lv, Ui.lp(-1, 0, 1f))
        left.addView(Ui.txt(this, "İpucu: favori için istasyona uzun bas", 2.2f, Ui.DIM))
        row.addView(left, Ui.lp(0, -1, 6f, 0.6f))

        // sağ: çalan
        val right = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; background = Ui.glass(); setPadding(Ui.u(2f), Ui.u(2f), Ui.u(2f), Ui.u(2f)) }
        right.addView(Ui.txt(this, "ŞU AN ÇALIYOR", 2.6f, Ui.ACCENT, true))
        right.addView(Ui.txt(this, "📻", 14f).apply { gravity = Gravity.CENTER }, Ui.lp(-1, -2, 0f, 1f))
        nowName = Ui.txt(this, "Bir istasyon seç", 3.8f, Ui.WHITE, true).apply { gravity = Gravity.CENTER; maxLines = 2 }
        nowSong = Ui.txt(this, "", 2.8f, Ui.DIM).apply { gravity = Gravity.CENTER; maxLines = 2 }
        status = Ui.txt(this, "", 2.6f, Ui.ACCENT).apply { gravity = Gravity.CENTER }
        right.addView(nowName, Ui.lp(-1, -2)); right.addView(nowSong, Ui.lp(-1, -2)); right.addView(status, Ui.lp(-1, -2))
        right.addView(android.view.View(this), Ui.lp(1, 0, 1f))
        val pr = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        playBtn = Ui.btn(this, "▶", 5f, true) { toggle() }
        pr.addView(playBtn, Ui.lp(0, Ui.u(12f), 1.3f, 0.5f))
        pr.addView(Ui.btn(this, "■", 5f) { RadioHub.player?.stop(); status.text = "Durdu" }, Ui.lp(0, Ui.u(12f), 1f, 0.5f))
        pr.addView(Ui.btn(this, "★", 5f) { RadioHub.current?.let { val a = Prefs.toggleFav(it); adapter.notifyDataSetChanged(); Ui.toast(this, if (a) "Favorilere eklendi" else "Favorilerden çıkarıldı") } }, Ui.lp(0, Ui.u(12f), 1f, 0.5f))
        right.addView(pr, Ui.lp(-1, -2))
        row.addView(right, Ui.lp(0, -1, 4f, 0.6f))

        RadioHub.current?.let { nowName.text = it.name }
        if (Prefs.favs().isNotEmpty()) showFavs() else loadPath("/json/stations/search?countrycode=TR&order=clickcount&reverse=true&limit=300&hidebroken=true", "Türkiye'nin popüler radyoları")
    }

    override fun onResume() { super.onResume(); RadioHub.player?.addListener(pl); refresh() }
    override fun onPause() { RadioHub.player?.removeListener(pl); super.onPause() }

    private fun set(list: List<Item>, title: String) {
        items = list; adapter.items = list; adapter.notifyDataSetChanged(); heading.text = "$title (${list.size})"
    }
    private fun showFavs() = set(Prefs.favs(), "Favoriler")

    private fun refresh() {
        val p = RadioHub.player
        nowName.text = RadioHub.current?.name ?: "Bir istasyon seç"
        if (p == null) { playBtn.text = "▶"; return }
        playBtn.text = if (p.isPlaying) "❚❚" else "▶"
        status.text = when {
            p.isPlaying -> "Çalıyor"
            p.playbackState == Player.STATE_BUFFERING -> "Bağlanıyor…"
            RadioHub.current != null -> "Duraklatıldı"
            else -> ""
        }
        adapter.notifyDataSetChanged()
    }

    private fun play(it: Item) {
        val p = RadioHub.get(this)
        p.removeListener(pl); p.addListener(pl)
        RadioHub.current = it
        nowSong.text = ""
        p.setMediaItem(MediaItem.fromUri(it.url)); p.prepare(); p.play()
        refresh()
    }

    private fun toggle() {
        val p = RadioHub.player ?: run { Ui.toast(this, "Önce bir istasyon seç"); return }
        if (p.isPlaying) p.pause() else if (RadioHub.current != null) { if (p.playbackState == Player.STATE_IDLE) p.prepare(); p.play() }
    }

    private fun stations(path: String): List<Item> {
        var last: Exception? = null
        for (b in api) {
            try {
                val arr = JSONArray(M3u.fetch(b + path))
                val out = ArrayList<Item>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val u = o.optString("url_resolved").ifEmpty { o.optString("url") }
                    val n = o.optString("name").trim()
                    if (u.isNotEmpty() && n.isNotEmpty()) out.add(Item(n, u, o.optString("tags")))
                }
                return out
            } catch (e: Exception) { last = e }
        }
        throw last ?: IOException("Bağlantı yok")
    }

    private fun loadPath(path: String, title: String) {
        heading.text = "Yükleniyor…"
        Ui.work(this, { stations(path) }) { r, e ->
            if (r != null) set(r, title) else { heading.text = "İnternet/liste hatası: ${e?.message}"; }
        }
    }

    private fun search() = Ui.input(this, "Radyo ara", "örn. Kral, Slow, Power", "") { q ->
        if (q.isNotEmpty()) loadPath("/json/stations/search?name=${URLEncoder.encode(q, "UTF-8")}&order=clickcount&reverse=true&limit=200&hidebroken=true", "Arama: $q")
    }

    private fun m3uUrl() = Ui.input(this, "M3U adresi", "https://…/liste.m3u", "") { u ->
        if (u.isNotEmpty()) { heading.text = "İndiriliyor…"; Ui.work(this, { M3u.parse(M3u.fetch(u)) }) { r, e -> if (r != null) set(r, "M3U listesi") else heading.text = "Hata: ${e?.message}" } }
    }

    private fun m3uFile() = FilePicker.show(this, "M3U dosyası seç", setOf("m3u", "m3u8")) { f: File ->
        set(M3u.parse(f.readText()), f.name)
    }
}
