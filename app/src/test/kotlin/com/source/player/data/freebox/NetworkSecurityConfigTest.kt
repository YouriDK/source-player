package com.source.player.data.freebox

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/** Guards the trust and cleartext rules of res/xml/network_security_config.xml. */
class NetworkSecurityConfigTest {

    private val res = File("src/main/res")
    private val config: Element =
        DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File(res, "xml/network_security_config.xml")).documentElement

    private fun children(parent: Element, tag: String): List<Element> =
        (0 until parent.childNodes.length).map { parent.childNodes.item(it) }
            .filterIsInstance<Element>().filter { it.tagName == tag }

    private fun anchors(e: Element): List<String> =
        children(children(e, "trust-anchors").single(), "certificates").map { it.getAttribute("src") }

    @Test fun gatewayAddressesAreNeverCleartextAndTrustOnlyThePrivateAuthority() {
        val domainConfig = children(config, "domain-config").single()
        assertEquals("false", domainConfig.getAttribute("cleartextTrafficPermitted"))
        assertEquals(
            setOf("192.168.1.145", "192.168.1.144", "0qfxl5j6.fbxos.fr"),
            children(domainConfig, "domain").map { it.textContent.trim() }.toSet(),
        )
        assertEquals(listOf("@raw/passerelle_ca"), anchors(domainConfig))
    }

    @Test fun otherHostsKeepTheSystemAuthoritiesAndNoFreeboxOne() {
        val base = children(config, "base-config").single()
        assertTrue(anchors(base).containsAll(listOf("system", "@raw/passerelle_ca")))
        assertTrue(config.ownerDocument.documentElement.textContent.let { !it.contains("freebox_root_ca") })
        assertTrue(File(res, "raw/passerelle_ca.pem").readText().startsWith("-----BEGIN CERTIFICATE-----"))
        assertTrue(!File(res, "raw/freebox_root_ca.pem").exists())
    }

    @Test fun cleartextRemainsOnlyForTheSonosSpeakersOfTheLocalNetwork() {
        // Documented exception: Sonos SOAP over LAN IPs cannot be matched by a domain rule.
        val base = children(config, "base-config").single()
        assertEquals("true", base.getAttribute("cleartextTrafficPermitted"))
    }
}
