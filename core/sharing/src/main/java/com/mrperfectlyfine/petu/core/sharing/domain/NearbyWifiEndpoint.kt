package com.mrperfectlyfine.petu.core.sharing.domain

import android.net.InetAddresses
import android.net.LinkAddress
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress

internal const val WIFI_ENDPOINT_TXT = "wifi-addr"
private const val MAX_ENDPOINT_BYTES = 45

/** TXT is untrusted routing metadata, never peer identity or approval. */
internal fun selectNearbyEndpoint(
    attributes: Map<String, ByteArray?>,
    legacyHost: InetAddress?,
    port: Int,
    wifiAddresses: List<LinkAddress>,
    wifiInterfaceIndex: Int?,
    localAddresses: List<InetAddress>,
): InetAddress {
    val hints = attributes.entries.filter { it.key.equals(WIFI_ENDPOINT_TXT, ignoreCase = true) }
    require(hints.size <= 1) { "Invalid nearby endpoint." }
    val address = if (hints.isEmpty()) {
        requireNotNull(legacyHost) { "Missing nearby endpoint." }
    } else {
        parseNearbyEndpoint(requireNotNull(hints.single().value) { "Invalid nearby endpoint." })
    }
    require(port in 1..65535 && allowedNearbyEndpoint(address, wifiAddresses, wifiInterfaceIndex, localAddresses)) {
        "Invalid nearby endpoint."
    }
    return address
}

private fun parseNearbyEndpoint(bytes: ByteArray): InetAddress {
    require(bytes.size in 1..MAX_ENDPOINT_BYTES && bytes.all {
        it.toInt().toChar() in "0123456789abcdefABCDEF:."
    }) { "Invalid nearby endpoint." }
    val value = bytes.toString(Charsets.US_ASCII)
    // Reject abbreviated/integer IPv4 and ambiguous octal-looking octets too.
    if ('.' in value) {
        val octets = value.substringAfterLast(':').split('.')
        require(octets.size == 4 && octets.all {
            it.length in 1..3 && it.all(Char::isDigit) &&
                (it.length == 1 || it.first() != '0') && it.toInt() in 0..255
        }) { "Invalid nearby endpoint." }
    } else require(':' in value) { "Invalid nearby endpoint." }
    val address = try { InetAddresses.parseNumericAddress(value) }
    catch (_: IllegalArgumentException) { throw IllegalArgumentException("Invalid nearby endpoint.") }
    // A remote link-local scope cannot be copied to the receiver's interface index.
    require(address !is Inet6Address || !address.isLinkLocalAddress) { "Invalid nearby endpoint." }
    return address
}

internal fun allowedNearbyEndpoint(
    address: InetAddress,
    wifiAddresses: List<LinkAddress>,
    wifiInterfaceIndex: Int?,
    localAddresses: List<InetAddress>,
): Boolean {
    if (address.isAnyLocalAddress || address.isLoopbackAddress || address.isMulticastAddress ||
        wifiAddresses.none { sameSubnet(address.address, it.address.address, it.prefixLength) }) return false
    if (address is Inet6Address && address.isLinkLocalAddress) {
        return wifiInterfaceIndex != null && wifiInterfaceIndex > 0 && address.scopeId == wifiInterfaceIndex &&
            wifiAddresses.none { it.address.address.contentEquals(address.address) }
    }
    return (wifiAddresses.map { it.address } + localAddresses).none {
        it.address.contentEquals(address.address)
    }
}

internal fun advertisedNearbyEndpoint(wifiAddresses: List<LinkAddress>): String? {
    val eligible = wifiAddresses.map { it.address }.filter {
        !it.isAnyLocalAddress && !it.isLoopbackAddress && !it.isMulticastAddress
    }
    val address = eligible.firstOrNull { it is Inet4Address }
        ?: eligible.firstOrNull { it is Inet6Address && !it.isLinkLocalAddress }
        ?: return null
    // Local interface scope names/indices must never be advertised to another device.
    return InetAddress.getByAddress(address.address).hostAddress
}
