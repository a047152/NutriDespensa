package pt.umaia.nutridespensa.ui.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import pt.umaia.nutridespensa.ui.Divider
import pt.umaia.nutridespensa.ui.Field
import pt.umaia.nutridespensa.ui.Pill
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
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import pt.umaia.nutridespensa.data.Product
import pt.umaia.nutridespensa.data.Stock
import pt.umaia.nutridespensa.ui.AppTopBar
import pt.umaia.nutridespensa.ui.EmptyState
import pt.umaia.nutridespensa.ui.StatusColors
import pt.umaia.nutridespensa.ui.StockTag
import pt.umaia.nutridespensa.ui.fmt

fun productSubtitle(p: Product): String {
    val kcal = p.per100.kcal?.let { "${fmt(it, 0)} kcal" } ?: "? kcal"
    val prot = p.per100.protein?.let { " · P ${fmt(it)} g" } ?: ""
    return "$kcal$prot /100 g"
}

/** 08 Despensa — produtos pessoais (Tenho / Por comprar). */
@Composable
fun PantryScreen(
    products: List<Product>,
    onAdd: () -> Unit,
    onEdit: (Product) -> Unit,
    onToggleStock: (Product) -> Unit,
    onDelete: (Product) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf<Stock?>(null) }
    val filtered = products
        .filter { filter == null || it.stock == filter }
        .filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) || (it.brand?.contains(query.trim(), true) ?: false) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            AppTopBar("Despensa")
            if (products.isEmpty()) {
                EmptyState("A despensa está vazia. Lê o primeiro rótulo.") { PrimaryButton("+ Adicionar produto", onAdd) }
                return@Column
            }
            Field(
                null, query, { query = it }, placeholder = "Pesquisar produto",
                leading = { Icon(Icons.Filled.Search, null, tint = Nd.Muted) },
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
            )
            Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill("Todos ${products.size}", filter == null) { filter = null }
                Pill("Tenho ${products.count { it.stock == Stock.HAVE }}", filter == Stock.HAVE) { filter = Stock.HAVE }
                Pill("Por comprar ${products.count { it.stock == Stock.TO_BUY }}", filter == Stock.TO_BUY) { filter = Stock.TO_BUY }
            }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp)) {
                items(filtered, key = { it.id }) { p ->
                    val state = rememberSwipeToDismissBoxState()
                    SwipeToDismissBox(
                        state = state,
                        enableDismissFromStartToEnd = false,
                        onDismiss = { if (it == SwipeToDismissBoxValue.EndToStart) onDelete(p) },
                        backgroundContent = {
                            Box(
                                Modifier.fillMaxSize().background(Nd.Orange).padding(horizontal = 20.dp),
                                contentAlignment = Alignment.CenterEnd,
                            ) { Text("Apagar", color = Color.White, fontWeight = FontWeight.SemiBold) }
                        },
                    ) {
                        Row(
                            Modifier.fillMaxWidth().background(Color.White).clickable { onEdit(p) }.padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(p.name + (p.brand?.let { " · $it" } ?: ""), style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold, color = Nd.Ink)
                                Text(
                                    productSubtitle(p) + if (p.pendingSync) " · por sincronizar" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (p.pendingSync) Nd.Orange else Nd.Muted,
                                )
                            }
                            Box(Modifier.clickable { onToggleStock(p) }) { StockTag(p.stock) }
                        }
                    }
                    Divider()
                }
                if (filtered.isEmpty()) item {
                    Text("Nada encontrado.", modifier = Modifier.padding(vertical = 16.dp), color = Nd.Muted)
                }
            }
        }
        if (products.isNotEmpty()) ExtendedFloatingActionButton(
            onClick = onAdd,
            containerColor = Nd.Green, contentColor = Color.White,
            shape = RoundedCornerShape(50),
            icon = { Icon(Icons.Filled.Add, null) },
            text = { Text("Adicionar", fontWeight = FontWeight.SemiBold) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }
}
