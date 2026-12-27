package pt.umaia.nutridespensa.ui.screens

import pt.umaia.nutridespensa.ui.MessageText
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import pt.umaia.nutridespensa.ui.Divider
import pt.umaia.nutridespensa.ui.InfoBox
import pt.umaia.nutridespensa.ui.PrimaryButton
import pt.umaia.nutridespensa.ui.SecondaryButton
import pt.umaia.nutridespensa.ui.theme.Nd
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import pt.umaia.nutridespensa.data.Diet
import pt.umaia.nutridespensa.data.Nutrient
import pt.umaia.nutridespensa.data.Targets
import pt.umaia.nutridespensa.domain.Analyzer
import pt.umaia.nutridespensa.domain.alerts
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
import pt.umaia.nutridespensa.ui.WarnBox
import pt.umaia.nutridespensa.ui.WarnText
import pt.umaia.nutridespensa.ui.fmt
import pt.umaia.nutridespensa.ui.fmtUnit

/** Aviso com os alimentos da dieta que não há em casa. Com [onClick], tem um botão com o texto [action]. */
@Composable
fun MissingBox(names: List<String>, modifier: Modifier = Modifier, action: String = "Ver substitutos", onClick: (() -> Unit)? = null) {
    if (names.isEmpty()) return
    WarnBox(modifier) {
        WarnText("Não tens em casa:", MessageText.foodNames(names) + ".")
        if (onClick != null) SecondaryButton(action, onClick, Modifier.fillMaxWidth().padding(top = 4.dp).background(Color.White, RoundedCornerShape(50)))
    }
}

/** 10 Análise — o que falta e o que excede as metas (cor + texto). */
@Composable
fun AnalysisScreen(
    diet: Diet,
    targets: Targets,
    catalog: FoodCatalog,
    suggestionCount: Int,
    onBack: () -> Unit,
    onSuggestions: () -> Unit,
    onCompare: () -> Unit,
) {
    var expanded by remember { mutableStateOf<Nutrient?>(null) }
    val checks = Analyzer.analyze(catalog.totals(diet), targets)
    val problems = checks.count { it.status != Status.OK }

    Column(Modifier.fillMaxSize()) {
        AppTopBar("Análise da dieta", onBack = onBack)
        if (diet.isEmpty) {
            EmptyState("A dieta está vazia. Adiciona alimentos antes de analisar.") { PrimaryButton("Voltar à dieta", onBack) }
            return@Column
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text(diet.name, style = MaterialTheme.typography.labelSmall, color = Nd.Label)
            MissingBox(catalog.missingNames(diet), Modifier.padding(vertical = 8.dp))
            checks.forEach { c ->
                val gapAbs = kotlin.math.abs(c.gap)
                val statusText = if (c.nutrient == Nutrient.KCAL) {
                    val d = c.value - c.target
                    (if (d < 0) "−" else "+") + fmt(kotlin.math.abs(d), 0)
                } else if (c.status == Status.MISSING) "Falta ${fmtUnit(gapAbs, c.nutrient.unit)}" else c.label
                Column(Modifier.clickable { expanded = if (expanded == c.nutrient) null else c.nutrient }) {
                    ProgressRow(
                        label = c.nutrient.label + when (c.nutrient) { Nutrient.FIBER -> " (mín.)"; Nutrient.SALT -> " (máx.)"; else -> "" },
                        value = c.value, target = c.target, unit = c.nutrient.unit, status = c.status, statusText = statusText,
                        // Energia: barra neutra e diferença em texto (−450), como no desenho.
                        barColor = if (c.nutrient == Nutrient.KCAL) Nd.Neutral else null,
                        statusColor = if (c.nutrient == Nutrient.KCAL) Nd.Ink else null,
                    )
                    if (expanded == c.nutrient) {
                        val top = Analyzer.contributors(diet, catalog, c.nutrient)
                        InfoBox(Modifier.padding(bottom = 8.dp)) {
                            Text("Quem mais contribui:", style = MaterialTheme.typography.labelMedium, color = Nd.Label)
                            if (top.isEmpty()) Text("Nenhum alimento.", style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
                            top.forEach { (item, v) ->
                                Text("• ${item.name} (${fmt(item.grams, 0)} g): ${fmtUnit(v, c.nutrient.unit)} ${c.nutrient.unit}",
                                    style = MaterialTheme.typography.bodySmall, color = Nd.Text)
                            }
                        }
                    }
                }
            }
            Text("Toca num nutriente para ver que alimentos mais contribuem.", style = MaterialTheme.typography.bodySmall,
                color = Nd.Muted, modifier = Modifier.padding(top = 12.dp))
        }
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Disclaimer()
            if (problems == 0 && suggestionCount == 0) {
                Text("Esta dieta cumpre as tuas metas.", color = Nd.GreenDark, fontWeight = FontWeight.SemiBold)
                PrimaryButton("Guardar dieta", onCompare, Modifier.fillMaxWidth())
            } else {
                PrimaryButton(when (suggestionCount) {
                    0 -> "Ver sugestões"
                    1 -> "Ver 1 sugestão"
                    else -> "Ver $suggestionCount sugestões"
                }, onSuggestions, Modifier.fillMaxWidth())
            }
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
    onSave: () -> Unit = {},
) {
    val checks = Analyzer.analyze(catalog.totals(session.working), targets)
    var choosingMeal by remember { mutableStateOf<Suggestion?>(null) }
    Column(Modifier.fillMaxSize()) {
        AppTopBar("Sugestões", onBack = onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val alerts = checks.alerts()
            if (alerts.isNotEmpty()) Text(alerts.joinToString(" · ") { alertText(it) }, style = MaterialTheme.typography.bodySmall,
                color = Nd.Muted)
            if (session.hasChanges) Text("${session.changes.size} ${if (session.changes.size == 1) "alteração aplicada (ainda não guardada)" else "alterações aplicadas (ainda não guardadas)"}.",
                color = Nd.GreenDark, style = MaterialTheme.typography.bodySmall)

            if (suggestions.isEmpty()) {
                InfoBox {
                    if (checks.all { it.status == Status.OK }) Text("Esta dieta cumpre as tuas metas.", color = Nd.GreenDark, fontWeight = FontWeight.SemiBold)
                    else {
                        Text("Não encontrei alternativa na despensa.", style = MaterialTheme.typography.titleSmall, color = Nd.Ink)
                        Text("Procura na tabela INSA ao montar a dieta, ou lê o rótulo de um produto novo.",
                            style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
                        SecondaryButton("Procurar na tabela INSA", onOpenDay, Modifier.fillMaxWidth())
                    }
                }
            }
            suggestions.forEach { s ->
                InfoBox {
                    Tag(s.type.label)
                    s.reason?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Nd.Orange) }
                    Text(s.title, style = MaterialTheme.typography.titleSmall, color = Nd.Ink, fontWeight = FontWeight.Bold)
                    val (main, rest) = s.effectParts()
                    // Verde e grande só quando corrige uma meta; ao trocar o que acabou é apenas a diferença.
                    if (s.reason == null) Text(main, style = MaterialTheme.typography.titleMedium, color = Nd.GreenDark)
                    else Text(main, style = MaterialTheme.typography.bodyMedium, color = Nd.Ink)
                    Text((listOf(s.originLabel) + rest).joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = Nd.Muted)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                        PrimaryButton("Aplicar", {
                            // Só ao adicionar é que a refeição é uma escolha; numa troca é sempre a do alimento.
                            if (s.mealIdx != null && s.result.meals.size > 1) choosingMeal = s else onApply(s)
                        }, Modifier.weight(1f))
                        SecondaryButton("Ignorar", { onIgnore(s) }, Modifier.weight(1f).background(Color.White, RoundedCornerShape(50)))
                    }
                }
            }
            // Alimentos em falta para os quais não há (ou já não há) proposta.
            val noOption = session.working.meals.flatMap { m -> m.items.filter(catalog::isMissing).map { it.name to "Não tens ${it.name} em casa · ${m.name}" } }
                .filter { (_, reason) -> suggestions.none { it.reason == reason } }.map { it.first }.distinct()
            if (noOption.isNotEmpty()) Text("Sem mais substitutos parecidos para: ${noOption.joinToString(", ")}.",
                style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
            SecondaryButton("Comparar antes / depois", onCompare, Modifier.fillMaxWidth())
            Disclaimer()
        }
        // Sempre à vista assim que há algo por guardar, sem obrigar a passar pela comparação.
        if (session.hasChanges) PrimaryButton("Guardar dieta", onSave, Modifier.fillMaxWidth().padding(16.dp))
    }
    choosingMeal?.let { s ->
        MealDialog(s, onDismiss = { choosingMeal = null }) { choosingMeal = null; onApply(s.inMeal(it)) }
    }
}

/** Pergunta em que refeição entra o alimento sugerido. Começa na que a app propõe. */
@Composable
private fun MealDialog(suggestion: Suggestion, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    var chosen by remember { mutableIntStateOf(suggestion.mealIdx ?: 0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Em que refeição?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(suggestion.title, style = MaterialTheme.typography.bodyMedium, color = Nd.Text, modifier = Modifier.padding(bottom = 8.dp))
                suggestion.result.meals.forEachIndexed { i, meal ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected = i == chosen, role = Role.RadioButton) { chosen = i },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RadioButton(selected = i == chosen, onClick = null,
                            colors = RadioButtonDefaults.colors(selectedColor = Nd.Green, unselectedColor = Nd.Label))
                        Text(meal.name, style = MaterialTheme.typography.bodyLarge, color = Nd.Ink)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(chosen) }) { Text("Adicionar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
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
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(session.working.name, style = MaterialTheme.typography.labelSmall, color = Nd.Label)
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text("", Modifier.weight(1.2f))
                if (showBefore) Text("Antes", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = Nd.Muted)
                Text(if (showBefore) "Depois" else "Atual", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = Nd.Muted)
            }
            rows.forEach { n ->
                val a = afterChecks[n]
                val b = beforeChecks[n]
                val improved = if (showBefore && a != null && b != null) Analyzer.improved(b, a) else null
                Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(n.label, Modifier.weight(1.2f), style = MaterialTheme.typography.bodyMedium, color = Nd.Text)
                    if (showBefore) Text("${fmtUnit(before[n], n.unit)} ${n.unit}", Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
                    Text(
                        buildAnnotatedString {
                            append("${fmtUnit(after[n], n.unit)} ${n.unit}")
                            if (improved != null) withStyle(SpanStyle(color = if (improved) Nd.GreenDark else Nd.Orange, fontWeight = FontWeight.Normal,
                                fontSize = MaterialTheme.typography.bodySmall.fontSize)) { append(if (improved) "  melhor" else "  pior") }
                        },
                        Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold,
                        color = if (a != null && a.status != Status.OK) Nd.Orange else if (improved == true) Nd.GreenDark else Nd.Ink,
                    )
                }
                Divider()
            }
            if (session.hasChanges) InfoBox(Modifier.padding(top = 10.dp)) {
                Text("Alterações", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = Nd.Ink)
                session.changes.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = Nd.Text) }
            }
        }
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (session.hasChanges) SecondaryButton("Desfazer alterações", onUndo, Modifier.fillMaxWidth())
            PrimaryButton("Guardar dieta", { onSave(); saved = true }, Modifier.fillMaxWidth())
        }
    }

    // Os alimentos em falta, INSA incluídos, já estão na lista: só se propõe ir vê-la, e só quando falta algum.
    val missing = catalog.missingNames(session.working)
    if (saved) AlertDialog(
        onDismissRequest = { saved = false; onDone() },
        title = { Text("Dieta guardada") },
        text = { Text(if (missing.isEmpty()) "Tens em casa tudo o que esta dieta pede." else "Ainda não tens em casa: ${MessageText.foodNames(missing)}.") },
        confirmButton = {
            if (missing.isEmpty()) TextButton(onClick = { saved = false; onDone() }) { Text("OK") }
            else TextButton(onClick = { saved = false; onShoppingList() }) { Text("Ver lista de compras") }
        },
        dismissButton = { if (missing.isNotEmpty()) TextButton(onClick = { saved = false; onDone() }) { Text("Agora não") } },
    )
}
