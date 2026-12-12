package com.example.questhz

import android.content.Context
import android.os.Build
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import java.io.File
import java.security.*
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec

class Adb(context: Context) : AbsAdbConnectionManager() {
    private val key: PrivateKey
    private val cert: Certificate

    init {
        setApi(Build.VERSION.SDK_INT)
        val k = File(context.filesDir, "adb.key")
        val c = File(context.filesDir, "adb.cert")
        if (k.exists() && c.exists()) {
            key = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(k.readBytes()))
            cert = c.inputStream().use { CertificateFactory.getInstance("X.509").generateCertificate(it) }
        } else {
            val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
            key = pair.private
            cert = CertificateFactory.getInstance("X.509")
                .generateCertificate(selfSigned(pair).inputStream())
            k.writeBytes(key.encoded)
            c.writeBytes(cert.encoded)
        }
    }

    /** Minimal self-signed X.509 certificate, DER encoded. No extra library needed. */
    private fun selfSigned(pair: KeyPair): ByteArray {
        fun der(tag: Int, vararg parts: ByteArray): ByteArray {
            val body = parts.fold(ByteArray(0)) { all, part -> all + part }
            val n = body.size
            val length = when {
                n < 128 -> byteArrayOf(n.toByte())
                n < 256 -> byteArrayOf(0x81.toByte(), n.toByte())
                else -> byteArrayOf(0x82.toByte(), (n shr 8).toByte(), n.toByte())
            }
            return byteArrayOf(tag.toByte()) + length + body
        }
        fun hex(h: String) = h.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val algorithm = hex("300d06092a864886f70d01010b0500") // SHA256withRSA
        val name = der(0x30, der(0x31, der(0x30, hex("0603550403"), der(0x0C, "QuestHz".toByteArray()))))
        val validity = der(0x30, der(0x17, "200101000000Z".toByteArray()), der(0x17, "491231235959Z".toByteArray()))
        val body = der(0x30, hex("020101"), algorithm, name, validity, name, pair.public.encoded)
        val signature = Signature.getInstance("SHA256withRSA").run {
            initSign(pair.private); update(body); sign()
        }
        return der(0x30, body, algorithm, der(0x03, byteArrayOf(0), signature))
    }

    override fun getPrivateKey() = key
    override fun getCertificate() = cert
    override fun getDeviceName() = "QuestHz"

    /** Runs a shell command and returns its output (errors included). */
    fun shell(command: String): String {
        val end = "__END__"
        openStream("shell:$command 2>&1; echo $end").use { stream ->
            val out = StringBuilder()
            val input = stream.openInputStream()
            val buf = ByteArray(1024)
            try {
                while (!out.contains(end)) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.append(String(buf, 0, n))
                }
            } catch (e: java.io.IOException) {
                if (!out.contains(end)) throw e
            }
            check(out.contains(end)) { "Connection closed before the command finished" }
            return out.toString().substringBefore(end).trim()
        }
    }
}
