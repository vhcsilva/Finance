package app.financas.pluggy

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import app.financas.domain.pluggy.PluggyBill
import app.financas.domain.pluggy.PluggyTx
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

class PluggyException(message: String) : Exception(message)

data class PluggyItemInfo(val id: String, val connectorName: String?, val status: String?, val lastUpdatedAt: String?)

data class PluggyAccount(
    val id: String,
    val itemId: String,
    val name: String,
    /** BANK ou CREDIT. */
    val type: String,
    val subtype: String?,
    val number: String?,
    /** Conta: saldo. Cartão: valor usado (fatura atual). */
    val balanceCents: Long,
    val closeDate: LocalDate? = null,
    val dueDate: LocalDate? = null,
    val creditLimitCents: Long? = null,
    val availableLimitCents: Long? = null,
) {
    val isCard: Boolean get() = type.equals("CREDIT", ignoreCase = true)
}

/** Cliente mínimo da API da Pluggy (https://api.pluggy.ai), sem dependências extras. */
class PluggyClient(private val baseUrl: String = "https://api.pluggy.ai") {

    /** POST /auth → apiKey válida por 2 horas. */
    suspend fun authenticate(clientId: String, clientSecret: String): String {
        val body = JSONObject().put("clientId", clientId.trim()).put("clientSecret", clientSecret.trim()).toString()
        val (code, text) = request("POST", "/auth", apiKey = null, body = body)
        return when (code) {
            in 200..299 -> JSONObject(text).optString("apiKey").ifEmpty { throw PluggyException("Resposta inesperada da Pluggy") }
            400, 401, 403 -> throw PluggyException("Client ID ou Client Secret inválidos")
            else -> throw PluggyException(errorMessage(code, text))
        }
    }

    suspend fun item(apiKey: String, itemId: String): PluggyItemInfo {
        val (code, text) = request("GET", "/items/${enc(itemId)}", apiKey)
        return when (code) {
            in 200..299 -> {
                val o = JSONObject(text)
                PluggyItemInfo(
                    id = o.optString("id", itemId),
                    connectorName = o.optJSONObject("connector")?.optStringOrNull("name"),
                    status = o.optStringOrNull("status"),
                    lastUpdatedAt = o.optStringOrNull("lastUpdatedAt"),
                )
            }
            400, 404 -> throw PluggyException("Item ID não encontrado nesta aplicação")
            401, 403 -> throw PluggyException("Sem permissão para este Item ID")
            else -> throw PluggyException(errorMessage(code, text))
        }
    }

    suspend fun accounts(apiKey: String, itemId: String): List<PluggyAccount> {
        val (code, text) = request("GET", "/accounts?itemId=${enc(itemId)}", apiKey)
        if (code !in 200..299) throw PluggyException(errorMessage(code, text))
        val arr = JSONObject(text).optJSONArray("results") ?: return emptyList()
        return (0 until arr.length()).map { i ->
            val a = arr.getJSONObject(i)
            val credit = a.optJSONObject("creditData")
            PluggyAccount(
                id = a.getString("id"),
                itemId = itemId,
                name = a.optStringOrNull("marketingName") ?: a.optStringOrNull("name") ?: "Conta",
                type = a.optString("type", "BANK"),
                subtype = a.optStringOrNull("subtype"),
                number = a.optStringOrNull("number"),
                balanceCents = cents(a.optDouble("balance", 0.0)),
                closeDate = credit?.optStringOrNull("balanceCloseDate")?.let(::parseDate),
                dueDate = credit?.optStringOrNull("balanceDueDate")?.let(::parseDate),
                creditLimitCents = credit?.takeIf { it.has("creditLimit") && !it.isNull("creditLimit") }?.let { cents(it.optDouble("creditLimit")) },
                availableLimitCents = credit?.takeIf { it.has("availableCreditLimit") && !it.isNull("availableCreditLimit") }?.let { cents(it.optDouble("availableCreditLimit")) },
            )
        }
    }

    /** Transações da conta a partir de [from], seguindo o cursor de GET /v2/transactions. */
    suspend fun transactions(apiKey: String, accountId: String, from: LocalDate): List<PluggyTx> {
        val out = mutableListOf<PluggyTx>()
        var query: String? = "?accountId=${enc(accountId)}&dateFrom=${enc(from.toString() + "T00:00:00.000Z")}"
        var guard = 0
        while (query != null && guard++ < 100) {
            val (code, text) = request("GET", "/v2/transactions$query", apiKey)
            if (code !in 200..299) throw PluggyException(errorMessage(code, text))
            val o = JSONObject(text)
            val arr = o.optJSONArray("results") ?: JSONArray()
            for (i in 0 until arr.length()) out += parseTx(arr.getJSONObject(i))
            query = o.optStringOrNull("next")?.let { if (it.startsWith("?")) it else "?$it" }
        }
        return out
    }

    /** Faturas do cartão (GET /bills, paginado). */
    suspend fun bills(apiKey: String, accountId: String): List<PluggyBill> {
        val out = mutableListOf<PluggyBill>()
        var page = 1
        while (page <= 20) {
            val (code, text) = request("GET", "/bills?accountId=${enc(accountId)}&pageSize=100&page=$page", apiKey)
            if (code == 404 || code == 400) return out // instituição sem o produto de faturas
            if (code !in 200..299) throw PluggyException(errorMessage(code, text))
            val o = JSONObject(text)
            val arr = o.optJSONArray("results") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val b = arr.getJSONObject(i)
                val due = b.optStringOrNull("dueDate")?.let(::parseDate) ?: continue
                out += PluggyBill(
                    id = b.getString("id"),
                    dueDate = due,
                    closeDate = b.optStringOrNull("billClosingDate")?.let(::parseDate),
                    total = cents(b.optDouble("totalAmount", 0.0)),
                )
            }
            if (page >= o.optInt("totalPages", 1)) break
            page++
        }
        return out
    }

    private fun parseTx(t: JSONObject): PluggyTx {
        val meta = t.optJSONObject("creditCardMetadata")
        return PluggyTx(
            id = t.getString("id"),
            description = t.optStringOrNull("description") ?: t.optStringOrNull("descriptionRaw") ?: "Transação",
            amount = cents(t.optDouble("amount", 0.0)),
            type = t.optString("type", ""),
            date = parseDate(t.optString("date")) ?: LocalDate.now(),
            status = t.optStringOrNull("status"),
            category = t.optStringOrNull("category"),
            installmentNumber = meta?.optInt("installmentNumber", 0)?.takeIf { it > 0 },
            totalInstallments = meta?.optInt("totalInstallments", 0)?.takeIf { it > 0 },
            purchaseDate = meta?.optStringOrNull("purchaseDate")?.let(::parseDate),
            billId = meta?.optStringOrNull("billId"),
        )
    }

    private suspend fun request(method: String, path: String, apiKey: String?, body: String? = null): Pair<Int, String> =
        withContext(Dispatchers.IO) {
            val conn = try {
                URL(baseUrl + path).openConnection() as HttpURLConnection
            } catch (e: IOException) {
                throw PluggyException("Endereço da Pluggy inválido")
            }
            try {
                conn.requestMethod = method
                conn.connectTimeout = 15_000
                conn.readTimeout = 30_000
                conn.setRequestProperty("Accept", "application/json")
                if (apiKey != null) conn.setRequestProperty("X-API-KEY", apiKey)
                if (body != null) {
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json")
                    conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                }
                val code = conn.responseCode
                val stream = if (code >= 400) conn.errorStream else conn.inputStream
                code to (stream?.bufferedReader()?.use { it.readText() } ?: "")
            } catch (e: IOException) {
                throw PluggyException("Não foi possível falar com a Pluggy. Verifique a internet.")
            } finally {
                conn.disconnect()
            }
        }

    private fun cents(v: Double): Long = Math.round(v * 100)

    private fun errorMessage(code: Int, text: String): String {
        val msg = runCatching { JSONObject(text).optStringOrNull("message") }.getOrNull()
        return "Erro $code da Pluggy" + (msg?.let { ": $it" } ?: "")
    }

    private fun enc(s: String) = URLEncoder.encode(s.trim(), "UTF-8")

    companion object {
        private val UUID = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")
        fun isItemId(s: String) = UUID.matches(s.trim())

        fun statusLabel(status: String?): String = when (status) {
            "UPDATED" -> "Atualizado"
            "UPDATING" -> "Atualizando"
            "OUTDATED" -> "Desatualizado"
            "LOGIN_ERROR" -> "Erro de login no banco"
            "WAITING_USER_INPUT", "WAITING_USER_ACTION" -> "Aguardando você no Meu Pluggy"
            null -> "Não testado"
            else -> status.lowercase().replaceFirstChar { it.uppercase() }
        }

        fun statusOk(status: String?) = status == "UPDATED" || status == "UPDATING"

        /**
         * Datas da Pluggy vêm em UTC. Meia-noite UTC é tratada como a própria data
         * (é como os bancos informam o dia); outros horários são convertidos para o horário de Brasília.
         */
        fun parseDate(s: String?): LocalDate? {
            if (s.isNullOrBlank()) return null
            if (s.length == 10) return runCatching { LocalDate.parse(s) }.getOrNull()
            return runCatching {
                val instant = Instant.parse(if (s.endsWith("Z") || s.contains('+')) s else s + "Z")
                val utc = instant.atZone(ZoneOffset.UTC)
                if (utc.toLocalTime() == LocalTime.MIDNIGHT) utc.toLocalDate()
                else instant.atZone(ZoneId.of("America/Sao_Paulo")).toLocalDate()
            }.getOrElse { runCatching { LocalDate.parse(s.take(10)) }.getOrNull() }
        }
    }
}
