package com.yue.health.core.data

/**
 * 底栏标签配置（纯数据 + 纯函数，便于 JVM 单测）。
 *
 * [order] 是全部标签 id 的完整排列（含被隐藏的，保留其相对位置）；
 * [hidden] 是不显示在底栏的标签 id 集合。至少保留 1 个可见标签。
 */
data class NavBarConfig(
    val order: List<String>,
    val hidden: Set<String>
) {
    /** 实际显示在底栏的标签 id，按用户设定顺序。 */
    val visible: List<String> get() = order.filter { it !in hidden }

    /** 把 [from] 位置的标签移到 [to] 位置；越界或原地不动返回自身。 */
    fun move(from: Int, to: Int): NavBarConfig {
        if (from == to || from !in order.indices || to !in order.indices) return this
        val list = order.toMutableList()
        val item = list.removeAt(from)
        list.add(to, item)
        return copy(order = list)
    }

    /** 显示或隐藏指定标签；隐藏时拒绝把最后一个可见标签也隐藏掉。 */
    fun setVisible(id: String, shown: Boolean): NavBarConfig {
        if (id !in order) return this
        if (shown) return if (id in hidden) copy(hidden = hidden - id) else this
        if (id in hidden) return this
        if (visible.size <= 1) return this
        return copy(hidden = hidden + id)
    }

    companion object {
        /** 默认顺序：身体 / 经期 / 眼镜 / 体检 / 药品，与 [com.yue.health.HealthTab] 的 route 对应。 */
        val DEFAULT_ORDER: List<String> = listOf("body", "cycle", "optics", "lab", "med")
        val DEFAULT = NavBarConfig(DEFAULT_ORDER, emptySet())

        /**
         * 从持久化的逗号分隔字符串恢复配置：
         * 丢弃未知 / 重复 id，缺失的标签按默认顺序补到末尾，忽略未知隐藏项；
         * 若全部被隐藏则回退为显示排列中的第一个标签。
         */
        fun parse(
            orderRaw: String?,
            hiddenRaw: String?,
            defaults: List<String> = DEFAULT_ORDER
        ): NavBarConfig {
            val known = defaults.toSet()
            val parsedOrder = orderRaw.orEmpty().split(',').map { it.trim() }.filter { it in known }
            val order = (parsedOrder + defaults).distinct()
            val hidden = hiddenRaw.orEmpty().split(',').map { it.trim() }.filter { it in known }.toSet()
            val fixedHidden = if (order.none { it !in hidden }) hidden - order.first() else hidden
            return NavBarConfig(order, fixedHidden)
        }
    }
}
