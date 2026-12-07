package ir.ganjineh.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import ir.ganjineh.app.core.designsystem.component.GanjinehFloatingBottomBar
import ir.ganjineh.app.core.designsystem.component.GanjinehNavTab
import ir.ganjineh.app.core.designsystem.theme.GanjinehColors
import ir.ganjineh.app.feature.map.LocalMapViewHolder
import ir.ganjineh.app.feature.map.PersistentMapHost
import ir.ganjineh.app.feature.map.rememberActivityMapViewHolder
import ir.ganjineh.app.navigation.GanjinehDestination
import ir.ganjineh.app.navigation.GanjinehNavHost

@Composable
fun GanjinehApp(
    deepLinkNonce: Int = 0,
    deepLinkPropertyId: String? = null,
    deepLinkNotificationId: String? = null,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    LaunchedEffect(deepLinkNonce) {
        if (deepLinkNonce > 0 && (!deepLinkPropertyId.isNullOrBlank() || !deepLinkNotificationId.isNullOrBlank())) {
            val target = if (!deepLinkPropertyId.isNullOrBlank()) {
                GanjinehDestination.Search
            } else {
                GanjinehDestination.Profile
            }
            navController.navigate(target) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    val tabs = remember {
        listOf(
            GanjinehNavTab(
                route = GanjinehDestination.Home,
                label = "خانه",
                iconOutline = Icons.Outlined.Home,
                iconFilled = Icons.Filled.Home,
            ),
            GanjinehNavTab(
                route = GanjinehDestination.Map,
                label = "نقشه",
                iconOutline = Icons.Outlined.Map,
                iconFilled = Icons.Filled.Map,
            ),
            GanjinehNavTab(
                route = GanjinehDestination.Search,
                label = "جستجو",
                iconOutline = Icons.Outlined.Search,
                iconFilled = Icons.Filled.Search,
            ),
            GanjinehNavTab(
                route = GanjinehDestination.Saved,
                label = "ذخیره‌شده",
                iconOutline = Icons.Outlined.FavoriteBorder,
                iconFilled = Icons.Filled.Favorite,
            ),
            GanjinehNavTab(
                route = GanjinehDestination.Profile,
                label = "پروفایل",
                iconOutline = Icons.Outlined.Person,
                iconFilled = Icons.Filled.Person,
            ),
        )
    }

    val selectedIndex = remember(currentDestination) {
        when {
            currentDestination?.hasRoute<GanjinehDestination.Home>() == true -> 0
            currentDestination?.hasRoute<GanjinehDestination.Map>() == true -> 1
            currentDestination?.hasRoute<GanjinehDestination.Search>() == true -> 2
            currentDestination?.hasRoute<GanjinehDestination.Saved>() == true -> 3
            currentDestination?.hasRoute<GanjinehDestination.Profile>() == true -> 4
            else -> 0
        }
    }

    val showBottomBar = currentDestination?.let { dest ->
        dest.hasRoute<GanjinehDestination.Home>() ||
            dest.hasRoute<GanjinehDestination.Map>() ||
            dest.hasRoute<GanjinehDestination.Search>() ||
            dest.hasRoute<GanjinehDestination.Saved>() ||
            dest.hasRoute<GanjinehDestination.Profile>()
    } ?: true

    val mapViewHolder = rememberActivityMapViewHolder()

    CompositionLocalProvider(LocalMapViewHolder provides mapViewHolder) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(GanjinehColors.Background),
        ) {
            PersistentMapHost(
                holder = mapViewHolder,
                modifier = Modifier.fillMaxSize(),
            )

            GanjinehNavHost(
                navController = navController,
                modifier = Modifier.fillMaxSize(),
            )

            if (showBottomBar) {
                GanjinehFloatingBottomBar(
                    tabs = tabs,
                    selectedIndex = selectedIndex,
                    onTabSelected = { index ->
                        val target = tabs[index].route
                        navController.navigate(target) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }
}
