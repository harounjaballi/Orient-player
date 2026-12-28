package com.example.remote

import android.content.Context
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Téléphones autorisés. Le QR code contient un code secret à usage unique, valable quelques minutes ;
 * le téléphone reçoit en échange sa propre clé, qui ne marche qu'après l'accord donné sur la télévision.
 * La télévision ne garde que l'empreinte de cette clé.
 */
class RemotePairing(context: Context) {
    data class Phone(val hash: String, val name: String)

    /** Téléphone qui attend l'accord. [number] est affiché des deux côtés, pour reconnaître le bon appareil. */
    data class Request(val phone: Phone, val number: Int)

    class Reply(val key: String, val number: Int)

    private val prefs = context.getSharedPreferences("orient_remote", Context.MODE_PRIVATE)
    private var code = ""
    private var codeExpiresAt = 0L

    var phones by mutableStateOf(read())
        private set

    var request by mutableStateOf<Request?>(null)
        private set

    /** Nouveau code pour le QR ; l'ancien ne marche plus. */
    @Synchronized
    fun newCode(now: Long = System.currentTimeMillis()): String {
        code = randomText()
        codeExpiresAt = now + CODE_LIFE_MS
        return code
    }

    @Synchronized
    fun cancelCode() {
        code = ""
    }

    /** Demande de connexion : null si le code est faux, déjà utilisé ou périmé. */
    @Synchronized
    fun ask(given: String, name: String, now: Long = System.currentTimeMillis()): Reply? {
        if (code.isEmpty() || now > codeExpiresAt || !same(given, code)) return null
        code = ""
        val key = randomText()
        val cleanName = name.filter { it.isLetterOrDigit() || it in " -_.()" }.trim().take(30).ifEmpty { "Smartphone" }
        val number = 10 + SecureRandom().nextInt(90)
        request = Request(Phone(hash(key), cleanName), number)
        return Reply(key, number)
    }

    /** « Autoriser » sur la télévision. [asked] est la demande affichée : une autre n'est jamais acceptée à sa place. */
    @Synchronized
    fun approve(asked: Request) {
        if (request != asked) return
        save((phones + asked.phone).takeLast(MAX_PHONES))
        request = null
    }

    /** « Refuser », ou aucune réponse. */
    @Synchronized
    fun refuse() {
        request = null
    }

    fun isWaiting(key: String): Boolean = request?.let { same(it.phone.hash, hash(key)) } == true

    fun isAllowed(key: String): Boolean {
        if (key.isEmpty()) return false
        val given = hash(key)
        return phones.any { same(it.hash, given) }
    }

    @Synchronized
    fun forgetAll() = save(emptyList())

    private fun save(list: List<Phone>) {
        phones = list
        prefs.edit().putString("phones", JSONArray(list.map { JSONObject().put("hash", it.hash).put("name", it.name) }).toString()).apply()
    }

    private fun read(): List<Phone> = runCatching {
        val list = JSONArray(prefs.getString("phones", "[]"))
        (0 until list.length()).map { list.getJSONObject(it).run { Phone(getString("hash"), getString("name")) } }
    }.getOrDefault(emptyList())

    private fun randomText() = ByteArray(18).also { SecureRandom().nextBytes(it) }.let { Base64.encodeToString(it, FLAGS) }

    private fun hash(key: String) = Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(key.toByteArray()), FLAGS)

    private fun same(a: String, b: String) = MessageDigest.isEqual(a.toByteArray(), b.toByteArray())

    private companion object {
        const val CODE_LIFE_MS = 5 * 60_000L
        const val MAX_PHONES = 8
        const val FLAGS = Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
    }
}
