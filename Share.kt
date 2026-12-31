package com.mbtransfer
import android.net.Network
import androidx.compose.runtime.*
import okhttp3.*
import okio.ByteString
import java.net.*
import java.util.concurrent.*
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

/** Gateway on the sharing phone. */
object Share : WebSocketListener() {
  var status by mutableStateOf("Stopped"); var pending by mutableStateOf(false)
  var used by mutableStateOf(0L); var code by mutableStateOf("")
  private class Stream { val socket = Socket(); val io = Executors.newSingleThreadExecutor() }
  private val streams = ConcurrentHashMap<Int, Stream>()
  private val count = AtomicLong()
  private var ws: WebSocket? = null
  private var limit = 0L
  private lateinit var net: Network
  private lateinit var tunnel: Tunnel

  fun start(relay: String, network: Network, limitBytes: Long) {
    stop()
    fun rand(n: Int) = java.security.SecureRandom().let { r -> (1..n).map { "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"[r.nextInt(32)] }.joinToString("") }
    val id = rand(8); val secret = rand(16)
    net = network; limit = limitBytes; tunnel = Tunnel(secret); code = "$id-$secret"
    count.set(0); used = 0; status = "Waiting for a friend"
    ws = OkHttpClient.Builder().pingInterval(20, TimeUnit.SECONDS).build()
      .newWebSocket(Request.Builder().url("$relay?role=share&id=$id").build(), this)
  }
  fun approve(ok: Boolean) { pending = false; ws?.send(if (ok) "approve" else "reject"); if (ok) status = "Connected: 1 device" }
  fun revoke() { ws?.send("kick"); closeAll(); status = "Waiting for a friend" }
  fun stop(reason: String = "Stopped") {
    ws?.close(1000, null); ws = null; closeAll(); pending = false; code = ""; status = reason
  }
  private fun closeAll() = streams.keys.toList().forEach(::drop)
  private fun drop(id: Int) { streams.remove(id)?.let { it.socket.close(); it.io.shutdown() } }
  private fun meter(n: Int): Boolean {
    used = count.addAndGet(n.toLong())
    if (limit > 0 && used >= limit) { stop("Data limit reached"); return false }
    return true
  }
  override fun onMessage(webSocket: WebSocket, text: String) {
    if (webSocket != ws) return
    if (text == "join") pending = true
    if (text == "left") { closeAll(); pending = false; status = "Waiting for a friend" }
  }
  override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
    if (webSocket != ws) return
    val (type, id, data) = try { tunnel.open(bytes) } catch (e: Exception) { return }
    when (type) {
      OPEN -> {
        if (streams.size >= 32) { webSocket.send(tunnel.seal(CLOSE, id)); return }
        val s = Stream(); streams[id] = s
        s.io.execute {
          try {
            val target = String(data); val port = target.substringAfterLast(':').toInt()
            val ip = net.getAllByName(target.substringBeforeLast(':')).first()
            // never expose the owner's router or LAN
            require(port == 443 && ip is Inet4Address && !ip.isSiteLocalAddress && !ip.isLoopbackAddress && !ip.isLinkLocalAddress && !ip.isAnyLocalAddress)
            net.bindSocket(s.socket); s.socket.connect(InetSocketAddress(ip, port), 10000)
            webSocket.send(tunnel.seal(OPENED, id))
            thread {
              try {
                val b = ByteArray(16384); val input = s.socket.getInputStream()
                while (true) {
                  val n = input.read(b); if (n < 0 || !meter(n)) break
                  while (webSocket.queueSize() > 4_000_000) Thread.sleep(20)
                  webSocket.send(tunnel.seal(DATA, id, b.copyOf(n)))
                }
              } catch (_: Exception) {}
              webSocket.send(tunnel.seal(CLOSE, id)); drop(id)
            }
          } catch (e: Exception) { webSocket.send(tunnel.seal(CLOSE, id)); drop(id) }
        }
      }
      DATA -> streams[id]?.let { s -> if (meter(data.size)) s.io.execute {
        try { s.socket.getOutputStream().write(data) } catch (_: Exception) { drop(id) } } }
      CLOSE -> streams[id]?.let { s -> s.io.execute { drop(id) } }
    }
  }
  override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { if (webSocket == ws) stop("Relay closed") }
  override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { if (webSocket == ws) stop("Error: ${t.message}") }
}
