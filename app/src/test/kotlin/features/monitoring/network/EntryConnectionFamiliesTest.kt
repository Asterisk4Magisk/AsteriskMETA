// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.monitoring.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EntryConnectionFamiliesTest {
    @Test
    fun reportsBothFamiliesWhenEgressAndEntryAreDualStack() {
        assertEquals(
            setOf(AddressFamily.Ipv4, AddressFamily.Ipv6),
            entryConnectionFamilies(
                egressFamilies = setOf(AddressFamily.Ipv4, AddressFamily.Ipv6),
                entryFamilies = setOf(AddressFamily.Ipv4, AddressFamily.Ipv6),
            ),
        )
    }

    @Test
    fun dropsIpv6WhenOnlyOneSideSupportsIt() {
        assertEquals(
            setOf(AddressFamily.Ipv4),
            entryConnectionFamilies(
                egressFamilies = setOf(AddressFamily.Ipv4),
                entryFamilies = setOf(AddressFamily.Ipv4, AddressFamily.Ipv6),
            ),
        )
        assertEquals(
            setOf(AddressFamily.Ipv4),
            entryConnectionFamilies(
                egressFamilies = setOf(AddressFamily.Ipv4, AddressFamily.Ipv6),
                entryFamilies = setOf(AddressFamily.Ipv4),
            ),
        )
    }

    @Test
    fun reportsNothingWhenTheFamiliesAreDisjoint() {
        assertEquals(
            emptySet<AddressFamily>(),
            entryConnectionFamilies(
                egressFamilies = setOf(AddressFamily.Ipv4),
                entryFamilies = setOf(AddressFamily.Ipv6),
            ),
        )
    }

    @Test
    fun rendersFamiliesInIpv4ThenIpv6Order() {
        assertEquals(
            "IPv4/IPv6",
            entryConnectionFamilyText(
                families = setOf(AddressFamily.Ipv6, AddressFamily.Ipv4),
                ipv4Label = "IPv4",
                ipv6Label = "IPv6",
            ),
        )
        assertEquals(
            "IPv4",
            entryConnectionFamilyText(
                families = setOf(AddressFamily.Ipv4),
                ipv4Label = "IPv4",
                ipv6Label = "IPv6",
            ),
        )
        assertEquals(
            "IPv6",
            entryConnectionFamilyText(
                families = setOf(AddressFamily.Ipv6),
                ipv4Label = "IPv4",
                ipv6Label = "IPv6",
            ),
        )
    }

    @Test
    fun rendersNothingForMissingOrEmptyFamilies() {
        assertNull(
            entryConnectionFamilyText(families = null, ipv4Label = "IPv4", ipv6Label = "IPv6"),
        )
        assertNull(
            entryConnectionFamilyText(
                families = emptySet(),
                ipv4Label = "IPv4",
                ipv6Label = "IPv6",
            ),
        )
    }
}
