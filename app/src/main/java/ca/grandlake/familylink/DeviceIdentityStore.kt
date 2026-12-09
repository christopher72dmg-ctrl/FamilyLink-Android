package ca.grandlake.familylink

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.ECGenParameterSpec

/**
 * A stable identity for this installation.
 *
 * The private key never leaves Android Keystore. The public key can later be
 * shared during QR pairing so another FamilyLink device can verify this phone.
 */
data class FamilyDeviceIdentity(
    val deviceId: String,
    val displayName: String,
    val publicKeyBase64: String
)

class DeviceIdentityStore(context: Context) {
    private val preferences = context.getSharedPreferences(
        "familylink_device_identity",
        Context.MODE_PRIVATE
    )
    private val keyAlias = "familylink_device_signing_key"

    @Synchronized
    fun getOrCreate(displayName: String? = null): FamilyDeviceIdentity {
        val keyPair = getOrCreateKeyPair()
        val publicKeyBytes = keyPair.public.encoded
        val deviceId = MessageDigest.getInstance("SHA-256")
            .digest(publicKeyBytes)
            .take(16)
            .joinToString("") { "%02x".format(it) }

        val savedName = preferences.getString("display_name", null)
        val chosenName = displayName?.trim()?.takeIf { it.isNotEmpty() }
            ?: savedName?.takeIf { it.isNotEmpty() }
            ?: "My FamilyLink"

        if (chosenName != savedName) {
            preferences.edit().putString("display_name", chosenName).apply()
        }

        return FamilyDeviceIdentity(
            deviceId = deviceId,
            displayName = chosenName,
            publicKeyBase64 = Base64.encodeToString(publicKeyBytes, Base64.NO_WRAP)
        )
    }

    /** Signs pairing data without exposing the private key. */
    @Synchronized
    fun sign(data: ByteArray): ByteArray {
        val keyPair = getOrCreateKeyPair()
        return Signature.getInstance("SHA256withECDSA").run {
            initSign(keyPair.private)
            update(data)
            sign()
        }
    }

    private fun getOrCreateKeyPair(): KeyPair {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existingPrivateKey = keyStore.getKey(keyAlias, null) as? java.security.PrivateKey
        val existingCertificate = keyStore.getCertificate(keyAlias)

        if (existingPrivateKey != null && existingCertificate != null) {
            return KeyPair(existingCertificate.publicKey, existingPrivateKey)
        }

        val generator = KeyPairGenerator.getInstance("EC", "AndroidKeyStore")
        generator.initialize(
            KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
            )
                .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                .setDigests(KeyProperties.DIGEST_SHA256)
                .build()
        )
        return generator.generateKeyPair()
    }
}
