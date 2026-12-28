package pt.umaia.nutridespensa.ui.screens

import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import kotlinx.coroutines.delay
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.zIndex
import pt.umaia.nutridespensa.R
import pt.umaia.nutridespensa.ui.theme.Nd
import kotlin.math.floor
import kotlin.math.roundToInt

/** Estado de arrastar uma refeição. As posições são verticais e contadas a partir do topo de [area]. */
class MealDragState {
    var area: LayoutCoordinates? = null
    /** Refeição a ser arrastada (null = nenhuma). */
    var from by mutableStateOf<Int?>(null)
    var fingerY by mutableStateOf(0f)
    /** Onde o dedo começou. O primeiro desenho pode já vir depois de vários movimentos rápidos. */
    var startY = 0f
    /** Medidas da lista de nomes, dadas por quem a desenha (0 = ainda não apareceu). */
    var top = 0f
    var row = 0f

    /** Lugar onde fica a refeição se for largada agora. */
    fun target(count: Int): Int? = from?.let { targetOf(it, count) }
    fun targetOf(from: Int, count: Int): Int = from.let { if (row <= 0f) it else floor((fingerY - top) / row).toInt().coerceIn(0, count - 1) }
}

/** Pega “=” de uma refeição. Também se move com ações do leitor de ecrã, sem arrastar. */
@Composable
fun MealDragHandle(state: MealDragState, index: Int, count: Int, name: String, onTap: () -> Unit = {}, onMove: (from: Int, to: Int) -> Unit) {
    var handle by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val move by rememberUpdatedState(onMove)
    fun follow(position: Offset) {
        val area = state.area?.takeIf { it.isAttached } ?: return
        val h = handle?.takeIf { it.isAttached } ?: return
        state.fingerY = area.localPositionOf(h, position).y
    }
    Box(
        Modifier.size(48.dp).clip(CircleShape)
            .onGloballyPositioned { handle = it }
            .semantics {
                contentDescription = "Mudar a ordem de $name"
                customActions = listOfNotNull(
                    if (index > 0) CustomAccessibilityAction("Mover para cima") { move(index, index - 1); true } else null,
                    if (index < count - 1) CustomAccessibilityAction("Mover para baixo") { move(index, index + 1); true } else null,
                )
            }
            // Um toque sem arrastar explica para que serve.
            .clickable(onClickLabel = "Como mudar a ordem", onClick = onTap)
            .pointerInput(index, count) {
                detectDragGestures(
                    onDragStart = { follow(it); state.startY = state.fingerY; state.row = 0f; state.from = index },
                    onDrag = { change, _ -> change.consume(); follow(change.position) },
                    onDragEnd = {
                        val to = state.target(count) ?: index
                        state.from = null
                        if (to != index) move(index, to)
                    },
                    onDragCancel = { state.from = null },
                )
            },
        contentAlignment = Alignment.Center,
    ) { Icon(painterResource(R.drawable.ic_drag_handle), contentDescription = null, tint = Nd.Muted) }
}

/**
 * Enquanto se arrasta, tapa a dieta e mostra só os nomes das refeições. Com linhas pequenas e iguais
 * vê-se a ordem toda, em vez de ter de passar por cima de refeições com muitos alimentos.
 */
@Composable
fun MealReorderOverlay(state: MealDragState, names: List<String>) {
    // Ao largar, a lista desvanece com a ordem que estava à vista, para não dar um salto.
    val now = state.from
    val held = remember { mutableStateOf<Pair<Int, List<String>>?>(null) }
    if (now != null && held.value?.first != now) held.value = now to names
    AnimatedVisibility(now != null, enter = fadeIn(tween(150, easing = EaseOut)), exit = fadeOut(tween(120))) {
        held.value?.let { (from, shown) -> if (from in shown.indices) ReorderList(state, from, shown) }
    }
    // Só esquece depois de desaparecer: a próxima vez que se arrasta usa os nomes novos.
    LaunchedEffect(now) { if (now == null) { delay(130); held.value = null } }
}

@Composable
private fun ReorderList(state: MealDragState, from: Int, names: List<String>) {
    val haptics = LocalHapticFeedback.current
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.White)) {
        val rowDp = min(56.dp, maxHeight / names.size)
        val row = with(LocalDensity.current) { rowDp.toPx() }
        val room = with(LocalDensity.current) { maxHeight.toPx() } - row * names.size
        // A lista abre com a refeição debaixo do dedo, sem sair do ecrã.
        val top = remember(from) { (state.startY - row / 2 - from * row).coerceIn(0f, room.coerceAtLeast(0f)) }
        state.top = top
        state.row = row
        val target = state.targetOf(from, names.size)
        var last by remember(from) { mutableStateOf(from) }
        LaunchedEffect(target) {
            if (last != target) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            last = target
        }
        names.forEachIndexed { i, name ->
            val dragged = i == from
            val slot = when {
                dragged -> i
                i in (from + 1)..target -> i - 1
                i in target until from -> i + 1
                else -> i
            }
            val rest by animateFloatAsState(top + slot * row, tween(180, easing = EaseOut), label = "meal")
            Row(
                Modifier.fillMaxWidth().height(rowDp)
                    .zIndex(if (dragged) 1f else 0f)
                    // A arrastada segue o dedo sem atraso; só as outras é que deslizam.
                    .graphicsLayer {
                        translationY = if (dragged) (state.fingerY - row / 2).coerceIn(0f, size.height * (names.size - 1) + room.coerceAtLeast(0f)).roundToInt().toFloat() else rest
                    }
                    .padding(horizontal = 16.dp, vertical = 3.dp)
                    .then(if (dragged) Modifier.shadow(6.dp, RoundedCornerShape(10.dp)) else Modifier)
                    .background(if (dragged) Nd.GreenSoft else Color.White, RoundedCornerShape(10.dp))
                    .border(1.dp, if (dragged) Nd.Green else Nd.Border, RoundedCornerShape(10.dp))
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontWeight = if (dragged) FontWeight.Bold else FontWeight.SemiBold, color = if (dragged) Nd.GreenDark else Nd.Ink)
                Icon(painterResource(R.drawable.ic_drag_handle), contentDescription = null, tint = if (dragged) Nd.Green else Nd.Muted)
            }
        }
    }
}
