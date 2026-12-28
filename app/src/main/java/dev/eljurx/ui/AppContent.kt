package dev.eljurx.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import dev.eljurx.ui.theme.AppStyle
import dev.eljurx.ui.theme.LocalAppStyle
import dev.eljurx.ui.theme.appCardBorder
import dev.eljurx.ui.theme.appScaffoldColor
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.remember
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import dev.eljurx.ui.widget.WidgetRefresher
import dev.eljurx.notify.SyncWorker
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dev.eljurx.EljurApp
import dev.eljurx.data.Session
import dev.eljurx.ui.home.HomeScreen
import dev.eljurx.ui.homework.HomeworkScreen
import dev.eljurx.ui.login.LoginScreen
import dev.eljurx.ui.marks.MarksScreen
import dev.eljurx.ui.messages.MessagesScreen
import dev.eljurx.ui.schedule.ScheduleScreen
import dev.eljurx.ui.settings.SettingsScreen
import dev.eljurx.ui.theme.EljurTheme

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("home", "Главная", Icons.Filled.Home),
    Tab("schedule", "Расписание", Icons.Filled.CalendarMonth),
    Tab("homework", "Домашка", Icons.Filled.DateRange),
    Tab("marks", "Оценки", Icons.Filled.Star),
    Tab("messages", "Сообщения", Icons.Filled.Email),
)

@Composable
internal fun MainActivityContent(destination: AppDestination?, onDestinationOpened: () -> Unit) {
    val app = LocalContext.current.applicationContext as EljurApp
    val session by app.sessionManager.session.collectAsState(initial = Session())

    val online by app.connectivity.online.collectAsState()
    val notifPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    val notificationsWanted = session.isLoggedIn && session.wantsNotifications
    LaunchedEffect(notificationsWanted) {
        if (Build.VERSION.SDK_INT >= 33 && notificationsWanted) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    LaunchedEffect(session.accountId, online) {
        if (session.isLoggedIn && online) runCatching { app.repository.refreshProfile() }
    }
    LaunchedEffect(session.accountId, session.syncIntervalHours) {
        if (session.isLoggedIn) SyncWorker.schedule(app, session.syncIntervalHours)
    }
    LaunchedEffect(session.scopeId, online) {
        if (session.isLoggedIn) {
            WidgetRefresher.refresh(app)
            if (online) SyncWorker.syncNow(app)
        }
    }

    val darkTheme = when (session.themeMode) {
        "light" -> false
        "dark" -> true
        else -> null
    }
    EljurTheme(
        darkTheme = darkTheme,
        accentId = session.accentId,
        amoled = session.amoled,
        styleId = session.styleId,
    ) {
        val revision by app.repository.revision.collectAsState()
        androidx.compose.runtime.CompositionLocalProvider(LocalRevision provides (revision * 2 + if (online) 1 else 0)) {
            key(session.scopeId) {
                val nav = rememberNavController()
                val startRoute = if (session.isLoggedIn) "home" else "login"
                val backStack by nav.currentBackStackEntryAsState()
                val currentRoute = backStack?.destination?.route

                fun openTab(route: String) {
                    nav.navigate(route) {
                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }

                LaunchedEffect(destination, session.isLoggedIn, currentRoute) {
                    if (destination != null && session.isLoggedIn && currentRoute != null) {
                        if (currentRoute != destination.route) openTab(destination.route)
                        onDestinationOpened()
                    }
                }

                Scaffold(
                    containerColor = appScaffoldColor(),
                    contentColor = MaterialTheme.colorScheme.onBackground,
                    bottomBar = {
                        if (session.isLoggedIn && currentRoute in tabs.map { it.route }) {
                            Column {
                                if (!online) OfflineBar(session.lastSync)
                                AppBottomNavigation(currentRoute, ::openTab)
                            }
                        }
                    },
                ) { padding ->
                    NavHost(
                        navController = nav,
                        startDestination = startRoute,
                        modifier = Modifier.padding(padding),
                    ) {
                        composable("login") { LoginScreen() }
                        composable("home") {
                            HomeScreen(
                                onOpenSettings = { nav.navigate("settings") },
                                onOpenSchedule = { openTab("schedule") },
                            )
                        }
                        composable("schedule") { ScheduleScreen() }
                        composable("homework") { HomeworkScreen() }
                        composable("marks") { MarksScreen() }
                        composable("messages") { MessagesScreen() }
                        composable("settings") { SettingsScreen(onBack = { nav.popBackStack() }) }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppBottomNavigation(currentRoute: String?, onSelect: (String) -> Unit) {
    val style = LocalAppStyle.current
    if (!style.custom) {
        // Preserve standard Material navigation in both existing styles.
        NavigationBar {
            tabs.forEach { tab ->
                NavigationBarItem(
                    selected = currentRoute == tab.route,
                    onClick = { onSelect(tab.route) },
                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                )
            }
        }
        return
    }

    val colors = MaterialTheme.colorScheme
    val floating = style == AppStyle.GLASS
    val outerShape = when (style) {
        AppStyle.GLASS -> RoundedCornerShape(30.dp)
        AppStyle.ACADEMIC -> RoundedCornerShape(8.dp)
        AppStyle.BRUTALISM -> RoundedCornerShape(2.dp)
        else -> RectangleShape
    }
    val itemShape = when (style) {
        AppStyle.GLASS -> RoundedCornerShape(22.dp)
        AppStyle.ACADEMIC -> RoundedCornerShape(5.dp)
        AppStyle.BRUTALISM -> RoundedCornerShape(2.dp)
        else -> RoundedCornerShape(8.dp)
    }
    val customPadding = if (floating) 12.dp else 0.dp

    Surface(
        modifier = Modifier.fillMaxWidth().navigationBarsPadding()
            .padding(horizontal = customPadding, vertical = if (floating) 6.dp else 0.dp),
        shape = outerShape,
        color = if (floating) colors.surfaceContainerHigh else colors.surfaceContainerLow,
        border = appCardBorder(),
        shadowElevation = if (floating) 3.dp else 0.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().selectableGroup().padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            tabs.forEach { tab ->
                val selected = currentRoute == tab.route
                val cup = style == AppStyle.CUPERTINO
                val brutal = style == AppStyle.BRUTALISM
                val tint = when {
                    !selected -> colors.onSurfaceVariant
                    cup -> colors.primary
                    brutal -> colors.onSecondaryContainer
                    else -> colors.onPrimaryContainer
                }
                val selectedBackground = when {
                    !selected || cup -> Color.Transparent
                    brutal -> colors.secondaryContainer
                    else -> colors.primaryContainer
                }
                Column(
                    modifier = Modifier.weight(1f).heightIn(min = 56.dp).clip(itemShape)
                        .background(selectedBackground)
                        .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(tab.route) })
                        .padding(horizontal = 2.dp, vertical = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(tab.icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected || brutal) FontWeight.Bold else FontWeight.Normal,
                        color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun syncTime(timestamp: Long): String = remember(timestamp) {
    if (timestamp == 0L) "Синхронизаций ещё не было"
    else "Синхронизация " + Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("dd.MM · HH:mm"))
}

@Composable
private fun OfflineBar(lastSync: Long) {
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val color = MaterialTheme.colorScheme.onSecondaryContainer
        Icon(Icons.Filled.CloudOff, null, tint = color)
        Text("Офлайн · " + syncTime(lastSync), Modifier.padding(start = 10.dp),
            style = MaterialTheme.typography.labelMedium, color = color)
    }
}
