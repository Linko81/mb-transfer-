package com.mbtransfer
import androidx.compose.runtime.*
import okhttp3.*
import okio.ByteString
import java.net.*
import java.util.concurrent.*
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/** Local HTTPS proxy on 127.0.0.1:8080 that sends traffic through the tunnel. */
object Receive : WebSocketListener() {
  var status by mutableStateOf("Disconnected"); var ip by mutableStateOf("")
  private var ws: WebSocket? = null
  private var server: ServerSocket? = null
  private lateinit var tunnel: Tunnel
  private val ids = AtomicInteger()
  private class Stream(val socket: Socket) { val io = Executors.newSingleThreadExecutor(); val opened = CompletableFuture<Boolean>() }
  private val streams = ConcurrentHashMap<Int, Stream>()

  fun connect(relay: String, code: String) {
    stop()
    val p = code.trim().uppercase().split("-")
    if (p.size != 2) { status = "Invalid connection code"; return }
    tunnel = Tunnel(p[1]); status = "Waiting for approval"
    ws = OkHttpClient.Builder().pingInterval(20, TimeUnit.SECONDS).build()
      .newWebSocket(Request.Builder().url("$relay?role=recv&id=${p[0]}").build(), this)
  }
  fun stop(reason: String = "Disconnected") {
    ws?.close(1000, null); ws = null; server?.close(); server = null
    streams.keys.toList().forEach(::drop); status = reason; ip = ""
  }
  private fun drop(id: Int) { streams.remove(id)?.let { it.opened.complete(false); it.socket.close(); it.io.shutdown() } }
  private fun listen(w: WebSocket) {
    val s = ServerSocket(8080, 50, InetAddress.getByName("127.0.0.1")); server = s
    thread { while (!s.isClosed) try { val c = s.accept(); thread { serve(w, c) } } catch (_: Exception) {} }
  }
  private fun serve(w: WebSocket, c: Socket) {
    val id = ids.incrementAndGet()
    try {
      val input = c.getInputStream(); val head = StringBuilder()
      while (!head.endsWith("\r\n\r\n") && head.length < 8192) { val x = input.read(); if (x < 0) break; head.append(x.toChar()) }
      val parts = head.lines().first().split(" ")
      require(parts[0] == "CONNECT")
      val st = Stream(c); streams[id] = st
      w.send(tunnel.seal(OPEN, id, parts[1].toByteArray()))
      require(st.opened.get(15, TimeUnit.SECONDS))
      c.getOutputStream().write("HTTP/1.1 200 OK\r\n\r\n".toByteArray())
      val b = ByteArray(16384)
      while (true) {
        val n = input.read(b); if (n < 0) break
        while (w.queueSize() > 4_000_000) Thread.sleep(20)
        w.send(tunnel.seal(DATA, id, b.copyOf(n)))
      }
    } catch (_: Exception) {}
    w.send(tunnel.seal(CLOSE, id)); drop(id); c.close()
  }
  fun test() = thread {
    ip = "Checking…"
    ip = try {
      OkHttpClient.Builder().proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", 8080))).build()
        .newCall(Request.Builder().url("https://api.ipify.org").build()).execute().use { "Public IP: " + it.body!!.string() }
    } catch (e: Exception) { "Test failed: ${e.message}" }
  }
  override fun onMessage(webSocket: WebSocket, text: String) {
    if (webSocket != ws) return
    if (text == "approved") try { listen(webSocket); status = "Connected" } catch (e: Exception) { stop("Port 8080 busy") }
  }
  override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
    if (webSocket != ws) return
    val (type, id, data) = try { tunnel.open(bytes) } catch (e: Exception) { return }
    val s = streams[id] ?: return
    when (type) {
      OPENED -> s.opened.complete(true)
      DATA -> s.io.execute { try { s.socket.getOutputStream().write(data) } catch (_: Exception) { drop(id) } }
      CLOSE -> { s.opened.complete(false); s.io.execute { drop(id) } }
    }
  }
  override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { if (webSocket == ws) stop("Ended: $reason") }
  override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { if (webSocket == ws) stop("Ended: $reason") }
  override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { if (webSocket == ws) stop("Error: ${t.message}") }
}
