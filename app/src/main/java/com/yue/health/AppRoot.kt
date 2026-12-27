package com.yue.health

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.yue.health.core.data.NavBarConfig
import com.yue.health.core.design.BodyTeal
import com.yue.health.core.design.HealthCard
import com.yue.health.core.design.LabPurple
import com.yue.health.core.design.MedAmber
import com.yue.health.core.design.OpticsBlue
import com.yue.health.core.design.PeriodPink
import com.yue.health.feature.backup.DataSyncScreen
import com.yue.health.feature.body.BodyFieldManageScreen
import com.yue.health.feature.body.BodyScreen
import com.yue.health.feature.body.BodyTrendScreen
import com.yue.health.feature.cycle.CycleRecordListScreen
import com.yue.health.feature.cycle.CycleScreen
import com.yue.health.feature.cycle.CycleSettingsScreen
import com.yue.health.feature.lab.CompareScreen
import com.yue.health.feature.lab.LabScreen
import com.yue.health.feature.lab.ReportDetailScreen
import com.yue.health.feature.med.MedDetailScreen
import com.yue.health.feature.med.MedEditScreen
import com.yue.health.feature.med.MedScreen
import com.yue.health.feature.optics.ExamEditScreen
import com.yue.health.feature.optics.ExamListScreen
import com.yue.health.feature.optics.GlassesEditScreen
import com.yue.health.feature.optics.GlassesListScreen
import com.yue.health.feature.optics.OpticsScreen
import com.yue.health.feature.settings.NavBarSettingsScreen
import com.yue.health.feature.settings.SettingsScreen

/** 底部 5 个 Tab 的默认顺序：身体 / 经期 / 眼镜 / 体检 / 药品，用户可在「设置 → 导航栏」里排序与隐藏（v1.17.0）。 */
enum class HealthTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val accent: Color
) {
    BODY("body", "身体", Icons.Rounded.MonitorWeight, BodyTeal),
    CYCLE("cycle", "经期", Icons.Rounded.WaterDrop, PeriodPink),
    OPTICS("optics", "眼镜", Icons.Rounded.Visibility, OpticsBlue),
    LAB("lab", "体检", Icons.Rounded.Description, LabPurple),
    MED("med", "药品", Icons.Rounded.Medication, MedAmber)
}

private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_NAV_SETTINGS = "settings/nav"
private const val ROUTE_DATA_SYNC = "settings/data"
private const val ROUTE_BODY_TREND = "body/trend/{fieldId}"
private const val ROUTE_BODY_FIELDS = "body/fields"
private const val ROUTE_CYCLE_RECORDS = "cycle/records"
private const val ROUTE_CYCLE_SETTINGS = "cycle/settings"
private const val ROUTE_OPTICS_EXAMS = "optics/exams"
private const val ROUTE_OPTICS_GLASSES = "optics/glasses"
private const val ROUTE_OPTICS_EXAM_EDIT = "optics/exams/edit?examId={examId}"
private const val ROUTE_OPTICS_GLASSES_EDIT = "optics/glasses/edit?glassesId={glassesId}&examId={examId}"
private const val ROUTE_LAB_REPORT = "lab/report/{reportId}?page={page}"
private const val ROUTE_LAB_COMPARE = "lab/compare/{reportId}"
private const val ROUTE_MED_DETAIL = "med/detail/{medicationId}"
private const val ROUTE_MED_EDIT = "med/edit?medicationId={medicationId}"

/**
 * 页面转场。
 *
 * - 前进：二级页从底部 100% 滑上来盖住下页，下页缩到 0.96（300ms）；Tab 间切换为轻淡入淡出；
 * - 返回：**不做任何动画**，直接瞬间切回上一页（与 StudentInfo 那种 `when(route)` 换页的返回一致），
 *   包括二级页返回和 Tab 间的系统返回。
 */
private object PageTransitions {
    private const val PUSH_MS = 300

    /** 下层页面（上一页）被上层页面盖住时的缩小比例。 */
    private const val UNDER_SCALE = 0.96f

    private val DecelEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

    private fun AnimatedContentTransitionScope<NavBackStackEntry>.isTabSwitch(): Boolean {
        val tabs = HealthTab.entries.map { it.route }.toSet()
        return initialState.destination.route in tabs && targetState.destination.route in tabs
    }

    private val TabEnter = fadeIn(tween(durationMillis = 150, delayMillis = 90))
    private val TabExit = fadeOut(tween(durationMillis = 100))

    val enter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        if (isTabSwitch()) {
            TabEnter
        } else {
            slideInVertically(tween(PUSH_MS, easing = DecelEasing)) { it }
        }
    }

    val exit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        if (isTabSwitch()) {
            TabExit
        } else {
            scaleOut(tween(PUSH_MS, easing = DecelEasing), targetScale = UNDER_SCALE)
        }
    }

    /** 返回：无动画，瞬间显示上一页。 */
    val popEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        EnterTransition.None
    }

    /** 返回：无动画，当前页瞬间消失。 */
    val popExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        ExitTransition.None
    }

    /**
     * 侧边手势返回（预测性返回，Android 14+ 手势导航）：也必须显式关闭，
     * 否则 NavHost 会走默认的 predictivePop 转场（淡入 + 缩到 0.7），
     * 也就是边滑边缩小的预览动画——点左上角返回没有动画、但手势返回有，就是这个原因。
     */
    val predictivePopEnter: AnimatedContentTransitionScope<NavBackStackEntry>.(Int) -> EnterTransition = {
        EnterTransition.None
    }

    val predictivePopExit: AnimatedContentTransitionScope<NavBackStackEntry>.(Int) -> ExitTransition = {
        ExitTransition.None
    }
}

/** [openCycleTabSignal] 递增时切到经期 Tab（例如点击经期提醒通知）。 */
@Composable
fun AppRoot(openCycleTabSignal: Int = 0) {
    val context = LocalContext.current
    val store = remember { (context.applicationContext as HealthApp).settingsStore }
    // 先等底栏配置读完再渲染 NavHost：避免首帧停在默认 Tab 再跳走，也让 startDestination 取第一个可见标签。
    val navConfig by store.navBarConfig.collectAsStateWithLifecycle(initialValue = null)
    val config = navConfig ?: run {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        )
        return
    }
    AppRootContent(openCycleTabSignal = openCycleTabSignal, navConfig = config)
}

@Composable
private fun AppRootContent(openCycleTabSignal: Int, navConfig: NavBarConfig) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val tabRoutes = remember { HealthTab.entries.map { it.route }.toSet() }
    val visibleTabs = remember(navConfig) {
        navConfig.visible.mapNotNull { route -> HealthTab.entries.firstOrNull { it.route == route } }
    }
    val visibleRoutes = remember(visibleTabs) { visibleTabs.map { it.route } }
    val showBottomBar = currentRoute != null && currentRoute in tabRoutes
    // 启动页取首次加载时第一个可见标签并固定：之后用户调整顺序不会重建 NavHost 导航图（不会丢返回栈）。
    val startDestination = remember { visibleTabs.first().route }

    fun selectTab(tab: HealthTab) {
        navController.navigate(tab.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(openCycleTabSignal) {
        if (openCycleTabSignal > 0) selectTab(HealthTab.CYCLE)
    }

    // 留在哪个 Tab 上（离开 Tab 进设置页时也记住），用于配置变更后判断返回时是否要跳走。
    var lastTabRoute by remember { mutableStateOf<String?>(null) }
    var redirectOnReturn by remember { mutableStateOf(false) }
    val currentTabRoute = currentRoute?.takeIf { it in tabRoutes }
    LaunchedEffect(currentTabRoute) {
        if (currentTabRoute != null) {
            lastTabRoute = currentTabRoute
            if (redirectOnReturn) {
                redirectOnReturn = false
                // 返回后发现原 Tab 已被隐藏：切到第一个可见标签（通知深链临时打开的隐藏 Tab 不受影响）。
                if (currentTabRoute !in visibleRoutes) selectTab(visibleTabs.first())
            }
        }
    }
    LaunchedEffect(navConfig) {
        if (currentTabRoute == null) {
            // 配置在设置页里被修改：记录返回时是否需要重定向
            redirectOnReturn = lastTabRoute != null && lastTabRoute !in visibleRoutes
        } else if (currentTabRoute !in visibleRoutes) {
            selectTab(visibleTabs.first())
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar) {
                HealthBottomBar(
                    tabs = visibleTabs,
                    currentRoute = currentRoute,
                    onSelect = ::selectTab
                )
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.padding(innerPadding),
            enterTransition = PageTransitions.enter,
            exitTransition = PageTransitions.exit,
            popEnterTransition = PageTransitions.popEnter,
            popExitTransition = PageTransitions.popExit,
            predictivePopEnterTransition = PageTransitions.predictivePopEnter,
            predictivePopExitTransition = PageTransitions.predictivePopExit
        ) {
            composable(HealthTab.BODY.route) {
                PageSurface {
                    BodyScreen(
                        onOpenSettings = { navController.navigate(ROUTE_SETTINGS) { launchSingleTop = true } },
                        onOpenTrend = { fieldId ->
                            navController.navigate("body/trend/$fieldId") { launchSingleTop = true }
                        },
                        onOpenFields = { navController.navigate(ROUTE_BODY_FIELDS) { launchSingleTop = true } }
                    )
                }
            }
            composable(
                route = ROUTE_BODY_TREND,
                arguments = listOf(navArgument("fieldId") { type = NavType.LongType })
            ) { entry ->
                val fieldId = entry.arguments?.getLong("fieldId") ?: 0L
                PageSurface {
                    BodyTrendScreen(
                        initialFieldId = fieldId,
                        onBack = { navController.popBackStack() }
                    )
                }
            }
            composable(ROUTE_BODY_FIELDS) {
                PageSurface { BodyFieldManageScreen(onBack = { navController.popBackStack() }) }
            }
            composable(HealthTab.CYCLE.route) {
                PageSurface {
                    CycleScreen(
                        onOpenSettings = { navController.navigate(ROUTE_SETTINGS) { launchSingleTop = true } },
                        onOpenRecords = { navController.navigate(ROUTE_CYCLE_RECORDS) { launchSingleTop = true } }
                    )
                }
            }
            composable(HealthTab.OPTICS.route) {
                PageSurface {
                    OpticsScreen(
                        onOpenSettings = { navController.navigate(ROUTE_SETTINGS) { launchSingleTop = true } },
                        onAddGlasses = {
                            navController.navigate("optics/glasses/edit?glassesId=0&examId=0") { launchSingleTop = true }
                        },
                        onAddExam = {
                            navController.navigate("optics/exams/edit?examId=0") { launchSingleTop = true }
                        },
                        onOpenExams = { navController.navigate(ROUTE_OPTICS_EXAMS) { launchSingleTop = true } },
                        onOpenGlassesRecords = { navController.navigate(ROUTE_OPTICS_GLASSES) { launchSingleTop = true } }
                    )
                }
            }
            composable(ROUTE_OPTICS_GLASSES) {
                PageSurface {
                    GlassesListScreen(
                        onBack = { navController.popBackStack() },
                        onAddGlasses = {
                            navController.navigate("optics/glasses/edit?glassesId=0&examId=0") { launchSingleTop = true }
                        },
                        onOpenGlasses = { id ->
                            navController.navigate("optics/glasses/edit?glassesId=$id&examId=0") { launchSingleTop = true }
                        }
                    )
                }
            }
            composable(
                route = ROUTE_OPTICS_GLASSES_EDIT,
                arguments = listOf(
                    navArgument("glassesId") { type = NavType.LongType; defaultValue = 0L },
                    navArgument("examId") { type = NavType.LongType; defaultValue = 0L }
                )
            ) { entry ->
                PageSurface {
                    GlassesEditScreen(
                        glassesId = entry.arguments?.getLong("glassesId") ?: 0L,
                        examId = entry.arguments?.getLong("examId") ?: 0L,
                        onBack = { navController.popBackStack() }
                    )
                }
            }
            composable(ROUTE_OPTICS_EXAMS) {
                PageSurface {
                    ExamListScreen(
                        onBack = { navController.popBackStack() },
                        onAddExam = {
                            navController.navigate("optics/exams/edit?examId=0") { launchSingleTop = true }
                        },
                        onOpenExam = { id ->
                            navController.navigate("optics/exams/edit?examId=$id") { launchSingleTop = true }
                        }
                    )
                }
            }
            composable(
                route = ROUTE_OPTICS_EXAM_EDIT,
                arguments = listOf(navArgument("examId") { type = NavType.LongType; defaultValue = 0L })
            ) { entry ->
                PageSurface {
                    ExamEditScreen(
                        examId = entry.arguments?.getLong("examId") ?: 0L,
                        onBack = { navController.popBackStack() },
                        onCreateGlasses = { id ->
                            navController.popBackStack()
                            navController.navigate("optics/glasses/edit?glassesId=0&examId=$id") {
                                launchSingleTop = true
                            }
                        }
                    )
                }
            }
            composable(HealthTab.LAB.route) {
                PageSurface {
                    LabScreen(
                        onOpenSettings = { navController.navigate(ROUTE_SETTINGS) { launchSingleTop = true } },
                        onOpenReport = { id ->
                            navController.navigate("lab/report/$id?page=0") { launchSingleTop = true }
                        }
                    )
                }
            }
            composable(
                route = ROUTE_LAB_REPORT,
                arguments = listOf(
                    navArgument("reportId") { type = NavType.LongType },
                    navArgument("page") { type = NavType.IntType; defaultValue = 0 }
                )
            ) { entry ->
                PageSurface {
                    ReportDetailScreen(
                        reportId = entry.arguments?.getLong("reportId") ?: 0L,
                        initialPage = (entry.arguments?.getInt("page") ?: 1) - 1,
                        onBack = { navController.popBackStack() },
                        onOpenCompare = { id ->
                            navController.navigate("lab/compare/$id") { launchSingleTop = true }
                        }
                    )
                }
            }
            composable(
                route = ROUTE_LAB_COMPARE,
                arguments = listOf(navArgument("reportId") { type = NavType.LongType })
            ) { entry ->
                PageSurface {
                    CompareScreen(
                        reportId = entry.arguments?.getLong("reportId") ?: 0L,
                        onBack = { navController.popBackStack() }
                    )
                }
            }
            composable(ROUTE_SETTINGS) {
                PageSurface {
                    SettingsScreen(
                        onBack = { navController.popBackStack() },
                        onOpenCycleSettings = { navController.navigate(ROUTE_CYCLE_SETTINGS) { launchSingleTop = true } },
                        onOpenDataSync = { navController.navigate(ROUTE_DATA_SYNC) { launchSingleTop = true } },
                        onOpenNavBar = { navController.navigate(ROUTE_NAV_SETTINGS) { launchSingleTop = true } }
                    )
                }
            }
            composable(ROUTE_NAV_SETTINGS) {
                PageSurface {
                    NavBarSettingsScreen(onBack = { navController.popBackStack() })
                }
            }
            composable(ROUTE_DATA_SYNC) {
                PageSurface {
                    DataSyncScreen(onBack = { navController.popBackStack() })
                }
            }
            composable(HealthTab.MED.route) {
                PageSurface {
                    MedScreen(
                        onOpenSettings = { navController.navigate(ROUTE_SETTINGS) { launchSingleTop = true } },
                        onOpenMedication = { id ->
                            navController.navigate("med/detail/$id") { launchSingleTop = true }
                        },
                        onAddMedication = {
                            navController.navigate("med/edit?medicationId=0") { launchSingleTop = true }
                        }
                    )
                }
            }
            composable(
                route = ROUTE_MED_DETAIL,
                arguments = listOf(navArgument("medicationId") { type = NavType.LongType })
            ) { entry ->
                PageSurface {
                    MedDetailScreen(
                        medicationId = entry.arguments?.getLong("medicationId") ?: 0L,
                        onBack = { navController.popBackStack() },
                        onEditMedication = { id ->
                            navController.navigate("med/edit?medicationId=$id") { launchSingleTop = true }
                        }
                    )
                }
            }
            composable(
                route = ROUTE_MED_EDIT,
                arguments = listOf(navArgument("medicationId") { type = NavType.LongType; defaultValue = 0L })
            ) { entry ->
                PageSurface {
                    MedEditScreen(
                        medicationId = entry.arguments?.getLong("medicationId") ?: 0L,
                        onBack = { navController.popBackStack() },
                        onSaved = { id ->
                            // 新增保存后直接进详情页，并移除编辑页出栈（返回不会回到已保存的编辑页）
                            navController.navigate("med/detail/$id") {
                                popUpTo("med/edit?medicationId=0") { inclusive = true }
                            }
                        }
                    )
                }
            }
            composable(ROUTE_CYCLE_RECORDS) {
                PageSurface { CycleRecordListScreen(onBack = { navController.popBackStack() }) }
            }
            composable(ROUTE_CYCLE_SETTINGS) {
                PageSurface { CycleSettingsScreen(onBack = { navController.popBackStack() }) }
            }
        }
    }
}

/**
 * 给每个页面铺一层不透明的主题背景色。
 *
 * 页面自身只有内容没有背景，转场滑动时两页重叠，下层页面的内容（如标题栏图标）会从上层页面的
 * 空白间隙透出来，所以这里统一给每个路由包一层实色底。
 */
@Composable
private fun PageSurface(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        content()
    }
}

@Composable
private fun HealthBottomBar(
    tabs: List<HealthTab>,
    currentRoute: String?,
    onSelect: (HealthTab) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    androidx.compose.foundation.layout.Column {
        HorizontalDivider(color = scheme.outlineVariant)
        NavigationBar(
            containerColor = scheme.surface,
            tonalElevation = 0.dp
        ) {
            tabs.forEach { tab ->
                val selected = currentRoute == tab.route
                NavigationBarItem(
                    selected = selected,
                    onClick = { if (!selected) onSelect(tab) },
                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                    label = { Text(tab.label, style = MaterialTheme.typography.labelMedium) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = tab.accent,
                        selectedTextColor = tab.accent,
                        indicatorColor = tab.accent.copy(alpha = 0.14f),
                        unselectedIconColor = scheme.onSurfaceVariant,
                        unselectedTextColor = scheme.onSurfaceVariant
                    )
                )
            }
        }
    }
}

/**
 * M0 占位页：统一顶栏（标题 + 右上角设置入口）+ 当前模块说明卡。
 * 后续里程碑由各 feature 包的实际页面替换。
 */
@Composable
fun ModulePlaceholder(
    title: String,
    headline: String,
    description: String,
    milestone: String,
    accent: Color,
    onOpenSettings: () -> Unit
) {
    androidx.compose.foundation.layout.Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Rounded.Settings, contentDescription = "设置")
            }
        }
        Spacer(Modifier.height(12.dp))
        HealthCard {
            PlaceholderContent(headline, description, milestone, accent)
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = "当前为 M0 工程骨架，该页面将在后续里程碑按方案落地。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ColumnScope.PlaceholderContent(
    headline: String,
    description: String,
    milestone: String,
    accent: Color
) {
    Text(text = headline, style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(6.dp))
    Text(
        text = description,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(14.dp))
    Surface(shape = CircleShape, color = accent.copy(alpha = 0.14f)) {
        Text(
            text = "$milestone 交付",
            style = MaterialTheme.typography.labelMedium,
            color = accent,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
