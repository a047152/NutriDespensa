package pt.umaia.nutridespensa.ui.screens

import androidx.compose.ui.layout.onSizeChanged
import pt.umaia.nutridespensa.ui.rememberSheetClose
import androidx.compose.foundation.layout.fillMaxHeight
import pt.umaia.nutridespensa.domain.displayName
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import pt.umaia.nutridespensa.ui.fmtGrams
import pt.umaia.nutridespensa.data.Source
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import kotlinx.coroutines.delay
import androidx.compose.runtime.LaunchedEffect
import pt.umaia.nutridespensa.domain.StockRules
import pt.umaia.nutridespensa.ui.SectionLabel
import pt.umaia.nutridespensa.ui.QuantityDialog
import pt.umaia.nutridespensa.ui.DangerButton
import pt.umaia.nutridespensa.ui.SearchField
import pt.umaia.nutridespensa.ui.nb
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.layout.Box
import pt.umaia.nutridespensa.domain.FoodCatalog
import pt.umaia.nutridespensa.data.GenericFood
import pt.umaia.nutridespensa.domain.Search
import pt.umaia.nutridespensa.ui.listItem
import pt.umaia.nutridespensa.ui.KeepScroll
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.graphics.Color
import pt.umaia.nutridespensa.ui.Field
import pt.umaia.nutridespensa.ui.Stepper
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import pt.umaia.nutridespensa.ui.Divider
import pt.umaia.nutridespensa.ui.InfoBox
import pt.umaia.nutridespensa.ui.PrimaryButton
import pt.umaia.nutridespensa.ui.SecondaryButton
import pt.umaia.nutridespensa.ui.TopAction
import pt.umaia.nutridespensa.ui.theme.Nd
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import pt.umaia.nutridespensa.data.Diet
import pt.umaia.nutridespensa.data.ItemOrigin
import pt.umaia.nutridespensa.data.ManualShoppingItem
import pt.umaia.nutridespensa.data.Product
import pt.umaia.nutridespensa.data.Stock
import pt.umaia.nutridespensa.ui.AppTopBar
import pt.umaia.nutridespensa.ui.fmt

/** Uma linha da lista: produto “Por comprar”, com as gramas que as dietas pedem (0 se nenhuma o usar). */
data class ShoppingLine(
    val product: Product, val grams: Double, val diets: Int,
    /** Dietas que pedem este alimento da tabela INSA. Enquanto pedirem e não houver em casa, ele fica na lista. */
    val insaDiets: List<String> = emptyList(),
    /** Falso num alimento INSA que entrou pela dieta e em que ainda ninguém escolheu quantos comprar. */
    val counted: Boolean = true,
    /** Outro item da lista que pode ser o mesmo alimento (“Brócolos” e “Brócolos, cozidos”). */
    val sameAs: String? = null,
) {
    /** Só a tabela INSA descreve a preparação. “Feijão preto cozido” escrito pela pessoa compra-se mesmo assim. */
    internal val nameParts: Pair<String, String?>
        get() = if (product.source == Source.INSA) Search.splitPreparation(product.name) else product.name to null
    internal val displayName get() = product.displayName
}

/** De um alimento INSA ainda sem embalagem só se sabe o que as dietas pedem: “1 unidade” não dizia nada. */
private fun ShoppingLine.amountText(): String =
    if (!counted) "${fmtGrams(grams)} g".nb() else toBuyText(product)

private fun ShoppingLine.subtitle(): String {
    // Os alimentos INSA são sempre em gramas; os outros, na medida da embalagem.
    val unit = if (insaDiets.isNotEmpty()) "g" else product.packageUnit
    val asked = if (grams <= 0) "" else "${fmtGrams(grams)} $unit · $diets ${if (diets == 1) "dieta" else "dietas"}"
    return listOfNotNull(asked.ifEmpty { null }, if (product.stock == Stock.HAVE) "já tens ${product.quantity} em casa" else null)
        .joinToString(" · ").replaceFirstChar { it.uppercase() }.nb()
}

/** O que se lê na quantidade, que se pode tocar para mudar. De um alimento INSA que ninguém contou ainda não há número a mostrar. */
private fun ShoppingLine.unitsText(): String =
    if (!counted) "Escolher quantidade" else toBuyText(product)

/**
 * Todos os produtos “Por comprar”, incluindo os que já há em casa mas se quer comprar mais.
 * Para os que não há em casa, soma também as gramas usadas em todas as dietas guardadas.
 * Os alimentos INSA dessas dietas entram sozinhos enquanto não houver em casa.
 */
fun shoppingLines(diets: List<Diet>, products: Map<String, Product>, generic: Map<String, GenericFood> = emptyMap()): List<ShoppingLine> {
    val catalog = FoodCatalog(products, generic)
    val fromInsa = mutableMapOf<String, Product>()
    val insaDiets = mutableMapOf<String, List<String>>()
    val grams = mutableMapOf<String, Double>()
    val dietCount = mutableMapOf<String, Int>()
    for (d in diets) {
        val inThisDiet = mutableSetOf<String>()
        for (item in d.allItems) {
            val p = catalog.toBuy(item) ?: continue
            if (item.origin == ItemOrigin.INSA) {
                fromInsa[p.id] = p
                insaDiets[p.id] = (insaDiets[p.id].orEmpty() + d.name).distinct()
            }
            grams[p.id] = (grams[p.id] ?: 0.0) + item.grams
            inThisDiet += p.id
        }
        inThisDiet.forEach { dietCount[it] = (dietCount[it] ?: 0) + 1 }
    }
    val lines = (fromInsa + products).values.filter { it.unitsToBuy > 0 }
        .map { ShoppingLine(it, grams[it.id] ?: 0.0, dietCount[it.id] ?: 0, insaDiets[it.id].orEmpty(),
            counted = it.unitsChosen || it.id !in insaDiets || it.quantity > 1 || it.packageAmount != null) }
        .sortedWith(compareBy({ Search.sortKey(it.nameParts.first) }, { it.nameParts.second != null }, { Search.sortKey(it.product.name) }))
    // Ficam seguidos por causa da ordem: o aviso vai no de baixo e refere o de cima.
    return lines.mapIndexed { i, l ->
        val above = lines.getOrNull(i - 1)
        if (above != null && Search.same(above.nameParts.first, l.nameParts.first) && (above.nameParts.second ?: l.nameParts.second) != null)
            l.copy(sameAs = above.displayName) else l
    }
}

/** Tempo que um item marcado espera antes de mudar de lugar, para a linha seguinte não vir parar debaixo do dedo. */
const val MOVE_DELAY_MILLIS = 600L

/** 13 Lista de compras — produtos “Por comprar”. Os itens à mão (só com nome) já não se criam, mas os antigos continuam a aparecer. */
@Composable
fun ShoppingScreen(
    diets: List<Diet>,
    products: List<Product>,
    manual: List<ManualShoppingItem>,
    onCheck: (Product, Boolean) -> Unit,
    onEdit: (Product) -> Unit,
    onRemove: (Product) -> Unit,
    onFinish: () -> Unit,
    onAddProduct: () -> Unit,
    onCheckManual: (ManualShoppingItem, Boolean) -> Unit,
    onDeleteManual: (ManualShoppingItem) -> Unit,
    onAddFromPantry: (Map<String, Int>) -> Unit = {},
    generic: Map<String, GenericFood> = emptyMap(),
    onHaveAtHome: (Product) -> Unit = {},
    onUnits: (Product, Int) -> Unit = { _, _ -> },
    /** Gramas a comprar, ao todo, de um alimento INSA. */
    onWeight: (Product, Double) -> Unit = { _, _ -> },
    /** Altura dos botões de baixo, em píxeis, para as mensagens não os taparem. */
    onFooterHeight: (Int) -> Unit = {},
) {
    var counting by remember { mutableStateOf<Product?>(null) }
    val context = LocalContext.current
    val byId = products.associateBy { it.id }
    val lines = shoppingLines(diets, byId, generic)
    var removing by remember { mutableStateOf<Product?>(null) }
    var deletingManual by remember { mutableStateOf<ManualShoppingItem?>(null) }
    var fromPantry by remember { mutableStateOf(false) }
    val total = lines.size + manual.size
    val checkedCount = lines.count { it.product.inCart } + manual.count { it.checked }

    @Composable
    fun Line(modifier: Modifier, checked: Boolean, onCheck: ((Boolean) -> Unit)?, title: String, subtitle: String, preparation: String? = null, note: String? = null,
        units: String? = null, onUnits: () -> Unit = {}, trailing: @Composable () -> Unit = {}) {
        Column(modifier) {
            Row(
                Modifier.fillMaxWidth().then(if (onCheck != null) Modifier.toggleable(checked, role = Role.Checkbox, onValueChange = onCheck) else Modifier)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Quem responde ao toque é a linha: o leitor de ecrã lê o nome do produto junto com o visto.
                Checkbox(
                    checked = checked, onCheckedChange = null, modifier = Modifier.size(48.dp),
                    colors = CheckboxDefaults.colors(checkedColor = Nd.Green, uncheckedColor = Nd.Label),
                )
                // Espaço próprio, para um nome de duas linhas não ficar colado às divisórias.
                Column(Modifier.weight(1f).padding(top = 8.dp, bottom = if (units == null || note != null) 8.dp else 0.dp)) {
                    Text(
                        buildAnnotatedString {
                            append(title.nb())
                            if (preparation != null) withStyle(SpanStyle(color = Nd.Muted, fontWeight = FontWeight.Normal,
                                fontSize = MaterialTheme.typography.bodySmall.fontSize)) { append(" ($preparation)") }
                        }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                        color = if (checked) Nd.Muted else Nd.Ink,
                        textDecoration = if (checked) TextDecoration.LineThrough else null,
                    )
                    // Na mesma linha, para caberem mais itens no ecrã; com letra grande, o que as dietas pedem passa para baixo.
                    // Tocar na quantidade muda-a sem abrir o formulário.
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                      if (units != null) Box(
                        Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClickLabel = "Mudar a quantidade", role = Role.Button, onClick = onUnits)
                            .heightIn(min = 40.dp).padding(end = 8.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(units, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
                            color = if (checked) Nd.Muted else Nd.GreenDark, textDecoration = TextDecoration.Underline)
                      }
                      if (subtitle.isNotEmpty()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
                    }
                    if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
                }
                trailing()
            }
            Divider()
        }
    }

    Column(Modifier.fillMaxSize()) {
        AppTopBar("Lista de compras") {
            // Só há o que partilhar se faltar comprar alguma coisa.
            if (total > checkedCount) TopAction("Partilhar", icon = Icons.Filled.Share, color = Nd.Green, onClick = {
                val text = buildString {
                    appendLine("Lista de compras (NutriDespensa)")
                    lines.filter { !it.product.inCart }.forEach { val (name, preparation) = it.nameParts
                        appendLine("☐ $name${preparation?.let { p -> " ($p)" } ?: ""} — ${it.amountText()}") }
                    manual.filter { !it.checked }.forEach { appendLine("☐ ${it.name}") }
                }
                val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }
                context.startActivity(Intent.createChooser(send, "Partilhar lista"))
            })
        }
        fun key(row: Any) = if (row is ShoppingLine) "p" + row.product.id else "m" + (row as ManualShoppingItem).id
        val listState = rememberLazyListState()
        fun isChecked(row: Any) = if (row is ShoppingLine) row.product.inCart else (row as ManualShoppingItem).checked
        // Os marcados passam para o fim, mas só depois de uma pausa sem mais toques. O visto aparece logo.
        val rows: List<Any> = lines + manual
        val checkedKeys = rows.filter(::isChecked).map(::key).toSet()
        var moved by remember { mutableStateOf(checkedKeys) }
        LaunchedEffect(checkedKeys) { if (moved != checkedKeys) { delay(MOVE_DELAY_MILLIS); moved = checkedKeys } }
        val (inCart, left) = rows.partition { key(it) in moved }
        KeepScroll(listState, left.map(::key) + (if (inCart.isEmpty()) emptyList() else listOf("carrinho")) + inCart.map(::key))
        // Fora da lista: ao deslizar continua à vista.
        if (total > 0) Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 4.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when (val missing = total - checkedCount) {
                        total -> "$total ${if (total == 1) "item" else "itens"}"
                        0 -> "Está tudo marcado"
                        else -> "${if (missing == 1) "Falta" else "Faltam"} $missing de $total"
                    },
                    style = MaterialTheme.typography.bodySmall, color = Nd.Muted, modifier = Modifier.weight(1f),
                )
        }
        LazyColumn(Modifier.weight(1f), listState, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
            if (total == 0) item {
                Column(Modifier.padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Não falta nada. A lista está vazia.", color = Nd.Text)
                    InfoBox {
                        Text("Quando houver produtos aqui, marca o que já compraste. Com “Compras feitas”, os marcados passam para a despensa.",
                            style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
                    }
                }
            }
            val line: @Composable LazyItemScope.(Any) -> Unit = line@{ row ->
                val m = row as? ManualShoppingItem
                if (m != null) {
                    Line(Modifier.listItem(this), m.checked, { onCheckManual(m, it) }, m.name, "") {
                        IconButton(onClick = { deletingManual = m }) { Icon(Icons.Filled.Delete, "Apagar ${m.name}", tint = Nd.Muted) }
                    }
                    return@line
                }
                val l = row as ShoppingLine
                val p = l.product
                Line(Modifier.listItem(this), p.inCart, { onCheck(p, it) }, l.nameParts.first, l.subtitle(), l.nameParts.second,
                    note = l.sameAs?.let { "Pode ser o mesmo que “$it”" },
                    units = l.unitsText(), onUnits = { counting = p }) {
                    IconButton(onClick = { onEdit(p) }) { Icon(Icons.Filled.Edit, "Editar ${p.displayName}", tint = Nd.Muted) }
                    IconButton(onClick = { removing = p }) { Icon(Icons.Filled.Delete, "Tirar ${p.displayName} da lista", tint = Nd.Muted) }
                }
            }
            items(left, key = ::key) { line(it) }
            if (inCart.isNotEmpty()) item(key = "carrinho") {
                SectionLabel("Já no carrinho", Modifier.listItem(this).padding(top = 18.dp, bottom = 4.dp))
            }
            items(inCart, key = ::key) { line(it) }
        }
        // Fora da lista: ao deslizar, continuam sempre à vista.
        Column(Modifier.onSizeChanged { onFooterHeight(it.height) }) {
        Divider()
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = if (total > 0) 0.dp else 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton("+ Adicionar da despensa", { fromPantry = true }, Modifier.fillMaxWidth())
            SecondaryButton("+ Adicionar novo produto", onAddProduct, Modifier.fillMaxWidth())
        }
        if (total > 0) Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Explica porque é que o botão ainda está apagado.
            if (checkedCount == 0) Text("Marca o que já compraste.", style = MaterialTheme.typography.bodySmall, color = Nd.Muted,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            PrimaryButton(
                if (checkedCount > 0) "Compras feitas ($checkedCount)" else "Compras feitas",
                onFinish, Modifier.fillMaxWidth(), enabled = checkedCount > 0,
            )
        }
        }
    }

    counting?.let { p ->
        val weigh = StockRules.canWeigh(p)
        QuantityDialog(if (weigh) "Quanto queres comprar?" else "Quantos queres comprar?", p.displayName, p.unitsToBuy,
            onDismiss = { counting = null }, max = StockRules.MAX,
            grams = p.packageAmount?.times(p.quantity), onSaveGrams = if (weigh) ({ g -> counting = null; onWeight(p, g) }) else null) { n ->
            counting = null
            onUnits(p, n)
        }
    }
    removing?.let { p ->
        val asking = lines.firstOrNull { it.product.id == p.id }?.insaDiets.orEmpty()
        // Tirá-lo daqui não servia de nada: a dieta continua a pedi-lo e ele voltava logo.
        if (asking.isNotEmpty()) AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Já tens “${p.displayName}” em casa?") },
            text = { Text("Está na lista porque ${if (asking.size == 1) "a dieta" else "as dietas"} ${asking.joinToString(", ") { "“$it”" }} ${if (asking.size == 1) "o pede" else "o pedem"}. " +
                "Se já tens, passa para a despensa. Se não o queres comprar, tira-o da dieta.") },
            confirmButton = { TextButton(onClick = { removing = null; onHaveAtHome(p) }) { Text("Já tenho") } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancelar") } },
        )
        else AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Tirar “${p.displayName}” da lista?") },
            text = {
                Text(if (p.stock == Stock.HAVE) "O produto continua na despensa."
                else "Como não o tens em casa, o produto é apagado, incluindo os valores nutricionais.")
            },
            // Vermelho só quando o produto se perde; se continuar na despensa, é uma ação normal.
            confirmButton = {
                val remove = { removing = null; onRemove(p) }
                if (p.stock == Stock.HAVE) TextButton(onClick = remove) { Text("Tirar") } else DangerButton("Tirar", remove)
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancelar") } },
        )
    }
    deletingManual?.let { m ->
        AlertDialog(
            onDismissRequest = { deletingManual = null },
            title = { Text("Apagar “${m.name}”?") },
            text = { Text("Sai da lista de compras.") },
            confirmButton = { DangerButton("Apagar", { deletingManual = null; onDeleteManual(m) }) },
            dismissButton = { TextButton(onClick = { deletingManual = null }) { Text("Cancelar") } },
        )
    }
    if (fromPantry) PantryPickerSheet(products.filter { it.stock == Stock.HAVE }, onDismiss = { fromPantry = false }) {
        fromPantry = false
        onAddFromPantry(it)
    }
}

/** Escolher produtos da despensa para comprar mais. Devolve as embalagens a comprar de cada um; todos continuam na despensa. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PantryPickerSheet(pantry: List<Product>, onDismiss: () -> Unit, onAdd: (Map<String, Int>) -> Unit) {
    var query by remember { mutableStateOf("") }
    var units by remember { mutableStateOf(emptyMap<String, Int>()) }
    // Os que já estão na lista ficam no fim e não se podem escolher.
    val rows = pantry.filter { Search.matches(query, it.name, it.brand) }
        .sortedWith(compareBy({ it.extraToBuy > 0 }, { Search.sortKey(it.name) }))

    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val close = rememberSheetClose(sheet)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = Color.White) {
        // Sempre com a mesma altura: ao pesquisar, os resultados não fogem do dedo.
        Column(Modifier.fillMaxHeight(0.92f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Adicionar da despensa", style = MaterialTheme.typography.titleMedium, color = Nd.Ink, modifier = Modifier.semantics { heading() })
            Text("Os produtos escolhidos entram na lista e continuam na despensa.", style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
            if (pantry.isNotEmpty()) SearchField(query, { query = it })
            LazyColumn(Modifier.weight(1f)) {
                items(rows, key = { it.id }) { p ->
                    val listed = p.extraToBuy > 0
                    val n = units[p.id]
                    fun toggle() { units = if (n == null) units + (p.id to 1) else units - p.id }
                    Row(
                        Modifier.fillMaxWidth().toggleable(n != null || listed, enabled = !listed, role = Role.Checkbox) { toggle() }.heightIn(min = 60.dp).padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = n != null || listed, onCheckedChange = null, enabled = !listed, modifier = Modifier.size(48.dp),
                            colors = CheckboxDefaults.colors(checkedColor = Nd.Green, uncheckedColor = Nd.Label),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(p.displayName.nb(), style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold, color = if (listed) Nd.Muted else Nd.Ink)
                            Text((p.brand?.let { "$it · " } ?: "").nb() + if (listed) "Já está na lista" else "Tens ${p.quantity} em casa", style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
                        }
                        if (n != null) Stepper(n, { units = units + (p.id to it) }, "Quantos queres comprar?", p.displayName)
                    }
                    Divider()
                }
                if (rows.isEmpty()) item {
                    Text(if (pantry.isEmpty()) "A despensa está vazia." else "Nada encontrado com “${query.trim()}”.", Modifier.padding(8.dp),
                        style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
                }
            }
            PrimaryButton(if (units.isEmpty()) "Adicionar à lista" else "Adicionar à lista (${units.size})", { close { onAdd(units) } },
                Modifier.fillMaxWidth().padding(bottom = 24.dp), enabled = units.isNotEmpty())
        }
    }
}
