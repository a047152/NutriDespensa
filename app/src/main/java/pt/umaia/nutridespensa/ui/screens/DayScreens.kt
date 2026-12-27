package pt.umaia.nutridespensa.ui.screens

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
) {
    var creating by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<Diet?>(null) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            AppTopBar("As minhas dietas")
            if (diets.isEmpty()) {
                EmptyState("Ainda não montaste nenhuma dieta.") { PrimaryButton("Montar dieta", { creating = true }) }
                return@Column
            }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 88.dp)) {
                items(diets, key = { it.id }) { d ->
                    val kcal = catalog.totals(d)[Nutrient.KCAL]
                    val active = d.id == activeId
                    Column(Modifier.listItem(this)) {
                        Row(
                            Modifier.fillMaxWidth().clickable { onOpen(d) }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(d.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Nd.Ink)
                                    if (active) SoftTag("ativa")
                                }
                                Text(
                                    "${d.allItems.size} alimentos · ${fmt(kcal, 0)} kcal",
                                    style = MaterialTheme.typography.bodySmall, color = Nd.Muted,
                                )
                            }
                            // Só este botão muda a dieta de hoje. Abrir uma dieta não a ativa.
                            IconButton(onClick = { onActivate(d) }, enabled = !active) {
                                Icon(
                                    painterResource(if (active) R.drawable.ic_event_available else R.drawable.ic_calendar),
                                    contentDescription = if (active) "${d.name} é a dieta de hoje" else "Usar ${d.name} hoje",
                                    tint = if (active) Nd.Green else Nd.Muted,
                                )
                            }
                            IconButton(onClick = { toDelete = d }) { Icon(Icons.Filled.Delete, contentDescription = "Apagar ${d.name}", tint = Nd.Muted) }
                        }
                        Divider()
                    }
                }
            }
        }
        if (diets.isNotEmpty()) ExtendedFloatingActionButton(
            onClick = { creating = true }, containerColor = Nd.Green, contentColor = Color.White, shape = RoundedCornerShape(50),
            // O texto do botão não chega ao leitor de ecrã: o nome vai no ícone.
            icon = { Icon(Icons.Filled.Add, contentDescription = "Nova dieta") }, text = { Text("Nova dieta", fontWeight = FontWeight.SemiBold) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }

    if (creating) NameDialog("Nova dieta", nextDietName(diets), onDismiss = { creating = false }) { creating = false; onCreate(it) }
    toDelete?.let { d ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Apagar “${d.name}”?") },
            text = { Text("A dieta é apagada. Os produtos da despensa ficam como estão.") },
            confirmButton = { TextButton(onClick = { toDelete = null; onDelete(d) }) { Text("Apagar") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancelar") } },
        )
    }
}

@Composable
fun NameDialog(
    title: String, initial: String, onDismiss: () -> Unit, placeholder: String? = null,
    error: (String) -> String? = { null }, onConfirm: (String) -> Unit,
) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Field("Nome", name, { name = it }, placeholder = placeholder, error = if (name.isBlank()) null else error(name)) },
        confirmButton = { TextButton(enabled = name.isNotBlank() && error(name) == null, onClick = { onConfirm(name.trim()) }) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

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
) {
    var renaming by remember { mutableStateOf(false) }
    var addingTo by remember { mutableStateOf<Int?>(null) }
    var editing by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var removing by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var replacing by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var addingMeal by remember { mutableStateOf(false) }
    var removingMeal by remember { mutableStateOf<Int?>(null) }
    val totals = catalog.totals(diet)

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
                    // Só há substitutos a propor para o que acabou; os alimentos INSA já estão na lista de compras.
                    onClick = onSubstitutes.takeIf { diet.allItems.any(catalog::isMissing) }) }
                shown.meals.forEachIndexed { mi, meal ->
                    item(key = "meal-${mealKeys[mi]}") {
                        Row(Modifier.listItem(this).fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(meal.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = Nd.Ink)
                            if (shown.meals.size > 1) {
                                MealDragHandle(drag, mi, shown.meals.size, meal.name, moveMeal)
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
                            val kcal = catalog.totals(item)[Nutrient.KCAL]
                            Column(Modifier.listItem(this)) {
                                Row(
                                    Modifier.fillMaxWidth().clickable { editing = mi to ii }.padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(item.name, style = MaterialTheme.typography.bodyMedium, color = Nd.Ink)
                                        // O peso vai sempre na segunda linha, para um nome comprido não o empurrar.
                                        if (exists) Text("${fmt(item.grams, 0)} g · ${fmt(kcal, 0)} kcal", style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
                                        else Text("${fmt(item.grams, 0)} g · já não existe na despensa", style = MaterialTheme.typography.bodySmall, color = Nd.Orange)
                                    }
                                    if (catalog.toBuy(item) != null) StockTag(Stock.TO_BUY)
                                    // Sem valores nutricionais (produto apagado) não há com que comparar.
                                    if (exists) IconButton(onClick = { replacing = mi to ii }) {
                                        Icon(painterResource(R.drawable.ic_swap), contentDescription = "Substituir ${item.name}", tint = Nd.Green)
                                    }
                                    IconButton(onClick = { removing = mi to ii }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Remover ${item.name}", tint = Nd.Muted)
                                    }
                                }
                                Divider()
                            }
                        }
                    }
                    item(key = "add-${mealKeys[mi]}") {
                        LinkButton("+ Adicionar alimento", { addingTo = mi }, Modifier.listItem(this))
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
                    Text("Analisar ›", style = MaterialTheme.typography.labelLarge, color = if (diet.isEmpty) Nd.Muted else Nd.GreenDark)
                }
                // Numa linha só deles, para números maiores não empurrarem o “Analisar”.
                Text(
                    "Proteína ${fmt(totals[Nutrient.PROTEIN], 0)} g · Carboidratos ${fmt(totals[Nutrient.CARBS], 0)} g · Gordura ${fmt(totals[Nutrient.FAT], 0)} g",
                    style = MaterialTheme.typography.labelSmall, color = Nd.Muted,
                )
            }
        }
    }

    if (renaming) NameDialog("Nome da dieta", diet.name, onDismiss = { renaming = false }) { renaming = false; onSave(diet.copy(name = it)) }

    if (addingMeal) NameDialog("Nova refeição", "", onDismiss = { addingMeal = false }, placeholder = "Ex.: Ceia", error = diet::mealNameError) {
        addingMeal = false
        onSave(diet.addMeal(it))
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
            confirmButton = { TextButton(onClick = { removingMeal = null; onRemoveMeal(mi) }) { Text("Remover", color = Nd.Orange) } },
            dismissButton = { TextButton(onClick = { removingMeal = null }) { Text("Cancelar") } },
        )
    }

    addingTo?.let { mi ->
        AddFoodSheet(
            mealName = diet.meals[mi].name,
            catalog = catalog,
            generic = generic,
            online = online,
            onDismiss = { addingTo = null },
            // O painel fica aberto, para juntar vários alimentos seguidos.
            onAdd = { item ->
                onSave(diet.copy(meals = diet.meals.mapIndexed { i, m -> if (i == mi) m.copy(items = m.items + item) else m }))
            },
            onNewProductToBuy = { addingTo = null; onNewProductToBuy(it) },
        )
    }

    replacing?.let { (mi, ii) ->
        val item = diet.meals.getOrNull(mi)?.items?.getOrNull(ii)
        if (item == null) replacing = null
        else ReplaceSheet(
            item = item, mealName = diet.meals[mi].name,
            options = remember(diet, catalog, targets, mi, ii) {
                SuggestionEngine(catalog, targets).options(diet, mi, ii, max = 6)
                    .map { ReplaceOption(it.result.meals[mi].items[ii], it.originLabel, it.effect) }
            },
            onDismiss = { replacing = null },
            onReplace = { new -> replacing = null; onReplaceItem(mi, ii, new) },
        )
    }

    removing?.let { (mi, ii) ->
        val item = diet.meals.getOrNull(mi)?.items?.getOrNull(ii)
        if (item == null) removing = null
        else AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Remover “${item.name}”?") },
            text = { Text("Sai desta refeição. O produto continua na despensa.".takeIf { item.origin == ItemOrigin.PANTRY } ?: "Sai desta refeição.") },
            confirmButton = { TextButton(onClick = { removing = null; onRemoveItem(mi, ii) }) { Text("Remover", color = Nd.Orange) } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancelar") } },
        )
    }

    editing?.let { (mi, ii) ->
        val item = diet.meals.getOrNull(mi)?.items?.getOrNull(ii)
        if (item == null) editing = null
        else GramsDialog(
            item = item,
            per100 = catalog.per100(item),
            onDismiss = { editing = null },
            onRemove = { editing = null; onRemoveItem(mi, ii) },
            onSave = { g -> editing = null; updateItem(mi, ii, item.copy(grams = g)) },
        )
    }
}

@Composable
private fun GramsDialog(item: DietItem, per100: Nutrients?, onDismiss: () -> Unit, onRemove: () -> Unit, onSave: (Double) -> Unit) {
    var grams by remember { mutableStateOf(fmtInput(item.grams, 0)) }
    val g = parseNum(grams)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(item.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("Quantidade (g)", grams, { grams = it }, keyboardType = KeyboardType.Decimal)
                if (g != null && per100 != null) Text(preview(per100, g), style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
            }
        },
        confirmButton = { TextButton(enabled = g != null && g > 0, onClick = { onSave(g!!) }) { Text("Guardar") } },
        dismissButton = {
            Row {
                TextButton(onClick = onRemove) { Text("Remover", color = Nd.Orange) }
                TextButton(onClick = onDismiss) { Text("Cancelar") }
            }
        },
    )
}

/** "+195 kcal · Proteína 3,8 g · Carboidratos 43 g · Gordura 0,5 g" */
fun preview(per100: Nutrients, grams: Double): String {
    val t = per100.forGrams(grams)
    return "+${fmt(t[Nutrient.KCAL], 0)} kcal · Proteína ${fmt(t[Nutrient.PROTEIN])} g · Carboidratos ${fmt(t[Nutrient.CARBS])} g · Gordura ${fmt(t[Nutrient.FAT])} g"
}

/** 09b Adicionar alimento — 3 separadores: Despensa, Tabela INSA, Por comprar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddFoodSheet(
    mealName: String,
    catalog: FoodCatalog,
    generic: List<GenericFood>,
    online: Boolean,
    onDismiss: () -> Unit,
    onAdd: (DietItem) -> Unit,
    onNewProductToBuy: (barcode: Boolean) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var tab by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<Triple<ItemOrigin, String, Pair<String, Nutrients>>?>(null) }
    var grams by remember { mutableStateOf("100") }
    var added by remember { mutableStateOf(emptyList<String>()) }
    /** O último alimento adicionado entrou na lista de compras. */
    var listed by remember { mutableStateOf(false) }

    val have = catalog.products.values.filter { it.stock == Stock.HAVE }.sortedBy { it.name }
    val toBuy = catalog.products.values.filter { it.unitsToBuy > 0 }.sortedBy { it.name }
    fun matches(name: String) = Search.matches(query, name)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = Color.White) {
        Column(Modifier.padding(horizontal = 16.dp).heightIn(min = 400.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // “ao” só serve para as refeições de origem; as criadas pela pessoa podem ser “Ceia”.
            Text(if (mealName in Diet.DEFAULT_MEALS) "Adicionar ao ${mealName.lowercase()}" else "Adicionar a “$mealName”", style = MaterialTheme.typography.titleMedium, color = Nd.Ink)
            PrimaryTabRow(
                selectedTabIndex = tab, containerColor = Color.White, contentColor = Nd.GreenDark,
                indicator = { TabRowDefaults.PrimaryIndicator(Modifier.tabIndicatorOffset(tab), color = Nd.Green, width = 64.dp) },
                divider = { HorizontalDivider(color = Nd.Divider) },
            ) {
                listOf("Despensa", "Tabela INSA", "Por comprar").forEachIndexed { i, t ->
                    Tab(
                        selected = tab == i, onClick = { tab = i; selected = null },
                        selectedContentColor = Nd.GreenDark, unselectedContentColor = Nd.Label,
                        text = { Text(t, style = MaterialTheme.typography.labelMedium, fontWeight = if (tab == i) FontWeight.Bold else FontWeight.Normal) },
                    )
                }
            }
            Field(null, query, { query = it }, placeholder = "Pesquisar", leading = { Icon(Icons.Filled.Search, null, tint = Nd.Muted) })

            val rows: List<Triple<ItemOrigin, String, Pair<String, Nutrients>>> = when (tab) {
                0 -> have.filter { matches(it.name) }.map { Triple(ItemOrigin.PANTRY, it.id, it.name to it.per100) }
                1 -> generic.filter { matches(it.name) }.map { Triple(ItemOrigin.INSA, it.id, it.name to it.per100) }
                else -> toBuy.filter { matches(it.name) }.map { Triple(ItemOrigin.PANTRY, it.id, it.name to it.per100) }
            }

            LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 320.dp)) {
                items(rows, key = { it.second }) { r ->
                    val (origin, id, np) = r
                    val isSel = selected?.second == id
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                            .background(if (isSel) Nd.GreenSoft else Color.White)
                            .clickable {
                                // Cada alimento começa na sua porção; tocar outra vez no mesmo não apaga o que se escreveu.
                                if (!isSel) grams = fmt(SuggestionEngine.defaultPortion(np.second), 0)
                                selected = r
                            }
                            .padding(horizontal = 6.dp, vertical = 9.dp)
                    ) {
                        Text(np.first, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Nd.Ink)
                        Text(
                            (if (origin == ItemOrigin.INSA) "INSA · " else if (tab == 2) "Por comprar · " else "Despensa · ") +
                                "${np.second.kcal?.let { fmt(it, 0) } ?: "?"} kcal /100 g",
                            style = MaterialTheme.typography.bodySmall, color = Nd.Muted,
                        )
                    }
                    Divider()
                }
                if (rows.isEmpty()) item {
                    Text("Nada encontrado. Lê o rótulo ou cria à mão.", modifier = Modifier.padding(8.dp), color = Nd.Muted,
                        style = MaterialTheme.typography.bodySmall)
                }
            }

            if (tab == 2) {
                SectionLabel("Produto novo que ainda não tens:")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Sem rede não dá para procurar o código no Open Food Facts: só manual.
                    if (online) SecondaryButton("Código de barras", { onNewProductToBuy(true) }, Modifier.weight(1f))
                    SecondaryButton("Criar à mão", { onNewProductToBuy(false) }, Modifier.weight(1f))
                }
            }

            selected?.let { (origin, id, np) ->
                val g = parseNum(grams)
                InfoBox {
                    Field("Quantidade (g)", grams, { grams = it }, keyboardType = KeyboardType.Decimal)
                    if (g != null) Text("${np.first}: ${preview(np.second, g)}", style = MaterialTheme.typography.labelSmall, color = Nd.Muted)
                }
                PrimaryButton("Adicionar", {
                    val item = DietItem(origin, id, np.first, g!!)
                    onAdd(item)
                    added = added + "${np.first} · ${fmt(g, 0)} g"
                    listed = origin == ItemOrigin.INSA && catalog.toBuy(item) != null
                    selected = null
                    query = ""
                }, Modifier.fillMaxWidth(), enabled = g != null && g > 0)
            }
            if (selected == null && added.isNotEmpty()) {
                Text("Adicionado: ${added.last()}" + (if (added.size > 1) " (${added.size} no total)" else "") + if (listed) ". Está na lista de compras." else "",
                    style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = Nd.GreenDark,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                SecondaryButton("Concluir", onDismiss, Modifier.fillMaxWidth())
            }
            Box(Modifier.padding(bottom = 24.dp))
        }
    }
}

private data class ReplaceOption(val item: DietItem, val origin: String, val difference: String)

/** Substitutos para um alimento de uma refeição. Escolhe-se um e só o botão “Substituir” faz a troca. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReplaceSheet(
    item: DietItem,
    mealName: String,
    options: List<ReplaceOption>,
    onDismiss: () -> Unit,
    onReplace: (DietItem) -> Unit,
) {
    var chosen by remember { mutableStateOf<DietItem?>(null) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Color.White) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            Text("Substituir ${item.name}", style = MaterialTheme.typography.titleMedium, color = Nd.Ink)
            Text("${fmt(item.grams, 0)} g · $mealName", style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
            if (options.isEmpty()) {
                Text("Não encontrei nenhum alimento com nutrientes parecidos.", style = MaterialTheme.typography.bodyMedium,
                    color = Nd.Text, modifier = Modifier.padding(vertical = 16.dp))
                SecondaryButton("Fechar", onDismiss, Modifier.fillMaxWidth())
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
                            Text("${o.item.name} · ${fmt(o.item.grams, 0)} g", style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold, color = Nd.Ink)
                            Text("${o.origin} · ${o.difference}", style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
                        }
                    }
                }
            }
            PrimaryButton("Substituir", { chosen?.let(onReplace) }, Modifier.fillMaxWidth().padding(top = 12.dp), enabled = chosen != null)
        }
    }
}
