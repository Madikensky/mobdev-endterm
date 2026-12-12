package kz.sitetracker.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.launch
import kz.sitetracker.SiteTrackerApplication
import kz.sitetracker.data.Session
import kz.sitetracker.ui.components.BrandBar
import kz.sitetracker.ui.components.LoadingBox
import kz.sitetracker.ui.components.SignInRequired
import kz.sitetracker.ui.screens.ConditionsRoute
import kz.sitetracker.ui.screens.DashboardRoute
import kz.sitetracker.ui.screens.IssueFormRoute
import kz.sitetracker.ui.screens.LoginRoute
import kz.sitetracker.ui.screens.ProfileRoute
import kz.sitetracker.ui.screens.SignupRoute
import kz.sitetracker.ui.screens.SiteDetailRoute
import kz.sitetracker.ui.screens.SiteFormRoute
import kz.sitetracker.ui.screens.SiteForecastRoute
import kz.sitetracker.ui.screens.SitesRoute
import kz.sitetracker.ui.theme.Flag
import kz.sitetracker.ui.theme.Ink
import kz.sitetracker.ui.theme.Plaster

sealed class Screen(val route: String) {
    data object Sites : Screen("sites")
    data object Conditions : Screen("conditions")
    data object Dashboard : Screen("dashboard")
    data object Profile : Screen("profile")
    data object Login : Screen("login")
    data object Signup : Screen("signup")

    data object SiteDetail : Screen("site/{siteId}") {
        fun create(siteId: Int) = "site/$siteId"
    }

    data object SiteForecast : Screen("forecast/{siteId}") {
        fun create(siteId: Int) = "forecast/$siteId"
    }

    data object SiteForm : Screen("site_form?siteId={siteId}") {
        fun add() = "site_form"
        fun edit(siteId: Int) = "site_form?siteId=$siteId"
    }

    data object IssueForm : Screen("issue_form/{siteId}") {
        fun create(siteId: Int) = "issue_form/$siteId"
    }
}

private data class Tab(val screen: Screen, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Screen.Sites, "Sites", Icons.Default.Home),
    Tab(Screen.Conditions, "Conditions", Icons.Default.LocationOn),
    Tab(Screen.Dashboard, "Dashboard", Icons.AutoMirrored.Filled.List),
    Tab(Screen.Profile, "Profile", Icons.Default.Person)
)

@Composable
fun SiteTrackerApp(initialSiteId: Int? = null, onInitialSiteHandled: () -> Unit = {}) {
    val context = LocalContext.current
    val container = remember { (context.applicationContext as SiteTrackerApplication).container }
    val navController = rememberNavController()
    val currentRoute = navController.currentBackStackEntryAsState().value?.destination?.route
    val session by container.authRepository.session.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val showMessage: (String) -> Unit = { message ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    // The server rejected the saved login: the user is a guest again and should know why.
    LaunchedEffect(Unit) {
        container.authRepository.events.collect { showMessage("Your session expired. Please log in again.") }
    }
    // Tapping a notification opens the site it is about.
    LaunchedEffect(initialSiteId) {
        if (initialSiteId != null) {
            navController.navigate(Screen.SiteDetail.create(initialSiteId))
            onInitialSiteHandled()
        }
    }

    NotificationPrompt(session is Session.Authenticated)

    val isTab = tabs.any { it.screen.route == currentRoute }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = { if (isTab) BrandBar() },
        bottomBar = { if (isTab) BottomTabs(navController, currentRoute) },
        floatingActionButton = {
            // Only signed-in users can add sites; guests do not even see the button.
            if (currentRoute == Screen.Sites.route && session is Session.Authenticated) {
                FloatingActionButton(
                    onClick = { navController.navigate(Screen.SiteForm.add()) },
                    containerColor = Flag,
                    contentColor = Ink
                ) { Icon(Icons.Default.Add, contentDescription = "Add site") }
            }
        }
    ) { padding ->
        if (session == null) {
            LoadingBox(Modifier.padding(padding))
            return@Scaffold
        }
        val goToLogin = { navController.navigate(Screen.Login.route) }
        val goToSignup = { navController.navigate(Screen.Signup.route) }

        NavHost(navController, startDestination = Screen.Sites.route, modifier = Modifier.padding(padding)) {
            composable(Screen.Sites.route) {
                SitesRoute(onOpenSite = { navController.navigate(Screen.SiteDetail.create(it)) })
            }
            composable(Screen.Conditions.route) {
                ConditionsRoute(
                    onOpenSite = { navController.navigate(Screen.SiteForecast.create(it)) },
                    onMessage = showMessage
                )
            }
            composable(Screen.Dashboard.route) {
                DashboardRoute(
                    onOpenSite = { navController.navigate(Screen.SiteDetail.create(it)) },
                    onSignIn = goToLogin,
                    onSignUp = goToSignup
                )
            }
            composable(Screen.Profile.route) {
                ProfileRoute(onSignIn = goToLogin, onSignUp = goToSignup, onMessage = showMessage)
            }
            composable(Screen.Login.route) {
                LoginRoute(
                    onBack = { navController.popBackStack() },
                    onSignedIn = { navController.popBackStack() },
                    onGoToSignUp = {
                        navController.navigate(Screen.Signup.route) { popUpTo(Screen.Login.route) { inclusive = true } }
                    }
                )
            }
            composable(Screen.Signup.route) {
                SignupRoute(
                    onBack = { navController.popBackStack() },
                    onSignedUp = { navController.popBackStack() },
                    onGoToLogin = {
                        navController.navigate(Screen.Login.route) { popUpTo(Screen.Signup.route) { inclusive = true } }
                    }
                )
            }
            composable(Screen.SiteForecast.route, arguments = listOf(navArgument("siteId") { type = NavType.IntType })) {
                SiteForecastRoute(onBack = { navController.popBackStack() })
            }
            composable(Screen.SiteDetail.route, arguments = listOf(navArgument("siteId") { type = NavType.IntType })) {
                SiteDetailRoute(
                    onBack = { navController.popBackStack() },
                    onEditSite = { navController.navigate(Screen.SiteForm.edit(it)) },
                    onReportIssue = { navController.navigate(Screen.IssueForm.create(it)) },
                    onOpenForecast = { navController.navigate(Screen.SiteForecast.create(it)) },
                    onSignIn = goToLogin,
                    onMessage = showMessage
                )
            }
            composable(
                Screen.SiteForm.route,
                arguments = listOf(navArgument("siteId") { type = NavType.IntType; defaultValue = -1 })
            ) {
                RequireAccount(session, onBack = { navController.popBackStack() }, goToLogin, goToSignup) {
                    SiteFormRoute(onBack = { navController.popBackStack() }, onMessage = showMessage)
                }
            }
            composable(Screen.IssueForm.route, arguments = listOf(navArgument("siteId") { type = NavType.IntType })) {
                RequireAccount(session, onBack = { navController.popBackStack() }, goToLogin, goToSignup) {
                    IssueFormRoute(onBack = { navController.popBackStack() }, onMessage = showMessage)
                }
            }
        }
    }
}

/** Protects a screen: guests (for example after the session expired while the form was open) see a sign-in prompt instead. */
@Composable
private fun RequireAccount(
    session: Session?,
    onBack: () -> Unit,
    onSignIn: () -> Unit,
    onSignUp: () -> Unit,
    content: @Composable () -> Unit
) {
    if (session is Session.Authenticated) content()
    else {
        kz.sitetracker.ui.components.ScreenHeader(title = "Account needed", onBack = onBack)
        SignInRequired("This action is only available with an account.", onSignIn, onSignUp)
    }
}

@Composable
private fun BottomTabs(navController: NavHostController, currentRoute: String?) {
    NavigationBar(containerColor = Ink, contentColor = Plaster) {
        tabs.forEach { tab ->
            NavigationBarItem(
                selected = currentRoute == tab.screen.route,
                onClick = {
                    navController.navigate(tab.screen.route) {
                        popUpTo(Screen.Sites.route) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                icon = { Icon(tab.icon, contentDescription = null) },
                label = { Text(tab.label) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = Ink,
                    selectedTextColor = Plaster,
                    indicatorColor = Flag,
                    unselectedIconColor = Color(0xFFCDD5D1),
                    unselectedTextColor = Color(0xFFCDD5D1)
                )
            )
        }
    }
}

/** After the first sign-in, explains why we want to send notifications before the system asks (Android 13+). */
@Composable
private fun NotificationPrompt(signedIn: Boolean) {
    val context = LocalContext.current
    val container = remember { (context.applicationContext as SiteTrackerApplication).container }
    var show by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    LaunchedEffect(signedIn) {
        if (signedIn && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !container.notifier.canPost() && !container.sessionStore.notificationPromptShown()
        ) show = true
    }
    if (show) {
        AlertDialog(
            onDismissRequest = { show = false; container.sessionStore.saveNotificationPromptShown() },
            title = { Text("Stay informed?") },
            text = { Text("Site Tracker can notify you when someone reports an issue on your site, when the weather becomes unsafe for work, and when your offline reports are sent.") },
            confirmButton = {
                TextButton(onClick = {
                    show = false
                    container.sessionStore.saveNotificationPromptShown()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }) { Text("Allow") }
            },
            dismissButton = {
                TextButton(onClick = { show = false; container.sessionStore.saveNotificationPromptShown() }) { Text("Not now") }
            }
        )
    }
}
