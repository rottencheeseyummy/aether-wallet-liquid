package com.aether.wallet.security

import okhttp3.CertificatePinner
import okhttp3.ConnectionSpec
import okhttp3.OkHttpClient
import okhttp3.TlsVersion
import java.net.URI
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Hardened OkHttp client enforcing TLS 1.3 / Modern TLS 1.2, strict timeouts,
 * optional SPKI SHA-256 Certificate Pinning, and HMAC-SHA256 request signing.
 */
object SecureHttpClient {

    private val modernTlsSpec = ConnectionSpec.Builder(ConnectionSpec.MODERN_TLS)
        .tlsVersions(TlsVersion.TLS_1_3, TlsVersion.TLS_1_2)
        .build()

    fun build(pinnedHostUrl: String? = null, certPinSha256: String = ""): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectionSpecs(listOf(modernTlsSpec))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(true)

        val cleanPin = certPinSha256.trim()
        if (cleanPin.isNotBlank() && !pinnedHostUrl.isNullOrBlank()) {
            try {
                val host = URI(pinnedHostUrl).host
                if (!host.isNullOrBlank()) {
                    val normalizedPin = if (cleanPin.startsWith("sha256/")) cleanPin else "sha256/$cleanPin"
                    val pinner = CertificatePinner.Builder()
                        .add(host, normalizedPin)
                        .build()
                    builder.certificatePinner(pinner)
                }
            } catch (_: Exception) {
                // Invalid URI syntax handled at request validation layer
            }
        }

        return builder.build()
    }

    fun generateNonce(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun computeHmacSha256(secret: String, payload: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return mac.doFinal(payload.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }
}
