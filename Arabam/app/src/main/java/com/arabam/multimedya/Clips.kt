package com.arabam.multimedya

import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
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

class ClipsActivity : BaseActivity() {
    private lateinit var exo: ExoPlayer
    private var clips: List<Item> = emptyList()
    private lateinit var adapter: ItemAdapter<Item>
    private lateinit var left: LinearLayout
    private lateinit var status: TextView
    private lateinit var guard: MoveGuard
    private var cur = -1

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val c = setup("Video Klipler")
        exo = VideoKit.player(this)
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        c.addView(row, Ui.lp(-1, 0, 1f))

        left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = Ui.glass(); setPadding(Ui.u(1.5f), Ui.u(1.5f), Ui.u(1.5f), Ui.u(1.5f)) }
        val r1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        r1.addView(Ui.btn(this, "Yenile", 2.8f, true) { scan() }, Ui.lp(0, -2, 1f, 0.3f))
        r1.addView(Ui.btn(this, "Dosya aç", 2.8f) { FilePicker.show(this@ClipsActivity, "Video seç", setOf("mp4", "mkv", "avi", "mov", "webm", "ts", "m4v", "3gp", "flv")) { f: File -> playSingle(f) } }, Ui.lp(0, -2, 1f, 0.3f))
        r1.addView(Ui.btn(this, "Tam ekran", 2.8f) { left.visibility = if (left.visibility == View.VISIBLE) View.GONE else View.VISIBLE }, Ui.lp(0, -2, 1.2f, 0.3f))
        left.addView(r1, Ui.lp(-1, -2))
        status = Ui.txt(this, "", 2.5f, Ui.ACCENT).apply { setPadding(Ui.u(1f), Ui.u(1f), 0, Ui.u(0.5f)) }
        left.addView(status)
        val lv = ListView(this); Ui.styleList(lv)
        adapter = ItemAdapter(this, clips, { it.name }, { it.group }, { clips.indexOf(it) == cur })
        lv.adapter = adapter
        lv.setOnItemClickListener { _, _, pos, _ -> playList(pos) }
        left.addView(lv, Ui.lp(-1, 0, 1f))
        row.addView(left, Ui.lp(0, -1, 3.5f, 0.6f))

        val frame = FrameLayout(this).apply { background = Ui.glass(2f, 0xFF000000.toInt()) }
        val pv = PlayerView(this).apply { player = exo; setBackgroundColor(Color.BLACK) }
        frame.addView(pv, FrameLayout.LayoutParams(-1, -1))
        val lockTv = Ui.txt(this, "Araç hareket halinde — video durduruldu", 3.4f, Ui.WHITE, true).apply {
            gravity = Gravity.CENTER; setBackgroundColor(0xF0000000.toInt()); visibility = View.GONE; isClickable = true
        }
        frame.addView(lockTv, FrameLayout.LayoutParams(-1, -1))
        guard = MoveGuard({ exo }, lockTv)
        row.addView(frame, Ui.lp(0, -1, 6.5f, 0.6f))

        exo.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) { status.text = "Oynatma hatası: ${error.errorCodeName}" }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) { cur = exo.currentMediaItemIndex; adapter.notifyDataSetChanged() }
        })
        scan()
    }

    override fun onPermsDone() { scan() }
    override fun onResume() { super.onResume(); guard.start() }
    override fun onPause() { guard.stop(); super.onPause() }
    override fun onStop() { exo.pause(); super.onStop() }
    override fun onDestroy() { exo.release(); super.onDestroy() }

    private fun scan() {
        Ui.work(this, {
            val out = ArrayList<Item>()
            val proj = arrayOf(MediaStore.Video.Media.DISPLAY_NAME, MediaStore.Video.Media.DATA)
            contentResolver.query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, proj, null, null, "${MediaStore.Video.Media.DISPLAY_NAME} COLLATE NOCASE")?.use { cu ->
                while (cu.moveToNext()) {
                    val p = cu.getString(1) ?: continue
                    out.add(Item(cu.getString(0) ?: File(p).name, Uri.fromFile(File(p)).toString(), File(p).parentFile?.name ?: ""))
                }
            }
            out
        }) { r, e ->
            if (r != null) { clips = r; adapter.items = r; adapter.notifyDataSetChanged(); status.text = "${r.size} video bulundu" }
            else status.text = "Tarama hatası: ${e?.message}"
        }
    }

    private fun playList(pos: Int) {
        exo.setMediaItems(clips.map { MediaItem.fromUri(it.url) }, pos, 0L)
        exo.prepare(); exo.play(); cur = pos; adapter.notifyDataSetChanged(); guard.recheck()
    }

    private fun playSingle(f: File) {
        exo.setMediaItem(MediaItem.fromUri(Uri.fromFile(f))); exo.prepare(); exo.play(); cur = -1; status.text = f.name; guard.recheck()
    }
}
