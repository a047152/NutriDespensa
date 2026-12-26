package pt.umaia.nutridespensa.ui.screens

import pt.umaia.nutridespensa.ui.listItem
import pt.umaia.nutridespensa.ui.KeepScroll
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.filled.Edit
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
data class ShoppingLine(val product: Product, val grams: Double, val diets: Int)

/**
 * Todos os produtos “Por comprar”, incluindo os que já há em casa mas se quer comprar mais.
 * Para os que não há em casa, soma também as gramas usadas em todas as dietas guardadas.
 */
fun shoppingLines(diets: List<Diet>, products: Map<String, Product>): List<ShoppingLine> {
    val grams = mutableMapOf<String, Double>()
    val dietCount = mutableMapOf<String, Int>()
    for (d in diets) {
        val inThisDiet = mutableSetOf<String>()
        for (item in d.allItems) {
            if (item.origin != ItemOrigin.PANTRY) continue
            val p = products[item.refId] ?: continue
            if (p.stock != Stock.TO_BUY) continue
            grams[p.id] = (grams[p.id] ?: 0.0) + item.grams
            inThisDiet += p.id
        }
        inThisDiet.forEach { dietCount[it] = (dietCount[it] ?: 0) + 1 }
    }
    return products.values.filter { it.unitsToBuy > 0 }
        .map { ShoppingLine(it, grams[it.id] ?: 0.0, dietCount[it.id] ?: 0) }
        .sortedBy { it.product.name.lowercase() }
}

/** 13 Lista de compras — produtos “Por comprar” das dietas + itens à mão. */
@Composable
fun ShoppingScreen(
    diets: List<Diet>,
    products: List<Product>,
    manual: List<ManualShoppingItem>,
    onCheck: (Product, Boolean) -> Unit,
    onEdit: (Product) -> Unit,
    onRemove: (Product) -> Unit,
    onFinish: () -> Unit,
    onAddManual: (String) -> Unit,
    onCheckManual: (ManualShoppingItem, Boolean) -> Unit,
    onDeleteManual: (ManualShoppingItem) -> Unit,
) {
    val context = LocalContext.current
    val byId = products.associateBy { it.id }
    val lines = shoppingLines(diets, byId)
    var removing by remember { mutableStateOf<Product?>(null) }
    var deletingManual by remember { mutableStateOf<ManualShoppingItem?>(null) }
    var adding by remember { mutableStateOf(false) }
    val total = lines.size + manual.size
    val checkedCount = lines.count { it.product.inCart } + manual.count { it.checked }

    @Composable
    fun Line(modifier: Modifier, checked: Boolean, onCheck: ((Boolean) -> Unit)?, title: String, subtitle: String, trailing: @Composable () -> Unit = {}) {
        Column(modifier) {
            Row(
                Modifier.fillMaxWidth().then(if (onCheck != null) Modifier.clickable { onCheck(!checked) } else Modifier)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = checked, onCheckedChange = onCheck,
                    colors = CheckboxDefaults.colors(checkedColor = Nd.Green, uncheckedColor = Nd.Label),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                        color = if (checked) Nd.Muted else Nd.Ink,
                        textDecoration = if (checked) TextDecoration.LineThrough else null,
                    )
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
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
                    lines.filter { !it.product.inCart }.forEach { appendLine("☐ ${it.product.name} — ${toBuyText(it.product)}") }
                    manual.filter { !it.checked }.forEach { appendLine("☐ ${it.name}") }
                }
                val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }
                context.startActivity(Intent.createChooser(send, "Partilhar lista"))
            })
        }
        // Os marcados passam para o fim: o que falta comprar fica sempre em cima.
        val rows: List<Any> = (lines + manual).sortedBy { if (it is ShoppingLine) it.product.inCart else (it as ManualShoppingItem).checked }
        fun key(row: Any) = if (row is ShoppingLine) "p" + row.product.id else "m" + (row as ManualShoppingItem).id
        val listState = rememberLazyListState()
        KeepScroll(listState, rows.map(::key))
        LazyColumn(Modifier.weight(1f), listState, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
            item {
                Text(
                    "$total ${if (total == 1) "item" else "itens"}" + if (checkedCount > 0) " · $checkedCount ${if (checkedCount == 1) "marcado" else "marcados"}" else "",
                    style = MaterialTheme.typography.bodySmall, color = Nd.Muted,
                )
            }
            if (total == 0) item {
                Column(Modifier.padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Não falta nada. A lista está vazia.", color = Nd.Text)
                    InfoBox {
                        Text("Quando houver produtos aqui, marca o que já compraste. Com “Compras feitas”, os marcados passam para a despensa.",
                            style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
                    }
                }
            }
            items(rows, key = ::key) { row ->
                val m = row as? ManualShoppingItem
                if (m != null) {
                    Line(Modifier.listItem(this), m.checked, { onCheckManual(m, it) }, m.name, "Item à mão") {
                        IconButton(onClick = { deletingManual = m }) { Icon(Icons.Filled.Delete, "Apagar ${m.name}", tint = Nd.Muted) }
                    }
                    return@items
                }
                val l = row as ShoppingLine
                val p = l.product
                Line(Modifier.listItem(this), p.inCart, { onCheck(p, it) }, p.name,
                    toBuyText(p) +
                        (if (l.grams > 0) " · as dietas pedem ${fmt(l.grams, 0)} g" + (if (l.diets > 1) " (${l.diets} dietas)" else "") else "") +
                        (if (p.stock == Stock.HAVE) " · já tens ${p.quantity} em casa" else "")) {
                    IconButton(onClick = { onEdit(p) }) { Icon(Icons.Filled.Edit, "Editar ${p.name}", tint = Nd.Muted) }
                    IconButton(onClick = { removing = p }) { Icon(Icons.Filled.Delete, "Tirar ${p.name} da lista", tint = Nd.Muted) }
                }
            }
            item {
                SecondaryButton("+ Item à mão", { adding = true }, Modifier.fillMaxWidth().padding(top = 12.dp))
            }
        }
        if (total > 0) Column(Modifier.padding(16.dp)) {
            PrimaryButton(
                if (checkedCount > 0) "Compras feitas ($checkedCount)" else "Compras feitas",
                onFinish, Modifier.fillMaxWidth(), enabled = checkedCount > 0,
            )
        }
    }

    removing?.let { p ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Tirar “${p.name}” da lista?") },
            text = {
                Text(if (p.stock == Stock.HAVE) "O produto continua na despensa."
                else "Como não o tens em casa, o produto é apagado, incluindo os valores nutricionais.")
            },
            confirmButton = { TextButton(onClick = { removing = null; onRemove(p) }) { Text("Tirar") } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancelar") } },
        )
    }
    deletingManual?.let { m ->
        AlertDialog(
            onDismissRequest = { deletingManual = null },
            title = { Text("Apagar “${m.name}”?") },
            text = { Text("Sai da lista de compras.") },
            confirmButton = { TextButton(onClick = { deletingManual = null; onDeleteManual(m) }) { Text("Apagar", color = Nd.Orange) } },
            dismissButton = { TextButton(onClick = { deletingManual = null }) { Text("Cancelar") } },
        )
    }
    if (adding) NameDialog("Item à mão", "", onDismiss = { adding = false }) { adding = false; onAddManual(it) }
}
