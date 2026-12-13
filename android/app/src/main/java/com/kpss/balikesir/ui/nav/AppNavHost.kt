package com.kpss.balikesir.ui.nav

import android.net.Uri
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.unit.IntOffset
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.kpss.balikesir.ui.detail.DetailScreen
import com.kpss.balikesir.ui.list.ListScreen
import com.kpss.balikesir.ui.settings.IllerScreen
import com.kpss.balikesir.ui.settings.SettingsScreen
import com.kpss.balikesir.ui.theme.KpssEasing
import com.kpss.balikesir.ui.theme.LocalReducedMotion
import com.kpss.balikesir.ui.theme.NAV_DURATION_MS

object Routes {
    const val LIST = "list"
    const val SETTINGS = "settings"
    const val ILLER = "settings/iller"
    const val ARG_ILAN_ID = "ilanId"
    const val DETAIL = "detail/{$ARG_ILAN_ID}"

    fun detail(ilanId: String): String = "detail/${Uri.encode(ilanId)}"
}

private fun enter(fromRight: Boolean): EnterTransition =
    fadeIn(tween<Float>(NAV_DURATION_MS, easing = KpssEasing)) +
        slideInHorizontally(tween<IntOffset>(NAV_DURATION_MS, easing = KpssEasing)) { full ->
            if (fromRight) full / 4 else -full / 4
        }

private fun exit(toLeft: Boolean): ExitTransition =
    fadeOut(tween<Float>(NAV_DURATION_MS, easing = KpssEasing)) +
        slideOutHorizontally(tween<IntOffset>(NAV_DURATION_MS, easing = KpssEasing)) { full ->
            if (toLeft) -full / 4 else full / 4
        }

@Composable
fun AppNavHost(
    pendingIlanId: String?,
    onPendingConsumed: () -> Unit,
    notificationsOff: Boolean,
    onEnableNotifications: () -> Unit,
    onDismissNotifications: () -> Unit
) {
    val navController = rememberNavController()
    val reduced = LocalReducedMotion.current

    NavHost(
        navController = navController,
        startDestination = Routes.LIST,
        enterTransition = { if (reduced) EnterTransition.None else enter(fromRight = true) },
        exitTransition = { if (reduced) ExitTransition.None else exit(toLeft = true) },
        popEnterTransition = { if (reduced) EnterTransition.None else enter(fromRight = false) },
        popExitTransition = { if (reduced) ExitTransition.None else exit(toLeft = false) }
    ) {
        composable(Routes.LIST) {
            ListScreen(
                onIlanClick = { ilanId ->
                    navController.navigate(Routes.detail(ilanId)) { launchSingleTop = true }
                },
                onSettingsClick = {
                    navController.navigate(Routes.SETTINGS) { launchSingleTop = true }
                },
                notificationsOff = notificationsOff,
                onEnableNotifications = onEnableNotifications,
                onDismissNotifications = onDismissNotifications
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                onBack = {
                    if (navController.previousBackStackEntry != null) navController.popBackStack()
                },
                onIllerClick = {
                    navController.navigate(Routes.ILLER) { launchSingleTop = true }
                }
            )
        }
        composable(Routes.ILLER) {
            IllerScreen(
                onBack = {
                    if (navController.previousBackStackEntry != null) navController.popBackStack()
                }
            )
        }
        composable(
            route = Routes.DETAIL,
            arguments = listOf(navArgument(Routes.ARG_ILAN_ID) { type = NavType.StringType })
        ) {
            DetailScreen(
                onBack = {
                    if (navController.previousBackStackEntry != null) navController.popBackStack()
                }
            )
        }
    }

    LaunchedEffect(pendingIlanId) {
        if (pendingIlanId != null) {
            navController.navigate(Routes.detail(pendingIlanId)) {
                popUpTo(Routes.LIST)
                launchSingleTop = true
            }
            onPendingConsumed()
        }
    }
}
