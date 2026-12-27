package pt.umaia.nutridespensa.ui

import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.imePadding
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import pt.umaia.nutridespensa.ui.screens.LeaveFormDialog
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import pt.umaia.nutridespensa.ui.theme.Nd
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    Tab(Routes.SETTINGS, "Definições", { Icons.Filled.Settings }),
)

/** Troca de página: a que sai desaparece depressa e a nova surge por cima, sem se misturarem. */
private val pageEnter = fadeIn(tween(200, easing = EaseOut))
private val pageExit = fadeOut(tween(90))

/** Separador a que cada ecrã pertence. Ao adicionar ou editar um produto depende de onde se veio: ver [rememberCurrentTab]. */
private fun tabFor(route: String?, suggestionsFrom: String): String? = when (route) {
    Routes.HOME -> Routes.HOME
    // As sugestões abrem-se do Início ou de uma dieta: fica marcado o separador de onde se veio.
    Routes.SUGGESTIONS, Routes.COMPARE -> suggestionsFrom
    Routes.PANTRY -> Routes.PANTRY
    Routes.DAYS, Routes.DAY, Routes.ANALYSIS -> Routes.DAYS
    Routes.SHOPPING -> Routes.SHOPPING
    Routes.SETTINGS, Routes.EDIT_PROFILE, Routes.EDIT_GOALS -> Routes.SETTINGS
    else -> null
}

/** Separador marcado na barra. Nos ecrãs de produto continua o de onde se veio, mesmo depois de espreitar as Definições. */
@Composable
internal fun rememberCurrentTab(route: String?, suggestionsFrom: String): String {
    var last by rememberSaveable { mutableStateOf(Routes.HOME) }
    val tab = tabFor(route, suggestionsFrom)
    SideEffect { if (tab != null && tab != Routes.SETTINGS) last = tab }
    return tab ?: last
}

/** Conteúdo por cima da barra inferior: encolhe com o teclado, que tapa a barra mas nunca os campos. */
@Composable
internal fun ColumnScope.AboveKeyboard(barHeight: Dp, content: @Composable BoxScope.() -> Unit) =
    Box(Modifier.weight(1f).consumeWindowInsets(PaddingValues(bottom = barHeight)).imePadding(), content = content)

@Composable
fun NutriApp(vm: AppViewModel) {
    val session by vm.session.collectAsStateWithLifecycle()
    val online by vm.online.collectAsStateWithLifecycle()
    val pending by vm.pendingWrites.collectAsStateWithLifecycle()

    // Arranque: a logo fica o tempo mínimo e até se saber se há sessão iniciada.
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

/** Moldura de todos os ecrãs: branca e fora das barras do Android. */
@Composable
internal fun AppFrame(content: @Composable ColumnScope.() -> Unit) {
    Scaffold(Modifier.fillMaxSize(), containerColor = Color.White) { padding ->
        // consumeWindowInsets: sem isto a barra inferior voltava a somar o espaço da barra do Android.
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding), content = content)
    }
}

@Composable
private fun AppContent(vm: AppViewModel, session: Session, online: Boolean, pending: Int) {
    AppFrame {
        // Desliza em vez de aparecer de repente, para não empurrar os botões debaixo do dedo.
        AnimatedVisibility(!online, enter = expandVertically(tween(200, easing = EaseOut)) + fadeIn(tween(200)),
            exit = shrinkVertically(tween(180, easing = EaseOut)) + fadeOut(tween(120))) { OfflineBanner(pending) }
        Box(Modifier.weight(1f)) {
            when (val s = session) {
                Session.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = Nd.Green)
                        if (!online) Text("A carregar o perfil. Na primeira entrada é preciso rede.", Modifier.padding(16.dp))
                    }
                }
                Session.SignedOut -> Box(Modifier.fillMaxSize().imePadding()) { SignedOutScreens(online) }
                is Session.SignedIn ->
                    if (s.doc?.onboarded == true) MainNav(vm, online, s)
                    else Box(Modifier.fillMaxSize().imePadding()) { Onboarding(vm, s) }
            }
        }
    }
}

/** Primeira utilização: 02 Perfil → 03 Objetivo e metas. */
@Composable
private fun Onboarding(vm: AppViewModel, s: Session.SignedIn) {
    val nav = rememberNavController()
    NavHost(nav, startDestination = "profile", enterTransition = { pageEnter }, exitTransition = { pageExit }) {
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
    val currentTab = rememberCurrentTab(entry?.destination?.route, suggestionsFrom)
    fun openSuggestions(diet: Diet, from: String, route: String = Routes.SUGGESTIONS) {
        suggestionsFrom = from
        vm.openSuggestions(diet)
        nav.navigate(route)
    }
    val messages = rememberMessages()

    // Sair do formulário de um produto: se houver alterações por guardar, pergunta primeiro.
    var leaving by remember { mutableStateOf<(() -> Unit)?>(null) }
    fun leaveForm(action: () -> Unit) { if (vm.draftChanged()) leaving = action else action() }
    // O mesmo para o perfil e as metas, abertos a partir das Definições.
    var leavingGoals by remember { mutableStateOf<(() -> Unit)?>(null) }
    var profileChanged by remember { mutableStateOf(false) }
    var goalsChanged by remember { mutableStateOf(false) }
    fun leaveSettingsForms(action: () -> Unit) {
        val unsaved = (profileChanged && isOpen(nav, Routes.EDIT_PROFILE)) || (goalsChanged && isOpen(nav, Routes.EDIT_GOALS))
        if (unsaved) leavingGoals = action else action()
    }
    var barHeight by remember { mutableStateOf(0.dp) }
    val density = LocalDensity.current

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
        AboveKeyboard(barHeight) {
        NavHost(nav, startDestination = Routes.HOME, modifier = Modifier.fillMaxSize(),
            enterTransition = { pageEnter }, exitTransition = { pageExit }) {

            composable(Routes.HOME) {
                HomeScreen(
                    diet = activeDiet, targets = targets, catalog = catalog,
                    onSuggestions = { d -> openSuggestions(d, Routes.HOME) },
                    onBuildDay = {
                        val d = activeDiet
                        if (d != null) nav.navigate(Routes.day(d.id))
                        else vm.createDiet(nextDietName(diets))?.let { nav.navigate(Routes.day(it)) }
                    },
                    onReadLabel = { nav.navigate(Routes.capture(CaptureMode.LABEL)) },
                    onBarcode = { nav.navigate(Routes.capture(CaptureMode.BARCODE)) },
                    onShoppingList = { goToTab(nav, Routes.SHOPPING) },
                )
            }

            composable(Routes.SETTINGS) {
                SettingsScreen(
                    email = s.user.email, lastSync = lastSync, pendingWrites = pending,
                    onEditProfile = { nav.navigate(Routes.EDIT_PROFILE) },
                    onSignOut = { vm.signOut() },
                )
            }
            composable(Routes.EDIT_PROFILE) {
                BackHandler { leaveSettingsForms { nav.popBackStack() } }
                ProfileScreen(initial = doc.profile, onBack = { leaveSettingsForms { nav.popBackStack() } }, editing = true,
                    onChanged = { profileChanged = it }) { p ->
                    vm.pendingProfile = p
                    nav.navigate(Routes.EDIT_GOALS)
                }
            }
            composable(Routes.EDIT_GOALS) {
                val p = vm.pendingProfile ?: doc.profile!!
                // Se o perfil não mudou mantém as metas editadas; se mudou, recalcula.
                val keep = p == doc.profile
                // Daqui volta-se ao perfil, que continua preenchido: só se perdem as metas.
                fun back() { if (goalsChanged) leavingGoals = { nav.popBackStack() } else nav.popBackStack() }
                BackHandler { back() }
                GoalsScreen(p, doc.goal, if (keep) doc.targets else null, onBack = { back() }, editing = true,
                    onChanged = { goalsChanged = it }) { g, t ->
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
                    generic = vm.generic,
                    onGeneric = { f -> vm.startFromGeneric(f, stock); nav.navigate(Routes.confirm(true)) },
                )
            }
            composable(Routes.CONFIRM) { e ->
                val fromCapture = e.arguments?.getString("fromCapture") == "true"
                BackHandler { leaveForm { nav.popBackStack() } }
                ConfirmScreen(
                    draft = draft,
                    onChange = vm::updateDraft,
                    onBack = { leaveForm { nav.popBackStack() } },
                    onRetakePhoto = {
                        leaveForm {
                            if (fromCapture) nav.popBackStack()
                            else nav.navigate(Routes.capture(CaptureMode.LABEL, draft.stock)) { popUpTo(Routes.CONFIRM) { inclusive = true } }
                        }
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
                    onActivate = { d -> vm.setActiveDiet(d.id); messages.show(MessageText.dietActive(d.name)) },
                    onCreate = { name -> vm.createDiet(name)?.let { nav.navigate(Routes.day(it)) } },
                    onDelete = { d ->
                        val wasActive = d.id == activeDiet?.id
                        vm.deleteDiet(d.id)
                        messages.showWithUndo(MessageText.dietDeleted(d.name)) { vm.restoreDiet(d, wasActive) }
                    },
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
                if (ss == null) { BackIfStillOn(nav, Routes.SUGGESTIONS); return@composable }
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
                    onSave = { vm.saveSuggestionResult(); messages.show(MessageText.dietSaved(ss.original.name)) },
                )
            }
            composable(Routes.COMPARE) {
                val ss = suggestionSession
                if (ss == null) { BackIfStillOn(nav, Routes.COMPARE); return@composable }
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
                    onRemove = { p -> messages.showLeftList(MessageText.removedFromList(p.name), vm.removeFromList(p)) },
                    onFinish = { vm.finishShopping()?.let { f -> messages.showWithUndo(f.message) { vm.undoFinishShopping(f) } } },
                    onAddProduct = { nav.navigate(Routes.capture(CaptureMode.LABEL, Stock.TO_BUY)) },
                    onCheckManual = { m, c -> vm.setShoppingChecked(m.id, c) },
                    onDeleteManual = { m ->
                        vm.deleteShoppingItem(m.id)
                        messages.showLeftList(MessageText.removedFromList(m.name)) { vm.restoreShoppingItem(m) }
                    },
                    onAddFromPantry = { units -> vm.addFromPantry(units)?.let(messages::show) },
                    generic = vm.genericById,
                    onHaveAtHome = { p -> messages.showLeftList(MessageText.saved(p.name, Stock.HAVE, editing = false), vm.haveAtHome(p)) },
                )
            }
        }
        // Nestes ecrãs há um botão em baixo: a mensagem fica por cima dele, para não o tapar.
        val raised = entry?.destination?.route in setOf(Routes.PANTRY, Routes.DAYS, Routes.DAY, Routes.SHOPPING)
        MessageHost(messages, Modifier.align(Alignment.BottomCenter).padding(bottom = if (raised) 76.dp else 0.dp))
        }

        Column(Modifier.onSizeChanged { barHeight = with(density) { it.height.toDp() } }) {
            BottomBar(currentTab) { route ->
                // As Definições abrem por cima do formulário, que continua lá; os outros separadores fecham-no.
                leaveSettingsForms {
                    if (route == Routes.SETTINGS) openSettings(nav)
                    else if (isOpen(nav, Routes.CONFIRM)) leaveForm { openTab(nav, route, suggestionsFrom) }
                    else openTab(nav, route, suggestionsFrom)
                }
            }
        }
    }

    leavingGoals?.let { leave ->
        LeaveFormDialog(onStay = { leavingGoals = null }, onLeave = { leavingGoals = null; leave() }, text = "O que mudaste no perfil e nas metas perde-se.")
    }
    leaving?.let { leave ->
        LeaveFormDialog(
            // Se perguntou a partir das Definições, volta ao formulário.
            onStay = { leaving = null; nav.popBackStack(Routes.CONFIRM, inclusive = false) },
            onLeave = { leaving = null; leave() },
        )
    }
}

/** Barra inferior, visível em todos os ecrãs depois de entrar. */
@Composable
internal fun BottomBar(currentTab: String?, onTab: (String) -> Unit) {
    // As cinco legendas têm de caber numa linha: a letra grande do telemóvel só conta até à largura do ecrã deixar.
    val density = LocalDensity.current
    val maxScale = LocalConfiguration.current.screenWidthDp / 360f
    CompositionLocalProvider(LocalDensity provides Density(density.density, minOf(density.fontScale, maxScale))) {
        HorizontalDivider(color = Nd.Divider)
        NavigationBar(containerColor = Color.White, tonalElevation = 0.dp) {
            tabs.forEach { t ->
                val on = currentTab == t.route
                NavigationBarItem(
                    selected = on,
                    onClick = { onTab(t.route) },
                    icon = { Icon(t.icon(), contentDescription = null) },
                    label = {
                        Text(t.label, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 12.sp, letterSpacing = 0.sp, maxLines = 1, softWrap = false)
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Nd.GreenDark, selectedTextColor = Nd.GreenDark, indicatorColor = Nd.GreenSoft,
                        unselectedIconColor = Nd.Muted, unselectedTextColor = Nd.Muted,
                    ),
                )
            }
        }
    }
}

/** Ecrãs que se abrem por cima de um separador; ao mudar de separador fecham-se, para não reaparecerem depois. */
private val overlays = setOf(Routes.CAPTURE, Routes.CONFIRM, Routes.SETTINGS, Routes.EDIT_PROFILE, Routes.EDIT_GOALS)

/** O ecrã está aberto, mesmo que haja outro por cima? */
internal fun isOpen(nav: NavHostController, route: String) = runCatching { nav.getBackStackEntry(route) }.isSuccess

/**
 * Fecha um ecrã que ficou sem dados. Se já se estiver a sair dele para outro lado, não faz nada:
 * voltar atrás nesse momento fechava o ecrã novo (era o que acontecia com “Ver lista de compras”).
 */
@Composable
internal fun BackIfStillOn(nav: NavHostController, route: String) =
    LaunchedEffect(Unit) { if (nav.currentDestination?.route == route) nav.popBackStack() }

/** Abre as Definições por cima do ecrã atual: “voltar” regressa a ele. */
internal fun openSettings(nav: NavHostController) {
    if (!nav.popBackStack(Routes.SETTINGS, inclusive = false)) nav.navigate(Routes.SETTINGS) { launchSingleTop = true }
}

internal fun openTab(nav: NavHostController, route: String, suggestionsFrom: String) {
    while (nav.currentDestination?.route in overlays && nav.popBackStack()) Unit
    if (tabFor(nav.currentDestination?.route, suggestionsFrom) == route) backToTabStart(nav, route) else goToTab(nav, route)
}

/** Muda de separador. Cada um abre sempre no primeiro ecrã (ex.: “As minhas dietas”), na posição em que ficou. */
internal fun goToTab(nav: NavHostController, route: String) {
    // Fecha o que estava aberto por cima do separador que se deixa, para não reaparecer ao voltar.
    tabs.firstOrNull { it.route != Routes.HOME && nav.popBackStack(it.route, inclusive = false) }
        ?: nav.popBackStack(Routes.HOME, inclusive = false)
    // O Início está sempre por baixo dos outros: basta voltar a ele.
    if (route == Routes.HOME) { nav.popBackStack(Routes.HOME, inclusive = false); return }
    nav.navigate(route) {
        popUpTo(Routes.HOME) { saveState = true }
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
