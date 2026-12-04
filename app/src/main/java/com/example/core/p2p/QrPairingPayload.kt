package com.example.core.p2p

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

data class QrPairingPayload(
    val deviceName: String,
    val deviceAddress: String? = null,
    val networkName: String? = null,
    val passphrase: String? = null,
    val rawText: String = ""
) {
    fun hasDirectGroupCredentials(): Boolean {
        return !networkName.isNullOrBlank() && !passphrase.isNullOrBlank()
    }

    fun hasValidDeviceAddress(): Boolean {
        val addr = deviceAddress?.trim().orEmpty()
        return addr.isNotEmpty() && addr != PLACEHOLDER_MAC
    }

    fun isConnectable(): Boolean {
        return hasDirectGroupCredentials() || hasValidDeviceAddress()
    }

    companion object {
        const val PLACEHOLDER_MAC = "02:00:00:00:00:00"
    }
}

object QrPairingCodec {
    private const val SCHEME = "kilatdrop"
    private const val HOST = "pair"
    private const val PROTOCOL_VERSION = "1"

    fun encode(payload: QrPairingPayload): String {
        val params = buildList {
            add("v=$PROTOCOL_VERSION")
            add("n=${urlEncode(payload.deviceName.ifBlank { "Perangkat BOTsDrop" })}")
            payload.deviceAddress?.takeIf { it.isNotBlank() && it != QrPairingPayload.PLACEHOLDER_MAC }?.let {
                add("a=${urlEncode(it)}")
            }
            payload.networkName?.takeIf { it.isNotBlank() }?.let {
                add("s=${urlEncode(it)}")
            }
            payload.passphrase?.takeIf { it.isNotBlank() }?.let {
                add("p=${urlEncode(it)}")
            }
        }
        return "$SCHEME://$HOST?${params.joinToString("&")}"
    }

    fun decode(rawContent: String): QrPairingPayload? {
        val trimmed = rawContent.trim()
        if (trimmed.isEmpty()) return null

        if (trimmed.startsWith("$SCHEME://$HOST", ignoreCase = true)) {
            return decodeKilatDropUri(trimmed)?.copy(rawText = trimmed)
        }
        if (trimmed.startsWith("WIFI:", ignoreCase = true)) {
            return decodeStandardWifiQr(trimmed)?.copy(rawText = trimmed)
        }
        if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            val isVaultUrl = trimmed.contains("/vault", ignoreCase = true) ||
                trimmed.contains(":8080") ||
                trimmed.contains("botsdrop", ignoreCase = true)
            if (isVaultUrl) {
                return QrPairingPayload(
                    deviceName = "Tautan Web / Penyimpanan",
                    rawText = trimmed
                )
            }
            return null
        }
        return null
    }

    private fun decodeKilatDropUri(raw: String): QrPairingPayload? {
        val uri = runCatching { URI(raw) }.getOrNull() ?: return null
        if (!uri.scheme.equals(SCHEME, ignoreCase = true)) return null
        if (!uri.host.equals(HOST, ignoreCase = true)) return null

        val query = uri.rawQuery ?: return null
        val params = mutableMapOf<String, String>()
        query.split("&").forEach { pair ->
            val eqIdx = pair.indexOf('=')
            if (eqIdx > 0) {
                val key = urlDecode(pair.substring(0, eqIdx))
                val value = urlDecode(pair.substring(eqIdx + 1))
                params[key] = value
            }
        }

        val payload = QrPairingPayload(
            deviceName = params["n"]?.takeIf { it.isNotBlank() } ?: "Perangkat BOTsDrop",
            deviceAddress = params["a"]?.takeIf { it.isNotBlank() },
            networkName = params["s"]?.takeIf { it.isNotBlank() },
            passphrase = params["p"]?.takeIf { it.isNotBlank() }
        )
        return payload.takeIf { it.isConnectable() }
    }

    private fun decodeStandardWifiQr(raw: String): QrPairingPayload? {
        val body = raw.removePrefix("WIFI:").removePrefix("wifi:")
        var ssid: String? = null
        var pass: String? = null

        val tokens = splitEscaped(body, ';')
        for (token in tokens) {
            when {
                token.startsWith("S:") -> ssid = unescapeWifiField(token.substring(2))
                token.startsWith("P:") -> pass = unescapeWifiField(token.substring(2))
            }
        }
        if (ssid.isNullOrBlank() || pass.isNullOrBlank()) return null
        return QrPairingPayload(
            deviceName = ssid,
            networkName = ssid,
            passphrase = pass
        )
    }

    private fun splitEscaped(input: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var escaped = false
        for (ch in input) {
            if (escaped) {
                current.append('\\').append(ch)
                escaped = false
            } else if (ch == '\\') {
                escaped = true
            } else if (ch == delimiter) {
                if (current.isNotEmpty()) {
                    result.add(current.toString())
                    current.clear()
                }
            } else {
                current.append(ch)
            }
        }
        if (current.isNotEmpty()) result.add(current.toString())
        return result
    }

    private fun unescapeWifiField(raw: String): String {
        val out = StringBuilder()
        var escaped = false
        for (ch in raw) {
            if (escaped) {
                out.append(ch)
                escaped = false
            } else if (ch == '\\') {
                escaped = true
            } else {
                out.append(ch)
            }
        }
        return out.toString()
    }

    private fun urlEncode(value: String): String {
        return URLEncoder.encode(value, StandardCharsets.UTF_8.name())
    }

    private fun urlDecode(value: String): String {
        return runCatching {
            URLDecoder.decode(value, StandardCharsets.UTF_8.name())
        }.getOrDefault(value)
    }
}
