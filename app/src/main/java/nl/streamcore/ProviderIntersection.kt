package nl.streamcore

import java.net.URI
import java.util.Locale
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** Local-only eligibility helpers. Tokens are not entitlements; caller must resolve active,
 * visible authorized items again before applying an observation. Never log inputs or tokens. */
internal object ProviderIntersection {
    private val label = Regex("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?")
    fun domain(endpoint: String): String? {
        if (endpoint.length > 8192) return null
        val uri = runCatching { URI(endpoint) }.getOrNull() ?: return null
        if (uri.scheme?.lowercase(Locale.ROOT) !in setOf("http", "https")) return null
        // URI.host accepts ASCII DNS names (including already IDNA-encoded names).
        // Ambiguous Unicode, malformed, IP-only and single-label hosts fail closed.
        val host = uri.host?.lowercase(Locale.ROOT)?.removeSuffix(".") ?: return null
        val labels = host.split('.')
        return host.takeIf { it.length <= 253 && labels.size >= 2 &&
            labels.all(label::matches) && labels.last().any { c -> c in 'a'..'z' } }
    }

    /** Pair/session secret must be established by a reviewed mutually authenticated encrypted
     * transport, not derived from a public household ID. No transport exists in this increment. */
    fun providerToken(endpoint: String, sessionKey: ByteArray): String? {
        require(sessionKey.size == 32)
        val domain = domain(endpoint) ?: return null
        return token(sessionKey, "SC-SCOPE-PROVIDER-1", domain)
    }

    /** Caller passes only a validated, canonical, portable evidence identifier, never raw
     * provider-local IDs, filenames, account identifiers, URLs or credentials. */
    fun itemToken(providerToken: String, canonicalItem: String, sessionKey: ByteArray): String {
        require(sessionKey.size == 32 && validToken(providerToken))
        require(canonicalItem.length in 1..256 && canonicalItem.none { it.isISOControl() } &&
            !canonicalItem.contains("://") && !canonicalItem.contains('@'))
        return token(sessionKey, "SC-SCOPE-ITEM-1", providerToken, canonicalItem)
    }

    /** Same result as [itemToken], for a scan over a complete catalog: one Mac and no formatter. */
    class ItemTokens(providerToken: String, sessionKey: ByteArray) {
        private val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(sessionKey, "HmacSHA256")) }
        private val prefix = framed("SC-SCOPE-ITEM-1", providerToken)
        init { require(sessionKey.size == 32 && validToken(providerToken)) }
        fun token(canonicalItem: String): String {
            mac.update(prefix); mac.update(framed(canonicalItem))
            return hex(mac.doFinal())
        }
    }

    fun validToken(value: String) = value.length == 64 && value.all { it in '0'..'9' || it in 'a'..'f' }

    /** Exact intersection of already eligibility-filtered, opaque tokens. No remote catalog rows. */
    fun common(local: Set<String>, remote: Set<String>): Set<String> {
        require(local.size <= 100_000 && remote.size <= 100_000)
        require(local.all(::validToken) && remote.all(::validToken))
        return local.intersect(remote)
    }

    private const val DIGITS = "0123456789abcdef"
    private fun hex(bytes: ByteArray): String {
        val out = CharArray(bytes.size * 2)
        for (i in bytes.indices) { val b = bytes[i].toInt(); out[2 * i] = DIGITS[b shr 4 and 15]; out[2 * i + 1] = DIGITS[b and 15] }
        return String(out)
    }
    private fun framed(vararg fields: String): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            fields.forEach { field ->
                val data = field.toByteArray(Charsets.UTF_8)
                out.writeInt(data.size)
                out.write(data)
            }
        }
        return bytes.toByteArray()
    }
    private fun token(key: ByteArray, vararg fields: String): String =
        hex(Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }.doFinal(framed(*fields)))
}
