package com.example

import com.example.core.crypto.SecureTransferProtocol
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import javax.crypto.AEADBadTagException

class SecureTransferProtocolTest {

    @Test
    fun `ecdh key agreement derives identical aes key and sas on both peers`() {
        val senderKeys = SecureTransferProtocol.generateEphemeralKeyPair()
        val receiverKeys = SecureTransferProtocol.generateEphemeralKeyPair()

        val senderCtx = SecureTransferProtocol.deriveSessionContext(
            localKeyPair = senderKeys,
            remotePublicKeyBytes = receiverKeys.public.encoded
        )
        val receiverCtx = SecureTransferProtocol.deriveSessionContext(
            localKeyPair = receiverKeys,
            remotePublicKeyBytes = senderKeys.public.encoded
        )

        assertArrayEquals(senderCtx.aesKey.encoded, receiverCtx.aesKey.encoded)
        assertEquals(senderCtx.sasCode, receiverCtx.sasCode)
        assertEquals(6, senderCtx.sasCode.length)
        assertEquals(senderCtx.keyFingerprint, receiverCtx.keyFingerprint)
    }

    @Test
    fun `framed aes-256-gcm stream encrypts and decrypts cleanly`() {
        val alice = SecureTransferProtocol.generateEphemeralKeyPair()
        val bob = SecureTransferProtocol.generateEphemeralKeyPair()
        val aliceCtx = SecureTransferProtocol.deriveSessionContext(alice, bob.public.encoded)
        val bobCtx = SecureTransferProtocol.deriveSessionContext(bob, alice.public.encoded)

        val payload = ByteArray(1024 * 600) { (it % 251).toByte() }
        val chunkSize = SecureTransferProtocol.CHUNK_SIZE_BYTES
        val wireOut = ByteArrayOutputStream()
        var seq = 0L
        DataOutputStream(wireOut).use { dos ->
            var offset = 0
            while (offset < payload.size) {
                val len = minOf(chunkSize, payload.size - offset)
                SecureTransferProtocol.writeEncryptedFrame(
                    output = dos,
                    aesKey = aliceCtx.aesKey,
                    streamId = 1,
                    sequence = seq++,
                    plaintext = payload,
                    offset = offset,
                    length = len
                )
                offset += len
            }
        }

        val recovered = ByteArrayOutputStream()
        DataInputStream(ByteArrayInputStream(wireOut.toByteArray())).use { dis ->
            for (i in 0L until seq) {
                val chunk = SecureTransferProtocol.readEncryptedFrame(dis, bobCtx.aesKey, 1, i)
                recovered.write(chunk)
            }
        }

        assertArrayEquals(payload, recovered.toByteArray())
    }

    @Test
    fun `tampered ciphertext fails gcm authentication`() {
        val alice = SecureTransferProtocol.generateEphemeralKeyPair()
        val bob = SecureTransferProtocol.generateEphemeralKeyPair()
        val aliceCtx = SecureTransferProtocol.deriveSessionContext(alice, bob.public.encoded)
        val bobCtx = SecureTransferProtocol.deriveSessionContext(bob, alice.public.encoded)

        val ciphertext = SecureTransferProtocol.encryptChunk(
            aesKey = aliceCtx.aesKey,
            streamId = 3,
            sequence = 7L,
            plaintext = "Rahasia Wi-Fi Direct".toByteArray(Charsets.UTF_8)
        )
        ciphertext[0] = (ciphertext[0].toInt() xor 0xFF).toByte()

        var failedAuth = false
        try {
            SecureTransferProtocol.decryptChunk(bobCtx.aesKey, 3, 7L, ciphertext)
        } catch (_: AEADBadTagException) {
            failedAuth = true
        }
        assertTrue("Expected AEADBadTagException on tampered ciphertext", failedAuth)
    }
}
