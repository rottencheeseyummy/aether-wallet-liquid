package com.aether.wallet.data.orderkuota

import com.aether.wallet.domain.model.OrderKuotaConfig
import com.aether.wallet.domain.model.OrderKuotaMode
import com.aether.wallet.security.SecureHttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.FormBody
import okhttp3.Request
import java.net.URLEncoder

data class QrisMutationItem(
    val amountIdr: Long,
    val issuerReff: String,
    val issuerName: String,
    val buyerName: String,
    val dateString: String,
    val isCredit: Boolean
)

sealed class MutasiFetchResult {
    data class Success(val items: List<QrisMutationItem>, val rawSummary: String) : MutasiFetchResult()
    data class Error(val message: String) : MutasiFetchResult()
}

/**
 * Pure parser for OkeConnect Gateway & OrderKuota v2 QRIS mutation JSON formats.
 * Unit-testable without Android dependencies.
 */
object OrderKuotaMutasiParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun parse(rawJson: String): List<QrisMutationItem> {
        val root = try {
            json.parseToJsonElement(rawJson).jsonObject
        } catch (_: Exception) {
            return emptyList()
        }

        // Locate array of mutations across OkeConnect ("data"), OrderKuota v2 ("qris_history.results"), or flat "results"
        val array: JsonArray = extractMutationArray(root) ?: return emptyList()

        return array.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val rawAmount = obj.firstString("amount", "kredit", "nominal", "jumlah") ?: return@mapNotNull null
            val amountLong = parseIdrAmount(rawAmount) ?: return@mapNotNull null
            if (amountLong <= 0L) return@mapNotNull null

            val typeRaw = obj.firstString("type", "jenis", "status")?.lowercase().orEmpty()
            val isCredit = when {
                typeRaw.contains("debit") || typeRaw == "db" || typeRaw == "out" -> false
                typeRaw.contains("failed") || typeRaw.contains("expired") -> false
                else -> true
            }

            val reff = obj.firstString("issuer_reff", "reference", "rrn", "id", "trx_id")
                ?: "OK-${amountLong}-${obj.firstString("date", "tanggal", "transaction_date").orEmpty().hashCode()}"
            val issuer = obj.firstString("brand_name", "issuer_name", "bank", "provider")
                ?: (obj["brand"] as? JsonObject)?.firstString("name")
                ?: "QRIS"
            val buyer = obj.firstString("buyer_name", "buyer_reff", "keterangan", "note") ?: "QRIS Customer"
            val date = obj.firstString("date", "tanggal", "transaction_date", "created_at") ?: ""

            QrisMutationItem(
                amountIdr = amountLong,
                issuerReff = reff,
                issuerName = issuer,
                buyerName = buyer,
                dateString = date,
                isCredit = isCredit
            )
        }
    }

    private fun extractMutationArray(root: JsonObject): JsonArray? {
        val directData = root["data"]
        if (directData is JsonArray) return directData
        if (directData is JsonObject) {
            (directData["results"] as? JsonArray)?.let { return it }
            (directData["mutations"] as? JsonArray)?.let { return it }
            return JsonArray(listOf(directData))
        }
        val qrisHistory = root["qris_history"] as? JsonObject
        if (qrisHistory != null) {
            (qrisHistory["results"] as? JsonArray)?.let { return it }
        }
        (root["results"] as? JsonArray)?.let { return it }
        return null
    }

    private fun JsonObject.firstString(vararg keys: String): String? {
        for (k in keys) {
            val v: JsonElement? = this[k]
            if (v is JsonPrimitive) {
                val c = v.contentOrNull?.trim()
                if (!c.isNullOrEmpty() && c != "null") return c
            }
        }
        return null
    }

    internal fun parseIdrAmount(raw: String): Long? {
        val cleaned = raw.trim()
            .replace("Rp", "", ignoreCase = true)
            .replace(" ", "")
        // Handle float strings like "50347.00" vs Indonesian thousand dots like "50.347"
        val decimalMatch = Regex("^(\\d+)\\.(\\d{1,2})$").matchEntire(cleaned)
        if (decimalMatch != null) {
            return decimalMatch.groupValues[1].toLongOrNull()
        }
        val digitsOnly = cleaned.replace(".", "").replace(",", "")
        return digitsOnly.toLongOrNull()
    }
}

/**
 * Hardened OrderKuota / OkeConnect QRIS H2H HTTP client.
 * Enforces HTTPS + TLS 1.3 + optional SPKI certificate pinning.
 */
class OrderKuotaClient {

    suspend fun fetchQrisMutations(config: OrderKuotaConfig): MutasiFetchResult = withContext(Dispatchers.IO) {
        try {
            when (config.mode) {
                OrderKuotaMode.OKECONNECT_GATEWAY -> fetchOkeConnectGateway(config)
                OrderKuotaMode.ORDERKUOTA_DIRECT_V2 -> fetchOrderKuotaDirectV2(config)
                OrderKuotaMode.CUSTOM_H2H_BRIDGE -> fetchCustomBridge(config)
            }
        } catch (e: Exception) {
            MutasiFetchResult.Error("Koneksi OrderKuota gagal: ${e.localizedMessage ?: e.javaClass.simpleName}")
        }
    }

    private fun fetchOkeConnectGateway(config: OrderKuotaConfig): MutasiFetchResult {
        val merchant = config.merchantId.trim()
        val apiKey = config.apiKey.trim()
        if (merchant.isBlank() || apiKey.isBlank()) {
            return MutasiFetchResult.Error("Merchant ID dan API Key OkeConnect belum diisi.")
        }
        val encMerchant = URLEncoder.encode(merchant, "UTF-8")
        val encKey = URLEncoder.encode(apiKey, "UTF-8")
        val url = "https://gateway.okeconnect.com/api/mutasi/qris/$encMerchant/$encKey"

        val client = SecureHttpClient.build(url, config.certPinSha256)
        val req = Request.Builder()
            .url(url)
            .get()
            .header("Accept", "application/json")
            .header("User-Agent", "AetherWallet/1.0 (Android; Hardened)")
            .build()

        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                return MutasiFetchResult.Error("OkeConnect HTTP ${resp.code}: periksa Merchant ID / API Key.")
            }
            val items = OrderKuotaMutasiParser.parse(body)
            return MutasiFetchResult.Success(items, "OkeConnect OK · ${items.size} mutasi terbaca")
        }
    }

    private fun fetchOrderKuotaDirectV2(config: OrderKuotaConfig): MutasiFetchResult {
        val username = config.authUsername.trim()
        val token = config.authToken.trim()
        if (username.isBlank() || token.isBlank()) {
            return MutasiFetchResult.Error("Auth Username dan Auth Token OrderKuota belum diisi.")
        }
        // OrderKuota token format is typically "<accountId>:<secretHash>"
        val accountId = token.substringBefore(":").ifBlank { config.merchantId.trim() }
        val url = "https://app.orderkuota.com/api/v2/qris/mutasi/$accountId"

        val form = FormBody.Builder()
            .add("auth_username", username)
            .add("auth_token", token)
            .add("app_version_name", "25.03.11")
            .add("app_version_code", "250311")
            .add("requests[qris_history][jumlah]", "")
            .add("requests[qris_history][jenis]", "kredit")
            .add("requests[qris_history][page]", "1")
            .add("requests[qris_history][keterangan]", "")
            .build()

        val client = SecureHttpClient.build(url, config.certPinSha256)
        val req = Request.Builder()
            .url(url)
            .post(form)
            .header("Accept", "application/json")
            .header("Content-Type", "application/x-www-form-urlencoded")
            .header("User-Agent", "okhttp/4.12.0")
            .build()

        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                return MutasiFetchResult.Error("OrderKuota API v2 HTTP ${resp.code}: cek auth_username / auth_token.")
            }
            val items = OrderKuotaMutasiParser.parse(body)
            return MutasiFetchResult.Success(items, "OrderKuota v2 OK · ${items.size} mutasi")
        }
    }

    private fun fetchCustomBridge(config: OrderKuotaConfig): MutasiFetchResult {
        val url = config.customBridgeUrl.trim()
        if (!url.startsWith("https://", ignoreCase = true)) {
            return MutasiFetchResult.Error("Custom H2H Bridge wajib menggunakan HTTPS (TLS 1.3).")
        }
        val nonce = SecureHttpClient.generateNonce()
        val ts = (System.currentTimeMillis() / 1000L).toString()
        val signature = if (config.apiKey.isNotBlank()) {
            SecureHttpClient.computeHmacSha256(config.apiKey, "$ts:$nonce:$url")
        } else {
            ""
        }

        val client = SecureHttpClient.build(url, config.certPinSha256)
        val req = Request.Builder()
            .url(url)
            .get()
            .header("Accept", "application/json")
            .header("X-Aether-Timestamp", ts)
            .header("X-Aether-Nonce", nonce)
            .apply {
                if (config.merchantId.isNotBlank()) header("X-Merchant-Id", config.merchantId.trim())
                if (config.apiKey.isNotBlank()) header("X-Api-Key", config.apiKey.trim())
                if (signature.isNotBlank()) header("X-Aether-Signature", signature)
            }
            .build()

        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                return MutasiFetchResult.Error("Custom Bridge HTTP ${resp.code}")
            }
            val items = OrderKuotaMutasiParser.parse(body)
            return MutasiFetchResult.Success(items, "Custom Bridge OK · ${items.size} mutasi")
        }
    }
}
