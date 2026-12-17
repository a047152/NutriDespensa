package pt.umaia.nutridespensa.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import pt.umaia.nutridespensa.ui.Divider
import pt.umaia.nutridespensa.ui.InfoBox
import pt.umaia.nutridespensa.ui.PrimaryButton
import pt.umaia.nutridespensa.ui.SecondaryButton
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

/** Uma linha da lista vinda das dietas: produto «Por comprar» com as quantidades somadas. */
data class ShoppingLine(val product: Product, val grams: Double, val diets: Int)

/** Soma, por produto «Por comprar», as gramas usadas em todas as dietas guardadas. */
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
    return grams.map { (id, g) -> ShoppingLine(products.getValue(id), g, dietCount[id] ?: 1) }.sortedBy { it.product.name }
}

/** 13 Lista de compras — produtos «Por comprar» das dietas + itens à mão. */
@Composable
fun ShoppingScreen(
    diets: List<Diet>,
    products: List<Product>,
    manual: List<ManualShoppingItem>,
    onBought: (Product) -> Unit,
    onAddManual: (String) -> Unit,
    onCheckManual: (ManualShoppingItem, Boolean) -> Unit,
    onDeleteManual: (ManualShoppingItem) -> Unit,
) {
    val context = LocalContext.current
    val byId = products.associateBy { it.id }
    val lines = shoppingLines(diets, byId)
    // Comprados nesta visita: continuam visíveis (marcados) até sair do ecrã.
    var boughtNow by remember { mutableStateOf<List<ShoppingLine>>(emptyList()) }
    var adding by remember { mutableStateOf(false) }
    val pendingCount = lines.size + manual.count { !it.checked }

    @Composable
    fun Line(checked: Boolean, onCheck: ((Boolean) -> Unit)?, title: String, subtitle: String, trailing: @Composable () -> Unit = {}) {
        Column {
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
        AppTopBar("Lista de compras")
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
            item {
                Text(
                    "Das ${diets.size} ${if (diets.size == 1) "dieta guardada" else "dietas guardadas"} · $pendingCount ${if (pendingCount == 1) "item" else "itens"}",
                    style = MaterialTheme.typography.bodySmall, color = Nd.Muted,
                )
            }
            if (lines.isEmpty() && manual.isEmpty() && boughtNow.isEmpty()) item {
                Text("Não falta nada. Tens tudo em casa para esta dieta.", color = Nd.Text, modifier = Modifier.padding(vertical = 16.dp))
            }
            items(lines, key = { "p" + it.product.id }) { l ->
                Line(false, { boughtNow = boughtNow + l; onBought(l.product) }, l.product.name,
                    "${fmt(l.grams, 0)} g" + if (l.diets > 1) " (${l.diets} dias)" else "")
            }
            items(boughtNow.filter { b -> lines.none { it.product.id == b.product.id } }, key = { "b" + it.product.id }) { l ->
                Line(true, null, l.product.name, "Passou a «Tenho» na despensa")
            }
            items(manual, key = { "m" + it.id }) { m ->
                Line(m.checked, { onCheckManual(m, it) }, m.name, "Item à mão") {
                    IconButton(onClick = { onDeleteManual(m) }) { Icon(Icons.Filled.Delete, "Apagar ${m.name}", tint = Nd.Muted) }
                }
            }
            item {
                SecondaryButton("+ Item à mão", { adding = true }, Modifier.fillMaxWidth().padding(top = 12.dp))
            }
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            InfoBox {
                Text("Ao marcar como comprado, o produto passa a «Tenho» na despensa.",
                    style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
            }
            PrimaryButton(
                "Partilhar lista",
                enabled = pendingCount > 0,
                onClick = {
                    val text = buildString {
                        appendLine("Lista de compras (NutriDespensa)")
                        lines.forEach { appendLine("☐ ${it.product.name} — ${fmt(it.grams, 0)} g") }
                        manual.filter { !it.checked }.forEach { appendLine("☐ ${it.name}") }
                    }
                    val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }
                    context.startActivity(Intent.createChooser(send, "Partilhar lista"))
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (adding) NameDialog("Item à mão", "", onDismiss = { adding = false }) { adding = false; onAddManual(it) }
}
