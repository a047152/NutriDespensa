package pt.umaia.nutridespensa.ui.screens

import pt.umaia.nutridespensa.domain.displayName
import pt.umaia.nutridespensa.ui.SecondaryButton
import pt.umaia.nutridespensa.ui.pressScale
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.heightIn
import pt.umaia.nutridespensa.ui.DangerButton
import pt.umaia.nutridespensa.ui.QuantityDialog
import pt.umaia.nutridespensa.ui.SearchField
import pt.umaia.nutridespensa.ui.nb
import pt.umaia.nutridespensa.ui.scaledWidth
import pt.umaia.nutridespensa.domain.Search
import pt.umaia.nutridespensa.ui.listItem
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.width
import pt.umaia.nutridespensa.domain.StockRules
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import pt.umaia.nutridespensa.ui.Divider
import pt.umaia.nutridespensa.ui.Field
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import pt.umaia.nutridespensa.ui.PrimaryButton
import pt.umaia.nutridespensa.ui.theme.Nd
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import pt.umaia.nutridespensa.R
import pt.umaia.nutridespensa.data.Product
import pt.umaia.nutridespensa.data.Stock
import pt.umaia.nutridespensa.ui.AppTopBar
import pt.umaia.nutridespensa.ui.EmptyState
import pt.umaia.nutridespensa.ui.StatusColors
import pt.umaia.nutridespensa.ui.fmt
import pt.umaia.nutridespensa.ui.fmtAmount

fun productSubtitle(p: Product): String {
    val kcal = p.per100.kcal?.let { "${fmt(it, 0)} kcal" } ?: "? kcal"
    val prot = p.per100.protein?.let { " · Proteína ${fmt(it)} g" } ?: ""
    return "$kcal$prot /100 ${p.packageUnit}".nb()
}

/** O que falta comprar: "2 × 500 g (1 kg)", "500 g", "2 unidades" ou "1 unidade". */
fun toBuyText(p: Product): String =
    productAmountText(p.copy(quantity = p.unitsToBuy)) ?: "1 unidade"

/** "500 g", "3 × 500 g (1,5 kg)", "3 unidades", ou null se não houver nada a dizer. Sem [total], só "3 × 500 g". */
fun productAmountText(p: Product, total: Boolean = true): String? {
    val one = p.packageAmount?.let { fmtAmount(it, p.packageUnit).nb() }
    return when {
        one != null && p.quantity > 1 && !total -> "${p.quantity} × $one".nb()
        one != null && p.quantity > 1 -> "${p.quantity} × $one (${fmtAmount(p.packageAmount * p.quantity, p.packageUnit)})".nb()
        one != null -> one
        p.quantity > 1 -> "${p.quantity} unidades"
        else -> null
    }
}

/** 08 Despensa — só o que há em casa (“Tenho”). O que falta comprar está na lista de compras. */
@Composable
fun PantryScreen(
    products: List<Product>,
    onAdd: () -> Unit,
    onEdit: (Product) -> Unit,
    onRanOut: (Product) -> Unit,
    onDelete: (Product) -> Unit,
    onQuantity: (Product, delta: Int) -> Unit = { _, _ -> },
) {
    // Guardada: abrir um produto e voltar não obriga a pesquisar outra vez.
    var query by rememberSaveable { mutableStateOf("") }
    var ranOut by remember { mutableStateOf<Product?>(null) }
    var counting by remember { mutableStateOf<Product?>(null) }
    var deleting by remember { mutableStateOf<Product?>(null) }
    val list = rememberLazyListState()
    val filtered = products
        .filter { Search.matches(query, it.name, it.brand) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            AppTopBar("Despensa")
            if (products.isEmpty()) {
                EmptyState("A despensa está vazia. Lê o primeiro rótulo.") { PrimaryButton("+ Adicionar produto", onAdd) }
                return@Column
            }
            SearchField(
                query, { query = it }, placeholder = "Pesquisar produto",
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
            )
            Text((if (query.isBlank()) "" else "${filtered.size} de ") + "${products.size} ${if (products.size == 1) "produto" else "produtos"}", style = MaterialTheme.typography.bodySmall, color = Nd.Muted,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
            LazyColumn(Modifier.weight(1f), list, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp)) {
                items(filtered, key = { it.id }) { p ->
                    Column(Modifier.listItem(this)) {
                        Row(
                            Modifier.fillMaxWidth().clickable { onEdit(p) }.padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(p.displayName.nb(), style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold, color = Nd.Ink)
                                // “12 unidades” repetia o número que está ao lado: só se mostra quando há um peso.
                                // A marca vai nesta linha: ao lado do nome, partia-o em dois.
                                // Sem o total, para caber numa linha. A cinzento: aqui o peso não se toca.
                                val amount = if (p.packageAmount != null) productAmountText(p, total = false) else null
                                val details = listOfNotNull(p.brand?.nb(), amount)
                                if (details.isNotEmpty()) Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
                                // O que falta sincronizar aparece só na faixa “Sem rede”, para a linha não piscar a cada toque.
                                Text(productSubtitle(p), style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
                                if (p.extraToBuy > 0) Text("Também na lista de compras (${p.extraToBuy})", style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
                            }
                            // Com 1 unidade o “−” fica apagado: para dizer que acabou há o carrinho.
                            RowAction(R.drawable.ic_remove, "Menos uma unidade de ${p.displayName}", enabled = p.quantity > 1) { onQuantity(p, -1) }
                            // Muda logo, sem animação: toca-se muitas vezes seguidas.
                            // Tocar no número deixa escrever a quantidade, em vez de carregar muitas vezes no “+”.
                            Box(Modifier.width(scaledWidth(24)).heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp))
                                .clickable(onClickLabel = "Escrever a quantidade", role = Role.Button) { counting = p }, contentAlignment = Alignment.Center) {
                                Text("${p.quantity}", Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleSmall, color = Nd.Ink,
                                    textAlign = TextAlign.Center, maxLines = 1, softWrap = false)
                            }
                            RowAction(R.drawable.ic_add, "Mais uma unidade de ${p.displayName}", enabled = p.quantity < StockRules.MAX) { onQuantity(p, 1) }
                            // Acabou: sai da despensa e vai para a lista de compras.
                            RowAction(R.drawable.ic_add_to_cart, "${p.displayName} acabou, adicionar à lista de compras") { ranOut = p }
                            RowAction(R.drawable.ic_delete, "Apagar ${p.displayName}", tint = Nd.Muted) { deleting = p }
                        }
                        Divider()
                    }
                }
                if (filtered.isEmpty()) item {
                    Text("Nada encontrado com “${query.trim()}”.", modifier = Modifier.padding(vertical = 16.dp), color = Nd.Muted)
                    SecondaryButton("Adicionar produto", onAdd, Modifier.fillMaxWidth())
                }
            }
        }
        val addPress = remember { MutableInteractionSource() }
        if (products.isNotEmpty()) ExtendedFloatingActionButton(
            onClick = onAdd, interactionSource = addPress,
            // Sempre com o texto, também ao deslizar: pedido de quem usa a app.
            expanded = true,
            containerColor = Nd.Green, contentColor = Color.White,
            shape = RoundedCornerShape(50),
            // O texto do botão não chega ao leitor de ecrã: o nome vai no ícone.
            icon = { Icon(Icons.Filled.Add, contentDescription = "Adicionar produto") },
            text = { Text("Adicionar", fontWeight = FontWeight.SemiBold) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp).pressScale(addPress),
        )
    }
    counting?.let { p ->
        QuantityDialog("Quantos tens?", p.displayName, p.quantity, onDismiss = { counting = null }, max = StockRules.MAX) { n ->
            counting = null
            if (n != p.quantity) onQuantity(p, n - p.quantity)
        }
    }
    deleting?.let { p ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Apagar “${p.displayName}”?") },
            text = {
                Text("O produto sai da despensa, incluindo os valores nutricionais." +
                    if (p.extraToBuy > 0) " Também sai da lista de compras." else "")
            },
            confirmButton = { DangerButton("Apagar", { deleting = null; onDelete(p) }) },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancelar") } },
        )
    }
    ranOut?.let { p ->
        AlertDialog(
            onDismissRequest = { ranOut = null },
            title = { Text("“${p.displayName}” acabou?") },
            text = {
                Text(if (p.extraToBuy > 0) "Sai da despensa. Na lista de compras ficam ${StockRules.ranOut(p).quantity}: ${p.quantity} da despensa e ${p.extraToBuy} que já lá ${if (p.extraToBuy == 1) "estava" else "estavam"}."
                else "Sai da despensa e passa para a lista de compras.")
            },
            confirmButton = { TextButton(onClick = { ranOut = null; onRanOut(p) }) { Text("Adicionar à lista") } },
            dismissButton = { TextButton(onClick = { ranOut = null }) { Text("Cancelar") } },
        )
    }
}

/** Ícone de uma linha da despensa. São quatro lado a lado, por isso têm 40 de largura (e 48 de altura). */
@Composable
private fun RowAction(icon: Int, description: String, tint: Color = Nd.Green, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.size(width = 40.dp, height = 48.dp).clip(RoundedCornerShape(50))
            // Apagado, segura o toque: sem isto a linha por baixo abria a edição do produto.
            .then(if (enabled) Modifier else Modifier.pointerInput(Unit) { detectTapGestures { } })
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(painterResource(icon), contentDescription = description, tint = if (enabled) tint else Nd.Off) }
}
