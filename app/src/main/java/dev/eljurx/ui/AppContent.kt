package dev.eljurx.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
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
fun MainActivityContent() {
    val app = LocalContext.current.applicationContext as EljurApp
    val session by app.sessionManager.session.collectAsState(initial = Session())

    val notifPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // запуск синхронизации после входа
    LaunchedEffect(session.isLoggedIn) {
        if (session.isLoggedIn) {
            dev.eljurx.notify.SyncWorker.schedule(app, session.syncIntervalHours)
            dev.eljurx.notify.SyncWorker.syncNow(app)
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
        val nav = rememberNavController()
        val startRoute = if (session.isLoggedIn) "home" else "login"
        val backStack by nav.currentBackStackEntryAsState()
        val currentRoute = backStack?.destination?.route

        Scaffold(
            bottomBar = {
                if (session.isLoggedIn && currentRoute in tabs.map { it.route }) {
                    NavigationBar {
                        tabs.forEach { tab ->
                            NavigationBarItem(
                                selected = currentRoute == tab.route,
                                onClick = {
                                    nav.navigate(tab.route) {
                                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                            )
                        }
                    }
                }
            },
        ) { padding ->
            NavHost(
                navController = nav,
                startDestination = startRoute,
                modifier = Modifier.padding(padding),
            ) {
                composable("login") {
                    LoginScreen(
                        onLoggedIn = {
                            nav.navigate("home") {
                                popUpTo("login") { inclusive = true }
                            }
                        },
                    )
                }
                composable("home") { HomeScreen(onOpenSettings = { nav.navigate("settings") }) }
                composable("schedule") { ScheduleScreen() }
                composable("homework") { HomeworkScreen() }
                composable("marks") { MarksScreen() }
                composable("messages") { MessagesScreen() }
                composable("settings") { SettingsScreen(onBack = { nav.popBackStack() }) }
            }
        }
    }
}
