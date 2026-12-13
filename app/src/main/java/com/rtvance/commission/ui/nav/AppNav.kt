package com.rtvance.commission.ui.nav

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import com.rtvance.commission.ui.chores.ChoreListScreen
import com.rtvance.commission.ui.chores.ChoreListViewModel
import kotlinx.coroutines.launch
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.navArgument
import com.rtvance.commission.ui.chores.ChoreDetailScreen
import com.rtvance.commission.ui.history.CompleteHistoryScreen
import com.rtvance.commission.ui.chores.ChoreDetailViewModel
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rtvance.commission.AppContainer
import com.rtvance.commission.ui.settings.SettingsScreen
import com.rtvance.commission.ui.create.CreateChoreScreen
import com.rtvance.commission.ui.create.BulkViewModel
import com.rtvance.commission.ui.create.CreateChoreViewModel
import com.rtvance.commission.domain.Tab
import com.rtvance.commission.ui.predefined.PredefinedScreen
import com.rtvance.commission.ui.predefined.PredefinedViewModel
import com.rtvance.commission.ui.hub.HubScreen
import com.rtvance.commission.ui.hub.HubViewModel
import com.rtvance.commission.ui.progress.ProgressScreen
import com.rtvance.commission.ui.progress.ProgressViewModel
import com.rtvance.commission.ui.main.ComingSoon
import com.rtvance.commission.ui.bank.BankScreen
import com.rtvance.commission.ui.bank.BankViewModel
import com.rtvance.commission.ui.bank.BankActionsViewModel
import com.rtvance.commission.ui.users.UsersScreen
import com.rtvance.commission.ui.users.UsersViewModel
import com.rtvance.commission.ui.main.MainScaffold
import com.rtvance.commission.data.net.AuthEvent
import com.rtvance.commission.ui.login.LoginScreen
import com.rtvance.commission.ui.login.LoginViewModel
import com.rtvance.commission.ui.setup.ServerSetupScreen

object Routes {
    const val SETUP = "setup"
    const val LOGIN = "login"
    const val CHORES = "chores"
    const val CHORE = "chore/{id}"
    const val PREDEFINED = "predefined"
    const val CREATE = "create"
    const val EDIT = "chore/{id}/edit"
    const val SETTINGS = "settings"
    const val HISTORY = "history"
    const val DEVICE = "device"
    fun chore(id: Int) = "chore/$id"
    fun edit(id: Int) = "chore/$id/edit"
}

@Composable
fun AppNav(container: AppContainer) {
    val nav = rememberNavController()
    val scope = rememberCoroutineScope()

    // A session that dies mid-use sends the user back to Login (not if already there: no loops).
    LaunchedEffect(Unit) {
        container.events.flow.collect { e ->
            val here = nav.currentDestination?.route
            if (e == AuthEvent.SessionExpired && here != Routes.LOGIN && here != Routes.SETUP && here != Routes.DEVICE) {
                nav.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } }
            }
            // DEVICE_REQUIRED: this device's access key is missing or expired (App.jsx shows DeviceExpiredOverlay).
            if (e == AuthEvent.DeviceRequired && here != Routes.DEVICE && here != Routes.SETUP) {
                nav.navigate(Routes.DEVICE) { popUpTo(0) { inclusive = true } }
            }
        }
    }

    val signOut: () -> Unit = {
        scope.launch {
            com.rtvance.commission.media.Push.unregister(container)
            container.auth.logout()
            container.session.set(null)
            container.prefs.heldAlerts = null
            container.prefs.schoolSettings = null
            container.prefs.alertBaseline = null // the next person to sign in starts from a clean slate
            // Statements, exports, camera shots, voice clips and cached photos belong to the person who just left.
            container.wipePrivateCache()
            nav.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } }
        }
    }

    // Tapping a notification opens its chore once someone is signed in.
    val openChore by container.openChore.collectAsStateWithLifecycle()
    val signedIn by container.session.user.collectAsStateWithLifecycle()
    LaunchedEffect(openChore, signedIn) {
        val id = openChore ?: return@LaunchedEffect
        if (signedIn != null) { container.openChore.value = null; nav.navigate(Routes.chore(id)) }
    }

    // Android can kill the app while the system camera is open. It comes back on the restored screen (a chore) with nobody in
    // the session, which hid the Submit button and every other signed-in control. Re-read who is signed in from the server.
    val backEntry by nav.currentBackStackEntryAsState()
    val route = backEntry?.destination?.route
    LaunchedEffect(route, signedIn) {
        if (signedIn != null || route == null) return@LaunchedEffect
        if (route == Routes.LOGIN || route == Routes.SETUP || route == Routes.DEVICE || container.settings.baseUrl == null) return@LaunchedEffect
        val me = (container.auth.currentUser() as? com.rtvance.commission.data.repo.ApiResult.Ok)?.value ?: return@LaunchedEffect
        container.session.set(com.rtvance.commission.data.session.SessionUser(me.id, me.name, me.role, me.ttsAvailable))
    }

    // Back/✕ pops only the screen it was tapped on, and never the last one: a double tap used to pop the chore list as well,
    // leaving an empty stack and a blank screen until the app was swiped closed.
    fun back(entry: androidx.navigation.NavBackStackEntry) {
        if (com.rtvance.commission.domain.canPopBack(nav.currentBackStackEntry?.id == entry.id, nav.previousBackStackEntry != null)) nav.popBackStack()
    }

    // Safety net: if the stack ever empties anyway, go back to a real screen instead of drawing nothing.
    LaunchedEffect(nav) {
        var hadScreens = false
        nav.currentBackStack.collect { stack ->
            val r = com.rtvance.commission.domain.navRecovery(
                stackEmpty = stack.isEmpty(), hadScreens = hadScreens,
                hasServer = container.settings.baseUrl != null, signedIn = container.session.user.value != null,
            )
            if (stack.isNotEmpty()) hadScreens = true
            val route = when (r) {
                com.rtvance.commission.domain.NavRecovery.NONE -> null
                com.rtvance.commission.domain.NavRecovery.SETUP -> Routes.SETUP
                com.rtvance.commission.domain.NavRecovery.LOGIN -> Routes.LOGIN
                com.rtvance.commission.domain.NavRecovery.CHORES -> Routes.CHORES
            }
            if (route != null) nav.navigate(route)
        }
    }

    val start = if (container.settings.baseUrl == null) Routes.SETUP else Routes.LOGIN
    NavHost(nav, startDestination = start) {
        composable(Routes.SETUP) {
            ServerSetupScreen(container.settings) {
                nav.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } }
            }
        }
        composable(Routes.DEVICE) {
            com.rtvance.commission.ui.device.DeviceExpiredScreen(
                onActivated = { nav.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } },
                onDismiss = { nav.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } },
            )
        }
        composable(Routes.LOGIN) {
            val vm: LoginViewModel = viewModel(factory = viewModelFactory { initializer { LoginViewModel(container.auth) } })
            LoginScreen(
                viewModel = vm,
                onSignedIn = { u ->
                    container.session.set(u)
                    scope.launch { com.rtvance.commission.media.Push.registerCurrent(container) }
                    scope.launch { com.rtvance.commission.media.Alerts.deliver(container, emptyList()) } // caches school hours, releases held alerts
                    // Best-effort: have the server render the child's chore scripts now so they play instantly later.
                    if (u.ttsAvailable) scope.launch {
                        (container.chores.chores("assigned") as? com.rtvance.commission.data.repo.ApiResult.Ok)
                            ?.let { container.tts.preCache(com.rtvance.commission.domain.preCacheTexts(it.value)) }
                    }
                    nav.navigate(Routes.CHORES) { popUpTo(0) { inclusive = true } }
                },
                onChangeServer = { nav.navigate(Routes.SETUP) },
            )
        }
        composable(Routes.CHORES) {
            val user by container.session.user.collectAsStateWithLifecycle()
            val devMode by container.prefs.devMode.collectAsStateWithLifecycle()
            val u = user
            if (u == null) {
                // Process restarted while a session cookie still exists: go through login (it resumes the session).
                LaunchedEffect(Unit) { nav.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } }
            } else if (u.role == "kiosk") {
                com.rtvance.commission.ui.kiosk.KioskScreen(u.name, onSignOut = signOut)
            } else {
                MainScaffold(
                    u,
                    initialTab = container.prefs.defaultTab.value,
                    onSettings = { nav.navigate(Routes.SETTINGS) },
                    onHistory = if (u.isParent) ({ nav.navigate(Routes.HISTORY) }) else null,
                    onSignOut = signOut,
                    devMode = devMode,
                ) { tab ->
                    when (tab) {
                        Tab.CHORES -> {
                            val vm: ChoreListViewModel = viewModel(factory = viewModelFactory { initializer { ChoreListViewModel(container.chores, changes = container.changes) } })
                            ChoreListScreen(
                                viewModel = vm,
                                onOpen = { nav.navigate(Routes.chore(it)) },
                                onPickFromList = { nav.navigate(Routes.PREDEFINED) },
                                isParent = u.isParent,
                                currentUserId = u.id,
                                onCreate = { nav.navigate(Routes.CREATE) },
                            )
                        }
                        Tab.PROGRESS -> {
                            val vm: ProgressViewModel = viewModel(factory = viewModelFactory { initializer { ProgressViewModel(container.chores, u, container.changes) } })
                            ProgressScreen(vm, u.isParent) { nav.navigate(Routes.chore(it)) }
                        }
                        Tab.HUB -> {
                            val vm: HubViewModel = viewModel(factory = viewModelFactory { initializer { HubViewModel(container.chores, u, container.changes, pollMs = 15_000, stamps = container.sync, jitter = { 0.9 + kotlin.random.Random.nextDouble() * 0.2 }) } })
                            HubScreen(vm, u.id, onCreate = { nav.navigate(Routes.CREATE) }, onEditRepeating = if (u.isParent) ({ nav.navigate(Routes.edit(it)) }) else null) { nav.navigate(Routes.chore(it)) }
                        }
                        Tab.BANK -> {
                            val vm: BankViewModel = viewModel(factory = viewModelFactory { initializer { BankViewModel(container.bank, u, container.changes) } })
                            val actions: BankActionsViewModel = viewModel(factory = viewModelFactory { initializer { BankActionsViewModel(container.bank, container.changes) } })
                            BankScreen(vm, actions, u.id)
                        }
                        Tab.ADMIN -> com.rtvance.commission.ui.admin.AdminScreen(
                            androidx.compose.ui.platform.LocalContext.current.let { c -> c.packageManager.getPackageInfo(c.packageName, 0).versionName.orEmpty() },
                        )
                        Tab.USERS -> {
                            val vm: UsersViewModel = viewModel(factory = viewModelFactory { initializer { UsersViewModel(container.bank) } })
                            UsersScreen(vm, isAdmin = u.role == "admin")
                        }
                    }
                }
            }
        }
        composable(Routes.SETTINGS) { entry ->
            SettingsScreen(
                prefs = container.prefs,
                role = signedIn?.role.orEmpty(),
                userId = signedIn?.id ?: 0,
                versionName = androidx.compose.ui.platform.LocalContext.current.let { c -> c.packageManager.getPackageInfo(c.packageName, 0).versionName.orEmpty() },
                onBack = { back(entry) },
                onSignOut = signOut,
            )
        }
        composable(Routes.HISTORY) { entry ->
            CompleteHistoryScreen(container.chores) { back(entry) }
        }
        composable(Routes.CREATE) { entry ->
            val vm: CreateChoreViewModel = viewModel(factory = viewModelFactory { initializer { CreateChoreViewModel(container.chores, container.bank, container.changes, template = container.pendingTemplate.also { container.pendingTemplate = null }) } })
            val bulk: BulkViewModel = viewModel(factory = viewModelFactory { initializer { BulkViewModel(container.bulk, container.changes, container.bulkDraft) } })
            CreateChoreScreen(vm, bulk) { back(entry) }
        }
        composable(Routes.PREDEFINED) { entry ->
            val vm: PredefinedViewModel = viewModel(factory = viewModelFactory { initializer { PredefinedViewModel(container.chores, container.changes) } })
            val isParent = signedIn?.isParent == true
            PredefinedScreen(
                vm,
                onUseTemplate = if (isParent) { p ->
                    container.pendingTemplate = p
                    nav.navigate(Routes.CREATE) { popUpTo(Routes.PREDEFINED) { inclusive = true } }
                } else null,
            ) { back(entry) }
        }
        composable(
            Routes.CHORE,
            arguments = listOf(navArgument("id") { type = NavType.IntType }),
        ) { entry ->
            val id = entry.arguments!!.getInt("id")
            val vm: ChoreDetailViewModel = viewModel(
                key = "chore-$id",
                factory = viewModelFactory { initializer { ChoreDetailViewModel(id, container.chores, container.changes) } },
            )
            ChoreDetailScreen(
                viewModel = vm,
                apiBase = container.settings.baseUrl.orEmpty(),
                imageLoader = container.imageLoader,
                user = signedIn,
                onBack = { back(entry) },
                onEdit = { nav.navigate(Routes.edit(it)) },
            )
        }
        composable(Routes.EDIT, arguments = listOf(navArgument("id") { type = NavType.IntType })) { entry ->
            val id = entry.arguments!!.getInt("id")
            val vm: CreateChoreViewModel = viewModel(key = "edit-$id", factory = viewModelFactory { initializer { CreateChoreViewModel(container.chores, container.bank, container.changes, editId = id) } })
            val bulk: BulkViewModel = viewModel(key = "bulk-edit-$id", factory = viewModelFactory { initializer { BulkViewModel(container.bulk, container.changes) } })
            CreateChoreScreen(vm, bulk) { back(entry) }
        }
    }
}
