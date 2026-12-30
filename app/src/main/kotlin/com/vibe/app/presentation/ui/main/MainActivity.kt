package com.vibe.app.presentation.ui.main

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.vibe.app.AppContainer
import com.vibe.app.VibeApplication
import com.vibe.app.presentation.common.Route
import com.vibe.app.presentation.theme.VibeAppTheme
import com.vibe.app.presentation.ui.chat.WorkspaceScreen
import com.vibe.app.presentation.ui.diagnostic.DiagnosticScreen
import com.vibe.app.presentation.ui.files.FilesEditorScreen
import com.vibe.app.presentation.ui.home.HomeScreen
import com.vibe.app.presentation.ui.pastebuild.PasteBuildScreen
import com.vibe.app.presentation.ui.pastebuild.PasteBuildViewModel
import com.vibe.app.presentation.ui.setting.AboutScreen
import com.vibe.app.presentation.ui.setting.ProvidersScreen
import com.vibe.app.presentation.ui.setting.SettingsScreen
import com.vibe.app.presentation.ui.setup.SetupScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as VibeApplication).container
        setContent {
            val viewModel: MainViewModel = viewModel(factory = MainViewModel.factory(container))
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            VibeAppTheme(
                themeMode = settings.themeMode,
                dynamicColor = settings.dynamicColor
            ) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    VibeNavHost(
                        container = container,
                        viewModel = viewModel,
                        startAtSetup = !settings.onboardingCompleted
                    )
                }
            }
        }
    }
}

@Composable
private fun VibeNavHost(
    container: AppContainer,
    viewModel: MainViewModel,
    startAtSetup: Boolean
) {
    val navController = rememberNavController()
    NavHost(
        navController = navController,
        startDestination = if (startAtSetup) Route.Setup else Route.Home
    ) {
        composable<Route.Setup> {
            SetupScreen(
                viewModel = viewModel,
                onFinished = {
                    viewModel.completeOnboarding()
                    navController.navigate(Route.Home) {
                        popUpTo(Route.Setup) { inclusive = true }
                    }
                }
            )
        }
        composable<Route.Home> {
            HomeScreen(
                viewModel = viewModel,
                onOpenWorkspace = { projectId -> navController.navigate(Route.Workspace(projectId)) },
                onOpenPasteBuild = { navController.navigate(Route.PasteBuild()) },
                onOpenProviders = { navController.navigate(Route.Providers) },
                onOpenSettings = { navController.navigate(Route.Settings) }
            )
        }
        composable<Route.PasteBuild> { entry ->
            val route = entry.toRoute<Route.PasteBuild>()
            val pasteViewModel: PasteBuildViewModel = viewModel(
                factory = PasteBuildViewModel.factory(container, route.projectId)
            )
            PasteBuildScreen(
                viewModel = pasteViewModel,
                onBack = { navController.popBackStack() },
                onOpenFiles = { projectId -> navController.navigate(Route.Files(projectId)) },
                onOpenDiagnostics = { projectId -> navController.navigate(Route.Diagnostics(projectId)) }
            )
        }
        composable<Route.Workspace> { entry ->
            val route = entry.toRoute<Route.Workspace>()
            WorkspaceScreen(
                projectId = route.projectId,
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onOpenFiles = { navController.navigate(Route.Files(route.projectId)) },
                onOpenDiagnostics = { navController.navigate(Route.Diagnostics(route.projectId)) },
                onOpenPasteBuild = { navController.navigate(Route.PasteBuild(route.projectId)) },
                onOpenProviders = { navController.navigate(Route.Providers) }
            )
        }
        composable<Route.Files> { entry ->
            val route = entry.toRoute<Route.Files>()
            FilesEditorScreen(
                projectId = route.projectId,
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onOpenDiagnostics = { navController.navigate(Route.Diagnostics(route.projectId)) }
            )
        }
        composable<Route.Diagnostics> { entry ->
            val route = entry.toRoute<Route.Diagnostics>()
            DiagnosticScreen(
                projectId = route.projectId,
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onOpenFiles = { navController.navigate(Route.Files(route.projectId)) }
            )
        }
        composable<Route.Providers> {
            ProvidersScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable<Route.Settings> {
            SettingsScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onOpenProviders = { navController.navigate(Route.Providers) },
                onOpenAbout = { navController.navigate(Route.About) }
            )
        }
        composable<Route.About> {
            AboutScreen(onBack = { navController.popBackStack() })
        }
    }
}
