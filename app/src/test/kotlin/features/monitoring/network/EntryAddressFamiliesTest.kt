// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.monitoring.network

import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.InetAddress

class EntryAddressFamiliesTest {
    @Test
    fun reportsIpv4Only() {
        val addresses = listOf(InetAddress.getByName("1.1.1.1"), InetAddress.getByName("8.8.8.8"))
        assertEquals(setOf(AddressFamily.Ipv4), entryAddressFamilies(addresses))
    }

    @Test
    fun reportsIpv6Only() {
        val addresses = listOf(InetAddress.getByName("2606:4700:4700::1111"))
        assertEquals(setOf(AddressFamily.Ipv6), entryAddressFamilies(addresses))
    }

    @Test
    fun reportsBothFamiliesInIpv4ThenIpv6Order() {
        val addresses = listOf(
            InetAddress.getByName("2606:4700:4700::1111"),
            InetAddress.getByName("1.1.1.1"),
        )
        assertEquals(
            listOf(AddressFamily.Ipv4, AddressFamily.Ipv6),
            entryAddressFamilies(addresses).toList(),
        )
    }

    @Test
    fun reportsNothingForAnEmptyList() {
        assertEquals(emptySet<AddressFamily>(), entryAddressFamilies(emptyList()))
    }
}
