// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package engine.network

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import java.net.InetAddress

class PrivateNetworkRoutesTest {
    @Test
    fun ipv4RoutesCoverPublicSpaceAndExcludePrivateSpace() {
        assertCoverage(
            routes = PrivateNetworkRoutes.ipv4,
            included = listOf("1.1.1.1", "8.8.8.8", "172.15.255.255", "172.32.0.1", "192.167.255.255", "192.169.0.1"),
            excluded = listOf(
                "0.0.0.0", "10.255.255.255", "100.64.0.1", "100.127.255.255",
                "127.0.0.1", "169.254.1.1", "172.16.0.1", "172.31.255.255",
                "192.168.1.1", "224.0.0.1", "255.255.255.255",
            ),
        )
    }

    @Test
    fun ipv6RoutesCoverPublicSpaceAndExcludePrivateSpace() {
        assertCoverage(
            routes = PrivateNetworkRoutes.ipv6,
            included = listOf("2001:4860:4860::8888", "2606:4700:4700::1111", "fbff::1", "fe00::1"),
            excluded = listOf("::", "::1", "::ffff:192.168.1.1", "fc00::1", "fdff::1", "fe80::1", "febf::1", "ff02::1"),
        )
    }

    private fun assertCoverage(
        routes: List<NetworkRouteCidr>,
        included: List<String>,
        excluded: List<String>,
    ) {
        included.forEach { address -> assertTrue("$address must enter the VPN", isRouted(address, routes)) }
        excluded.forEach { address -> assertFalse("$address must bypass the VPN", isRouted(address, routes)) }
    }

    private fun isRouted(address: String, routes: List<NetworkRouteCidr>): Boolean {
        val parsed = InetAddress.getByName(address)
        val bytes = if (address.contains(':') && parsed is java.net.Inet4Address) {
            ByteArray(10) + byteArrayOf(0xff.toByte(), 0xff.toByte()) + parsed.address
        } else {
            parsed.address
        }
        val value = BigInteger(1, bytes)
        val bitLength = bytes.size * 8
        return routes.any { route ->
            if (route.address.contains(':') != address.contains(':')) return@any false
            val routeBytes = InetAddress.getByName(route.address).address
            val start = BigInteger(1, routeBytes)
            val size = BigInteger.ONE.shiftLeft(bitLength - route.prefixLength)
            value >= start && value < start + size
        }
    }
}
