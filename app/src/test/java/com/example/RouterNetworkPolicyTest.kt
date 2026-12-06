package com.example

import com.example.network.LocalNetworkPolicy
import com.example.network.RouterDataParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouterNetworkPolicyTest {

    @Test
    fun allowsLocalHostsAndRfc1918RangesOnly() {
        assertTrue(LocalNetworkPolicy.isLocalRouterHost("localhost"))
        assertTrue(LocalNetworkPolicy.isLocalRouterHost("127.0.0.1"))
        assertTrue(LocalNetworkPolicy.isLocalRouterHost("mwlogin.net"))
        assertTrue(LocalNetworkPolicy.isLocalRouterHost("sub.mwlogin.net"))
        assertTrue(LocalNetworkPolicy.isLocalRouterHost("10.0.0.1"))
        assertTrue(LocalNetworkPolicy.isLocalRouterHost("172.16.0.1"))
        assertTrue(LocalNetworkPolicy.isLocalRouterHost("172.31.255.254"))
        assertTrue(LocalNetworkPolicy.isLocalRouterHost("192.168.1.1"))

        assertFalse(LocalNetworkPolicy.isLocalRouterHost("172.15.0.1"))
        assertFalse(LocalNetworkPolicy.isLocalRouterHost("172.32.0.1"))
        assertFalse(LocalNetworkPolicy.isLocalRouterHost("8.8.8.8"))
        assertFalse(LocalNetworkPolicy.isLocalRouterHost("example.com"))
    }

    @Test
    fun validatesAndNormalizesMacAddresses() {
        assertTrue(RouterDataParser.isValidMacAddress("aa-bb-cc-11-22-33"))
        assertEquals("AA:BB:CC:11:22:33", RouterDataParser.normalizeMacAddress("aa-bb-cc-11-22-33"))
        assertFalse(RouterDataParser.isValidMacAddress("invalid-mac"))
    }
}
