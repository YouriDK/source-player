package com.source.player.data.freebox.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiUrlsTest {

    private val discovery = ApiVersionDto(
        apiVersion = "16.0",
        apiBaseUrl = "/api/",
        apiDomain = "0qfxl5j6.fbxos.fr",
        httpsAvailable = true,
        httpsPort = 20097,
    )

    @Test fun defaultHostIsTheGatewayWithItsPort() = assertEquals("192.168.1.145:20097", ApiUrls.LAN_HOST)

    @Test fun lanBaseIsHttpsOnTheGatewayByDefault() =
        assertEquals("https://192.168.1.145:20097/api/v16", ApiUrls.lanBase(discovery))

    @Test fun remoteBaseUsesTheAnnouncedDomainAndPort() =
        assertEquals("https://0qfxl5j6.fbxos.fr:20097/api/v16", ApiUrls.remoteBase(discovery))

    @Test fun remoteBaseIsNullWithoutHttps() =
        assertNull(ApiUrls.remoteBase(discovery.copy(httpsAvailable = false)))

    @Test fun apiBaseKeepsAHostThatCarriesItsPort() =
        assertEquals(
            "https://host:8443/api/v16",
            ApiUrls.apiBase("https", "host:8443", null, "/api/", "16.0"),
        )

    @Test fun normalizeHostCleansWhatWasPasted() {
        assertEquals("host:20097", ApiUrls.normalizeHost("  https://Host:20097/api_version "))
        assertEquals("192.168.1.144:20097", ApiUrls.normalizeHost("192.168.1.144:20097"))
        assertNull(ApiUrls.normalizeHost("   "))
        assertNull(ApiUrls.normalizeHost(null))
        assertNull(ApiUrls.normalizeHost("two words"))
    }

    @Test fun formerFreeboxHostMeansNoManualHost() {
        assertEquals(ApiUrls.LAN_HOST, ApiUrls.lanHost("mafreebox.freebox.fr"))
        assertEquals(ApiUrls.LAN_HOST, ApiUrls.lanHost("http://MaFreebox.freebox.fr/"))
        assertEquals(ApiUrls.LAN_HOST, ApiUrls.lanHost(null))
        assertTrue(ApiUrls.isDefaultHost("mafreebox.freebox.fr"))
    }

    @Test fun aManualHostWinsAndIsNotDefault() {
        assertEquals("192.168.1.144:20097", ApiUrls.lanHost("192.168.1.144:20097"))
        assertFalse(ApiUrls.isDefaultHost("192.168.1.144:20097"))
        assertTrue(ApiUrls.isDefaultHost(ApiUrls.LAN_HOST))
        assertTrue(ApiUrls.isDefaultHost(""))
    }

    @Test fun downloadUrlKeepsTheBase64AsIs() {
        // Source puts the raw base64 in the URL: "+", "/" and "=" stay (the gateway accepts them).
        val b64 = "L0hvbWUgQ2xvdWQv+/w=="
        assertEquals("https://192.168.1.145:20097/api/v16/dl/$b64", ApiUrls.downloadUrl(ApiUrls.lanBase(discovery), b64))
    }

    @Test fun streamingAccessBuildsTheSameDownloadUrl() {
        val base = ApiUrls.lanBase(discovery)
        val access = com.source.player.data.freebox.StreamingAccess(base, "token")
        val b64 = com.source.player.data.freebox.FreeboxPaths.toB64("fbx://Home Cloud/Musique/a.flac")
        assertEquals(ApiUrls.downloadUrl(base, b64), access.downloadUrl("fbx://Home Cloud/Musique/a.flac"))
    }
}
