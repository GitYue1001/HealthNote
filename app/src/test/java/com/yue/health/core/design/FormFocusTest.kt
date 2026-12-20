package com.yue.health.core.design

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FormFocusTest {
    @Test
    fun next_form_order_moves_to_following_slot() {
        val orders = listOf(0, 1, 2)
        assertEquals(1, nextFormOrder(orders, 0))
        assertEquals(2, nextFormOrder(orders, 1))
        // 最后一个输入框回车：没有下一项（控制器会收起键盘）
        assertNull(nextFormOrder(orders, 2))
    }

    @Test
    fun next_form_order_skips_unregistered_and_keeps_gaps() {
        // 轴位(2) 因散光为 0 被禁用未注册：柱镜(1) 回车直接到右眼球镜(3)
        val orders = listOf(0, 1, 3, 4)
        assertEquals(1, nextFormOrder(orders, 0))
        assertEquals(3, nextFormOrder(orders, 1))
        assertEquals(4, nextFormOrder(orders, 3))
        assertNull(nextFormOrder(orders, 4))
        // 身体记录弹层：可见字段 0..n-1 之后是备注(1000)
        assertEquals(1000, nextFormOrder(listOf(0, 1, 2, 1000), 2))
    }

    @Test
    fun next_form_order_single_slot_or_unknown_has_no_next() {
        assertNull(nextFormOrder(listOf(0), 0))
        assertNull(nextFormOrder(listOf(0, 1), 9))
        assertNull(nextFormOrder(emptyList(), 0))
    }
}
