package pt.umaia.nutridespensa.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import pt.umaia.nutridespensa.data.Diet
import pt.umaia.nutridespensa.data.Nutrient
import pt.umaia.nutridespensa.data.Targets
import pt.umaia.nutridespensa.domain.Analyzer
import pt.umaia.nutridespensa.domain.FoodCatalog
import pt.umaia.nutridespensa.domain.Status
import pt.umaia.nutridespensa.domain.Suggestion
import pt.umaia.nutridespensa.domain.SuggestionType
import pt.umaia.nutridespensa.ui.AppTopBar
import pt.umaia.nutridespensa.ui.Disclaimer
import pt.umaia.nutridespensa.ui.EmptyState
import pt.umaia.nutridespensa.ui.ProgressRow
import pt.umaia.nutridespensa.ui.StatusColors
import pt.umaia.nutridespensa.ui.SuggestionSession
import pt.umaia.nutridespensa.ui.Tag
import pt.umaia.nutridespensa.ui.fmt
import pt.umaia.nutridespensa.ui.fmtUnit

/** 10 Análise — o que falta e o que excede as metas (cor + texto). */
@Composable
fun AnalysisScreen(
    diet: Diet,
    targets: Targets,
    catalog: FoodCatalog,
    onBack: () -> Unit,
    onSuggestions: () -> Unit,
    onCompare: () -> Unit,
) {
    var expanded by remember { mutableStateOf<Nutrient?>(null) }
    val checks = Analyzer.analyze(catalog.totals(diet), targets)
    val problems = checks.count { it.status != Status.OK }

    Column(Modifier.fillMaxSize()) {
        AppTopBar("Análise do dia", onBack = onBack)
        if (diet.isEmpty) {
            EmptyState("O dia está vazio. Adiciona alimentos antes de analisar.") { Button(onClick = onBack) { Text("Voltar ao dia") } }
            return@Column
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Text(diet.name, style = MaterialTheme.typography.titleMedium)
            checks.forEach { c ->
                val gapAbs = kotlin.math.abs(c.gap)
                val statusText = when (c.status) {
                    Status.MISSING -> "Falta ${fmtUnit(gapAbs, c.nutrient.unit)}"
                    Status.EXCESS -> "Excede ${fmtUnit(gapAbs, c.nutrient.unit)}"
                    Status.OK -> "OK"
                }
                Column(Modifier.clickable { expanded = if (expanded == c.nutrient) null else c.nutrient }) {
                    ProgressRow(
                        label = c.nutrient.label + when (c.nutrient) { Nutrient.FIBER -> " (mín.)"; Nutrient.SALT -> " (máx.)"; else -> "" },
                        value = c.value, target = c.target, unit = c.nutrient.unit, status = c.status, statusText = statusText,
                    )
                    if (expanded == c.nutrient) {
                        val top = Analyzer.contributors(diet, catalog, c.nutrient)
                        Column(Modifier.padding(start = 12.dp, bottom = 8.dp)) {
                            Text("Quem mais contribui:", style = MaterialTheme.typography.labelMedium)
                            if (top.isEmpty()) Text("Nenhum alimento.", style = MaterialTheme.typography.bodySmall)
                            top.forEach { (item, v) ->
                                Text("• ${item.name} (${fmt(item.grams, 0)} g): ${fmtUnit(v, c.nutrient.unit)} ${c.nutrient.unit}",
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
            Text("Toca num nutriente para ver que alimentos mais contribuem.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp))
            Disclaimer()
        }
        if (problems == 0) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Este dia cumpre as tuas metas.", color = StatusColors.ok, fontWeight = FontWeight.SemiBold)
                Button(onClick = onCompare, modifier = Modifier.fillMaxWidth()) { Text("Guardar dieta") }
            }
        } else {
            Button(onClick = onSuggestions, modifier = Modifier.fillMaxWidth().padding(16.dp)) { Text("Ver sugestões") }
        }
    }
}

/** 11 Sugestão — adicionar, remover ou substituir um alimento (regras simples no telemóvel). */
@Composable
fun SuggestionsScreen(
    session: SuggestionSession,
    suggestions: List<Suggestion>,
    targets: Targets,
    catalog: FoodCatalog,
    onBack: () -> Unit,
    onApply: (Suggestion) -> Unit,
    onIgnore: (Suggestion) -> Unit,
    onCompare: () -> Unit,
    onOpenDay: () -> Unit,
) {
    val checks = Analyzer.analyze(catalog.totals(session.working), targets)
    Column(Modifier.fillMaxSize()) {
        AppTopBar("Sugestões", onBack = onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val alerts = checks.filter { it.status != Status.OK && it.nutrient != Nutrient.KCAL }
            if (alerts.isNotEmpty()) Text(alerts.joinToString(" · ") { alertText(it) }, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (session.hasChanges) Text("${session.changes.size} ${if (session.changes.size == 1) "alteração aplicada" else "alterações aplicadas"} (ainda não guardadas).",
                color = StatusColors.ok, style = MaterialTheme.typography.bodySmall)

            if (suggestions.isEmpty()) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (checks.all { it.status == Status.OK }) Text("Este dia cumpre as tuas metas.", color = StatusColors.ok)
                        else {
                            Text("Não encontrei alternativa na despensa.")
                            Text("Procura na tabela INSA ao montar o dia, ou lê o rótulo de um produto novo.", style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(onClick = onOpenDay) { Text("Procurar na tabela INSA") }
                        }
                    }
                }
            }
            suggestions.forEach { s ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Tag(
                            s.type.label,
                            when (s.type) { SuggestionType.ADD -> StatusColors.ok; SuggestionType.REPLACE -> MaterialTheme.colorScheme.primary; SuggestionType.REMOVE -> StatusColors.excess },
                        )
                        Text(s.title, style = MaterialTheme.typography.titleMedium)
                        Text("${s.originLabel} · ${s.effect}", style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { onApply(s) }) { Text("Aplicar") }
                            TextButton(onClick = { onIgnore(s) }) { Text("Ignorar") }
                        }
                    }
                }
            }
            Disclaimer()
        }
        Button(onClick = onCompare, modifier = Modifier.fillMaxWidth().padding(16.dp)) { Text("Comparar antes / depois") }
    }
}

/** 12 Antes / depois — efeito das sugestões aplicadas; guardar ou desfazer. */
@Composable
fun CompareScreen(
    session: SuggestionSession,
    targets: Targets,
    catalog: FoodCatalog,
    onBack: () -> Unit,
    onUndo: () -> Unit,
    onSave: () -> Unit,
    onShoppingList: () -> Unit,
    onDone: () -> Unit,
) {
    var saved by remember { mutableStateOf(false) }
    val before = catalog.totals(session.original)
    val after = catalog.totals(session.working)
    val afterChecks = Analyzer.analyze(after, targets).associateBy { it.nutrient }
    val beforeChecks = Analyzer.analyze(before, targets).associateBy { it.nutrient }
    val rows = listOf(Nutrient.KCAL, Nutrient.PROTEIN, Nutrient.CARBS, Nutrient.FAT, Nutrient.FIBER, Nutrient.SALT, Nutrient.SUGARS)
    val showBefore = session.hasChanges

    Column(Modifier.fillMaxSize()) {
        AppTopBar("Antes / depois", onBack = onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(session.working.name, style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text("", Modifier.weight(1.2f))
                if (showBefore) Text("Antes", Modifier.weight(1f), textAlign = TextAlign.End, style = MaterialTheme.typography.labelLarge)
                Text(if (showBefore) "Depois" else "Atual", Modifier.weight(1f), textAlign = TextAlign.End, style = MaterialTheme.typography.labelLarge)
            }
            HorizontalDivider()
            rows.forEach { n ->
                val a = afterChecks[n]
                val improved = a != null && a.status == Status.OK && beforeChecks[n]?.status != Status.OK
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(n.label, Modifier.weight(1.2f))
                    if (showBefore) Text("${fmtUnit(before[n], n.unit)} ${n.unit}", Modifier.weight(1f), textAlign = TextAlign.End)
                    Text(
                        "${fmtUnit(after[n], n.unit)} ${n.unit}" + if (improved) " ✓" else "",
                        Modifier.weight(1f), textAlign = TextAlign.End,
                        color = a?.let { StatusColors.of(it.status) } ?: MaterialTheme.colorScheme.onSurface,
                        fontWeight = if (improved) FontWeight.Bold else null,
                    )
                }
            }
            if (session.hasChanges) Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Alterações", style = MaterialTheme.typography.titleSmall)
                    session.changes.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (session.hasChanges) OutlinedButton(onClick = onUndo, modifier = Modifier.weight(1f)) { Text("Desfazer alterações") }
            Button(onClick = { onSave(); saved = true }, modifier = Modifier.weight(1f)) { Text("Guardar dieta") }
        }
    }

    if (saved) AlertDialog(
        onDismissRequest = { saved = false; onDone() },
        title = { Text("Dieta guardada") },
        text = { Text("Queres gerar a lista de compras com os produtos que ainda não tens?") },
        confirmButton = { TextButton(onClick = { saved = false; onShoppingList() }) { Text("Gerar lista de compras") } },
        dismissButton = { TextButton(onClick = { saved = false; onDone() }) { Text("Agora não") } },
    )
}
