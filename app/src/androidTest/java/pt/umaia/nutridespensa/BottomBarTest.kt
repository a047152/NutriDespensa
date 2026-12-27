package pt.umaia.nutridespensa

import pt.umaia.nutridespensa.ui.goToTab
import pt.umaia.nutridespensa.ui.BackIfStillOn
import pt.umaia.nutridespensa.ui.rememberCurrentTab
import pt.umaia.nutridespensa.ui.isOpen
import pt.umaia.nutridespensa.ui.AboveKeyboard
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.fillMaxSize
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.ViewCompat
import androidx.core.graphics.Insets
import android.view.ViewGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import pt.umaia.nutridespensa.ui.AppFrame
import pt.umaia.nutridespensa.ui.BottomBar
import pt.umaia.nutridespensa.ui.Routes
import pt.umaia.nutridespensa.ui.openSettings
import pt.umaia.nutridespensa.ui.openTab
import pt.umaia.nutridespensa.ui.screens.CaptureMode

/** Barra inferior: tamanho no ecrã e para onde vai cada toque. */
@RunWith(AndroidJUnit4::class)
class BottomBarTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private lateinit var nav: NavHostController

    @Test fun barDoesNotReserveTheSystemBarTwice() {
        rule.runOnUiThread { rule.activity.enableEdgeToEdge() }
        rule.setContent {
            AppFrame {
                Box(Modifier.weight(1f))
                Column(Modifier.testTag("rodape")) { BottomBar(Routes.HOME) {} }
            }
        }
        val b = rule.onNodeWithTag("rodape").getUnclippedBoundsInRoot()
        val height = b.bottom - b.top
        assertTrue("altura $height", height > 70.dp && height < 84.dp)
    }

    private fun start() {
        rule.setContent {
            nav = rememberNavController()
            NavHost(nav, startDestination = Routes.HOME) {
                listOf(Routes.HOME, Routes.PANTRY, Routes.DAYS, Routes.DAY, Routes.SHOPPING, Routes.SETTINGS,
                    Routes.EDIT_PROFILE, Routes.EDIT_GOALS, Routes.CAPTURE, Routes.CONFIRM).forEach { r -> composable(r) { Text(r) } }
            }
        }
    }
    private fun go(action: () -> Unit) { rule.runOnUiThread(action); rule.waitForIdle() }
    private fun tab(route: String) = go { openTab(nav, route, Routes.HOME) }
    private fun gear() = go { openSettings(nav) }
    private fun back() = go { nav.popBackStack() }
    private fun at(route: String) = assertEquals(route, nav.currentDestination?.route)

    @Test fun settingsOpenFromAnyScreenAndBackReturnsToIt() {
        start()
        tab(Routes.DAYS); go { nav.navigate(Routes.day("1")) }
        gear(); at(Routes.SETTINGS)
        gear(); at(Routes.SETTINGS)
        back(); at(Routes.DAY)
        tab(Routes.PANTRY); go { nav.navigate(Routes.capture(CaptureMode.LABEL)) }; go { nav.navigate(Routes.confirm(true)) }
        gear(); back(); at(Routes.CONFIRM)
        gear(); go { nav.navigate(Routes.EDIT_PROFILE) }
        gear(); at(Routes.SETTINGS)
    }

    @Test fun tabsAlwaysOpenOnTheirFirstScreen() {
        start()
        tab(Routes.DAYS); go { nav.navigate(Routes.day("1")) }
        gear(); tab(Routes.SHOPPING); at(Routes.SHOPPING)
        tab(Routes.DAYS); at(Routes.DAYS)         // “As minhas dietas”, não a dieta que estava aberta
        go { nav.navigate(Routes.day("1")) }; tab(Routes.HOME); tab(Routes.DAYS); at(Routes.DAYS)
        go { nav.navigate(Routes.day("1")) }; gear(); tab(Routes.DAYS); at(Routes.DAYS)
        go { nav.navigate(Routes.day("1")) }; tab(Routes.DAYS); at(Routes.DAYS)
        tab(Routes.HOME); go { nav.navigate(Routes.day("1")) }; tab(Routes.SHOPPING); tab(Routes.HOME); at(Routes.HOME); tab(Routes.DAYS); at(Routes.DAYS)
        gear(); tab(Routes.HOME); at(Routes.HOME)
        tab(Routes.PANTRY); go { nav.navigate(Routes.confirm(false)) }
        tab(Routes.SHOPPING); tab(Routes.PANTRY); at(Routes.PANTRY)
    }

    @Test fun productFormKeepsTheTabItCameFrom() {
        var shown = ""
        rule.setContent {
            nav = rememberNavController()
            val entry by nav.currentBackStackEntryAsState()
            shown = rememberCurrentTab(entry?.destination?.route, Routes.HOME)
            NavHost(nav, startDestination = Routes.HOME) {
                listOf(Routes.HOME, Routes.PANTRY, Routes.SHOPPING, Routes.SETTINGS, Routes.CAPTURE, Routes.CONFIRM).forEach { r -> composable(r) { Text(r) } }
            }
        }
        tab(Routes.SHOPPING); go { nav.navigate(Routes.capture(CaptureMode.LABEL)) }; assertEquals(Routes.SHOPPING, shown)
        go { nav.navigate(Routes.confirm(true)) }; assertEquals(Routes.SHOPPING, shown)
        gear(); assertEquals(Routes.SETTINGS, shown); assertTrue(isOpen(nav, Routes.CONFIRM))
        back(); at(Routes.CONFIRM); assertEquals(Routes.SHOPPING, shown)
        tab(Routes.PANTRY); assertEquals(Routes.PANTRY, shown); assertTrue(!isOpen(nav, Routes.CONFIRM))
    }

    /** Simula o teclado aberto: os campos ficam por cima dele e a barra inferior fica tapada, no mesmo sítio. */
    @Test fun keyboardShrinksTheContentButNotTheBar() {
        var barHeight by mutableStateOf(0.dp)
        rule.runOnUiThread { rule.activity.enableEdgeToEdge() }
        rule.setContent {
            val density = LocalDensity.current
            AppFrame {
                AboveKeyboard(barHeight) { Box(Modifier.fillMaxSize().testTag("campos")) }
                Column(Modifier.testTag("rodape").onSizeChanged { barHeight = with(density) { it.height.toDp() } }) { BottomBar(Routes.HOME) {} }
            }
        }
        val before = rule.onNodeWithTag("campos").getUnclippedBoundsInRoot().bottom
        val bar = rule.onNodeWithTag("rodape").getUnclippedBoundsInRoot()
        val px = (300 * rule.activity.resources.displayMetrics.density).toInt()
        rule.runOnUiThread {
            val root = rule.activity.window.decorView
            val now = ViewCompat.getRootWindowInsets(root)!!
            val open = WindowInsetsCompat.Builder(now).setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, px))
                .setVisible(WindowInsetsCompat.Type.ime(), true).build()
            ViewCompat.dispatchApplyWindowInsets(rule.activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0), open)
        }
        rule.waitForIdle()
        val screen = rule.activity.window.decorView.height / rule.activity.resources.displayMetrics.density
        val after = rule.onNodeWithTag("campos").getUnclippedBoundsInRoot().bottom
        assertEquals(bar.top.value, before.value, 1f)
        assertEquals(screen - 300f, after.value, 1.5f)
        assertEquals(bar.top.value, rule.onNodeWithTag("rodape").getUnclippedBoundsInRoot().top.value, 1f)
    }

    /** “Ver lista de compras” fecha as sugestões e muda de separador ao mesmo tempo. */
    @Test fun leavingTheComparisonOpensTheShoppingList() {
        var open by mutableStateOf(true)
        rule.setContent {
            nav = rememberNavController()
            NavHost(nav, startDestination = Routes.HOME) {
                listOf(Routes.HOME, Routes.SHOPPING, Routes.DAYS).forEach { r -> composable(r) { Text(r) } }
                composable(Routes.COMPARE) { if (open) Text("antes") else BackIfStillOn(nav, Routes.COMPARE) }
            }
        }
        go { nav.navigate(Routes.COMPARE) }
        go { open = false; goToTab(nav, Routes.SHOPPING) }; at(Routes.SHOPPING)
        open = true; tab(Routes.HOME); go { nav.navigate(Routes.COMPARE) }
        go { open = false; goToTab(nav, Routes.HOME) }; at(Routes.HOME)
        open = true; go { nav.navigate(Routes.COMPARE) }
        go { open = false }; at(Routes.HOME)
    }
}
