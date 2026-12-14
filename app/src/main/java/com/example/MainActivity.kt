package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.BooleanStudioScreen
import com.example.ui.DualWorldBuilderScreen
import com.example.ui.DualWorldViewModel
import com.example.ui.FormationLibraryScreen
import com.example.ui.WorldScreen
import com.example.ui.theme.DualWorldTheme
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ResonanceCyan
import com.example.ui.theme.ResonanceCyanDeep

private const val ROUTE_WORLD = "world"
private const val ROUTE_DUAL32 = "dual32"
private const val ROUTE_HEXCODEC = "hexcodec"
private const val ROUTE_LIBRARY = "library"

private data class NavDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val destinations = listOf(
    NavDestination(ROUTE_WORLD, R.string.nav_world, Icons.Filled.Public, Icons.Outlined.Public),
    NavDestination(ROUTE_DUAL32, R.string.nav_manifold, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    NavDestination(ROUTE_HEXCODEC, R.string.nav_hexcodec, Icons.Filled.GridView, Icons.Outlined.GridView),
    NavDestination(ROUTE_LIBRARY, R.string.nav_library, Icons.Filled.CollectionsBookmark, Icons.Outlined.CollectionsBookmark)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DualWorldTheme {
                DualWorldApp()
            }
        }
    }
}

@Composable
fun DualWorldApp(
    viewModel: DualWorldViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val libraryItems by viewModel.libraryConstructions.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_WORLD
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.statusBanner) {
        val msg = uiState.statusBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    val navigateTo: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            containerColor = ObsidianBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = ObsidianSurface) {
                        destinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ResonanceCyan,
                                    selectedTextColor = ResonanceCyan,
                                    indicatorColor = ResonanceCyanDeep
                                ),
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(containerColor = ObsidianSurface) {
                        destinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ResonanceCyan,
                                    selectedTextColor = ResonanceCyan,
                                    indicatorColor = ResonanceCyanDeep
                                ),
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_WORLD,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(ROUTE_WORLD) {
                        WorldScreen(
                            uiState = uiState,
                            onSelectScene = viewModel::setSceneMode,
                            onSelectMaterial = viewModel::setMaterialMode,
                            onSelectTool = viewModel::setInteractionTool,
                            onOrbitDrag = viewModel::orbitCamera,
                            onPaintAt = viewModel::paintBooleanField,
                            onZoom = viewModel::zoomCamera,
                            onResetCamera = viewModel::resetCamera,
                            onToggleSim = viewModel::toggleSimulation,
                            onToggleAudio = viewModel::toggleAudio,
                            onToggleSit = viewModel::toggleSitOnChair,
                            onToggleWalk = viewModel::toggleWalking,
                            onToggleFire = viewModel::toggleFire,
                            onCycleDualities = viewModel::cycleDualitySnap,
                            onImpulse = viewModel::applyPhysicsImpulse,
                            onExpressFromBoolean = viewModel::expressSwarmFromBooleanField,
                            onSaveFormation = viewModel::saveCurrentWorldFormation
                        )
                    }
                    composable(ROUTE_DUAL32) {
                        DualWorldBuilderScreen(
                            uiState = uiState,
                            onOrbitDrag = viewModel::orbitCamera,
                            onSelectTarget = viewModel::setMorphTarget,
                            onSelectCell = viewModel::selectDualCell,
                            onAssignCellRole = viewModel::cycleDualCellRole,
                            onStepMorph = viewModel::runMorphogenesisStep,
                            onToggleAutoMorph = viewModel::toggleAutoMorph,
                            onResetManifold = viewModel::resetDualWorld,
                            onCrystallizeToWorld = {
                                viewModel.crystallizeDualWorldToLibraryAndSpawn()
                                navigateTo(ROUTE_WORLD)
                            }
                        )
                    }
                    composable(ROUTE_HEXCODEC) {
                        BooleanStudioScreen(
                            uiState = uiState,
                            onPaintAt = viewModel::paintBooleanField,
                            onSelectCell = viewModel::selectBooleanCell,
                            onToggleLineBit = viewModel::toggleSelectedCellLine,
                            onToggleChangingBit = viewModel::toggleSelectedCellChangingBit,
                            onSelectBrushPreset = viewModel::setBrushPreset,
                            onTransformChangingLines = viewModel::transformAllChangingLines,
                            onMemorize = viewModel::memorizeBooleanField,
                            onRecallMemory = viewModel::recallBooleanMemory,
                            onExpressToWorld = {
                                viewModel.expressSwarmFromBooleanField()
                                navigateTo(ROUTE_WORLD)
                            }
                        )
                    }
                    composable(ROUTE_LIBRARY) {
                        FormationLibraryScreen(
                            constructions = libraryItems,
                            onSpawnInWorld = { entity ->
                                viewModel.spawnFromLibrary(entity)
                                navigateTo(ROUTE_WORLD)
                            },
                            onSaveActiveSnapshot = viewModel::saveCurrentWorldFormation,
                            onDeleteEntry = viewModel::deleteLibraryEntry
                        )
                    }
                }
            }
        }
    }
}
