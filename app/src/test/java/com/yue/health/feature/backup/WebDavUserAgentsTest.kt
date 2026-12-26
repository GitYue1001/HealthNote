package com.yue.health.feature.backup

import org.junit.Assert.assertEquals
import org.junit.Test

class WebDavUserAgentsTest {

    @Test
    fun blank_or_whitespace_falls_back_to_default() {
        assertEquals(WebDavUserAgents.DEFAULT, WebDavUserAgents.resolve(""))
        assertEquals(WebDavUserAgents.DEFAULT, WebDavUserAgents.resolve("   \t "))
        assertEquals("HealthNote/1.10", WebDavUserAgents.DEFAULT)
    }

    @Test
    fun custom_user_agent_is_trimmed_and_kept() {
        assertEquals("MyClient/2.0", WebDavUserAgents.resolve("  MyClient/2.0  "))
    }

    @Test
    fun zotero_8_preset_resolves_to_zotero_8() {
        assertEquals("Zotero/8.0", WebDavUserAgents.ZOTERO_8)
        assertEquals("Zotero/8.0", WebDavUserAgents.resolve(WebDavUserAgents.ZOTERO_8))
    }

    @Test
    fun config_defaults_to_empty_user_agent() {
        val cfg = WebDavConfig("https://nas.example.com/dav", "u", "p")
        assertEquals("", cfg.userAgent)
        assertEquals("Zotero/8.0", cfg.copy(userAgent = WebDavUserAgents.ZOTERO_8).userAgent)
    }
}
