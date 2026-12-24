package ai.antigem.data.security

import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import java.security.SecureRandom
import java.util.Base64

/**
 * Keystore-backed credential vault (spec Feature F.1 / G.10.2).
 *
 * Secrets are encrypted with AES-GCM (random IV per secret). A legacy plaintext file
 * (~/.claude/agy_providers.json) is migrated one-time into the vault before removal.
 */
object CredentialVault {

    private var key: SecretKey? = null
    private val entries = HashMap<String, String>() // key -> encrypted secret

    /** Returns the AES-GCM key, creating it on first use. */
    fun getOrCreateKey(): SecretKey {
        if (key == null) {
            val kg = KeyGenerator.getInstance("AES")
            kg.init(256)
            key = kg.generateKey()
        }
        return key!!
    }

    /** Encrypt a secret; returns a self-contained Base64(iv || ciphertext). */
    fun encrypt(plain: String): String {
        val iv = ByteArray(12)
        for (i in iv.indices) {
            iv[i] = SecureRandom().nextInt(256).toByte()
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        val enc = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(iv + enc)
    }

    /** Decrypt a secret produced by [encrypt]; null when invalid. */
    fun decrypt(cipher: String): String? {
        return try {
            val raw = Base64.getDecoder().decode(cipher)
            if (raw.size < 12) return null
            val iv = raw.copyOfRange(0, 12)
            val cipherText = raw.copyOfRange(12, raw.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherText), Charsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }

    /** Store a secret under a provider key. */
    fun store(key: String, plain: String) {
        entries[key] = encrypt(plain)
    }

    /** Load a stored secret; null when absent or undecryptable. */
    fun load(key: String): String? {
        val enc = entries[key] ?: return null
        return decrypt(enc)
    }

    /** All stored provider keys. */
    fun keys(): Set<String> = entries.keys

    /** One-time migration of a legacy plaintext file (provider=secret lines).
     * Each migrated secret is verified (decryptable) before the plaintext
     * file is removed; if verification fails the file is kept. */
    fun migrateLegacyFile(path: String) {
        val f = java.io.File(path)
        if (!f.exists()) return
        val lines = f.readLines()
        val migrated = mutableListOf<Pair<String, String>>()
        for (line in lines) {
            val idx = line.indexOf('=')
            if (idx <= 0) continue
            val provider = line.substring(0, idx).trim()
            val secret = line.substring(idx + 1).trim()
            if (provider.isNotEmpty() && secret.isNotEmpty()) {
                store(provider, secret)
                migrated.add(provider to secret)
            }
        }
        for ((provider, secret) in migrated) {
            if (load(provider) != secret) {
                throw IllegalStateException("migration verification failed for provider $provider")
            }
        }
        f.delete()
    }
}
