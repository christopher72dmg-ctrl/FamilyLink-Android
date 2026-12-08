package ca.grandlake.familylink

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class FamilyMessage(val body: String, val createdAt: Long, val person: String = "Mom")

class LocalMessageStore(context: Context) {
    private val file = File(context.filesDir, "family_messages.enc")
    private val alias = "familylink_local_message_key"

    fun load(): List<FamilyMessage> = runCatching {
        if (!file.exists()) return emptyList()
        val packed = Base64.decode(file.readText(), Base64.NO_WRAP)
        require(packed.size > 12) { "Invalid encrypted message file" }
        val iv = packed.copyOfRange(0, 12)
        val encrypted = packed.copyOfRange(12, packed.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        val json = JSONArray(String(cipher.doFinal(encrypted), Charsets.UTF_8))
        buildList {
            for (i in 0 until json.length()) {
                val item = json.getJSONObject(i)
                add(FamilyMessage(
                    item.getString("body"),
                    item.getLong("createdAt"),
                    item.optString("person", "Mom")
                ))
            }
        }
    }.getOrDefault(emptyList())

    fun save(messages: List<FamilyMessage>) {
        val json = JSONArray()
        messages.forEach { message ->
            json.put(JSONObject()
                .put("body", message.body)
                .put("createdAt", message.createdAt)
                .put("person", message.person))
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(json.toString().toByteArray(Charsets.UTF_8))
        val packed = cipher.iv + encrypted
        file.writeText(Base64.encodeToString(packed, Base64.NO_WRAP))
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = keyStore.getKey(alias, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }
}
