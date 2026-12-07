package ir.ganjineh.app.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import ir.ganjineh.app.core.designsystem.theme.GanjinehColors
import ir.ganjineh.app.core.designsystem.theme.GanjinehMotion
import ir.ganjineh.app.feature.home.HomeRoute
import ir.ganjineh.app.feature.map.MapRoute
import ir.ganjineh.app.feature.profile.ProfileRoute
import ir.ganjineh.app.feature.saved.SavedRoute
import ir.ganjineh.app.feature.search.SearchRoute

@Composable
fun GanjinehNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
) {
    val navigateToTab: (GanjinehDestination) -> Unit = { destination ->
        navController.navigate(destination) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    NavHost(
        navController = navController,
        startDestination = GanjinehDestination.Home,
        modifier = modifier,
        enterTransition = {
            fadeIn(animationSpec = tween(GanjinehMotion.StateChangeDurationMs))
        },
        exitTransition = {
            fadeOut(animationSpec = tween(GanjinehMotion.StateChangeDurationMs))
        },
    ) {
        composable<GanjinehDestination.Home> {
            Box(Modifier.fillMaxSize().background(GanjinehColors.Background)) {
                HomeRoute(
                    onNavigateToSearch = { navigateToTab(GanjinehDestination.Search) },
                    onNavigateToMap = { navigateToTab(GanjinehDestination.Map) },
                    onNavigateToProfile = { navigateToTab(GanjinehDestination.Profile) },
                )
            }
        }
        composable<GanjinehDestination.Map> {
            MapRoute(
                onNavigateToSearch = { navigateToTab(GanjinehDestination.Search) },
            )
        }
        composable<GanjinehDestination.Search> {
            Box(Modifier.fillMaxSize().background(GanjinehColors.Background)) {
                SearchRoute()
            }
        }
        composable<GanjinehDestination.Saved> {
            Box(Modifier.fillMaxSize().background(GanjinehColors.Background)) {
                SavedRoute(
                    onNavigateToHome = { navigateToTab(GanjinehDestination.Home) },
                )
            }
        }
        composable<GanjinehDestination.Profile> {
            Box(Modifier.fillMaxSize().background(GanjinehColors.Background)) {
                ProfileRoute(
                    onNavigateToMap = { navigateToTab(GanjinehDestination.Map) },
                    onNavigateToSearch = { navigateToTab(GanjinehDestination.Search) },
                    onNavigateToSaved = { navigateToTab(GanjinehDestination.Saved) },
                )
            }
        }
    }
}
