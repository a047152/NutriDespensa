package pt.umaia.nutridespensa.ui

import pt.umaia.nutridespensa.ui.screens.SignedOutScreens
import pt.umaia.nutridespensa.ui.screens.SplashScreen
import pt.umaia.nutridespensa.ui.screens.SPLASH_MILLIS
import pt.umaia.nutridespensa.data.Diet
import kotlinx.coroutines.delay
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.background
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import pt.umaia.nutridespensa.ui.theme.Nd
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import pt.umaia.nutridespensa.R
import pt.umaia.nutridespensa.data.Source
import pt.umaia.nutridespensa.data.Stock
import pt.umaia.nutridespensa.domain.SuggestionEngine
import pt.umaia.nutridespensa.ui.screens.AnalysisScreen
import pt.umaia.nutridespensa.ui.screens.CaptureMode
import pt.umaia.nutridespensa.ui.screens.CaptureScreen
import pt.umaia.nutridespensa.ui.screens.CompareScreen
import pt.umaia.nutridespensa.ui.screens.ConfirmScreen
import pt.umaia.nutridespensa.ui.screens.DayEditorScreen
import pt.umaia.nutridespensa.ui.screens.DaysScreen
import pt.umaia.nutridespensa.ui.screens.GoalsScreen
import pt.umaia.nutridespensa.ui.screens.HomeScreen
import pt.umaia.nutridespensa.ui.screens.PantryScreen
import pt.umaia.nutridespensa.ui.screens.ProfileScreen
import pt.umaia.nutridespensa.ui.screens.SettingsScreen
import pt.umaia.nutridespensa.ui.screens.nextDietName
import pt.umaia.nutridespensa.ui.screens.ShoppingScreen
import pt.umaia.nutridespensa.ui.screens.SuggestionsScreen

/** Rotas. Os números são os dos ecrãs no documento de fluxo. */
object Routes {
    const val HOME = "home"                       // 04
    const val PANTRY = "pantry"                   // 08
    const val DAYS = "days"                       // 09 (lista de dietas)
    const val DAY = "day/{id}"                    // 09 / 09b
    const val ANALYSIS = "analysis/{id}"          // 10
    const val SUGGESTIONS = "suggestions"         // 11
    const val COMPARE = "compare"                 // 12
    const val SHOPPING = "shopping"               // 13
    const val SETTINGS = "settings"               // 05
    const val EDIT_PROFILE = "edit/profile"       // 02 a partir das Definições
    const val EDIT_GOALS = "edit/goals"           // 03 a partir das Definições
    const val CAPTURE = "capture/{mode}/{stock}"  // 06
    const val CONFIRM = "confirm/{fromCapture}"   // 07 / 07b

    fun day(id: String) = "day/$id"
    fun analysis(id: String) = "analysis/$id"
    fun capture(mode: CaptureMode, stock: Stock = Stock.HAVE) = "capture/${mode.name}/${stock.name}"
    fun confirm(fromCapture: Boolean) = "confirm/$fromCapture"
}

private data class Tab(val route: String, val label: String, val icon: @Composable () -> ImageVector)

private val tabs = listOf(
    Tab(Routes.HOME, "Início", { Icons.Filled.Home }),
    Tab(Routes.PANTRY, "Despensa", { ImageVector.vectorResource(R.drawable.ic_pantry) }),
    Tab(Routes.DAYS, "Dieta", { Icons.Filled.DateRange }),
    Tab(Routes.SHOPPING, "Lista", { Icons.Filled.ShoppingCart }),
)

/** Ecrãs onde aparece a barra inferior, e a que separador pertencem. */
private fun tabFor(route: String?, suggestionsFrom: String): String? = when (route) {
    Routes.HOME -> Routes.HOME
    // As sugestões abrem-se do Início ou de uma dieta: fica marcado o separador de onde se veio.
    Routes.SUGGESTIONS, Routes.COMPARE -> suggestionsFrom
    Routes.PANTRY -> Routes.PANTRY
    Routes.DAYS, Routes.DAY, Routes.ANALYSIS -> Routes.DAYS
    Routes.SHOPPING -> Routes.SHOPPING
    else -> null
}

@Composable
fun NutriApp(vm: AppViewModel) {
    val session by vm.session.collectAsStateWithLifecycle()
    val online by vm.online.collectAsStateWithLifecycle()
    val pending by vm.pendingWrites.collectAsStateWithLifecycle()

    // Arranque: a logo fica até a leitura do código de barras acabar e se saber se há sessão iniciada.
    var minimumShown by rememberSaveable { mutableStateOf(false) }
    var started by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (!minimumShown) { delay(SPLASH_MILLIS); minimumShown = true } }
    LaunchedEffect(minimumShown, session) { if (minimumShown && session != Session.Loading) started = true }

    Box(Modifier.fillMaxSize().background(Color.White)) {
        if (started) AppContent(vm, session, online, pending)
        AnimatedVisibility(!started, enter = EnterTransition.None, exit = fadeOut(tween(300))) {
            SplashScreen(if (minimumShown && !online) "A carregar o perfil. Na primeira entrada é preciso rede." else null)
        }
    }
}

@Composable
private fun AppContent(vm: AppViewModel, session: Session, online: Boolean, pending: Int) {
    Scaffold(Modifier.fillMaxSize(), containerColor = Color.White) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (!online) OfflineBanner(pending)
            Box(Modifier.weight(1f)) {
                when (val s = session) {
                    Session.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = Nd.Green)
                            if (!online) Text("A carregar o perfil. Na primeira entrada é preciso rede.", Modifier.padding(16.dp))
                        }
                    }
                    Session.SignedOut -> SignedOutScreens(online)
                    is Session.SignedIn ->
                        if (s.doc?.onboarded == true) MainNav(vm, online, s)
                        else Onboarding(vm, s)
                }
            }
        }
    }
}

/** Primeira utilização: 02 Perfil → 03 Objetivo e metas. */
@Composable
private fun Onboarding(vm: AppViewModel, s: Session.SignedIn) {
    val nav = rememberNavController()
    NavHost(nav, startDestination = "profile") {
        composable("profile") {
            ProfileScreen(initial = vm.pendingProfile ?: s.doc?.profile, onBack = null) { p ->
                vm.pendingProfile = p
                nav.navigate("goals")
            }
        }
        composable("goals") {
            val p = vm.pendingProfile
            if (p == null) LaunchedEffect(Unit) { nav.popBackStack() }
            else GoalsScreen(p, s.doc?.goal, null, onBack = { nav.popBackStack() }) { g, t -> vm.saveProfileAndGoal(p, g, t) }
        }
    }
}

@Composable
private fun MainNav(vm: AppViewModel, online: Boolean, s: Session.SignedIn) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    var suggestionsFrom by rememberSaveable { mutableStateOf(Routes.HOME) }
    val currentTab = tabFor(entry?.destination?.route, suggestionsFrom)
    fun openSuggestions(diet: Diet, from: String, route: String = Routes.SUGGESTIONS) {
        suggestionsFrom = from
        vm.openSuggestions(diet)
        nav.navigate(route)
    }
    val messages = rememberMessages()

    val doc = s.doc!!
    val targets = doc.targets!!
    val products by vm.products.collectAsStateWithLifecycle()
    val diets by vm.diets.collectAsStateWithLifecycle()
    val catalog by vm.catalog.collectAsStateWithLifecycle()
    val activeDiet by vm.activeDiet.collectAsStateWithLifecycle()
    val draft by vm.draft.collectAsStateWithLifecycle()
    val suggestionSession by vm.suggestionSession.collectAsStateWithLifecycle()
    val manual by vm.manualShopping.collectAsStateWithLifecycle()
    val lastSync by vm.lastSync.collectAsStateWithLifecycle()
    val pending by vm.pendingWrites.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
        NavHost(nav, startDestination = Routes.HOME, modifier = Modifier.fillMaxSize()) {

            composable(Routes.HOME) {
                HomeScreen(
                    diet = activeDiet, targets = targets, catalog = catalog,
                    onSettings = { nav.navigate(Routes.SETTINGS) },
                    onSuggestions = { d -> openSuggestions(d, Routes.HOME) },
                    onBuildDay = {
                        val d = activeDiet
                        if (d != null) nav.navigate(Routes.day(d.id))
                        else vm.createDiet(nextDietName(diets))?.let { nav.navigate(Routes.day(it)) }
                    },
                    onReadLabel = { nav.navigate(Routes.capture(CaptureMode.LABEL)) },
                    onBarcode = { nav.navigate(Routes.capture(CaptureMode.BARCODE)) },
                )
            }

            composable(Routes.SETTINGS) {
                SettingsScreen(
                    email = s.user.email, cloudConsent = doc.cloudConsent, lastSync = lastSync, pendingWrites = pending,
                    onBack = { nav.popBackStack() },
                    onEditProfile = { nav.navigate(Routes.EDIT_PROFILE) },
                    onCloudConsent = { vm.setCloudConsent(it) },
                    onSignOut = { vm.signOut() },
                )
            }
            composable(Routes.EDIT_PROFILE) {
                ProfileScreen(initial = doc.profile, onBack = { nav.popBackStack() }, editing = true) { p ->
                    vm.pendingProfile = p
                    nav.navigate(Routes.EDIT_GOALS)
                }
            }
            composable(Routes.EDIT_GOALS) {
                val p = vm.pendingProfile ?: doc.profile!!
                // Se o perfil não mudou mantém as metas editadas; se mudou, recalcula.
                val keep = p == doc.profile
                GoalsScreen(p, doc.goal, if (keep) doc.targets else null, onBack = { nav.popBackStack() }, editing = true) { g, t ->
                    vm.saveProfileAndGoal(p, g, t)
                    nav.popBackStack(Routes.SETTINGS, inclusive = false)
                }
            }

            composable(Routes.CAPTURE) { e ->
                val mode = CaptureMode.valueOf(e.arguments?.getString("mode") ?: CaptureMode.LABEL.name)
                val stock = Stock.valueOf(e.arguments?.getString("stock") ?: Stock.HAVE.name)
                CaptureScreen(
                    initialMode = mode, online = online,
                    onBack = { nav.popBackStack() },
                    onKnownBarcode = { code ->
                        vm.startFromKnownBarcode(code, stock).also { if (it) nav.navigate(Routes.confirm(true)) }
                    },
                    onLabelRead = { r, code ->
                        vm.startFromReading(r.result.values, Source.LABEL, stock, r.result.perPortionOnly, r.millis, r.engine,
                            barcode = code, packageSize = r.result.packageSize)
                        nav.navigate(Routes.confirm(true))
                    },
                    onBarcodeFound = { code, f, ms ->
                        vm.startFromReading(f.per100, Source.OFF, stock, false, ms, "Open Food Facts", f.name, f.brand, code, f.packageSize)
                        nav.navigate(Routes.confirm(true))
                    },
                    onManual = { code -> vm.startManual(stock, code); nav.navigate(Routes.confirm(true)) },
                )
            }
            composable(Routes.CONFIRM) { e ->
                val fromCapture = e.arguments?.getString("fromCapture") == "true"
                ConfirmScreen(
                    draft = draft, online = online, cloudConsent = doc.cloudConsent,
                    onChange = vm::updateDraft,
                    onBack = { nav.popBackStack() },
                    onRetakePhoto = {
                        if (fromCapture) nav.popBackStack()
                        else nav.navigate(Routes.capture(CaptureMode.LABEL, draft.stock)) { popUpTo(Routes.CONFIRM) { inclusive = true } }
                    },
                    onSave = {
                        if (vm.saveDraft() != null) messages.show(MessageText.saved(draft.name, draft.stock, draft.editingId != null))
                        nav.popBackStack()
                        if (fromCapture) nav.popBackStack()
                    },
                )
            }

            composable(Routes.PANTRY) {
                PantryScreen(
                    products = products.filter { it.stock == Stock.HAVE },
                    onAdd = { nav.navigate(Routes.capture(CaptureMode.LABEL)) },
                    onEdit = { p -> vm.startEdit(p); nav.navigate(Routes.confirm(false)) },
                    onQuantity = { p, delta -> vm.changeQuantity(p.id, delta) },
                    onRanOut = { p -> vm.markRanOut(p); messages.show(MessageText.ranOut(p.name)) },
                    onDelete = { p -> vm.deleteProduct(p.id); messages.showDeleted(p) { vm.restoreProduct(it) } },
                )
            }

            composable(Routes.DAYS) {
                DaysScreen(
                    diets = diets, activeId = activeDiet?.id, catalog = catalog,
                    onOpen = { d -> nav.navigate(Routes.day(d.id)) },
                    onActivate = { d -> vm.setActiveDiet(d.id) },
                    onCreate = { name -> vm.createDiet(name)?.let { nav.navigate(Routes.day(it)) } },
                    onDelete = { d -> vm.deleteDiet(d.id) },
                )
            }
            composable(Routes.DAY) { e ->
                val id = e.arguments?.getString("id")
                val diet = diets.firstOrNull { it.id == id }
                if (diet == null) Loading()
                else DayEditorScreen(
                    diet = diet, targets = targets, catalog = catalog, generic = vm.generic, online = online,
                    onBack = { nav.popBackStack() },
                    onSave = { vm.saveDiet(it) },
                    onRemoveItem = { mi, ii ->
                        val item = diet.meals[mi].items[ii]
                        vm.updateItem(diet, mi, ii, null)
                        messages.showRemoved(item.name) { vm.restoreItem(diet.id, mi, ii, item) }
                    },
                    onAnalyze = { nav.navigate(Routes.analysis(diet.id)) },
                    onRemoveMeal = { mi ->
                        val meal = diet.meals[mi]
                        vm.saveDiet(diet.removeMeal(mi))
                        messages.showRemoved(meal.name) { vm.restoreMeal(diet.id, mi, meal) }
                    },
                    onReplaceItem = { mi, ii, new ->
                        val old = diet.meals[mi].items[ii]
                        vm.updateItem(diet, mi, ii, new)
                        messages.showWithUndo(MessageText.replaced(old.name, new.name)) { vm.undoReplace(diet.id, mi, ii, old, new) }
                    },
                    onSubstitutes = { openSuggestions(diet, Routes.DAYS) },
                    onNewProductToBuy = { barcode ->
                        if (barcode) nav.navigate(Routes.capture(CaptureMode.BARCODE, Stock.TO_BUY))
                        else { vm.startManual(Stock.TO_BUY); nav.navigate(Routes.confirm(false)) }
                    },
                )
            }
            composable(Routes.ANALYSIS) { e ->
                val id = e.arguments?.getString("id")
                val diet = diets.firstOrNull { it.id == id }
                if (diet == null) Loading()
                else AnalysisScreen(
                    diet = diet, targets = targets, catalog = catalog,
                    suggestionCount = remember(diet, targets, catalog, suggestionSession) {
                        val ss = vm.sessionFor(diet)
                        SuggestionEngine(catalog, targets).suggest(ss.working, ss.ignored).size
                    },
                    onBack = { nav.popBackStack() },
                    onSuggestions = { openSuggestions(diet, Routes.DAYS) },
                    onCompare = { openSuggestions(diet, Routes.DAYS, Routes.COMPARE) },
                )
            }
            composable(Routes.SUGGESTIONS) {
                val ss = suggestionSession
                if (ss == null) { LaunchedEffect(Unit) { nav.popBackStack() }; return@composable }
                val suggestions = remember(ss, catalog, targets) {
                    SuggestionEngine(catalog, targets).suggest(ss.working, ss.ignored)
                }
                SuggestionsScreen(
                    session = ss, suggestions = suggestions, targets = targets, catalog = catalog,
                    onBack = { nav.popBackStack() },
                    onApply = vm::apply,
                    onIgnore = vm::ignore,
                    onCompare = { nav.navigate(Routes.COMPARE) },
                    onOpenDay = { nav.navigate(Routes.day(ss.original.id)) },
                )
            }
            composable(Routes.COMPARE) {
                val ss = suggestionSession
                if (ss == null) { LaunchedEffect(Unit) { nav.popBackStack() }; return@composable }
                CompareScreen(
                    session = ss, targets = targets, catalog = catalog,
                    onBack = { nav.popBackStack() },
                    onUndo = vm::undoSuggestions,
                    onSave = vm::saveSuggestionResult,
                    onShoppingList = { vm.closeSuggestions(); goToTab(nav, Routes.SHOPPING) },
                    onDone = { vm.closeSuggestions(); goToTab(nav, Routes.HOME) },
                )
            }

            composable(Routes.SHOPPING) {
                ShoppingScreen(
                    diets = diets, products = products, manual = manual,
                    onCheck = { p, c -> vm.setInCart(p, c) },
                    onEdit = { p -> vm.startEdit(p); nav.navigate(Routes.confirm(false)) },
                    onRemove = { p -> vm.removeFromList(p) },
                    onFinish = { vm.finishShopping()?.let(messages::show) },
                    onAddManual = { vm.addShoppingItem(it) },
                    onCheckManual = { m, c -> vm.setShoppingChecked(m.id, c) },
                    onDeleteManual = { m -> vm.deleteShoppingItem(m.id) },
                )
            }
        }
        // Nestes ecrãs há um botão em baixo: a mensagem fica por cima dele, para não o tapar.
        val raised = entry?.destination?.route in setOf(Routes.PANTRY, Routes.DAYS, Routes.DAY)
        MessageHost(messages, Modifier.align(Alignment.BottomCenter).padding(bottom = if (raised) 76.dp else 0.dp))
        }

        if (currentTab != null) {
            HorizontalDivider(color = Nd.Divider)
            NavigationBar(containerColor = Color.White, tonalElevation = 0.dp) {
                tabs.forEach { t ->
                    val on = currentTab == t.route
                    NavigationBarItem(
                        selected = on,
                        // Tocar no separador já marcado volta ao primeiro ecrã dele.
                        onClick = { if (on) backToTabStart(nav, t.route) else goToTab(nav, t.route) },
                        icon = { Icon(t.icon(), contentDescription = null) },
                        label = { Text(t.label, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Nd.GreenDark, selectedTextColor = Nd.GreenDark, indicatorColor = Nd.GreenSoft,
                            unselectedIconColor = Nd.Muted, unselectedTextColor = Nd.Muted,
                        ),
                    )
                }
            }
        }
    }
}

private fun goToTab(nav: NavHostController, route: String) {
    nav.navigate(route) {
        popUpTo(Routes.HOME) { saveState = route != Routes.HOME }
        launchSingleTop = true
        restoreState = true
    }
}

private fun backToTabStart(nav: NavHostController, route: String) {
    // Se se chegou aqui sem passar pelo primeiro ecrã (ex.: do Início direto para a dieta), abre-o de novo.
    if (!nav.popBackStack(route, inclusive = false)) nav.navigate(route) {
        popUpTo(Routes.HOME)
        launchSingleTop = true
    }
}

@Composable
private fun Loading() = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
