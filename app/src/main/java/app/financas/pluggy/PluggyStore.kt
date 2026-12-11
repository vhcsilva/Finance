package app.financas.pluggy

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import java.time.LocalDate
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Uma conexão feita no Meu Pluggy (um banco). O nome e o status vêm do último teste. */
data class PluggyItem(val id: String, val name: String? = null, val status: String? = null)

data class PluggySettings(
    val clientId: String = "",
    val clientSecret: String = "",
    val items: List<PluggyItem> = emptyList(),
    /** Quando o último teste deu certo (epoch millis). */
    val lastTestOk: Long? = null,
    /** Última sincronização bem-sucedida (epoch millis). */
    val lastSyncAt: Long? = null,
    /** Conta da Pluggy → data da transação mais recente já trazida. */
    val syncedUntil: Map<String, LocalDate> = emptyMap(),
) {
    val configured: Boolean get() = clientId.isNotBlank() && clientSecret.isNotBlank()
}

/**
 * Guarda as credenciais da Pluggy criptografadas com uma chave do Android Keystore,
 * que nunca sai do aparelho. O arquivo fica fora do backup do Android (ver data_extraction_rules).
 */
class PluggyStore(context: Context) {
    private val sp = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<PluggySettings> = _settings.asStateFlow()

    fun save(settings: PluggySettings) {
        _settings.value = settings
        val json = JSONObject()
            .put("clientId", settings.clientId)
            .put("clientSecret", settings.clientSecret)
            .put("items", JSONArray().apply {
                settings.items.forEach { put(JSONObject().put("id", it.id).put("name", it.name).put("status", it.status)) }
            })
            .put("lastTestOk", settings.lastTestOk ?: -1L)
            .put("lastSyncAt", settings.lastSyncAt ?: -1L)
            .put("syncedUntil", JSONObject().apply { settings.syncedUntil.forEach { (k, v) -> put(k, v.toString()) } })
        sp.edit().putString(K_DATA, Crypto.encrypt(json.toString())).apply()
    }

    fun update(transform: (PluggySettings) -> PluggySettings) = save(transform(_settings.value))

    fun clear() {
        _settings.value = PluggySettings()
        sp.edit().clear().apply()
    }

    private fun load(): PluggySettings {
        val raw = sp.getString(K_DATA, null) ?: return PluggySettings()
        val text = Crypto.decrypt(raw) ?: return PluggySettings() // chave perdida (ex.: app reinstalado)
        return runCatching {
            val o = JSONObject(text)
            val arr = o.optJSONArray("items") ?: JSONArray()
            PluggySettings(
                clientId = o.optString("clientId"),
                clientSecret = o.optString("clientSecret"),
                items = (0 until arr.length()).map { i ->
                    val obj = arr.getJSONObject(i)
                    PluggyItem(obj.getString("id"), obj.optStringOrNull("name"), obj.optStringOrNull("status"))
                },
                lastTestOk = o.optLong("lastTestOk", -1L).takeIf { it >= 0 },
                lastSyncAt = o.optLong("lastSyncAt", -1L).takeIf { it >= 0 },
                syncedUntil = o.optJSONObject("syncedUntil")?.let { m ->
                    m.keys().asSequence().mapNotNull { k -> runCatching { k to LocalDate.parse(m.getString(k)) }.getOrNull() }.toMap()
                }.orEmpty(),
            )
        }.getOrDefault(PluggySettings())
    }

    private companion object {
        const val FILE = "pluggy"
        const val K_DATA = "data"
    }
}

internal fun JSONObject.optStringOrNull(name: String): String? =
    if (isNull(name)) null else optString(name).takeIf { it.isNotEmpty() }

private object Crypto {
    private const val ALIAS = "financas_pluggy"
    private const val TRANSFORM = "AES/GCM/NoPadding"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val out = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return b64(cipher.iv) + ":" + b64(out)
    }

    fun decrypt(stored: String): String? = runCatching {
        val (iv, data) = stored.split(':', limit = 2)
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, unb64(iv)))
        String(cipher.doFinal(unb64(data)), Charsets.UTF_8)
    }.getOrNull()

    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
    private fun unb64(s: String) = Base64.decode(s, Base64.NO_WRAP)
}
