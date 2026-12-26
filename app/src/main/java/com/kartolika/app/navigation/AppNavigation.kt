package com.kartolika.app.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.kartolika.app.R
import com.kartolika.app.di.ServiceLocator
import com.kartolika.app.ui.components.SettingsDrawerContent
import com.kartolika.app.ui.screens.about.AboutScreen
import com.kartolika.app.ui.screens.map.MapScreen
import com.kartolika.app.ui.screens.maps.MapsListScreen
import com.kartolika.app.ui.screens.profile.ProfileScreen
import com.kartolika.app.ui.screens.settings.SettingsScreen
import com.kartolika.app.ui.screens.splash.KartolikaSplash
import com.kartolika.app.util.StartupTimer
import kotlinx.coroutines.launch

object Routes {
    const val MAPS = "maps"
    const val MAP = "map/{mapId}"
    const val SETTINGS = "settings"
    const val ABOUT = "about"
    const val PROFILE = "profile"

    /** Ссылка на конкретную карту: Routes.map("3f2a..."). */
    fun map(mapId: String) = "map/$mapId"
}

@Composable
fun AppNavigation() {
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    var splashVisible by rememberSaveable { mutableStateOf(true) }

    // Название карты для шапки (заполняет MapScreen после загрузки данных)
    var mapScreenTitle by rememberSaveable { mutableStateOf("") }

    // Восстанавливаем сессию Supabase Auth из хранилища (если пользователь входил ранее).
    LaunchedEffect(Unit) {
        StartupTimer.mark("первая компоновка UI")
        ServiceLocator.authRepository.restoreSession()
        StartupTimer.mark("сессия Supabase восстановлена")
        ServiceLocator.rebindOwnerToCurrentUser()
        StartupTimer.mark("rebind владельцев выполнен")
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    // Закрыть drawer и уйти на экран
    val navigateFromDrawer: (String) -> Unit = { route ->
        scope.launch { drawerState.close() }
        navController.navigate(route) { launchSingleTop = true }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = currentRoute != Routes.MAP,
        drawerContent = {
            ModalDrawerSheet {
                SettingsDrawerContent(
                    onSettingsClick = { navigateFromDrawer(Routes.SETTINGS) },
                    onAboutClick = { navigateFromDrawer(Routes.ABOUT) },
                    onProfileClick = { navigateFromDrawer(Routes.PROFILE) }
                )
            }
        }
    ) {
        Scaffold(
            containerColor = if (currentRoute == Routes.MAPS || currentRoute == Routes.SETTINGS) {
                Color(0xFFF2EFE9)
            } else {
                MaterialTheme.colorScheme.surface
            },
            topBar = {
                if (currentRoute != Routes.MAPS) TopAppBar(
                    title = {
                        Text(
                            when (currentRoute) {
                                Routes.SETTINGS -> stringResource(R.string.settings_button)
                                Routes.MAP ->
                                    if (mapScreenTitle.isBlank()) "Карта" else mapScreenTitle
                                Routes.ABOUT -> "О приложении"
                                else -> stringResource(R.string.app_name)
                            }
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    navigationIcon = {
                        if (currentRoute == Routes.MAPS || currentRoute == null) {
                            IconButton(onClick = {
                                scope.launch { drawerState.open() }
                            }) {
                                Icon(
                                    imageVector = Icons.Filled.Menu,
                                    contentDescription = "Открыть меню"
                                )
                            }
                        } else if (navController.previousBackStackEntry != null) {
                            // На остальных экранах — стрелка назад
                            IconButton(onClick = { navController.popBackStack() }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.back_stack_button)
                                )
                            }
                        }
                    }
                )
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = Routes.MAPS,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                composable(Routes.MAPS) {
                    MapsListScreen(
                        onMapClick = { mapId ->
                            navController.navigate(Routes.map(mapId))
                        },
                        onMenuClick = {
                            scope.launch { drawerState.open() }
                        },
                    )
                }

                composable(
                    route = Routes.MAP,
                    arguments = listOf(navArgument("mapId") { type = NavType.StringType }),
                ) { backStackEntry ->
                    MapScreen(
                        mapId = backStackEntry.arguments?.getString("mapId").orEmpty(),
                        onTitleChange = { mapScreenTitle = it },
                    )
                }

                composable(Routes.SETTINGS) { SettingsScreen() }
                composable(Routes.PROFILE) { ProfileScreen() }
                composable(Routes.ABOUT) { AboutScreen() }
            }
        }
    }

    // Сплэш-оверлей поверх всего интерфейса: плавно тает после старта.
    AnimatedVisibility(
        visible = splashVisible,
        enter = fadeIn(),
        exit = fadeOut(tween(250)),
    ) {
        KartolikaSplash(onDismiss = { splashVisible = false })
    }
}