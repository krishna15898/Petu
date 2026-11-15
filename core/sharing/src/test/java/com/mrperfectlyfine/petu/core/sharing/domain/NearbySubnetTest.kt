package com.mrperfectlyfine.petu.core.sharing.domain

import java.net.InetAddress
import org.junit.Assert.*
import org.junit.Test

class NearbySubnetTest {
    @Test fun `private and public addresses must be in the actual Wi-Fi subnet`() {
        fun address(value: String) = InetAddress.getByName(value).address
        assertTrue(sameSubnet(address("192.168.1.42"), address("192.168.1.5"), 24))
        assertFalse(sameSubnet(address("192.168.2.42"), address("192.168.1.5"), 24))
        assertFalse(sameSubnet(address("8.8.8.8"), address("192.168.1.5"), 24))
    }
}
