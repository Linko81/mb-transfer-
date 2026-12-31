package com.mbtransfer
import android.net.*
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    val cm = getSystemService(ConnectivityManager::class.java)
    // stop sharing if the chosen network goes away or changes
    var shared: Network? = null
    cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
      override fun onAvailable(n: Network) { if (Share.code.isNotEmpty() && n != shared) Share.stop("Network changed") }
      override fun onLost(n: Network) { if (n == shared) Share.stop("Network lost") }
    })
    setContent {
      val colors = if (isSystemInDarkTheme()) darkColorScheme(primary = Color(0xFF5DDC8B))
        else lightColorScheme(primary = Color(0xFF0B8A43), background = Color.White, surface = Color.White)
      MaterialTheme(colorScheme = colors) { Surface(Modifier.fillMaxSize()) {
        var tab by remember { mutableStateOf(0) }
        var relay by remember { mutableStateOf("wss://YOUR-DOMAIN") }
        var wifi by remember { mutableStateOf(false) }
        var mb by remember { mutableStateOf("100") }
        var join by remember { mutableStateOf("") }
        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text("MB TRANSFER", style = MaterialTheme.typography.headlineMedium, color = colors.primary)
          Text("Share Internet. Anywhere. Anytime.")
          TabRow(tab) { listOf("Share", "Receive").forEachIndexed { i, t -> Tab(tab == i, { tab = i }, text = { Text(t) }) } }
          OutlinedTextField(relay, { relay = it.trim() }, label = { Text("Relay server") }, modifier = Modifier.fillMaxWidth())
          if (tab == 0) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              FilterChip(!wifi, { wifi = false }, { Text("Mobile data") })
              FilterChip(wifi, { wifi = true }, { Text("Wi-Fi") })
            }
            if (!wifi) {
              Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("100", "250", "500", "1024", "2048").forEach { FilterChip(mb == it, { mb = it }, { Text("$it MB") }) }
              }
              OutlinedTextField(mb, { mb = it.filter(Char::isDigit).take(6) }, label = { Text("Custom limit (MB)") })
            }
            Button({
              val n = cm.activeNetwork
              val ok = n != null && cm.getNetworkCapabilities(n)?.hasTransport(if (wifi) NetworkCapabilities.TRANSPORT_WIFI else NetworkCapabilities.TRANSPORT_CELLULAR) == true
              val limit = if (wifi) 0L else (mb.toLongOrNull() ?: 0L) * 1048576
              if (!ok) Share.status = "Turn on the selected network (and turn off other VPNs)"
              else if (!wifi && limit == 0L) Share.status = "Enter a data limit"
              else if (relay.startsWith("wss://")) { shared = n; Share.start(relay, n!!, limit) }
              else Share.status = "Relay must start with wss://"
            }, Modifier.fillMaxWidth()) { Text("Start sharing") }
            Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) {
              Text(Share.status)
              SelectionContainer { Text(Share.code, style = MaterialTheme.typography.titleLarge) }
              Text("Used: %.2f MB".format(Share.used / 1048576.0))
              if (Share.pending) Row { Button({ Share.approve(true) }) { Text("Approve") }; TextButton({ Share.approve(false) }) { Text("Reject") } }
              if (Share.code.isNotEmpty()) Row { TextButton({ Share.revoke() }) { Text("Disconnect friend") }; TextButton({ Share.stop() }) { Text("Stop") } }
            } }
          } else {
            OutlinedTextField(join, { join = it }, label = { Text("Connection code") }, modifier = Modifier.fillMaxWidth())
            Button({ if (relay.startsWith("wss://")) Receive.connect(relay, join) else Receive.status = "Relay must start with wss://" }, Modifier.fillMaxWidth()) { Text("Request connection") }
            Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) {
              Text(Receive.status); Text(Receive.ip)
              if (Receive.status == "Connected") Button({ Receive.test() }) { Text("Test connection") }
              TextButton({ Receive.stop() }) { Text("Disconnect") }
            } }
          }
        }
      } }
    }
  }
}
