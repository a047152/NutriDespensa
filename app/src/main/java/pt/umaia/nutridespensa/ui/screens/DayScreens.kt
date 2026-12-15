package pt.umaia.nutridespensa.ui.screens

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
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
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import pt.umaia.nutridespensa.data.Diet
import pt.umaia.nutridespensa.data.DietItem
import pt.umaia.nutridespensa.data.GenericFood
import pt.umaia.nutridespensa.data.ItemOrigin
import pt.umaia.nutridespensa.data.Nutrient
import pt.umaia.nutridespensa.data.Nutrients
import pt.umaia.nutridespensa.data.Stock
import pt.umaia.nutridespensa.data.Targets
import pt.umaia.nutridespensa.domain.FoodCatalog
import pt.umaia.nutridespensa.ui.AppTopBar
import pt.umaia.nutridespensa.ui.EmptyState
import pt.umaia.nutridespensa.ui.OriginTag
import pt.umaia.nutridespensa.ui.StatusColors
import pt.umaia.nutridespensa.ui.Tag
import pt.umaia.nutridespensa.ui.fmt
import pt.umaia.nutridespensa.ui.fmtInput
import pt.umaia.nutridespensa.ui.parseNum

/** Separador «Dia»: lista simples das dietas guardadas (cada dia guardado é uma dieta com nome). */
@Composable
fun DaysScreen(
    diets: List<Diet>,
    activeId: String?,
    catalog: FoodCatalog,
    onOpen: (Diet) -> Unit,
    onCreate: (String) -> Unit,
    onDelete: (Diet) -> Unit,
) {
    var creating by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<Diet?>(null) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            AppTopBar("Os meus dias")
            if (diets.isEmpty()) {
                EmptyState("Ainda não montaste nenhum dia.") { Button(onClick = { creating = true }) { Text("Montar dia") } }
                return@Column
            }
            LazyColumn(Modifier.weight(1f)) {
                items(diets, key = { it.id }) { d ->
                    val kcal = catalog.totals(d)[Nutrient.KCAL]
                    ListItem(
                        headlineContent = { Text(d.name, fontWeight = if (d.id == activeId) FontWeight.Bold else null) },
                        supportingContent = {
                            Text(
                                "${d.allItems.size} alimentos · ${fmt(kcal, 0)} kcal" +
                                    (if (d.id == activeId) " · ativa" else "") +
                                    (if (d.pendingSync) " · por sincronizar" else "")
                            )
                        },
                        trailingContent = {
                            IconButton(onClick = { toDelete = d }) { Icon(Icons.Filled.Delete, contentDescription = "Apagar ${d.name}") }
                        },
                        modifier = Modifier.clickable { onOpen(d) },
                    )
                    HorizontalDivider()
                }
            }
        }
        if (diets.isNotEmpty()) ExtendedFloatingActionButton(
            onClick = { creating = true }, icon = { Icon(Icons.Filled.Add, null) }, text = { Text("Novo dia") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }

    if (creating) NameDialog("Novo dia", "Dia ${diets.size + 1}", onDismiss = { creating = false }) { creating = false; onCreate(it) }
    toDelete?.let { d ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Apagar «${d.name}»?") },
            text = { Text("O dia é apagado. Os produtos da despensa ficam como estão.") },
            confirmButton = { TextButton(onClick = { toDelete = null; onDelete(d) }) { Text("Apagar") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancelar") } },
        )
    }
}

@Composable
fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nome") }, singleLine = true) },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onConfirm(name.trim()) }) { Text("Guardar") } },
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
    onAnalyze: () -> Unit,
    onNewProductToBuy: (barcode: Boolean) -> Unit,
) {
    var renaming by remember { mutableStateOf(false) }
    var addingTo by remember { mutableStateOf<Int?>(null) }
    var editing by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val totals = catalog.totals(diet)

    fun updateItem(mi: Int, ii: Int, item: DietItem?) = onSave(
        diet.copy(meals = diet.meals.mapIndexed { i, m ->
            if (i != mi) m else m.copy(items = m.items.mapIndexedNotNull { j, it -> if (j == ii) item else it })
        })
    )

    Column(Modifier.fillMaxSize()) {
        AppTopBar(diet.name, onBack = onBack) {
            IconButton(onClick = { renaming = true }) { Icon(Icons.Filled.Edit, contentDescription = "Editar nome") }
        }
        LazyColumn(Modifier.weight(1f)) {
            if (diet.isEmpty) item {
                Text("Adiciona o primeiro alimento.", modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            diet.meals.forEachIndexed { mi, meal ->
                item(key = "meal$mi") {
                    Text(meal.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp))
                }
                meal.items.forEachIndexed { ii, item ->
                    item(key = "item$mi-$ii-${item.refId}-${item.grams}") {
                        val state = rememberSwipeToDismissBoxState()
                        SwipeToDismissBox(
                            state = state,
                            enableDismissFromStartToEnd = false,
                            onDismiss = { if (it == SwipeToDismissBoxValue.EndToStart) updateItem(mi, ii, null) },
                            backgroundContent = {
                                Box(Modifier.fillMaxSize().background(StatusColors.excess).padding(horizontal = 20.dp), contentAlignment = Alignment.CenterEnd) {
                                    Text("Remover", color = MaterialTheme.colorScheme.onError)
                                }
                            },
                        ) {
                            val exists = catalog.exists(item)
                            val kcal = catalog.totals(item)[Nutrient.KCAL]
                            ListItem(
                                headlineContent = { Text("${item.name} · ${fmt(item.grams, 0)} g") },
                                supportingContent = {
                                    if (exists) Text("${fmt(kcal, 0)} kcal")
                                    else Text("Já não existe na despensa", color = StatusColors.excess)
                                },
                                trailingContent = { OriginTag(item.origin, catalog.product(item)?.stock) },
                                modifier = Modifier.clickable { editing = mi to ii },
                            )
                        }
                    }
                }
                item(key = "add$mi") {
                    TextButton(onClick = { addingTo = mi }, modifier = Modifier.padding(start = 8.dp)) { Text("+ Adicionar alimento") }
                }
            }
        }
        Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${fmt(totals[Nutrient.KCAL], 0)} / ${fmt(targets.kcal, 0)} kcal", fontWeight = FontWeight.SemiBold)
                    Text(
                        "P ${fmt(totals[Nutrient.PROTEIN], 0)} · H ${fmt(totals[Nutrient.CARBS], 0)} · G ${fmt(totals[Nutrient.FAT], 0)} g",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Button(onClick = onAnalyze, enabled = !diet.isEmpty) { Text("Analisar ›") }
            }
        }
    }

    if (renaming) NameDialog("Nome do dia", diet.name, onDismiss = { renaming = false }) { renaming = false; onSave(diet.copy(name = it)) }

    addingTo?.let { mi ->
        AddFoodSheet(
            mealName = diet.meals[mi].name,
            catalog = catalog,
            generic = generic,
            online = online,
            onDismiss = { addingTo = null },
            onAdd = { item ->
                addingTo = null
                onSave(diet.copy(meals = diet.meals.mapIndexed { i, m -> if (i == mi) m.copy(items = m.items + item) else m }))
            },
            onNewProductToBuy = { addingTo = null; onNewProductToBuy(it) },
        )
    }

    editing?.let { (mi, ii) ->
        val item = diet.meals.getOrNull(mi)?.items?.getOrNull(ii)
        if (item == null) editing = null
        else GramsDialog(
            item = item,
            per100 = catalog.per100(item),
            onDismiss = { editing = null },
            onRemove = { editing = null; updateItem(mi, ii, null) },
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
                OutlinedTextField(
                    value = grams, onValueChange = { grams = it }, label = { Text("Quantidade (g)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                if (g != null && per100 != null) Text(preview(per100, g), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(enabled = g != null && g > 0, onClick = { onSave(g!!) }) { Text("Guardar") } },
        dismissButton = {
            Row {
                TextButton(onClick = onRemove) { Text("Remover", color = StatusColors.excess) }
                TextButton(onClick = onDismiss) { Text("Cancelar") }
            }
        },
    )
}

/** "+195 kcal · P 3,8 g · H 43 g" */
fun preview(per100: Nutrients, grams: Double): String {
    val t = per100.forGrams(grams)
    return "+${fmt(t[Nutrient.KCAL], 0)} kcal · P ${fmt(t[Nutrient.PROTEIN])} g · H ${fmt(t[Nutrient.CARBS])} g · G ${fmt(t[Nutrient.FAT])} g"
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

    val have = catalog.products.values.filter { it.stock == Stock.HAVE }.sortedBy { it.name }
    val toBuy = catalog.products.values.filter { it.stock == Stock.TO_BUY }.sortedBy { it.name }
    fun matches(name: String) = query.isBlank() || name.contains(query.trim(), ignoreCase = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.padding(horizontal = 16.dp).heightIn(min = 400.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Adicionar a: ${mealName.lowercase()}", style = MaterialTheme.typography.titleMedium)
            PrimaryTabRow(selectedTabIndex = tab) {
                listOf("Despensa", "Tabela INSA", "Por comprar").forEachIndexed { i, t ->
                    Tab(selected = tab == i, onClick = { tab = i; selected = null }, text = { Text(t) })
                }
            }
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true, placeholder = { Text("Pesquisar") },
                leadingIcon = { Icon(Icons.Filled.Search, null) }, modifier = Modifier.fillMaxWidth(),
            )

            val rows: List<Triple<ItemOrigin, String, Pair<String, Nutrients>>> = when (tab) {
                0 -> have.filter { matches(it.name) }.map { Triple(ItemOrigin.PANTRY, it.id, it.name to it.per100) }
                1 -> generic.filter { matches(it.name) }.map { Triple(ItemOrigin.INSA, it.id, it.name to it.per100) }
                else -> toBuy.filter { matches(it.name) }.map { Triple(ItemOrigin.PANTRY, it.id, it.name to it.per100) }
            }

            LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 320.dp)) {
                items(rows, key = { it.second }) { r ->
                    val (origin, id, np) = r
                    val isSel = selected?.second == id
                    ListItem(
                        headlineContent = { Text(np.first, fontWeight = if (isSel) FontWeight.Bold else null) },
                        supportingContent = {
                            Text(
                                (if (origin == ItemOrigin.INSA) "INSA · " else if (tab == 2) "Por comprar · " else "") +
                                    "${np.second.kcal?.let { fmt(it, 0) } ?: "?"} kcal /100 g"
                            )
                        },
                        modifier = Modifier.clickable { selected = r },
                    )
                }
                if (rows.isEmpty()) item {
                    Text("Nada encontrado. Lê o rótulo ou cria à mão.", modifier = Modifier.padding(8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            if (tab == 2) {
                Text("Produto novo que ainda não tens:", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Sem rede não dá para procurar o código no Open Food Facts: só manual.
                    if (online) OutlinedButton(onClick = { onNewProductToBuy(true) }) { Text("Código de barras") }
                    OutlinedButton(onClick = { onNewProductToBuy(false) }) { Text("Criar à mão") }
                }
            }

            selected?.let { (origin, id, np) ->
                val g = parseNum(grams)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = grams, onValueChange = { grams = it }, label = { Text("Quantidade (g)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f),
                    )
                    Button(enabled = g != null && g > 0, onClick = { onAdd(DietItem(origin, id, np.first, g!!)) }) { Text("Adicionar") }
                }
                if (g != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Tag(np.first)
                    Text(preview(np.second, g), style = MaterialTheme.typography.bodySmall)
                }
            }
            Box(Modifier.padding(bottom = 24.dp))
        }
    }
}
