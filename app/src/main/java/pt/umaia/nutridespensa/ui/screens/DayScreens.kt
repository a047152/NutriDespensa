package pt.umaia.nutridespensa.ui.screens

import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import pt.umaia.nutridespensa.ui.rememberSheetClose
import pt.umaia.nutridespensa.domain.displayName
import pt.umaia.nutridespensa.ui.pressScale
import pt.umaia.nutridespensa.ui.EaseOut
import kotlinx.coroutines.delay
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.expandVertically
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.AnimatedVisibility
import pt.umaia.nutridespensa.ui.atTop
import pt.umaia.nutridespensa.ui.fmtGrams
import pt.umaia.nutridespensa.data.Product
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.TextAutoSize
import pt.umaia.nutridespensa.ui.Pill
import pt.umaia.nutridespensa.ui.DangerButton
import pt.umaia.nutridespensa.ui.SearchField
import pt.umaia.nutridespensa.ui.nb
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import pt.umaia.nutridespensa.domain.Search
import pt.umaia.nutridespensa.ui.uniqueKeys
import pt.umaia.nutridespensa.ui.listItem
import pt.umaia.nutridespensa.ui.KeepScroll
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.TabRowDefaults
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import pt.umaia.nutridespensa.ui.Divider
import pt.umaia.nutridespensa.ui.Field
import pt.umaia.nutridespensa.ui.InfoBox
import pt.umaia.nutridespensa.ui.LinkButton
import pt.umaia.nutridespensa.ui.PrimaryButton
import pt.umaia.nutridespensa.ui.SecondaryButton
import pt.umaia.nutridespensa.ui.SectionLabel
import pt.umaia.nutridespensa.ui.SoftTag
import pt.umaia.nutridespensa.ui.TopAction
import pt.umaia.nutridespensa.ui.theme.Nd
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import pt.umaia.nutridespensa.R
import pt.umaia.nutridespensa.data.Diet
import pt.umaia.nutridespensa.data.DietItem
import pt.umaia.nutridespensa.data.GenericFood
import pt.umaia.nutridespensa.data.ItemOrigin
import pt.umaia.nutridespensa.data.Nutrient
import pt.umaia.nutridespensa.data.Nutrients
import pt.umaia.nutridespensa.data.Stock
import pt.umaia.nutridespensa.data.Targets
import pt.umaia.nutridespensa.domain.FoodCatalog
import pt.umaia.nutridespensa.domain.SuggestionEngine
import pt.umaia.nutridespensa.ui.AppTopBar
import pt.umaia.nutridespensa.ui.EmptyState
import pt.umaia.nutridespensa.ui.StockTag
import pt.umaia.nutridespensa.ui.StatusColors
import pt.umaia.nutridespensa.ui.Tag
import pt.umaia.nutridespensa.ui.fmt
import pt.umaia.nutridespensa.ui.fmtInput
import pt.umaia.nutridespensa.ui.parseNum

/** “Dieta N” com o próximo número que ainda não está em uso. */
fun nextDietName(diets: List<Diet>): String {
    val used = diets.map { it.name.trim().lowercase() }.toSet()
    return generateSequence(diets.size + 1) { it + 1 }.map { "Dieta $it" }.first { it.lowercase() !in used }
}

/** Porque não dá para usar este nome numa dieta (null = dá). Ao mudar o nome, [current] é o que ela já tem. */
fun dietNameError(diets: List<Diet>, name: String, current: String? = null): String? = when {
    name.trim() == current -> null
    name.isBlank() -> "Escreve um nome"
    name.trim().length > MAX_DIET_NAME -> "Usa até $MAX_DIET_NAME letras"
    diets.any { it.name.trim() != current && it.name.trim().equals(name.trim(), ignoreCase = true) } -> "Já tens esta dieta"
    else -> null
}

private const val MAX_DIET_NAME = 30

/** Nome para uma cópia: “Dieta 1 (cópia)”, “Dieta 1 (cópia 2)”… */
fun copyDietName(diets: List<Diet>, name: String): String {
    val used = diets.map { it.name.trim().lowercase() }.toSet()
    return generateSequence(1) { it + 1 }.map { (if (it == 1) " (cópia)" else " (cópia $it)").let { end -> name.take(MAX_DIET_NAME - end.length).trimEnd() + end } }
        .first { it.lowercase() !in used }
}

/** Separador “Dieta”: lista simples das dietas guardadas. */
@Composable
fun DaysScreen(
    diets: List<Diet>,
    activeId: String?,
    catalog: FoodCatalog,
    onOpen: (Diet) -> Unit,
    onActivate: (Diet) -> Unit,
    onCreate: (String) -> Unit,
    onDelete: (Diet) -> Unit,
    onDuplicate: (Diet) -> Unit = {},
    /** Meta de energia, para se ver qual das dietas se aproxima mais dela. */
    goalKcal: Double? = null,
) {
    val list = rememberLazyListState()
    var creating by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<Diet?>(null) }
    // A de hoje primeiro e as outras por nome: editar uma dieta não a muda de lugar.
    val sorted = diets.sortedWith(compareBy({ it.id != activeId }, { Search.sortKey(it.name) }))

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            AppTopBar("As minhas dietas")
            if (diets.isEmpty()) {
                EmptyState("Ainda não tens nenhuma dieta.") { PrimaryButton("Nova dieta", { creating = true }) }
                return@Column
            }
            LazyColumn(Modifier.weight(1f), list, contentPadding = PaddingValues(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 88.dp)) {
                items(sorted, key = { it.id }) { d ->
                    val kcal = catalog.totals(d)[Nutrient.KCAL]
                    val active = d.id == activeId
                    Column(Modifier.listItem(this)) {
                        Row(
                            Modifier.fillMaxWidth().clickable { onOpen(d) }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(d.name, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                                        color = Nd.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (active) SoftTag("hoje")
                                }
                                Text(
                                    "${d.allItems.size} alimentos · ${fmt(kcal, 0)}${goalKcal?.let { " de ${fmt(it, 0)}" } ?: ""} kcal".nb(),
                                    style = MaterialTheme.typography.bodySmall, color = Nd.Muted,
                                )
                            }
                            // Só este botão muda a dieta de hoje. Abrir uma dieta não a ativa.
                            if (!active) LinkButton("Usar hoje", { onActivate(d) }, Modifier.semantics { contentDescription = "Usar ${d.name} hoje" },
                                contentPadding = PaddingValues(horizontal = 8.dp))
                            IconButton(onClick = { onDuplicate(d) }) {
                                Icon(painterResource(R.drawable.ic_copy), contentDescription = "Duplicar ${d.name}", tint = Nd.Muted, modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = { toDelete = d }) { Icon(Icons.Filled.Delete, contentDescription = "Apagar ${d.name}", tint = Nd.Muted) }
                        }
                        Divider()
                    }
                }
            }
        }
        val addPress = remember { MutableInteractionSource() }
        if (diets.isNotEmpty()) ExtendedFloatingActionButton(
            onClick = { creating = true }, interactionSource = addPress, expanded = list.atTop(), containerColor = Nd.Green, contentColor = Color.White, shape = RoundedCornerShape(50),
            // O texto do botão não chega ao leitor de ecrã: o nome vai no ícone.
            icon = { Icon(Icons.Filled.Add, contentDescription = "Nova dieta") }, text = { Text("Nova dieta", fontWeight = FontWeight.SemiBold) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp).pressScale(addPress),
        )
    }

    if (creating) NameDialog("Nova dieta", nextDietName(diets), onDismiss = { creating = false }, action = "Criar", error = { dietNameError(diets, it) }) { creating = false; onCreate(it) }
    toDelete?.let { d ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Apagar “${d.name}”?") },
            text = { Text("A dieta é apagada. Os produtos da despensa ficam como estão.") },
            confirmButton = { DangerButton("Apagar", { toDelete = null; onDelete(d) }) },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancelar") } },
        )
    }
}

@Composable
fun NameDialog(
    title: String, initial: String, onDismiss: () -> Unit, placeholder: String? = null, action: String = "Guardar",
    error: (String) -> String? = { null }, onConfirm: (String) -> Unit,
) {
    var name by remember { mutableStateOf(initial) }
    val ok = name.isNotBlank() && error(name) == null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Field("Nome", name, { name = it }, placeholder = placeholder, error = if (name.isBlank()) null else error(name),
            capitalize = true, onDone = { if (ok) onConfirm(name.trim()) }, autoFocus = true, selectAll = true) },
        confirmButton = { TextButton(enabled = ok, onClick = { onConfirm(name.trim()) }) { Text(action) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

/** Quanto tempo fica à vista “Guardado”, depois de cada mudança. */
private const val SAVED_MILLIS = 2500L

/** 09 Construir dia — refeições com itens da despensa, da tabela INSA e produtos por comprar. */
@Composable
fun DayEditorScreen(
    diet: Diet,
    targets: Targets,
    catalog: FoodCatalog,
    generic: List<GenericFood>,
    online: Boolean,
    onBack: () -> Unit,
    onSave: (Diet) -> Unit,
    onRemoveItem: (mealIdx: Int, itemIdx: Int) -> Unit,
    onAnalyze: () -> Unit,
    onNewProductToBuy: (barcode: Boolean) -> Unit,
    onSubstitutes: () -> Unit = {},
    onReplaceItem: (mealIdx: Int, itemIdx: Int, new: DietItem) -> Unit = { _, _, _ -> },
    onRemoveMeal: (mealIdx: Int) -> Unit = {},
    /** Tocou no “=” sem arrastar. */
    onDragHint: () -> Unit = {},
    /** Abre logo a tabela INSA (vem de “Procurar na tabela INSA”, nas sugestões). */
    openInsa: Boolean = false,
    onInsaOpened: () -> Unit = {},
    /** Abre logo a troca do alimento que ficou sem valores (vem do aviso no Início ou na Análise). */
    chooseOther: Boolean = false,
    onChooseOtherOpened: () -> Unit = {},
    /** Porque não dá para mudar o nome da dieta para este (null = dá). */
    nameError: (String) -> String? = { null },
) {
    var renaming by remember { mutableStateOf(false) }
    var addingTo by remember { mutableStateOf<Int?>(null) }
    var editing by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var removing by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var replacing by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var addingMeal by remember { mutableStateOf(false) }
    var removingMeal by remember { mutableStateOf<Int?>(null) }
    var renamingMeal by remember { mutableStateOf<Int?>(null) }
    // Alimento cujo produto foi apagado: escolhe-se outro para o lugar dele.
    var choosingOther by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var startOnInsa by remember { mutableStateOf(false) }
    LaunchedEffect(openInsa) {
        if (!openInsa) return@LaunchedEffect
        startOnInsa = true
        addingTo = diet.meals.indexOfFirst { it.items.isEmpty() }.takeIf { it >= 0 } ?: diet.meals.lastIndex
        onInsaOpened()
    }
    LaunchedEffect(chooseOther) {
        if (!chooseOther) return@LaunchedEffect
        choosingOther = diet.meals.withIndex().firstNotNullOfOrNull { (mi, m) ->
            m.items.indexOfFirst { !catalog.exists(it) }.takeIf { it >= 0 }?.let { mi to it }
        }
        onChooseOtherOpened()
    }
    val totals = catalog.totals(diet)
    // “Guardado” aparece só depois de uma mudança: sempre à vista, deixava de se ler.
    val content = diet.name to diet.meals
    var lastContent by remember(diet.id) { mutableStateOf(content) }
    var justSaved by remember { mutableStateOf(false) }
    LaunchedEffect(content) {
        justSaved = content != lastContent
        lastContent = content
        if (justSaved) { delay(SAVED_MILLIS); justSaved = false }
    }

    val drag = remember { MealDragState() }
    // Ao largar, mostra logo a ordem nova, sem esperar que a gravação volte da cache.
    var reordered by remember(diet) { mutableStateOf<Diet?>(null) }
    val shown = reordered ?: diet
    // Tem de ser uma lambda: uma referência “::” conta como igual entre desenhos e a pega ficava com a dieta antiga.
    val moveMeal = { from: Int, to: Int -> shown.moveMeal(from, to).let { reordered = it; onSave(it) } }

    fun updateItem(mi: Int, ii: Int, item: DietItem) = onSave(
        diet.copy(meals = diet.meals.mapIndexed { i, m ->
            if (i != mi) m else m.copy(items = m.items.mapIndexed { j, it -> if (j == ii) item else it })
        })
    )

    Column(Modifier.fillMaxSize()) {
        AppTopBar(diet.name, onBack = onBack) { TopAction("Editar nome") { renaming = true } }
        Box(Modifier.weight(1f).onGloballyPositioned { drag.area = it }) {
            val listState = rememberLazyListState()
            val mealKeys = uniqueKeys(shown.meals.map { it.name })
            val foodKeys = shown.meals.map { m -> uniqueKeys(m.items.map { "${it.origin}-${it.refId}" }) }
            KeepScroll(listState, mealKeys.zip(foodKeys))
            LazyColumn(Modifier.fillMaxSize(), listState, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                if (diet.isEmpty) item {
                    Text("Adiciona o primeiro alimento.", modifier = Modifier.padding(vertical = 8.dp), color = Nd.Muted,
                        style = MaterialTheme.typography.bodySmall)
                }
                val missing = catalog.missingNames(diet)
                if (missing.isNotEmpty()) item(key = "missing") { MissingBox(missing, Modifier.padding(top = 4.dp),
                    onClick = onSubstitutes) }
                shown.meals.forEachIndexed { mi, meal ->
                    item(key = "meal-${mealKeys[mi]}") {
                        Row(Modifier.listItem(this).fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Row(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable(onClickLabel = "Mudar o nome") { renamingMeal = mi }.heightIn(min = 48.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                // Com letra grande, as kcal passam para baixo em vez de cortarem o nome.
                                FlowRow(Modifier.weight(1f, fill = false), horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                                    Text(meal.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, color = Nd.Ink,
                                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    if (meal.items.any(catalog::exists)) Text("${fmt(meal.items.sumOf { catalog.totals(it)[Nutrient.KCAL] }, 0)} kcal".nb(),
                                        style = MaterialTheme.typography.bodySmall, color = Nd.Muted, maxLines = 1)
                                }
                                Icon(painterResource(R.drawable.ic_edit), contentDescription = null, tint = Nd.Muted, modifier = Modifier.padding(start = 8.dp).size(16.dp))
                            }
                            if (shown.meals.size > 1) {
                                MealDragHandle(drag, mi, shown.meals.size, meal.name, onDragHint, moveMeal)
                                // X para a refeição e lixo para o alimento, para não se confundirem.
                                IconButton(onClick = { removingMeal = mi }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Remover refeição ${meal.name}", tint = Nd.Muted)
                                }
                            }
                        }
                    }
                    meal.items.forEachIndexed { ii, item ->
                        item(key = "item-${mealKeys[mi]}-${foodKeys[mi][ii]}") {
                            val exists = catalog.exists(item)
                            val name = catalog.listName(item)
                            val kcal = catalog.totals(item)[Nutrient.KCAL]
                            Column(Modifier.listItem(this)) {
                                Row(
                                    Modifier.fillMaxWidth().clickable { editing = mi to ii }.padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(name.nb(), style = MaterialTheme.typography.bodyMedium, color = Nd.Ink)
                                        // O peso vai sempre na segunda linha, para um nome comprido não o empurrar.
                                        if (exists) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                                            Text("${fmtGrams(item.grams)} ${catalog.unit(item)} · ${fmt(kcal, 0)} kcal".nb(), style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
                                            // Por baixo do nome, para não o apertar.
                                            if (catalog.toBuy(item) != null) StockTag(Stock.TO_BUY)
                                        }
                                        else {
                                            Text("${fmtGrams(item.grams)} ${catalog.unit(item)} · já não existe na despensa".nb(), style = MaterialTheme.typography.bodySmall, color = Nd.Orange)
                                            LinkButton("Escolher outro", { choosingOther = mi to ii }, contentPadding = PaddingValues(vertical = 8.dp))
                                        }
                                    }
                                    // Sem valores nutricionais (produto apagado) não há com que comparar.
                                    if (exists) IconButton(onClick = { replacing = mi to ii }) {
                                        Icon(painterResource(R.drawable.ic_swap), contentDescription = "Substituir $name", tint = Nd.Green)
                                    }
                                    IconButton(onClick = { removing = mi to ii }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Remover $name", tint = Nd.Muted)
                                    }
                                }
                                Divider()
                            }
                        }
                    }
                    item(key = "add-${mealKeys[mi]}") {
                        LinkButton("+ Adicionar alimento", { addingTo = mi }, Modifier.listItem(this), contentPadding = PaddingValues(vertical = 8.dp))
                    }
                }
                item(key = "addMeal") {
                    if (shown.meals.size < Diet.MAX_MEALS)
                        SecondaryButton("+ Adicionar refeição", { addingMeal = true }, Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp))
                    else Text("Uma dieta pode ter até ${Diet.MAX_MEALS} refeições.", style = MaterialTheme.typography.bodySmall,
                        color = Nd.Muted, modifier = Modifier.padding(vertical = 12.dp))
                }
            }
            MealReorderOverlay(drag, shown.meals.map { it.name })
        }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Nd.Box)
                    .clickable(enabled = !diet.isEmpty, onClick = onAnalyze)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(fmt(totals[Nutrient.KCAL], 0)) }
                            append(" / ${fmt(targets.kcal, 0)} kcal")
                        },
                        style = MaterialTheme.typography.bodyMedium, color = Nd.Ink, modifier = Modifier.weight(1f),
                    )
                    // Ao lado, e não por baixo, para o rodapé não mudar de altura.
                    AnimatedVisibility(justSaved, enter = fadeIn(tween(200, easing = EaseOut)), exit = fadeOut(tween(200))) {
                        Text("Guardado", Modifier.padding(end = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
                            style = MaterialTheme.typography.labelSmall, color = Nd.GreenDark)
                    }
                    val color = if (diet.isEmpty) Nd.Muted else Nd.GreenDark
                    Text("Analisar", style = MaterialTheme.typography.labelLarge, color = color)
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
                }
                // Numa linha só deles, para números maiores não empurrarem o “Analisar”.
                Text(
                    "Proteína ${fmt(totals[Nutrient.PROTEIN], 0)} g · Carboidratos ${fmt(totals[Nutrient.CARBS], 0)} g · Gordura ${fmt(totals[Nutrient.FAT], 0)} g".nb(),
                    style = MaterialTheme.typography.labelSmall, color = Nd.Muted,
                )
            }
        }
    }

    if (renaming) NameDialog("Nome da dieta", diet.name, onDismiss = { renaming = false }, error = nameError) { renaming = false; onSave(diet.copy(name = it)) }

    if (addingMeal) NameDialog("Nova refeição", "", onDismiss = { addingMeal = false }, placeholder = "Ex.: Ceia", action = "Criar", error = diet::mealNameError) {
        addingMeal = false
        onSave(diet.addMeal(it))
    }
    renamingMeal?.let { mi ->
        val meal = diet.meals.getOrNull(mi)
        if (meal == null) renamingMeal = null
        else NameDialog("Nome da refeição", meal.name, onDismiss = { renamingMeal = null }, error = { diet.mealNameError(it, mi) }) {
            renamingMeal = null
            if (it != meal.name) onSave(diet.renameMeal(mi, it))
        }
    }
    removingMeal?.let { mi ->
        val meal = diet.meals.getOrNull(mi)
        if (meal == null) removingMeal = null
        else AlertDialog(
            onDismissRequest = { removingMeal = null },
            title = { Text("Remover “${meal.name}”?") },
            text = {
                Text(when (meal.items.size) {
                    0 -> "A refeição está vazia."
                    1 -> "O alimento desta refeição também sai da dieta."
                    else -> "Os ${meal.items.size} alimentos desta refeição também saem da dieta."
                })
            },
            confirmButton = { DangerButton("Remover", { removingMeal = null; onRemoveMeal(mi) }) },
            dismissButton = { TextButton(onClick = { removingMeal = null }) { Text("Cancelar") } },
        )
    }

    addingTo?.let { mi ->
        AddFoodSheet(
            // “ao” só serve para as refeições de origem; as criadas pela pessoa podem ser “Ceia”.
            title = diet.meals[mi].name.let { if (it in Diet.DEFAULT_MEALS) "Adicionar ao ${it.lowercase()}" else "Adicionar a “$it”" },
            firstTab = if (startOnInsa) 1 else 0,
            catalog = catalog,
            generic = generic,
            online = online,
            onDismiss = { addingTo = null; startOnInsa = false },
            // O painel fica aberto, para juntar vários alimentos seguidos.
            onAdd = { item ->
                onSave(diet.addItem(mi, item))
            },
            onNewProductToBuy = { addingTo = null; startOnInsa = false; onNewProductToBuy(it) },
        )
    }

    choosingOther?.let { (mi, ii) ->
        val old = diet.meals.getOrNull(mi)?.items?.getOrNull(ii)
        if (old == null) choosingOther = null
        else AddFoodSheet(
            title = "Trocar ${catalog.listName(old)}", action = "Trocar", closeOnAdd = true, startGrams = old.grams,
            catalog = catalog, generic = generic, online = online,
            onDismiss = { choosingOther = null },
            onAdd = { new -> choosingOther = null; onReplaceItem(mi, ii, new) },
            onNewProductToBuy = { choosingOther = null; onNewProductToBuy(it) },
        )
    }

    replacing?.let { (mi, ii) ->
        val item = diet.meals.getOrNull(mi)?.items?.getOrNull(ii)
        if (item == null) replacing = null
        else ReplaceSheet(
            name = catalog.listName(item), item = item, unit = catalog.unit(item), mealName = diet.meals[mi].name,
            options = remember(diet, catalog, targets, mi, ii) {
                SuggestionEngine(catalog, targets).options(diet, mi, ii, max = 6)
                    .map { s -> s.result.meals[mi].items[ii].let { ReplaceOption(it, catalog.listName(it), catalog.unit(it), s.originLabel, s.effect) } }
            },
            onDismiss = { replacing = null },
            onReplace = { new -> replacing = null; onReplaceItem(mi, ii, new) },
            onOther = { replacing = null; choosingOther = mi to ii },
        )
    }

    removing?.let { (mi, ii) ->
        val item = diet.meals.getOrNull(mi)?.items?.getOrNull(ii)
        if (item == null) removing = null
        else AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Remover “${catalog.listName(item)}”?") },
            text = { Text("Sai desta refeição. O produto continua na despensa.".takeIf { item.origin == ItemOrigin.PANTRY } ?: "Sai desta refeição.") },
            confirmButton = { DangerButton("Remover", { removing = null; onRemoveItem(mi, ii) }) },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancelar") } },
        )
    }

    editing?.let { (mi, ii) ->
        val item = diet.meals.getOrNull(mi)?.items?.getOrNull(ii)
        if (item == null) editing = null
        else GramsDialog(
            item = item, name = catalog.listName(item),
            per100 = catalog.per100(item),
            unit = catalog.unit(item),
            onDismiss = { editing = null },
            // Pergunta sempre primeiro, como no caixote.
            onRemove = { editing = null; removing = mi to ii },
            onSave = { g -> editing = null; updateItem(mi, ii, item.copy(grams = g)) },
        )
    }
}

@Composable
private fun GramsDialog(item: DietItem, name: String, per100: Nutrients?, unit: String, onDismiss: () -> Unit, onRemove: () -> Unit, onSave: (Double) -> Unit) {
    var grams by remember { mutableStateOf(fmtInput(item.grams)) }
    val g = parseNum(grams)?.takeIf { it > 0 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(name.nb()) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("Quantidade ($unit)", grams, { grams = it }, keyboardType = KeyboardType.Decimal, warning = tooMuch(g, unit), onDone = { g?.let(onSave) }, autoFocus = true, selectAll = true)
                GramShortcuts(g, unit, per100) { grams = it }
                if (g != null && per100 != null) Text(preview(per100, g, sign = ""), style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
            }
        },
        confirmButton = {
            // “Remover” fica do lado oposto, para não se carregar nele em vez de “Cancelar”. Com letra grande, passa para cima.
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Box(Modifier.offset(x = (-12).dp)) { DangerButton("Remover", onRemove) }
                Row {
                    TextButton(onClick = onDismiss) { Text("Cancelar") }
                    TextButton(enabled = g != null, onClick = { onSave(g!!) }) { Text("Guardar") }
                }
            }
        },
    )
}

/** Um zero a mais estraga as contas do dia. Só avisa: a pessoa pode ter razão. */
private fun tooMuch(grams: Double?, unit: String): String? =
    if (grams != null && grams > 2000) "Mais de 2 000 $unit. Confirma se está certo.".nb() else null

/** "+195 kcal · Proteína 3,8 g · Carboidratos 43 g · Gordura 0,5 g" */
fun preview(per100: Nutrients, grams: Double, sign: String = "+"): String {
    val t = per100.forGrams(grams)
    return "$sign${fmt(t[Nutrient.KCAL], 0)} kcal · Proteína ${fmt(t[Nutrient.PROTEIN])} g · Carboidratos ${fmt(t[Nutrient.CARBS])} g · Gordura ${fmt(t[Nutrient.FAT])} g".nb()
}

/** Quantidades habituais deste alimento, para não ter de abrir o teclado: azeite conta-se aos 5 ml, fruta aos 50 g. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GramShortcuts(grams: Double?, unit: String, per100: Nutrients?, onPick: (String) -> Unit) = FlowRow(
    Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    SuggestionEngine.shortcuts(per100).forEach { g -> Pill("$g $unit".nb(), grams == g.toDouble(), padding = 11.dp) { onPick("$g") } }
}

/** Um alimento que se pode escolher para a dieta. */
private data class FoodRow(val origin: ItemOrigin, val id: String, val name: String, val per100: Nutrients, val brand: String? = null, val unit: String = "g", val shown: String = name)

private fun Product.toFoodRow() = FoodRow(ItemOrigin.PANTRY, id, name, per100, brand, packageUnit, displayName)

/** 09b Adicionar alimento — 3 separadores: Despensa, Tabela INSA, Por comprar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddFoodSheet(
    title: String,
    catalog: FoodCatalog,
    generic: List<GenericFood>,
    online: Boolean,
    onDismiss: () -> Unit,
    onAdd: (DietItem) -> Unit,
    onNewProductToBuy: (barcode: Boolean) -> Unit,
    firstTab: Int = 0,
    action: String = "Adicionar",
    /** Ao trocar basta um alimento; ao adicionar, o painel fica aberto para os seguintes. */
    closeOnAdd: Boolean = false,
    /** Ao trocar um alimento, começa com o peso do que sai. */
    startGrams: Double? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val close = rememberSheetClose(sheetState)
    var tab by remember { mutableIntStateOf(firstTab) }
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<FoodRow?>(null) }
    var grams by remember { mutableStateOf("100") }
    var added by remember { mutableStateOf(emptyList<String>()) }
    /** O último alimento adicionado entrou na lista de compras. */
    var listed by remember { mutableStateOf(false) }

    val have = catalog.products.values.filter { it.stock == Stock.HAVE }.sortedBy { Search.sortKey(it.name) }
    val toBuy = catalog.products.values.filter { it.unitsToBuy > 0 }.sortedBy { Search.sortKey(it.name) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = Color.White) {
        // Sempre com a mesma altura: ao trocar de separador, eles não fogem do dedo.
        Column(Modifier.padding(horizontal = 16.dp).fillMaxHeight(0.92f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Nd.Ink, modifier = Modifier.semantics { heading() },
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            PrimaryTabRow(
                selectedTabIndex = tab, containerColor = Color.White, contentColor = Nd.GreenDark,
                indicator = { TabRowDefaults.PrimaryIndicator(Modifier.tabIndicatorOffset(tab), color = Nd.Green, width = 64.dp) },
                divider = { HorizontalDivider(color = Nd.Divider) },
            ) {
                listOf("Despensa", "Tabela INSA", "Por comprar").forEachIndexed { i, t ->
                    Tab(
                        selected = tab == i, onClick = { tab = i; selected = null },
                        selectedContentColor = Nd.GreenDark, unselectedContentColor = Nd.Label,
                        // Com letra grande encolhe, em vez de partir “Despensa” em duas linhas.
                        text = { Text(t, style = MaterialTheme.typography.labelMedium, fontWeight = if (tab == i) FontWeight.Bold else FontWeight.Normal, maxLines = 1,
                            autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = MaterialTheme.typography.labelMedium.fontSize, stepSize = 0.5.sp)) },
                    )
                }
            }
            SearchField(query, { query = it })

            val rows: List<FoodRow> = when (tab) {
                0 -> have.map(Product::toFoodRow)
                1 -> generic.map { FoodRow(ItemOrigin.INSA, it.id, it.name, it.per100, shown = Search.displayName(it.name)) }
                else -> toBuy.map(Product::toFoodRow)
            }.filter { Search.matches(query, it.name, it.brand) }

            val ranked = Search.ranked(rows, query) { it.name }
            val category = remember(generic) { generic.associate { it.id to it.category } }
            val list = rememberLazyListState()
            LaunchedEffect(tab, query) { list.scrollToItem(0) }
            LazyColumn(Modifier.weight(1f), list) {
                val row: @Composable (FoodRow) -> Unit = { r ->
                    val isSel = selected?.id == r.id
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                            .background(if (isSel) Nd.GreenSoft else Color.White)
                            .selectable(selected = isSel, role = Role.RadioButton) {
                                // Cada alimento começa na sua porção; tocar outra vez no mesmo não apaga o que se escreveu.
                                if (!isSel) grams = fmtInput(startGrams ?: SuggestionEngine.defaultPortion(r.per100))
                                selected = r
                            }
                            .padding(horizontal = 6.dp, vertical = 9.dp)
                    ) {
                        Text(r.shown.nb(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Nd.Ink)
                        Text(
                            ((r.brand?.let { "$it · " } ?: "") + "${r.per100.kcal?.let { fmt(it, 0) } ?: "?"} kcal /100 ${r.unit}").nb(),
                            style = MaterialTheme.typography.bodySmall, color = Nd.Muted,
                        )
                    }
                    Divider()
                }
                if (tab == 1) foodGroups(ranked, query, { category[it.id].orEmpty() }, { it.id }, row)
                else items(ranked, key = { it.id }) { row(it) }
                if (rows.isEmpty()) item {
                    Text(when {
                        query.isNotBlank() -> "Nada encontrado com “${query.trim()}”."
                        tab == 0 -> "A despensa está vazia. Escolhe na tabela INSA ou adiciona um produto."
                        else -> "Não há nada por comprar."
                    }, modifier = Modifier.padding(8.dp), color = Nd.Muted,
                        style = MaterialTheme.typography.bodySmall)
                    // A pesquisa mantém-se: a tabela abre já com os resultados.
                    if (tab != 1 && query.isNotBlank() && generic.any { Search.matches(query, it.name) })
                        SecondaryButton("Procurar na tabela INSA", { tab = 1; selected = null }, Modifier.fillMaxWidth())
                }
            }

            if (tab == 2) {
                SectionLabel("Produto novo que ainda não tens:")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Sem rede não dá para procurar o código no Open Food Facts: só manual.
                    if (online) SecondaryButton("Código de barras", { close { onNewProductToBuy(true) } }, Modifier.weight(1f))
                    SecondaryButton("Introduzir à mão", { close { onNewProductToBuy(false) } }, Modifier.weight(1f))
                }
            }

            // Entra com suavidade, para a lista não dar um salto. Ao adicionar sai logo.
            var chosen by remember { mutableStateOf<FoodRow?>(null) }
            SideEffect { if (selected != null) chosen = selected }
            AnimatedVisibility(selected != null, enter = expandVertically(tween(200, easing = EaseOut)) + fadeIn(tween(200, easing = EaseOut)), exit = ExitTransition.None) {
              Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
               (selected ?: chosen)?.let { r ->
                val g = parseNum(grams)?.takeIf { it > 0 }
                fun add() {
                    val item = DietItem(r.origin, r.id, r.name, g ?: return)
                    if (closeOnAdd) return close { onAdd(item) }
                    onAdd(item)
                    added = added + "${r.shown} · ${fmtGrams(g)} ${r.unit}".nb()
                    listed = r.origin == ItemOrigin.INSA && catalog.toBuy(item) != null
                    selected = null
                    query = ""
                }
                InfoBox {
                    // A lista encolhe e pode esconder a linha escolhida: o nome fica sempre aqui.
                    Column {
                        Text(r.shown.nb(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Nd.Ink)
                        r.brand?.let { Text(it.nb(), style = MaterialTheme.typography.bodySmall, color = Nd.Muted) }
                    }
                    Field("Quantidade (${r.unit})", grams, { grams = it }, keyboardType = KeyboardType.Decimal, warning = tooMuch(g, r.unit), onDone = ::add, selectAll = true)
                    GramShortcuts(g, r.unit, r.per100) { grams = it }
                    if (g != null) Text(preview(r.per100, g), style = MaterialTheme.typography.labelSmall, color = Nd.Muted)
                }
                PrimaryButton(action, ::add, Modifier.fillMaxWidth(), enabled = g != null)
               }
              }
            }
            if (selected == null && added.isNotEmpty()) {
                Text("Adicionado: ${added.last()}" + (if (added.size > 1) " (${added.size} no total)" else "") + if (listed) ". Está na lista de compras." else "",
                    style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = Nd.GreenDark,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                SecondaryButton("Concluir", { close(onDismiss) }, Modifier.fillMaxWidth())
            }
            Box(Modifier.padding(bottom = 24.dp))
        }
    }
}

private data class ReplaceOption(val item: DietItem, val name: String, val unit: String, val origin: String, val difference: String)

/** Substitutos para um alimento de uma refeição. Escolhe-se um e só o botão “Substituir” faz a troca. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReplaceSheet(
    name: String,
    item: DietItem,
    unit: String,
    mealName: String,
    options: List<ReplaceOption>,
    onDismiss: () -> Unit,
    onReplace: (DietItem) -> Unit,
    /** Nenhum serve: escolher livremente na despensa ou na tabela INSA. */
    onOther: () -> Unit,
) {
    var chosen by remember { mutableStateOf<DietItem?>(null) }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val close = rememberSheetClose(sheet)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = Color.White) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            Text("Substituir $name".nb(), style = MaterialTheme.typography.titleMedium, color = Nd.Ink, modifier = Modifier.semantics { heading() })
            Text("${fmtGrams(item.grams)} $unit · $mealName".nb(), style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
            if (options.isEmpty()) {
                Text("Não há nenhum alimento com nutrientes parecidos.", style = MaterialTheme.typography.bodyMedium,
                    color = Nd.Text, modifier = Modifier.padding(vertical = 16.dp))
                PrimaryButton("Escolher outro alimento", { close(onOther) }, Modifier.fillMaxWidth())
                return@Column
            }
            LazyColumn(Modifier.weight(1f, fill = false).padding(top = 8.dp)) {
                items(options, key = { "${it.item.origin}-${it.item.refId}" }) { o ->
                    val selected = o.item == chosen
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (selected) Nd.GreenSoft else Color.White)
                            .selectable(selected = selected, role = Role.RadioButton) { chosen = o.item }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(horizontal = 12.dp),
                            colors = RadioButtonDefaults.colors(selectedColor = Nd.Green, unselectedColor = Nd.Label))
                        Column(Modifier.weight(1f)) {
                            Text("${o.name} · ${fmtGrams(o.item.grams)} ${o.unit}".nb(), style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold, color = Nd.Ink)
                            Text("${o.origin} · ${o.difference}".nb(), style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
                        }
                    }
                }
            }
            PrimaryButton("Substituir", { chosen?.let { close { onReplace(it) } } }, Modifier.fillMaxWidth().padding(top = 12.dp), enabled = chosen != null)
        }
    }
}
