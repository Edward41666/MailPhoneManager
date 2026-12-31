package com.mailphonemanager.app.ui

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.mailphonemanager.app.R
import com.mailphonemanager.app.data.prefs.AppSettings
import com.mailphonemanager.app.di.AppContainer
import com.mailphonemanager.app.ui.components.LoadingScreen
import com.mailphonemanager.app.ui.home.HomeScreen
import com.mailphonemanager.app.ui.lock.LockScreen
import com.mailphonemanager.app.ui.mail.ComposeScreen
import com.mailphonemanager.app.ui.mail.MailScreen
import com.mailphonemanager.app.ui.mail.MessageDetailScreen
import com.mailphonemanager.app.ui.phone.NumberEditScreen
import com.mailphonemanager.app.ui.phone.PhoneScreen
import com.mailphonemanager.app.ui.settings.AccountsScreen
import com.mailphonemanager.app.ui.settings.BackupScreen
import com.mailphonemanager.app.ui.settings.IntegrationsScreen
import com.mailphonemanager.app.ui.settings.PrivacyScreen
import com.mailphonemanager.app.ui.settings.SettingsScreen
import com.mailphonemanager.app.ui.settings.StorageScreen
import com.mailphonemanager.app.ui.temp.TempMailScreen
import com.mailphonemanager.app.ui.temp.TempPhoneScreen
import com.mailphonemanager.app.ui.theme.MpmTheme
import com.mailphonemanager.app.ui.vault.VaultEditScreen
import com.mailphonemanager.app.ui.vault.VaultScreen

private data class BottomItem(val route: String, val labelRes: Int, val icon: ImageVector)

private val bottomItems = listOf(
    BottomItem(Routes.HOME, R.string.nav_home, Icons.Filled.Home),
    BottomItem(Routes.MAIL, R.string.nav_mail, Icons.Filled.Email),
    BottomItem(Routes.PHONE, R.string.nav_phone, Icons.Filled.Phone),
    BottomItem(Routes.VAULT, R.string.nav_vault, Icons.Filled.Lock),
    BottomItem(Routes.SETTINGS, R.string.nav_settings, Icons.Filled.Settings)
)

@Composable
fun MpmApp(container: AppContainer) {
    val settings by container.settingsStore.settings.collectAsStateWithLifecycle()
    val unlocked by container.appLock.unlockedInSession.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(settings.language, settings.loaded) {
        if (!settings.loaded) return@LaunchedEffect
        val desired = LocaleListCompat.forLanguageTags(settings.language)
        if (AppCompatDelegate.getApplicationLocales().toLanguageTags() != desired.toLanguageTags()) {
            AppCompatDelegate.setApplicationLocales(desired)
        }
    }

    MpmTheme(themeSetting = settings.theme) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            when {
                !settings.loaded -> LoadingScreen()
                settings.lockEnabled && !unlocked -> LockScreen(container)
                else -> MainNavigation(container)
            }
        }
    }
}

@Composable
private fun MainNavigation(container: AppContainer) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = bottomItems.any { it.route == currentRoute }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    bottomItems.forEach { item ->
                        NavigationBarItem(
                            selected = currentRoute == item.route,
                            onClick = { navController.navigateTopLevel(item.route) },
                            icon = { Icon(item.icon, contentDescription = null) },
                            label = { Text(stringResource(item.labelRes), maxLines = 1) }
                        )
                    }
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(padding)
        ) {
            composable(Routes.HOME) { HomeScreen(container, navController) }
            composable(Routes.MAIL) { MailScreen(container, navController) }
            composable(Routes.PHONE) { PhoneScreen(container, navController) }
            composable(Routes.VAULT) { VaultScreen(container, navController) }
            composable(Routes.SETTINGS) { SettingsScreen(container, navController) }
            composable(Routes.TEMP_MAIL) { TempMailScreen(container, navController) }
            composable(Routes.TEMP_PHONE) { TempPhoneScreen(container, navController) }

            composable(
                route = Routes.MESSAGE,
                arguments = listOf(navArgument("messageId") { type = NavType.StringType })
            ) { entry ->
                MessageDetailScreen(container, navController, entry.arguments?.getString("messageId").orEmpty())
            }
            composable(
                route = Routes.COMPOSE,
                arguments = listOf(
                    navArgument("account") { type = NavType.StringType; defaultValue = "" },
                    navArgument("mode") { type = NavType.StringType; defaultValue = "new" },
                    navArgument("draftId") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("messageId") { type = NavType.StringType; nullable = true; defaultValue = null }
                )
            ) { entry ->
                ComposeScreen(
                    container = container,
                    navController = navController,
                    account = entry.arguments?.getString("account").orEmpty(),
                    mode = entry.arguments?.getString("mode") ?: "new",
                    draftId = entry.arguments?.getString("draftId"),
                    sourceMessageId = entry.arguments?.getString("messageId")
                )
            }
            composable(
                route = Routes.NUMBER_EDIT,
                arguments = listOf(navArgument("id") { type = NavType.StringType; defaultValue = "-1" })
            ) { entry ->
                NumberEditScreen(container, navController, entry.arguments?.getString("id")?.toLongOrNull() ?: -1L)
            }
            composable(
                route = Routes.VAULT_EDIT,
                arguments = listOf(
                    navArgument("id") { type = NavType.StringType; defaultValue = "-1" },
                    navArgument("type") { type = NavType.StringType; defaultValue = "NOTE" }
                )
            ) { entry ->
                VaultEditScreen(
                    container = container,
                    navController = navController,
                    itemId = entry.arguments?.getString("id")?.toLongOrNull() ?: -1L,
                    initialType = entry.arguments?.getString("type") ?: "NOTE"
                )
            }
            composable(Routes.ACCOUNTS) { AccountsScreen(container, navController) }
            composable(Routes.BACKUP) { BackupScreen(container, navController) }
            composable(Routes.INTEGRATIONS) { IntegrationsScreen(container, navController) }
            composable(Routes.STORAGE) { StorageScreen(container, navController) }
            composable(Routes.PRIVACY) { PrivacyScreen(navController) }
        }
    }
}

private fun NavHostController.navigateTopLevel(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
