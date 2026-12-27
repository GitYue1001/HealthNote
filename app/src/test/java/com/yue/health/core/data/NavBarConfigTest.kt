package com.yue.health.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class NavBarConfigTest {

    @Test
    fun parseDefaultsWhenMissing() {
        val cfg = NavBarConfig.parse(null, null)
        assertEquals(listOf("body", "cycle", "optics", "lab", "med"), cfg.order)
        assertEquals(emptySet<String>(), cfg.hidden)
        assertEquals(cfg.order, cfg.visible)
    }

    @Test
    fun parseKeepsCustomOrderAndHidden() {
        val cfg = NavBarConfig.parse("cycle,body,lab,optics,med", "med,lab")
        assertEquals(listOf("cycle", "body", "lab", "optics", "med"), cfg.order)
        assertEquals(setOf("lab", "med"), cfg.hidden)
        assertEquals(listOf("cycle", "body", "optics"), cfg.visible)
    }

    @Test
    fun parseDropsUnknownAndDuplicates() {
        val cfg = NavBarConfig.parse("cycle,unknown,cycle,body", "nope,body")
        assertEquals(listOf("cycle", "body", "optics", "lab", "med"), cfg.order)
        assertEquals(setOf("body"), cfg.hidden)
    }

    @Test
    fun parseAppendsMissingDefaultsInDefaultOrder() {
        val cfg = NavBarConfig.parse("med,lab", "")
        assertEquals(listOf("med", "lab", "body", "cycle", "optics"), cfg.order)
    }

    @Test
    fun parseRevealsFirstWhenAllHidden() {
        val cfg = NavBarConfig.parse("optics,body,cycle,lab,med", "optics,body,cycle,lab,med")
        assertEquals(listOf("optics"), cfg.visible)
        assertEquals(setOf("body", "cycle", "lab", "med"), cfg.hidden)
    }

    @Test
    fun parseTrimsAndIgnoresEmptySegments() {
        val cfg = NavBarConfig.parse(" cycle , , body ", " , med ")
        assertEquals(listOf("cycle", "body", "optics", "lab", "med"), cfg.order)
        assertEquals(setOf("med"), cfg.hidden)
    }

    @Test
    fun moveDownSwapsWithNext() {
        val moved = NavBarConfig.DEFAULT.move(0, 1)
        assertEquals(listOf("cycle", "body", "optics", "lab", "med"), moved.order)
        assertEquals(emptySet<String>(), moved.hidden)
    }

    @Test
    fun moveFirstToLastAndLastToFirst() {
        val toLast = NavBarConfig.DEFAULT.move(0, 4)
        assertEquals(listOf("cycle", "optics", "lab", "med", "body"), toLast.order)
        val toFirst = toLast.move(4, 0)
        assertEquals(NavBarConfig.DEFAULT_ORDER, toFirst.order)
    }

    @Test
    fun moveKeepsHiddenSet() {
        val cfg = NavBarConfig(NavBarConfig.DEFAULT_ORDER, setOf("lab"))
        val moved = cfg.move(3, 0)
        assertEquals(listOf("lab", "body", "cycle", "optics", "med"), moved.order)
        assertEquals(setOf("lab"), moved.hidden)
    }

    @Test
    fun moveInvalidIndexIsNoOp() {
        val cfg = NavBarConfig.DEFAULT
        assertSame(cfg, cfg.move(2, 2))
        assertSame(cfg, cfg.move(-1, 2))
        assertSame(cfg, cfg.move(0, 9))
    }

    @Test
    fun hideAndShowTab() {
        val hidden = NavBarConfig.DEFAULT.setVisible("optics", false)
        assertEquals(setOf("optics"), hidden.hidden)
        assertEquals(listOf("body", "cycle", "lab", "med"), hidden.visible)
        val shown = hidden.setVisible("optics", true)
        assertEquals(emptySet<String>(), shown.hidden)
        assertEquals(NavBarConfig.DEFAULT_ORDER, shown.visible)
    }

    @Test
    fun hideLastVisibleIsRejected() {
        var cfg: NavBarConfig = NavBarConfig.DEFAULT
        cfg = cfg.setVisible("body", false).setVisible("cycle", false)
            .setVisible("optics", false).setVisible("lab", false)
        assertEquals(listOf("med"), cfg.visible)
        val after = cfg.setVisible("med", false)
        assertEquals(listOf("med"), after.visible)
        assertEquals(setOf("body", "cycle", "optics", "lab"), after.hidden)
    }

    @Test
    fun setVisibleUnknownIdIsNoOp() {
        val cfg = NavBarConfig.DEFAULT
        assertSame(cfg, cfg.setVisible("settings", false))
        assertSame(cfg, cfg.setVisible("settings", true))
    }
}
