package com.example.core.crypto

import java.io.DataInputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class SessionCryptoContext(
    val aesKey: SecretKey,
    val sasCode: String,
    val keyFingerprint: String
)

object SecureTransferProtocol {
    const val CHUNK_SIZE_BYTES = 256 * 1024 // 256 KB high-throughput chunk
    const val MAX_FRAME_SIZE = CHUNK_SIZE_BYTES + 4096
    private const val GCM_TAG_BITS = 128
    private const val GCM_IV_BYTES = 12

    fun generateEphemeralKeyPair(): KeyPair {
        val generator = KeyPairGenerator.getInstance("EC")
        generator.initialize(ECGenParameterSpec("secp256r1"))
        return generator.generateKeyPair()
    }

    fun decodePublicKey(encoded: ByteArray): PublicKey {
        val spec = X509EncodedKeySpec(encoded)
        return KeyFactory.getInstance("EC").generatePublic(spec)
    }

    /**
     * Performs ECDH P-256 key agreement and derives an AES-256 session key + 6-digit SAS code
     * using HKDF-SHA256. Public keys are lexicographically sorted before transcript hashing so
     * both peers compute the exact same session key and SAS code regardless of connection role.
     */
    fun deriveSessionContext(
        localKeyPair: KeyPair,
        remotePublicKeyBytes: ByteArray
    ): SessionCryptoContext {
        val remotePublicKey = decodePublicKey(remotePublicKeyBytes)
        val agreement = KeyAgreement.getInstance("ECDH")
        agreement.init(localKeyPair.private)
        agreement.doPhase(remotePublicKey, true)
        val sharedSecret = agreement.generateSecret()

        val localBytes = localKeyPair.public.encoded
        val (firstPub, secondPub) = if (compareUnsigned(localBytes, remotePublicKeyBytes) <= 0) {
            localBytes to remotePublicKeyBytes
        } else {
            remotePublicKeyBytes to localBytes
        }

        val transcriptDigest = MessageDigest.getInstance("SHA-256").apply {
            update(firstPub)
            update(secondPub)
        }.digest()

        val aesKeyBytes = hkdfSha256(
            ikm = sharedSecret,
            salt = transcriptDigest,
            info = "KilatDrop-AES256-GCM-v1".toByteArray(Charsets.UTF_8),
            length = 32
        )

        val sasBytes = hkdfSha256(
            ikm = sharedSecret,
            salt = transcriptDigest,
            info = "KilatDrop-SAS-Code-v1".toByteArray(Charsets.UTF_8),
            length = 4
        )
        val sasInt = ByteBuffer.wrap(sasBytes).int and 0x7FFFFFFF
        val sasCode = (sasInt % 1_000_000).toString().padStart(6, '0')
        val fingerprint = transcriptDigest.take(8).joinToString("") { "%02X".format(it) }

        return SessionCryptoContext(
            aesKey = SecretKeySpec(aesKeyBytes, "AES"),
            sasCode = sasCode,
            keyFingerprint = fingerprint
        )
    }

    /**
     * Deterministic, strictly non-repeating 12-byte GCM IV constructed from
     * [4-byte streamId][8-byte sequenceCounter].
     */
    fun buildIv(streamId: Int, sequence: Long): ByteArray {
        return ByteBuffer.allocate(GCM_IV_BYTES)
            .putInt(streamId)
            .putLong(sequence)
            .array()
    }

    fun buildAad(streamId: Int, sequence: Long): ByteArray {
        return ByteBuffer.allocate(12)
            .putInt(streamId)
            .putLong(sequence)
            .array()
    }

    fun encryptChunk(
        aesKey: SecretKey,
        streamId: Int,
        sequence: Long,
        plaintext: ByteArray,
        offset: Int = 0,
        length: Int = plaintext.size
    ): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val iv = buildIv(streamId, sequence)
        cipher.init(Cipher.ENCRYPT_MODE, aesKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(buildAad(streamId, sequence))
        return cipher.doFinal(plaintext, offset, length)
    }

    fun decryptChunk(
        aesKey: SecretKey,
        streamId: Int,
        sequence: Long,
        ciphertext: ByteArray
    ): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val iv = buildIv(streamId, sequence)
        cipher.init(Cipher.DECRYPT_MODE, aesKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(buildAad(streamId, sequence))
        return cipher.doFinal(ciphertext)
    }

    fun writeEncryptedFrame(
        output: DataOutputStream,
        aesKey: SecretKey,
        streamId: Int,
        sequence: Long,
        plaintext: ByteArray,
        offset: Int = 0,
        length: Int = plaintext.size
    ) {
        val encrypted = encryptChunk(aesKey, streamId, sequence, plaintext, offset, length)
        output.writeInt(encrypted.size)
        output.write(encrypted)
    }

    fun readEncryptedFrame(
        input: DataInputStream,
        aesKey: SecretKey,
        streamId: Int,
        sequence: Long
    ): ByteArray {
        val frameSize = input.readInt()
        require(frameSize in 16..MAX_FRAME_SIZE) {
            "Ukuran frame terenkripsi tidak valid: $frameSize"
        }
        val encrypted = ByteArray(frameSize)
        input.readFully(encrypted)
        return decryptChunk(aesKey, streamId, sequence, encrypted)
    }

    fun hkdfSha256(
        ikm: ByteArray,
        salt: ByteArray,
        info: ByteArray,
        length: Int
    ): ByteArray {
        val prkMac = Mac.getInstance("HmacSHA256")
        val actualSalt = if (salt.isEmpty()) ByteArray(32) else salt
        prkMac.init(SecretKeySpec(actualSalt, "HmacSHA256"))
        val prk = prkMac.doFinal(ikm)

        val result = ByteArray(length)
        var t = ByteArray(0)
        var offset = 0
        var counter = 1
        while (offset < length) {
            val expandMac = Mac.getInstance("HmacSHA256")
            expandMac.init(SecretKeySpec(prk, "HmacSHA256"))
            expandMac.update(t)
            expandMac.update(info)
            expandMac.update(counter.toByte())
            t = expandMac.doFinal()
            val toCopy = minOf(t.size, length - offset)
            System.arraycopy(t, 0, result, offset, toCopy)
            offset += toCopy
            counter++
        }
        return result
    }

    fun sha256Hex(digest: MessageDigest): String {
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun compareUnsigned(a: ByteArray, b: ByteArray): Int {
        val minLen = minOf(a.size, b.size)
        for (i in 0 until minLen) {
            val ai = a[i].toInt() and 0xFF
            val bi = b[i].toInt() and 0xFF
            if (ai != bi) return ai - bi
        }
        return a.size - b.size
    }
}
