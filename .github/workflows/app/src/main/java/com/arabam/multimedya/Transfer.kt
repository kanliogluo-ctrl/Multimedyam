package com.arabam.multimedya

import android.content.Context
import android.media.MediaScannerConnection
import android.net.wifi.WifiManager
import android.os.Bundle
import android.os.Environment
import android.view.Gravity
import android.webkit.MimeTypeMap
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.TextView
import fi.iki.elonen.NanoHTTPD
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.net.URL
import java.util.UUID
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection

data class Peer(val alias: String, val ip: String, val port: Int, val protocol: String, val fingerprint: String)

/** LocalSend v2 protokolü: UDP çoklu yayın keşfi (224.0.0.167:53317) + HTTP(S) API. */
class LocalSend(private val ctx: Context, private val ui: (String) -> Unit, private val changed: () -> Unit) {
    companion object { const val PORT = 53317; const val GROUP = "224.0.0.167" }

    val fp = Prefs.deviceId()
    val peers = LinkedHashMap<String, Peer>()
    @Volatile var running = false
    @Volatile var receiving = true
    private var server: Srv? = null
    private var sock: MulticastSocket? = null
    private var lock: WifiManager.MulticastLock? = null
    val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Multimedya")

    private class Sess(val files: Map<String, Pair<String, Long>>, val tokens: Map<String, String>)
    private val sessions = HashMap<String, Sess>()

    fun info(ann: Boolean): JSONObject = JSONObject().put("alias", "Araç Multimedya").put("version", "2.0")
        .put("deviceModel", "YT9213AJ").put("deviceType", "headless").put("fingerprint", fp)
        .put("port", PORT).put("protocol", "http").put("download", false).put("announcement", ann).put("announce", ann)

    fun start() {
        if (running) return
        running = true
        dir.mkdirs()
        try {
            val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            lock = wm.createMulticastLock("arabam").apply { setReferenceCounted(false); acquire() }
        } catch (e: Exception) { }
        try { server = Srv().also { it.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false) } } catch (e: Exception) { ui("Alıcı sunucu başlatılamadı: ${e.message}") }
        Thread { listen() }.start()
    }

    fun stop() {
        running = false
        try { server?.stop() } catch (e: Exception) { }
        try { sock?.close() } catch (e: Exception) { }
        try { lock?.release() } catch (e: Exception) { }
    }

    private fun listen() {
        try {
            val s = MulticastSocket(null)
            s.reuseAddress = true
            s.bind(InetSocketAddress(PORT))
            s.joinGroup(InetAddress.getByName(GROUP))
            sock = s
            announce()
            val buf = ByteArray(8192)
            while (running) {
                val p = DatagramPacket(buf, buf.size)
                s.receive(p)
                handle(String(p.data, 0, p.length, Charsets.UTF_8), p.address.hostAddress)
            }
        } catch (e: Exception) { if (running) ui("Keşif hatası: ${e.message}") }
    }

    fun announce() {
        Thread {
            try {
                val d = info(true).toString().toByteArray()
                repeat(3) { sock?.send(DatagramPacket(d, d.size, InetAddress.getByName(GROUP), PORT)); Thread.sleep(400) }
            } catch (e: Exception) { }
        }.start()
    }

    private fun handle(js: String, ip: String?) {
        try {
            val j = JSONObject(js)
            val f = j.optString("fingerprint")
            if (f.isEmpty() || f == fp || ip == null) return
            val p = Peer(j.optString("alias", "?"), ip, j.optInt("port", PORT), j.optString("protocol", "https"), f)
            val isNew = synchronized(peers) { val n = !peers.containsKey(f); peers[f] = p; n }
            changed()
            if (isNew && (j.optBoolean("announcement") || j.optBoolean("announce"))) Thread { register(p) }.start()
        } catch (e: Exception) { }
    }

    private fun open(p: Peer, path: String): HttpURLConnection {
        val c = URL("${p.protocol}://${p.ip}:${p.port}$path").openConnection() as HttpURLConnection
        if (c is HttpsURLConnection) { c.sslSocketFactory = Net.factory; c.hostnameVerifier = HostnameVerifier { _, _ -> true } }
        c.connectTimeout = 5000; c.readTimeout = 120000
        return c
    }

    private fun register(p: Peer) {
        try {
            val c = open(p, "/api/localsend/v2/register")
            c.requestMethod = "POST"; c.doOutput = true; c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(info(false).toString().toByteArray()) }
            c.responseCode; c.disconnect()
        } catch (e: Exception) { }
    }

    private fun mime(f: File) = MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: "application/octet-stream"

    fun send(p: Peer, f: File) {
        Thread {
            try {
                val fj = JSONObject().put("f0", JSONObject().put("id", "f0").put("fileName", f.name).put("size", f.length()).put("fileType", mime(f)))
                val body = JSONObject().put("info", info(false)).put("files", fj).toString().toByteArray()
                ui("${p.alias}: onay bekleniyor (telefonda kabul et)…")
                val c = open(p, "/api/localsend/v2/prepare-upload")
                c.requestMethod = "POST"; c.doOutput = true; c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body) }
                if (c.responseCode != 200) { ui("Gönderim reddedildi/başarısız (HTTP ${c.responseCode})"); return@Thread }
                val r = JSONObject(c.inputStream.bufferedReader().readText()); c.disconnect()
                val sid = r.getString("sessionId")
                val tk = r.getJSONObject("files").getString("f0")
                val u = open(p, "/api/localsend/v2/upload?sessionId=$sid&fileId=f0&token=$tk")
                u.requestMethod = "POST"; u.doOutput = true
                u.setFixedLengthStreamingMode(f.length())
                u.setRequestProperty("Content-Type", "application/octet-stream")
                FileInputStream(f).use { i ->
                    u.outputStream.use { o ->
                        val buf = ByteArray(65536); var n: Int; var sent = 0L; var lastT = 0L
                        while (true) {
                            n = i.read(buf); if (n <= 0) break
                            o.write(buf, 0, n); sent += n
                            val now = System.currentTimeMillis()
                            if (now - lastT > 1000) { lastT = now; ui("${f.name}: %${if (f.length() > 0) sent * 100 / f.length() else 100}") }
                        }
                    }
                }
                if (u.responseCode == 200) ui("Gönderildi: ${f.name}") else ui("Gönderim hatası (HTTP ${u.responseCode})")
                u.disconnect()
            } catch (e: Exception) { ui("Gönderim hatası: ${e.message}") }
        }.start()
    }

    private fun readBody(s: NanoHTTPD.IHTTPSession): String {
        val len = s.headers["content-length"]?.toIntOrNull() ?: 0
        val buf = ByteArray(len); var off = 0
        while (off < len) { val n = s.inputStream.read(buf, off, len - off); if (n < 0) break; off += n }
        return String(buf, 0, off, Charsets.UTF_8)
    }

    private fun uniqueFile(name: String): File {
        val safe = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifEmpty { "dosya" }
        var f = File(dir, safe); var i = 1
        val base = f.nameWithoutExtension; val ext = f.extension.let { if (it.isEmpty()) "" else ".$it" }
        while (f.exists()) { f = File(dir, "$base ($i)$ext"); i++ }
        return f
    }

    private inner class Srv : NanoHTTPD(PORT) {
        private fun json(o: JSONObject) = NanoHTTPD.newFixedLengthResponse(Response.Status.OK, "application/json", o.toString())
        private fun plain(st: Response.IStatus, t: String = "") = NanoHTTPD.newFixedLengthResponse(st, "text/plain", t)

        override fun serve(s: IHTTPSession): Response {
            return try {
                val u = s.uri
                when {
                    u.endsWith("/info") -> json(info(false))
                    u.endsWith("/register") -> { handle(readBody(s), s.remoteIpAddress); json(info(false)) }
                    u.endsWith("/prepare-upload") -> prepare(s)
                    u.endsWith("/upload") -> upload(s)
                    u.endsWith("/cancel") -> plain(Response.Status.OK)
                    else -> plain(Response.Status.NOT_FOUND, "404")
                }
            } catch (e: Exception) { plain(Response.Status.INTERNAL_ERROR, e.message ?: "hata") }
        }

        private fun prepare(s: IHTTPSession): Response {
            val j = JSONObject(readBody(s))
            if (!receiving) return plain(Response.Status.FORBIDDEN, "Alım kapalı")
            val fl = j.getJSONObject("files")
            val names = HashMap<String, Pair<String, Long>>(); val toks = HashMap<String, String>(); val out = JSONObject()
            val keys = fl.keys()
            while (keys.hasNext()) {
                val id = keys.next(); val o = fl.getJSONObject(id)
                names[id] = Pair(o.optString("fileName", "dosya"), o.optLong("size"))
                val t = UUID.randomUUID().toString(); toks[id] = t; out.put(id, t)
            }
            val sid = UUID.randomUUID().toString()
            sessions[sid] = Sess(names, toks)
            ui("Gelen: ${names.size} dosya — ${j.optJSONObject("info")?.optString("alias") ?: "?"}")
            return json(JSONObject().put("sessionId", sid).put("files", out))
        }

        private fun upload(s: IHTTPSession): Response {
            val p = s.parms
            val sid = p["sessionId"] ?: return plain(Response.Status.FORBIDDEN)
            val id = p["fileId"] ?: return plain(Response.Status.FORBIDDEN)
            val sess = sessions[sid] ?: return plain(Response.Status.FORBIDDEN)
            if (sess.tokens[id] != p["token"]) return plain(Response.Status.FORBIDDEN)
            val name = sess.files[id]?.first ?: return plain(Response.Status.FORBIDDEN)
            val len = s.headers["content-length"]?.toLongOrNull() ?: 0L
            dir.mkdirs()
            val dest = uniqueFile(name)
            FileOutputStream(dest).use { o ->
                val buf = ByteArray(65536); var left = len
                while (left > 0) {
                    val n = s.inputStream.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                    if (n < 0) break
                    o.write(buf, 0, n); left -= n
                }
            }
            MediaScannerConnection.scanFile(ctx, arrayOf(dest.path), null, null)
            ui("Alındı: ${dest.name}  (Download/Multimedya)")
            return plain(Response.Status.OK)
        }
    }
}

class TransferActivity : BaseActivity() {
    private lateinit var ls: LocalSend
    private lateinit var log: TextView
    private lateinit var scroll: ScrollView
    private lateinit var ad: ItemAdapter<Peer>
    private var sel: Peer? = null

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val c = setup("Dosya Aktarımı (LocalSend uyumlu)")
        ls = LocalSend(this, { m -> runOnUiThread { addLog(m) } }, { runOnUiThread { refreshPeers() } })

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        c.addView(row, Ui.lp(-1, 0, 1f))

        val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = Ui.glass(); setPadding(Ui.u(1.5f), Ui.u(1.5f), Ui.u(1.5f), Ui.u(1.5f)) }
        left.addView(Ui.txt(this, "YAKINDAKİ CİHAZLAR", 2.6f, Ui.ACCENT, true))
        val lv = ListView(this); Ui.styleList(lv)
        ad = ItemAdapter(this, emptyList(), { it.alias }, { "${it.ip}  ${it.protocol}" }, { it.fingerprint == sel?.fingerprint })
        lv.adapter = ad
        lv.setOnItemClickListener { _, _, pos, _ -> sel = ad.items[pos]; ad.notifyDataSetChanged() }
        left.addView(lv, Ui.lp(-1, 0, 1f))
        left.addView(Ui.btn(this, "Yenile / Ara", 3f, true) { synchronized(ls.peers) { ls.peers.clear() }; refreshPeers(); ls.announce() }, Ui.lp(-1, -2, 0f, 0.3f))
        row.addView(left, Ui.lp(0, -1, 4f, 0.6f))

        val right = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = Ui.glass(); setPadding(Ui.u(2f), Ui.u(1.5f), Ui.u(2f), Ui.u(1.5f)) }
        right.addView(Ui.txt(this, "Bu cihaz: Araç Multimedya — ${myIp()}", 3f, Ui.WHITE, true))
        right.addView(Ui.txt(this, "Telefonda LocalSend aç, aynı Wi-Fi'de bu cihazı seç ve gönder. Alınanlar: Download/Multimedya", 2.4f, Ui.DIM))
        val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        r.addView(Ui.btn(this, "Alma: AÇIK", 3f, true) { t -> ls.receiving = !ls.receiving; t.text = if (ls.receiving) "Alma: AÇIK" else "Alma: KAPALI" }, Ui.lp(0, -2, 1f, 0.4f))
        r.addView(Ui.btn(this, "Dosya seç ve gönder", 3f) { pickAndSend() }, Ui.lp(0, -2, 1.6f, 0.4f))
        right.addView(r, Ui.lp(-1, -2, 0f, 0.5f))
        log = Ui.txt(this, "", 2.6f, Ui.WHITE).apply { setPadding(Ui.u(1f), Ui.u(1f), Ui.u(1f), Ui.u(1f)) }
        scroll = ScrollView(this).apply { background = Ui.glass(1.5f, 0x33000000) }
        scroll.addView(log)
        right.addView(scroll, Ui.lp(-1, 0, 1f))
        row.addView(right, Ui.lp(0, -1, 6f, 0.6f))

        ls.start()
        addLog("Hazır. Cihaz aranıyor…")
    }

    override fun onDestroy() { ls.stop(); super.onDestroy() }

    private fun pickAndSend() {
        val p = sel ?: run { Ui.toast(this, "Önce soldan bir cihaz seç"); return }
        FilePicker.show(this, "Gönderilecek dosya", null) { f -> ls.send(p, f) }
    }

    private fun refreshPeers() { synchronized(ls.peers) { ad.items = ls.peers.values.toList() }; ad.notifyDataSetChanged() }
    private fun addLog(m: String) { log.append(m + "\n"); scroll.post { scroll.fullScroll(android.view.View.FOCUS_DOWN) } }

    private fun myIp(): String {
        try {
            for (ni in NetworkInterface.getNetworkInterfaces().toList())
                for (ia in ni.inetAddresses.toList()) if (!ia.isLoopbackAddress && ia is Inet4Address) return ia.hostAddress ?: "?"
        } catch (e: Exception) { }
        return "Wi-Fi bağlı değil"
    }
}
