package com.mrperfectlyfine.petu.core.sharing.domain

import android.app.Application
import android.net.InetAddresses
import android.net.LinkAddress
import java.net.Inet6Address
import java.net.InetAddress
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE, application = Application::class)
class NearbyWifiEndpointTest {
    private val wifi = listOf(link(address("10.0.2.17"), 24))
    private val local = listOf(address("10.0.2.17"), address("10.0.2.15"))

    private fun address(value: String): InetAddress = InetAddresses.parseNumericAddress(value)
    // The public SDK exposes LinkAddress getters, but not its platform constructors.
    private fun link(address: InetAddress, prefix: Int): LinkAddress = mock<LinkAddress>().also {
        whenever(it.address).thenReturn(address)
        whenever(it.prefixLength).thenReturn(prefix)
    }
    private fun hint(value: String): Map<String, ByteArray?> =
        mapOf(WIFI_ENDPOINT_TXT to value.toByteArray(Charsets.US_ASCII))
    private fun select(
        attributes: Map<String, ByteArray?> = emptyMap(),
        legacy: InetAddress? = address("10.0.2.16"),
        port: Int = 44093,
        addresses: List<LinkAddress> = wifi,
        interfaceIndex: Int? = 7,
        locals: List<InetAddress> = local,
    ): InetAddress = selectNearbyEndpoint(attributes, legacy, port, addresses, interfaceIndex, locals)

    private fun rejected(block: () -> Unit) {
        assertTrue(runCatching(block).exceptionOrNull() is IllegalArgumentException)
    }

    @Test fun wifiHintSelectsThePeerInsteadOfTheResolvedOwnRadioAlias() {
        val selected = select(hint("10.0.2.16"), legacy = address("10.0.2.15"))
        assertEquals("10.0.2.16", selected.hostAddress)
        assertEquals("10.0.2.16", select(hint("10.0.2.16"), legacy = null).hostAddress)
    }

    @Test fun anAbsentHintRetainsValidatedLegacyCompatibility() {
        assertEquals("10.0.2.16", select().hostAddress)
        assertEquals("10.0.2.16", select(mapOf("unrelated" to byteArrayOf())).hostAddress)
        rejected { select(legacy = null) }
    }

    @Test fun malformedPresentHintNeverFallsBackToAnOtherwiseValidLegacyHost() {
        listOf("", "example.com", "dead.beef", "http://10.0.2.16", "10.0.2.16:44093",
            "[fd00::16]", "fe80::16%7", "10.0.2.16\u0000", "127.1", "2130706433",
            "010.0.2.16", "10.0.2.256", "{}", "f".repeat(46), "fd00:::16").forEach {
            rejected { select(hint(it)) }
        }
        rejected { select(mapOf(WIFI_ENDPOINT_TXT to null)) }
        rejected { select(mapOf(WIFI_ENDPOINT_TXT to byteArrayOf(0xc3.toByte(), 0xa9.toByte()))) }
    }

    @Test fun dnsSdAttributeKeysAreCaseInsensitiveButAmbiguousDuplicatesAreRejected() {
        assertEquals("10.0.2.16", select(mapOf("WIFI-ADDR" to "10.0.2.16".toByteArray())).hostAddress)
        rejected { select(hint("10.0.2.16") + ("WIFI-ADDR" to "10.0.2.18".toByteArray())) }
    }

    @Test fun ownWifiAndOtherInterfaceAliasesAreRejectedEvenInTheWifiSubnet() {
        for (own in local) {
            rejected { select(legacy = own) }
            rejected { select(hint(requireNotNull(own.hostAddress))) }
        }
        // LinkProperties itself must reject self even if another local enumeration omits it.
        rejected { select(legacy = address("10.0.2.17"), locals = emptyList()) }
        rejected { select(hint("::ffff:10.0.2.15")) }
    }

    @Test fun hintAndLegacyAdmissionRejectOffSubnetAndSpecialAddresses() {
        for (value in listOf("10.0.3.16", "8.8.8.8", "0.0.0.0", "127.0.0.1", "224.0.0.1", "fd00::16")) {
            rejected { select(hint(value)) }
            rejected { select(legacy = address(value)) }
        }
        rejected { select(port = 0) }
        rejected { select(port = 65536) }
    }

    @Test fun advertisementPrefersWifiIpv4AndNeverCopiesALocalIpv6Scope() {
        val global = Inet6Address.getByAddress(null, address("fd00:4::17").address, 7)
        val addresses = listOf(link(global, 64), link(address("10.0.2.17"), 24))
        assertEquals("10.0.2.17", advertisedNearbyEndpoint(addresses))
        val ipv6Hint = requireNotNull(advertisedNearbyEndpoint(listOf(link(global, 64))))
        assertFalse(ipv6Hint.contains('%'))
        assertArrayEquals(global.address, address(ipv6Hint).address)
        assertNull(advertisedNearbyEndpoint(listOf(link(address("fe80::17"), 64))))
    }

    @Test fun nonLinkLocalIpv6UsesItsWifiPrefixAndRejectsOtherInterfaceSelfAliases() {
        val addresses = listOf(link(address("fd00:4::17"), 64))
        val alias = address("fd00:4::15")
        val selected = select(hint("fd00:4::16"), addresses = addresses, locals = listOf(alias))
        assertArrayEquals(address("fd00:4::16").address, selected.address)
        rejected { select(hint("fd00:5::16"), addresses = addresses, locals = listOf(alias)) }
        rejected { select(hint("fd00:4::15"), addresses = addresses, locals = listOf(alias)) }
        rejected { select(legacy = alias, addresses = addresses, locals = listOf(alias)) }
    }

    @Test fun legacyLinkLocalRequiresTheSelectedWifiScopeAndRejectsOnlyWifiSelf() {
        fun scoped(value: String, index: Int) = Inet6Address.getByAddress(null, address(value).address, index)
        val addresses = listOf(link(scoped("fe80::17", 7), 64))
        val otherInterfaceSameBytes = scoped("fe80::16", 3)
        val peer = scoped("fe80::16", 7)
        assertSame(peer, select(legacy = peer, addresses = addresses, locals = listOf(otherInterfaceSameBytes)))
        rejected { select(legacy = otherInterfaceSameBytes, addresses = addresses) }
        rejected { select(legacy = address("fe80::16"), addresses = addresses) }
        rejected { select(legacy = peer, addresses = addresses, interfaceIndex = null) }
        rejected { select(legacy = scoped("fe80::17", 7), addresses = addresses) }
        rejected { select(hint("fe80::16"), legacy = peer, addresses = addresses) }
    }
}
