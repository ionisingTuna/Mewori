package com.mewori.app.core.navigation

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.mewori.app.R
import com.mewori.app.feature.calendar.CalendarScreen
import com.mewori.app.feature.dailypage.DailyPageScreen
import com.mewori.app.feature.diary.DiaryEntryScreen
import com.mewori.app.feature.diary.DiaryScreen
import com.mewori.app.feature.gallery.MediaGalleryScreen
import com.mewori.app.feature.notifications.NotificationsScreen
import com.mewori.app.feature.search.SearchScreen
import com.mewori.app.feature.settings.SettingsScreen
import com.mewori.app.feature.upcoming.UpcomingEventsScreen
import com.mewori.app.feature.widget.MeworiWidgetRouter
import com.mewori.app.ui.theme.MeworiThemeTokens
import java.time.LocalDate

@Composable
fun MeworiNavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    pendingWidgetDestination: String? = null,
    pendingWidgetNonce: Long = 0L,
    onConsumeWidgetDestination: () -> Unit = {},
    onAppLockSessionUnlocked: () -> Unit = {},
    isAppLocked: Boolean = false,
) {
    val colors = MeworiThemeTokens.colors
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination

    val isCalendarTab = destination?.hasRoute<CalendarRoute>() == true
    val isDiaryTab = destination?.hasRoute<DiaryRoute>() == true
    val isUpcomingTab = destination?.hasRoute<UpcomingRoute>() == true
    val showBottomBar = isCalendarTab || isDiaryTab || isUpcomingTab

    fun navigateTopTab(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(pendingWidgetDestination, pendingWidgetNonce) {
        val dest = pendingWidgetDestination ?: return@LaunchedEffect
        val todayEpoch = LocalDate.now().toEpochDay()
        when (dest) {
            MeworiWidgetRouter.DEST_TODAY -> {
                val popExistingDaily = navController.currentBackStackEntry?.destination?.hasRoute<DailyPageRoute>() == true
                navController.navigate(DailyPageRoute(epochDay = todayEpoch)) {
                    if (popExistingDaily) {
                        popUpTo<DailyPageRoute> { inclusive = true }
                    }
                }
            }
            MeworiWidgetRouter.DEST_UPCOMING,
            MeworiWidgetRouter.DEST_CYCLE,
            -> navigateTopTab(UpcomingRoute)
            MeworiWidgetRouter.DEST_SETTINGS -> {
                navController.navigate(SettingsRoute) {
                    launchSingleTop = true
                }
            }
            MeworiWidgetRouter.DEST_DIARY_TODAY -> {
                val popExistingDiary = navController.currentBackStackEntry?.destination?.hasRoute<DiaryEntryRoute>() == true
                navController.navigate(DiaryEntryRoute(epochDay = todayEpoch)) {
                    if (popExistingDiary) {
                        popUpTo<DiaryEntryRoute> { inclusive = true }
                    }
                }
            }
        }
        onConsumeWidgetDestination()
    }

    Scaffold(
        modifier = modifier,
        containerColor = colors.paperCream,
        bottomBar = {
            if (showBottomBar) {
                androidx.compose.foundation.layout.Column {
                    HorizontalDivider(color = colors.paperLine, thickness = 1.dp)
                    NavigationBar(
                        containerColor = colors.paperSurface,
                        tonalElevation = 0.dp,
                    ) {
                        val itemColors = NavigationBarItemDefaults.colors(
                            selectedIconColor = colors.sakuraDeep,
                            selectedTextColor = colors.sakuraDeep,
                            indicatorColor = colors.sakuraSoft,
                            unselectedIconColor = colors.inkSecondary,
                            unselectedTextColor = colors.inkSecondary,
                        )
                        NavigationBarItem(
                            selected = isCalendarTab,
                            onClick = { navigateTopTab(CalendarRoute) },
                            icon = {
                                Icon(
                                    imageVector = Icons.Outlined.CalendarMonth,
                                    contentDescription = null,
                                )
                            },
                            label = { Text(text = stringResource(id = R.string.nav_tab_calendar)) },
                            colors = itemColors,
                        )
                        NavigationBarItem(
                            selected = isDiaryTab,
                            onClick = { navigateTopTab(DiaryRoute) },
                            icon = {
                                Icon(
                                    imageVector = Icons.Outlined.Book,
                                    contentDescription = null,
                                )
                            },
                            label = { Text(text = stringResource(id = R.string.nav_tab_diary)) },
                            colors = itemColors,
                        )
                        NavigationBarItem(
                            selected = isUpcomingTab,
                            onClick = { navigateTopTab(UpcomingRoute) },
                            icon = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.EventNote,
                                    contentDescription = null,
                                )
                            },
                            label = { Text(text = stringResource(id = R.string.nav_tab_upcoming)) },
                            colors = itemColors,
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        val bottomPadding = PaddingValues(bottom = innerPadding.calculateBottomPadding())
        NavHost(
            navController = navController,
            startDestination = CalendarRoute,
            modifier = Modifier
                .padding(bottomPadding)
                .consumeWindowInsets(bottomPadding),
        ) {
            composable<CalendarRoute> {
                CalendarScreen(
                    onDayClick = { epochDay ->
                        navController.navigate(DailyPageRoute(epochDay = epochDay)) {
                            launchSingleTop = true
                        }
                    },
                    onOpenDiaryDay = { epochDay ->
                        navController.navigate(DiaryEntryRoute(epochDay = epochDay)) {
                            launchSingleTop = true
                        }
                    },
                    onSearchClick = {
                        navController.navigate(SearchRoute) {
                            launchSingleTop = true
                        }
                    },
                    onGalleryClick = {
                        navController.navigate(MediaGalleryRoute) {
                            launchSingleTop = true
                        }
                    },
                    onUpcomingClick = {
                        navigateTopTab(UpcomingRoute)
                    },
                    onNotificationsClick = {
                        navController.navigate(NotificationsRoute) {
                            launchSingleTop = true
                        }
                    },
                    onSettingsClick = {
                        navController.navigate(SettingsRoute) {
                            launchSingleTop = true
                        }
                    },
                )
            }

            composable<DiaryRoute> {
                DiaryScreen(
                    onOpenEntry = { epochDay ->
                        navController.navigate(DiaryEntryRoute(epochDay = epochDay))
                    },
                    onSearchClick = {
                        navController.navigate(SearchRoute)
                    },
                    onGalleryClick = {
                        navController.navigate(MediaGalleryRoute)
                    },
                )
            }

            composable<DiaryEntryRoute> {
                DiaryEntryScreen(
                    onBackClick = { navController.popBackStack() },
                    onOpenPlannerDay = { epochDay ->
                        navController.navigate(DailyPageRoute(epochDay = epochDay))
                    },
                )
            }

            composable<DailyPageRoute> {
                DailyPageScreen(
                    onBackClick = { navController.popBackStack() },
                )
            }

            composable<SearchRoute> {
                SearchScreen(
                    onBackClick = { navController.popBackStack() },
                    onOpenDayClick = { epochDay ->
                        navController.navigate(DailyPageRoute(epochDay = epochDay))
                    },
                    onOpenDiaryClick = { epochDay ->
                        navController.navigate(DiaryEntryRoute(epochDay = epochDay))
                    },
                )
            }

            composable<MediaGalleryRoute> {
                MediaGalleryScreen(
                    onBackClick = { navController.popBackStack() },
                    onSearchClick = {
                        navController.navigate(SearchRoute)
                    },
                    onOpenDayClick = { epochDay ->
                        navController.navigate(DailyPageRoute(epochDay = epochDay))
                    },
                    onOpenDiaryClick = { epochDay ->
                        navController.navigate(DiaryEntryRoute(epochDay = epochDay))
                    },
                )
            }

            composable<UpcomingRoute> {
                UpcomingEventsScreen(
                    onBackClick = null,
                    onOpenDayClick = { epochDay ->
                        navController.navigate(DailyPageRoute(epochDay = epochDay))
                    },
                )
            }

            composable<NotificationsRoute> {
                NotificationsScreen(
                    onBackClick = { navController.popBackStack() },
                    onOpenDayClick = { epochDay ->
                        navController.navigate(DailyPageRoute(epochDay = epochDay))
                    },
                )
            }

            composable<SettingsRoute> {
                SettingsScreen(
                    onBackClick = { navController.popBackStack() },
                    onAppLockSessionUnlocked = onAppLockSessionUnlocked,
                    isAppLocked = isAppLocked,
                )
            }
        }
    }
}
