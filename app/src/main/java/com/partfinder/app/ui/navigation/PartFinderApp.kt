package com.partfinder.app.ui.navigation

import android.net.Uri
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.partfinder.app.di.AppContainer
import com.partfinder.app.ui.bom.BomDetailScreen
import com.partfinder.app.ui.bom.BomDetailViewModel
import com.partfinder.app.ui.bom.BomListScreen
import com.partfinder.app.ui.bom.BomListViewModel
import com.partfinder.app.ui.compare.CompareScreen
import com.partfinder.app.ui.compare.CompareViewModel
import com.partfinder.app.ui.detail.PartDetailScreen
import com.partfinder.app.ui.detail.PartDetailViewModel
import com.partfinder.app.ui.search.SearchScreen
import com.partfinder.app.ui.search.SearchViewModel
import com.partfinder.app.ui.settings.SettingsScreen
import com.partfinder.app.ui.settings.SettingsViewModel

private sealed class TopLevelRoute(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    data object Search : TopLevelRoute("search", "Search", Icons.Default.Search)
    data object Compare : TopLevelRoute("compare", "Compare", Icons.Default.CompareArrows)
    data object Projects : TopLevelRoute("projects", "Projects", Icons.Default.Inventory2)
    data object Settings : TopLevelRoute("settings", "Settings", Icons.Default.Settings)
}

private object DetailRoutes {
    const val PART_DETAIL = "part/{mpn}"
    const val BOM_DETAIL = "bom/{projectId}"

    fun partDetail(mpn: String) = "part/${Uri.encode(mpn)}"
    fun bomDetail(projectId: Long) = "bom/$projectId"
}

@Composable
fun PartFinderApp(container: AppContainer) {
    val navController = rememberNavController()
    val compareParts by container.compareSelectionStore.selectedParts.collectAsStateWithLifecycle()

    val topLevelTabs = listOf(
        TopLevelRoute.Search,
        TopLevelRoute.Compare,
        TopLevelRoute.Projects,
        TopLevelRoute.Settings,
    )

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val showBottomBar = topLevelTabs.any { tab ->
        currentDestination?.hierarchy?.any { it.route == tab.route } == true
    }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    topLevelTabs.forEach { tab ->
                        val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                if (tab is TopLevelRoute.Compare && compareParts.isNotEmpty()) {
                                    BadgedBox(badge = { Badge { Text("${compareParts.size}") } }) {
                                        Icon(tab.icon, contentDescription = tab.label)
                                    }
                                } else {
                                    Icon(tab.icon, contentDescription = tab.label)
                                }
                            },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = TopLevelRoute.Search.route,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(TopLevelRoute.Search.route) {
                val vm: SearchViewModel = viewModel(
                    factory = SearchViewModel.Factory(
                        partRepository = container.partRepository,
                        bomRepository = container.bomRepository,
                        compareStore = container.compareSelectionStore,
                    ),
                )
                SearchScreen(
                    viewModel = vm,
                    onPartClick = { mpn -> navController.navigate(DetailRoutes.partDetail(mpn)) },
                    onOpenCompare = {
                        navController.navigate(TopLevelRoute.Compare.route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }

            composable(TopLevelRoute.Compare.route) {
                val vm: CompareViewModel = viewModel(
                    factory = CompareViewModel.Factory(container.compareSelectionStore),
                )
                CompareScreen(
                    viewModel = vm,
                    onOpenPart = { mpn -> navController.navigate(DetailRoutes.partDetail(mpn)) },
                    onGoToSearch = {
                        navController.navigate(TopLevelRoute.Search.route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }

            composable(TopLevelRoute.Projects.route) {
                val vm: BomListViewModel = viewModel(
                    factory = BomListViewModel.Factory(container.bomRepository),
                )
                BomListScreen(
                    viewModel = vm,
                    onOpenProject = { id -> navController.navigate(DetailRoutes.bomDetail(id)) },
                )
            }

            composable(TopLevelRoute.Settings.route) {
                val vm: SettingsViewModel = viewModel(
                    factory = SettingsViewModel.Factory(
                        credentialsStore = container.credentialsStore,
                        directPartRepository = container.directPartRepository,
                    ),
                )
                SettingsScreen(viewModel = vm)
            }

            composable(
                route = DetailRoutes.PART_DETAIL,
                arguments = listOf(navArgument("mpn") { type = NavType.StringType }),
            ) { backStackEntry ->
                val rawMpn = backStackEntry.arguments?.getString("mpn").orEmpty()
                val mpn = Uri.decode(rawMpn)
                val vm: PartDetailViewModel = viewModel(
                    key = "part_$mpn",
                    factory = PartDetailViewModel.Factory(
                        mpn = mpn,
                        partRepository = container.partRepository,
                        bomRepository = container.bomRepository,
                        compareStore = container.compareSelectionStore,
                    ),
                )
                PartDetailScreen(
                    viewModel = vm,
                    onNavigateBack = { navController.popBackStack() },
                    onOpenPart = { nextMpn -> navController.navigate(DetailRoutes.partDetail(nextMpn)) },
                )
            }

            composable(
                route = DetailRoutes.BOM_DETAIL,
                arguments = listOf(navArgument("projectId") { type = NavType.LongType }),
            ) { backStackEntry ->
                val projectId = backStackEntry.arguments?.getLong("projectId") ?: return@composable
                val vm: BomDetailViewModel = viewModel(
                    key = "bom_$projectId",
                    factory = BomDetailViewModel.Factory(
                        projectId = projectId,
                        bomRepository = container.bomRepository,
                    ),
                )
                BomDetailScreen(
                    viewModel = vm,
                    onNavigateBack = { navController.popBackStack() },
                    onOpenPart = { mpn -> navController.navigate(DetailRoutes.partDetail(mpn)) },
                )
            }
        }
    }
}
