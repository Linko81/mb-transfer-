package com.mbtransfer
import okio.ByteString
import okio.ByteString.Companion.toByteString
import java.nio.ByteBuffer
import java.security.*
import javax.crypto.Cipher
import javax.crypto.spec.*

const val OPEN = 1; const val DATA = 2; const val CLOSE = 3; const val OPENED = 4

/** AES-256-GCM between the two phones; the relay never gets the secret. */
class Tunnel(secret: String) {
  private val key = SecretKeySpec(MessageDigest.getInstance("SHA-256").digest(secret.toByteArray()), "AES")
  private val rnd = SecureRandom()
  private fun cipher(mode: Int, iv: ByteArray) =
    Cipher.getInstance("AES/GCM/NoPadding").apply { init(mode, key, GCMParameterSpec(128, iv)) }
  fun seal(type: Int, id: Int, data: ByteArray = ByteArray(0)): ByteString {
    val iv = ByteArray(12).also(rnd::nextBytes)
    val plain = ByteBuffer.allocate(5 + data.size).put(type.toByte()).putInt(id).put(data).array()
    return (iv + cipher(Cipher.ENCRYPT_MODE, iv).doFinal(plain)).toByteString()
  }
  fun open(m: ByteString): Triple<Int, Int, ByteArray> {
    val a = m.toByteArray()
    val p = cipher(Cipher.DECRYPT_MODE, a.copyOf(12)).doFinal(a, 12, a.size - 12)
    return Triple(p[0].toInt(), ByteBuffer.wrap(p, 1, 4).int, p.copyOfRange(5, p.size))
  }
}
