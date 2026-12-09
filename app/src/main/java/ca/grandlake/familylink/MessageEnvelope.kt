package ca.grandlake.familylink

import android.util.Base64
import org.json.JSONObject
import java.util.UUID

/**
 * Wire format shared by every FamilyLink transport (direct Wi-Fi, relay, and
 * future LoRa gateway). The payload is ciphertext; transports must never receive
 * readable message text.
 */
data class MessageEnvelope(
    val id: String,
    val senderId: String,
    val recipientId: String,
    val createdAt: Long,
    val nonce: ByteArray,
    val ciphertext: ByteArray,
    val version: Int = CURRENT_VERSION
) {
    fun toJson(): String = JSONObject()
        .put("version", version)
        .put("id", id)
        .put("senderId", senderId)
        .put("recipientId", recipientId)
        .put("createdAt", createdAt)
        .put("nonce", Base64.encodeToString(nonce, Base64.NO_WRAP))
        .put("ciphertext", Base64.encodeToString(ciphertext, Base64.NO_WRAP))
        .toString()

    companion object {
        const val CURRENT_VERSION = 1

        fun create(
            senderId: String,
            recipientId: String,
            nonce: ByteArray,
            ciphertext: ByteArray,
            createdAt: Long = System.currentTimeMillis()
        ) = MessageEnvelope(
            id = UUID.randomUUID().toString(),
            senderId = senderId,
            recipientId = recipientId,
            createdAt = createdAt,
            nonce = nonce.copyOf(),
            ciphertext = ciphertext.copyOf()
        )

        fun fromJson(json: String): MessageEnvelope {
            val item = JSONObject(json)
            val version = item.getInt("version")
            require(version == CURRENT_VERSION) { "Unsupported FamilyLink message version: $version" }
            val id = item.getString("id")
            require(runCatching { UUID.fromString(id) }.isSuccess) { "Invalid message ID" }

            return MessageEnvelope(
                id = id,
                senderId = item.getString("senderId"),
                recipientId = item.getString("recipientId"),
                createdAt = item.getLong("createdAt"),
                nonce = Base64.decode(item.getString("nonce"), Base64.DEFAULT),
                ciphertext = Base64.decode(item.getString("ciphertext"), Base64.DEFAULT),
                version = version
            ).also {
                require(it.senderId.isNotBlank() && it.recipientId.isNotBlank()) {
                    "Message sender and recipient are required"
                }
                require(it.nonce.size == 12) { "Invalid AES-GCM nonce" }
                require(it.ciphertext.size >= 16) { "Invalid encrypted message" }
            }
        }
    }
}
