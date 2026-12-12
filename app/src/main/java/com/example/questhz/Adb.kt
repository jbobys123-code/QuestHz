package com.example.questhz

import android.content.Context
import android.os.Build
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.math.BigInteger
import java.security.*
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date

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
            val name = X500Name("CN=QuestHz")
            val now = System.currentTimeMillis()
            val builder = JcaX509v3CertificateBuilder(name, BigInteger.valueOf(now),
                Date(now - 86_400_000L), Date(now + 3650L * 86_400_000L), name, pair.public)
            key = pair.private
            cert = JcaX509CertificateConverter().getCertificate(
                builder.build(JcaContentSignerBuilder("SHA256withRSA").build(key)))
            k.writeBytes(key.encoded)
            c.writeBytes(cert.encoded)
        }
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
