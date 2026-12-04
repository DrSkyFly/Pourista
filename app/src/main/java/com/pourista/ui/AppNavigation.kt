package com.pourista.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.animation.core.tween
import android.widget.Toast
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.pourista.R
import com.pourista.appContainer
import com.pourista.ui.brew.BrewScreen
import com.pourista.ui.brew.BrewViewModel
import com.pourista.ui.diagnostics.ScaleLogScreen
import com.pourista.ui.diagnostics.ScaleLogViewModel
import com.pourista.ui.history.BrewDetailScreen
import com.pourista.ui.history.BrewDetailViewModel
import com.pourista.ui.history.HistoryScreen
import com.pourista.ui.history.HistoryViewModel
import com.pourista.ui.recipes.RecipeEditorScreen
import com.pourista.ui.recipes.DRAFT_RECIPE_ID
import com.pourista.ui.recipes.RecipeEditorViewModel
import com.pourista.ui.recipes.RecipeListScreen
import com.pourista.ui.recipes.RecipesViewModel
import com.pourista.ui.settings.SettingsScreen
import com.pourista.ui.settings.SettingsViewModel
import com.pourista.ui.theme.AppTheme

private object Routes {
    const val BREW = "brew"
    const val RECIPES = "recipes"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
    const val RECIPE_EDITOR = "recipe_editor"
    const val BREW_DETAIL = "brew_detail"
    const val SCALE_LOG = "scale_log"
    const val ARG_ID = "id"
    const val ARG_TAKE_PHOTO = "takePhoto"
}

private enum class TopLevel(
    val route: String,
    val icon: ImageVector,
    val labelRes: Int,
) {
    BREW(Routes.BREW, Icons.Rounded.LocalCafe, R.string.tab_brew),
    RECIPES(Routes.RECIPES, Icons.AutoMirrored.Rounded.MenuBook, R.string.tab_recipes),
    HISTORY(Routes.HISTORY, Icons.Rounded.History, R.string.tab_history),
    SETTINGS(Routes.SETTINGS, Icons.Rounded.Settings, R.string.tab_settings),
}

@Composable
fun AppNavigation() {
    val navController = rememberNavController()

    // A recipe opened from an outside file already lies in the database and is picked for brewing —
    // what is left to the screen is to show up and say how it went.
    val context = LocalContext.current
    val container = context.appContainer
    val opened by container.openedRecipes.collectAsStateWithLifecycle()
    val importedText = stringResource(R.string.recipes_imported, opened ?: 0)
    val failedText = stringResource(R.string.recipes_import_failed)
    LaunchedEffect(opened) {
        val count = opened ?: return@LaunchedEffect
        container.clearOpenedRecipes()
        if (count > 0) {
            navController.navigateToTab(Routes.BREW)
            Toast.makeText(context, importedText, Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, failedText, Toast.LENGTH_LONG).show()
        }
    }

    // Sideways the sections move into a side rail: in landscape every row of height counts, while
    // there is room across the width.
    val wide = isWideLayout()
    val bottomBar: @Composable () -> Unit = {
        if (!wide) {
            if (AppTheme.isClassic) ClassicBottomBar(navController) else BottomBar(navController)
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route
    val onTopLevel = TopLevel.entries.any { it.route == route }

    Row(Modifier.fillMaxSize()) {
        // The editor and the brew card are closed by the "back" button and have no use for the
        // sections — we do not show the rail there.
        if (wide && onTopLevel) SideRail(navController)
        AppNavHost(navController, bottomBar)
    }
}

@Composable
private fun AppNavHost(
    navController: NavHostController,
    bottomBar: @Composable () -> Unit,
) {
    NavHost(
        navController = navController,
        startDestination = Routes.BREW,
        // The screen comes in from the right and leaves the same way on "back": that way it shows
        // the editor and the card lie on top of a section rather than replace it.
        enterTransition = { fadeIn(tween(SCREEN_IN_MS)) + slideInHorizontally { it / SCREEN_SLIDE } },
        exitTransition = { fadeOut(tween(SCREEN_OUT_MS)) },
        popEnterTransition = { fadeIn(tween(SCREEN_IN_MS)) },
        popExitTransition = {
            fadeOut(tween(SCREEN_OUT_MS)) + slideOutHorizontally { it / SCREEN_SLIDE }
        },
    ) {
        composable(Routes.BREW) {
            val context = LocalContext.current
            val viewModel: BrewViewModel = viewModel { BrewViewModel(context.appContainer) }
            BrewScreen(
                viewModel = viewModel,
                onEditRecipe = { id -> navController.navigate("${Routes.RECIPE_EDITOR}/$id") },
                onOpenDraft = { navController.navigate("${Routes.RECIPE_EDITOR}/$DRAFT_RECIPE_ID") },
                onOpenHistory = { navController.navigateToTab(Routes.HISTORY) },
                onOpenFinishedPhoto = { id ->
                    navController.navigate("${Routes.BREW_DETAIL}/$id?${Routes.ARG_TAKE_PHOTO}=true")
                },
                bottomBar = bottomBar,
            )
        }

        composable(Routes.RECIPES) {
            val context = LocalContext.current
            val viewModel: RecipesViewModel = viewModel { RecipesViewModel(context.appContainer) }
            RecipeListScreen(
                viewModel = viewModel,
                classic = AppTheme.isClassic,
                onEdit = { id -> navController.navigate("${Routes.RECIPE_EDITOR}/$id") },
                onCreate = { navController.navigate("${Routes.RECIPE_EDITOR}/0") },
                onBrew = { navController.navigateToTab(Routes.BREW) },
                bottomBar = bottomBar,
            )
        }

        composable(Routes.HISTORY) {
            val context = LocalContext.current
            val viewModel: HistoryViewModel = viewModel { HistoryViewModel(context.appContainer) }
            HistoryScreen(
                viewModel = viewModel,
                classic = AppTheme.isClassic,
                onOpen = { id -> navController.navigate("${Routes.BREW_DETAIL}/$id") },
                onOpenDraft = { navController.navigate("${Routes.RECIPE_EDITOR}/$DRAFT_RECIPE_ID") },
                bottomBar = bottomBar,
            )
        }

        composable(Routes.SETTINGS) {
            val context = LocalContext.current
            val viewModel: SettingsViewModel = viewModel { SettingsViewModel(context.appContainer) }
            SettingsScreen(
                viewModel = viewModel,
                onOpenScaleLog = { navController.navigate(Routes.SCALE_LOG) },
                bottomBar = bottomBar,
            )
        }

        composable(Routes.SCALE_LOG) {
            val context = LocalContext.current
            val viewModel: ScaleLogViewModel = viewModel { ScaleLogViewModel(context.appContainer) }
            ScaleLogScreen(
                viewModel = viewModel,
                onClose = { navController.popBackStack() },
            )
        }

        composable(
            route = "${Routes.RECIPE_EDITOR}/{${Routes.ARG_ID}}",
            arguments = listOf(navArgument(Routes.ARG_ID) { type = NavType.LongType }),
        ) { entry ->
            val context = LocalContext.current
            val recipeId = entry.arguments?.getLong(Routes.ARG_ID) ?: 0L
            val viewModel: RecipeEditorViewModel = viewModel(key = "recipe_$recipeId") {
                RecipeEditorViewModel(context.appContainer, recipeId)
            }
            RecipeEditorScreen(
                viewModel = viewModel,
                classic = AppTheme.isClassic,
                onClose = { navController.popBackStack() },
            )
        }

        composable(
            route = "${Routes.BREW_DETAIL}/{${Routes.ARG_ID}}?${Routes.ARG_TAKE_PHOTO}={${Routes.ARG_TAKE_PHOTO}}",
            arguments = listOf(
                navArgument(Routes.ARG_ID) { type = NavType.LongType },
                navArgument(Routes.ARG_TAKE_PHOTO) {
                    type = NavType.BoolType
                    defaultValue = false
                },
            ),
        ) { entry ->
            val context = LocalContext.current
            val brewId = entry.arguments?.getLong(Routes.ARG_ID) ?: 0L
            val viewModel: BrewDetailViewModel = viewModel(key = "brew_$brewId") {
                BrewDetailViewModel(context.appContainer, brewId)
            }
            BrewDetailScreen(
                viewModel = viewModel,
                classic = AppTheme.isClassic,
                onClose = { navController.popBackStack() },
                onOpenDraft = { navController.navigate("${Routes.RECIPE_EDITOR}/$DRAFT_RECIPE_ID") },
                takePhoto = entry.arguments?.getBoolean(Routes.ARG_TAKE_PHOTO) == true,
            )
        }
    }
}

@Composable
private fun SideRail(navController: NavHostController) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    NavigationRail {
        TopLevel.entries.forEach { item ->
            val selected = currentDestination?.hierarchy?.any { it.route == item.route } == true
            NavigationRailItem(
                selected = selected,
                onClick = { navController.navigateToTab(item.route) },
                icon = { Icon(item.icon, contentDescription = null) },
                label = { Text(stringResource(item.labelRes)) },
            )
        }
    }
}

@Composable
private fun ClassicBottomBar(navController: NavHostController) {
    val entry by navController.currentBackStackEntryAsState()
    ShortNavigationBar {
        TopLevel.entries.forEach { item ->
            ShortNavigationBarItem(
                selected = entry?.destination?.hierarchy?.any { it.route == item.route } == true,
                onClick = { navController.navigateToTab(item.route) },
                icon = { Icon(item.icon, contentDescription = null) },
                label = { Text(stringResource(item.labelRes)) },
            )
        }
    }
}

@Composable
internal fun BottomBar(navController: NavHostController) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    Row(
        Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .navigationBarsPadding()
            .padding(horizontal = 8.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        TopLevel.entries.forEach { item ->
            val selected = currentDestination?.hierarchy?.any { it.route == item.route } == true
            val color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            Column(
                Modifier.weight(1f).selectable(
                    selected = selected, role = Role.Tab,
                    onClick = { navController.navigateToTab(item.route) },
                ).heightIn(min = 64.dp).padding(horizontal = 2.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(Modifier.width(20.dp).height(2.dp).background(
                    if (selected) color else Color.Transparent, RoundedCornerShape(2.dp),
                ))
                Spacer(Modifier.height(6.dp))
                Icon(item.icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
                Spacer(Modifier.height(3.dp))
                Text(stringResource(item.labelRes), style = MaterialTheme.typography.labelSmall,
                    color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** The lengths of the transitions between screens. */
private const val SCREEN_IN_MS = 220
private const val SCREEN_OUT_MS = 180

/** How far a screen shifts: a share of the width rather than the whole width. */
private const val SCREEN_SLIDE = 10

private fun NavHostController.navigateToTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
