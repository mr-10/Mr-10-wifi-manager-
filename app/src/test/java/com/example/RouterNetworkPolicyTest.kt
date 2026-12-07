package com.example

import com.example.data.GatewayInfo
import com.example.data.RouterProfile
import com.example.data.RouterSnapshot
import com.example.data.WanConnectionMode
import com.example.network.InMemoryCertificatePinStore
import com.example.network.LocalNetworkPolicy
import com.example.network.RouterDataParser
import com.example.network.TofuLocalTrustManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import java.security.Principal
import java.security.PublicKey
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.Date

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
        assertTrue(LocalNetworkPolicy.isLocalRouterHost("192.168.1.123"))

        // Spoofed prefix domains & public IPs must never pass
        assertFalse(LocalNetworkPolicy.isLocalRouterHost("10.evil.com"))
        assertFalse(LocalNetworkPolicy.isLocalRouterHost("192.168.1.1.evil.com"))
        assertFalse(LocalNetworkPolicy.isLocalRouterHost("evilmwlogin.net"))
        assertFalse(LocalNetworkPolicy.isLocalRouterHost("172.15.0.1"))
        assertFalse(LocalNetworkPolicy.isLocalRouterHost("172.32.0.1"))
        assertFalse(LocalNetworkPolicy.isLocalRouterHost("8.8.8.8"))
        assertFalse(LocalNetworkPolicy.isLocalRouterHost("example.com"))

        assertFalse(LocalNetworkPolicy.isUrlAllowedForRouterTraffic("https://10.evil.com/login"))
        assertTrue(LocalNetworkPolicy.isUrlAllowedForRouterTraffic("http://192.168.1.123/"))
    }

    @Test
    fun detectsSubnetMismatchBetweenTpLinkAndMercusysGateway() {
        assertTrue(LocalNetworkPolicy.areOnDifferentSubnets("http://192.168.0.1", "192.168.1.123"))
        assertTrue(LocalNetworkPolicy.areOnDifferentSubnets("https://192.168.0.1", "192.168.1.123"))
        assertFalse(LocalNetworkPolicy.areOnDifferentSubnets("http://192.168.1.1", "192.168.1.123"))
        assertFalse(LocalNetworkPolicy.areOnDifferentSubnets("https://mwlogin.net", "192.168.1.123"))
    }

    @Test
    fun selectsMercusysProfileWhenGatewayIs1921681x() {
        val profiles = listOf(
            RouterProfile(id = "mercusys_mwlogin", name = "Mercusys (mwlogin.net)", vendor = "Mercusys", baseUrl = "https://mwlogin.net"),
            RouterProfile(id = "tplink_local", name = "TP-Link Archer", vendor = "TP-Link", baseUrl = "http://192.168.0.1"),
            RouterProfile(id = "generic_gateway", name = "Local Gateway", vendor = "Generic", baseUrl = "http://192.168.1.1")
        )
        val gw = GatewayInfo(gatewayIp = "192.168.1.123", baseUrl = "http://192.168.1.123", isWifiConnected = true)
        assertEquals("mercusys_mwlogin", LocalNetworkPolicy.findBestMatchingProfileId(profiles, gw))

        val tpGw = GatewayInfo(gatewayIp = "192.168.0.1", baseUrl = "http://192.168.0.1", isWifiConnected = true)
        assertEquals("tplink_local", LocalNetworkPolicy.findBestMatchingProfileId(profiles, tpGw))
    }

    @Test
    fun manualBaseUrlTakesPrecedenceOverDetectedGateway() {
        val effective = LocalNetworkPolicy.resolveEffectiveBaseUrl(
            profileBaseUrl = "http://192.168.1.1",
            detectedGatewayBaseUrl = "http://192.168.1.123",
            bindDetectedGateway = true,
            hasManualBaseUrl = true
        )
        assertEquals("http://192.168.1.1", effective)

        val bound = LocalNetworkPolicy.resolveEffectiveBaseUrl(
            profileBaseUrl = "https://mwlogin.net",
            detectedGatewayBaseUrl = "http://192.168.1.123",
            bindDetectedGateway = true,
            hasManualBaseUrl = false
        )
        assertEquals("http://192.168.1.123", bound)
    }

    @Test
    fun stripsExpiredTokenAndAppliesFreshToken() {
        val stripped = LocalNetworkPolicy.resolveEndpointUrl(
            rawEndpoint = "https://mwlogin.net/webpages/index.html?t=fd808fd1#wirelessBasic",
            profileBaseUrl = "https://mwlogin.net",
            detectedGatewayBaseUrl = "http://192.168.1.123",
            bindDetectedGateway = true,
            sessionToken = "",
            hasManualBaseUrl = false
        )
        assertEquals("http://192.168.1.123/webpages/index.html#wirelessBasic", stripped)

        val refreshed = LocalNetworkPolicy.resolveEndpointUrl(
            rawEndpoint = "https://mwlogin.net/webpages/index.html?t=fd808fd1#wirelessBasic",
            profileBaseUrl = "https://mwlogin.net",
            detectedGatewayBaseUrl = "http://192.168.1.123",
            bindDetectedGateway = true,
            sessionToken = "abc12345",
            hasManualBaseUrl = false
        )
        assertEquals("http://192.168.1.123/webpages/index.html?t=abc12345#wirelessBasic", refreshed)
    }

    @Test
    fun tofuPinningPinsFirstLocalCertAndRejectsChanges() {
        val pinStore = InMemoryCertificatePinStore()
        val trustManager = TofuLocalTrustManager(host = "mwlogin.net", pinStore = pinStore)
        val certA = fakeCert(byteArrayOf(1, 2, 3, 4))
        val certB = fakeCert(byteArrayOf(9, 8, 7, 6))

        // First connect pins certA
        trustManager.checkServerTrusted(arrayOf(certA), "RSA")
        assertNotNull(pinStore.getPin("mwlogin.net"))

        // Subsequent connect with same cert succeeds
        trustManager.checkServerTrusted(arrayOf(certA), "RSA")

        // Different cert must be rejected
        var rejected = false
        try {
            trustManager.checkServerTrusted(arrayOf(certB), "RSA")
        } catch (_: CertificateException) {
            rejected = true
        }
        assertTrue(rejected)

        // After clearing pins, certB can be pinned on fresh connect
        pinStore.clearPins()
        assertNull(pinStore.getPin("mwlogin.net"))
        trustManager.checkServerTrusted(arrayOf(certB), "RSA")
        assertEquals(TofuLocalTrustManager.sha256Fingerprint(certB), pinStore.getPin("mwlogin.net"))
    }

    @Test
    fun parsesTokensAndJsonSnapshotCleanly() {
        assertEquals(
            "fresh999",
            RouterDataParser.extractTokenFromUrlOrBody("http://192.168.1.123/index.html?t=fresh999", null)
        )
        assertEquals(
            "stokToken12",
            RouterDataParser.extractTokenFromUrlOrBody(null, """{"stok":"stokToken12"}""")
        )

        val json = """
            {
              "devices":[{"id":"d1","name":"Pixel","ip":"192.168.1.50","mac":"aa:bb:cc:dd:ee:ff","band":"5 GHz","rx":600,"tx":400}],
              "blacklist":["11:22:33:44:55:66"],
              "wan":{"mode":"pppoe","ip":"203.0.113.5","dns1":"9.9.9.9","dns2":"1.1.1.1"},
              "wireless":{"ssid24":"Home24","ssid5":"Home5","broadcast":false,"enabled":true}
            }
        """.trimIndent()
        val updated = RouterDataParser.mergeResponseIntoSnapshot(
            current = RouterSnapshot(),
            endpoint = "http://192.168.1.123/index.html",
            statusCode = 200,
            body = json
        )
        assertEquals(1, updated.devices.size)
        assertEquals("Pixel", updated.devices[0].name)
        assertEquals("AA:BB:CC:DD:EE:FF", updated.devices[0].macAddress)
        assertEquals(1, updated.blockedMacs.size)
        assertEquals(WanConnectionMode.PPPOE, updated.internet.wanMode)
        assertEquals("Home5", updated.wireless.ssid5)
        assertFalse(updated.wireless.broadcastSsid)
    }

    @Test
    fun validatesAndNormalizesMacAddresses() {
        assertTrue(RouterDataParser.isValidMacAddress("aa-bb-cc-11-22-33"))
        assertEquals("AA:BB:CC:11:22:33", RouterDataParser.normalizeMacAddress("aa-bb-cc-11-22-33"))
        assertFalse(RouterDataParser.isValidMacAddress("invalid-mac"))
    }

    private fun fakeCert(encodedBytes: ByteArray): X509Certificate {
        return object : X509Certificate() {
            override fun getEncoded(): ByteArray = encodedBytes
            override fun verify(key: PublicKey?) = throw CertificateException("self-signed")
            override fun verify(key: PublicKey?, sigProvider: String?) = throw CertificateException("self-signed")
            override fun toString(): String = "FakeCert"
            override fun getPublicKey(): PublicKey? = null
            override fun hasUnsupportedCriticalExtension(): Boolean = false
            override fun getCriticalExtensionOIDs(): MutableSet<String> = mutableSetOf()
            override fun getNonCriticalExtensionOIDs(): MutableSet<String> = mutableSetOf()
            override fun getExtensionValue(oid: String?): ByteArray? = null
            override fun checkValidity() = Unit
            override fun checkValidity(date: Date?) = Unit
            override fun getVersion(): Int = 3
            override fun getSerialNumber(): BigInteger = BigInteger.ONE
            override fun getIssuerDN(): Principal = Principal { "CN=Router" }
            override fun getSubjectDN(): Principal = Principal { "CN=Router" }
            override fun getNotBefore(): Date = Date(0)
            override fun getNotAfter(): Date = Date(Long.MAX_VALUE)
            override fun getTBSCertificate(): ByteArray = encodedBytes
            override fun getSignature(): ByteArray = encodedBytes
            override fun getSigAlgName(): String = "SHA256withRSA"
            override fun getSigAlgOID(): String = "1.2.840.113549.1.1.11"
            override fun getSigAlgParams(): ByteArray? = null
            override fun getIssuerUniqueID(): BooleanArray? = null
            override fun getSubjectUniqueID(): BooleanArray? = null
            override fun getKeyUsage(): BooleanArray? = null
            override fun getBasicConstraints(): Int = -1
        }
    }
}
