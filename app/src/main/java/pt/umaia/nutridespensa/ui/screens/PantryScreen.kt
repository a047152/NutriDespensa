package pt.umaia.nutridespensa.ui.screens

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
                EmptyState("A despensa está vazia. Lê o primeiro rótulo.") { Button(onClick = onAdd) { Text("Adicionar produto") } }
                return@Column
            }
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                placeholder = { Text("Pesquisar") }, leadingIcon = { Icon(Icons.Filled.Search, null) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = filter == null, onClick = { filter = null }, label = { Text("Todos ${products.size}") })
                FilterChip(selected = filter == Stock.HAVE, onClick = { filter = Stock.HAVE },
                    label = { Text("Tenho ${products.count { it.stock == Stock.HAVE }}") })
                FilterChip(selected = filter == Stock.TO_BUY, onClick = { filter = Stock.TO_BUY },
                    label = { Text("Por comprar ${products.count { it.stock == Stock.TO_BUY }}") })
            }
            LazyColumn(Modifier.weight(1f)) {
                items(filtered, key = { it.id }) { p ->
                    val state = rememberSwipeToDismissBoxState()
                    SwipeToDismissBox(
                        state = state,
                        enableDismissFromStartToEnd = false,
                        onDismiss = { if (it == SwipeToDismissBoxValue.EndToStart) onDelete(p) },
                        backgroundContent = {
                            Box(
                                Modifier.fillMaxSize().background(StatusColors.excess).padding(horizontal = 20.dp),
                                contentAlignment = Alignment.CenterEnd,
                            ) { Text("Apagar", color = MaterialTheme.colorScheme.onError) }
                        },
                    ) {
                        ListItem(
                            headlineContent = { Text(p.name + (p.brand?.let { " · $it" } ?: "")) },
                            supportingContent = {
                                Text(
                                    productSubtitle(p) + if (p.pendingSync) " · por sincronizar" else "",
                                    color = if (p.pendingSync) StatusColors.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            trailingContent = { Box(Modifier.clickable { onToggleStock(p) }) { StockTag(p.stock) } },
                            modifier = Modifier.clickable { onEdit(p) },
                        )
                    }
                    HorizontalDivider()
                }
                if (filtered.isEmpty()) item {
                    Text("Nada encontrado.", modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (products.isNotEmpty()) ExtendedFloatingActionButton(
            onClick = onAdd,
            icon = { Icon(Icons.Filled.Add, null) },
            text = { Text("Adicionar") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }
}
