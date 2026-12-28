package pt.umaia.nutridespensa.ui.screens

import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.lazy.items
import pt.umaia.nutridespensa.ui.fmtGrams
import pt.umaia.nutridespensa.ui.LinkButton
import pt.umaia.nutridespensa.domain.NutrientCheck
import pt.umaia.nutridespensa.ui.uniqueKeys
import pt.umaia.nutridespensa.ui.listItem
import pt.umaia.nutridespensa.ui.fmtNutrient
import pt.umaia.nutridespensa.ui.SectionLabel
import pt.umaia.nutridespensa.ui.ExpandArrow
import pt.umaia.nutridespensa.ui.EaseOut
import pt.umaia.nutridespensa.ui.nb
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.AnimatedVisibility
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
        WarnText("Não tens em casa:", (MessageText.foodNames(names) + ".").nb())
        if (onClick != null) SecondaryButton(action, onClick, Modifier.fillMaxWidth().padding(top = 4.dp).background(Color.White, RoundedCornerShape(50)))
    }
}

/** Alimentos cujo produto foi apagado: diz que não contam, para o total não enganar. */
@Composable
fun NoValuesBox(names: List<String>, modifier: Modifier = Modifier, onChooseOther: () -> Unit) {
    if (names.isEmpty()) return
    WarnBox(modifier) {
        WarnText(if (names.size == 1) "1 alimento sem valores, não entra nas contas:" else "${names.size} alimentos sem valores, não entram nas contas:",
            (MessageText.foodNames(names) + ".").nb())
        SecondaryButton("Escolher outro", onChooseOther, Modifier.fillMaxWidth().padding(top = 4.dp).background(Color.White, RoundedCornerShape(50)))
    }
}

/** “Falta 119 g”, “Faltam 2 645 kcal”, “150 kcal a mais”, “OK” ou “Excede”. */
private fun statusText(c: NutrientCheck): String {
    val amount = fmt(c.shownGap, 0)
    return when {
        c.nutrient == Nutrient.KCAL -> if (amount == "0") "OK" else if (c.gap > 0) "Faltam $amount kcal" else "$amount kcal a mais"
        c.status == Status.MISSING -> "Falta ${fmtUnit(c.shownGap, c.nutrient.unit)} ${c.nutrient.unit}"
        else -> c.label
    }.nb()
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
    onChooseOther: () -> Unit = {},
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
            NoValuesBox(catalog.withoutValues(diet), Modifier.padding(top = 8.dp), onChooseOther)
            MissingBox(catalog.missingNames(diet), Modifier.padding(vertical = 8.dp))
            checks.forEach { c ->
                Expandable(c.nutrient, expanded, { expanded = it }, diet, catalog) { open ->
                    ProgressRow(
                        label = c.nutrient.label + when (c.nutrient) { Nutrient.FIBER -> " (mín.)"; Nutrient.SALT -> " (máx.)"; else -> "" },
                        value = c.value, target = c.target, unit = c.nutrient.unit, status = c.status, statusText = statusText(c),
                        // Energia: barra neutra e diferença em texto, como no desenho. A mais, fica laranja como no Início.
                        barColor = if (c.nutrient == Nutrient.KCAL && c.status != Status.EXCESS) Nd.Neutral else null,
                        statusColor = if (c.nutrient == Nutrient.KCAL && c.status != Status.EXCESS) Nd.Ink else null,
                        expanded = open,
                    )
                }
            }
            SectionLabel("Sem meta, só para saberes", Modifier.padding(top = 14.dp, bottom = 2.dp))
            val totals = catalog.totals(diet)
            listOf(Nutrient.SUGARS, Nutrient.SATURATES).forEach { n ->
                Expandable(n, expanded, { expanded = it }, diet, catalog) { open ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(n.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = Nd.Ink)
                        Text(fmtNutrient(n, totals[n]).nb(), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Nd.Ink)
                        ExpandArrow(open)
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Disclaimer()
            if (problems == 0 && suggestionCount == 0) {
                Text("Esta dieta cumpre as tuas metas.", color = Nd.GreenDark, fontWeight = FontWeight.SemiBold)
                // A dieta já está guardada: aqui só se volta a ela.
                PrimaryButton("Concluir", onBack, Modifier.fillMaxWidth())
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

/** Linha de um nutriente que se abre para mostrar os alimentos que mais contribuem. */
@Composable
private fun Expandable(n: Nutrient, expanded: Nutrient?, onExpand: (Nutrient?) -> Unit, diet: Diet, catalog: FoodCatalog, row: @Composable (open: Boolean) -> Unit) {
    val open = expanded == n
    Column(Modifier.clickable(onClickLabel = if (open) "Fechar" else "Ver os alimentos que mais contribuem") { onExpand(if (open) null else n) }
        .semantics { stateDescription = if (open) "Aberto" else "Fechado" }) {
        row(open)
        AnimatedVisibility(open, enter = expandVertically(tween(200, easing = EaseOut)) + fadeIn(tween(200)),
            exit = shrinkVertically(tween(150, easing = EaseOut)) + fadeOut(tween(100))) {
            val top = Analyzer.contributors(diet, catalog, n)
            InfoBox(Modifier.padding(bottom = 8.dp)) {
                Text("O que mais contribui:", style = MaterialTheme.typography.labelMedium, color = Nd.Label)
                if (top.isEmpty()) Text("Nenhum alimento.", style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
                top.forEach { (item, v) ->
                    Text("• ${catalog.listName(item)} (${fmtGrams(item.grams)} ${catalog.unit(item)}): ${fmtUnit(v, n.unit)} ${n.unit}".nb(),
                        style = MaterialTheme.typography.bodySmall, color = Nd.Text)
                }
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
    onRestoreIgnored: () -> Unit = {},
) {
    val checks = Analyzer.analyze(catalog.totals(session.working), targets)
    var choosingMeal by remember { mutableStateOf<Suggestion?>(null) }
    Column(Modifier.fillMaxSize()) {
        AppTopBar("Sugestões", onBack = onBack)
        val keys = uniqueKeys(suggestions.map { it.key })
        LazyColumn(
            Modifier.weight(1f), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val alerts = checks.alerts()
            if (alerts.isNotEmpty()) item(key = "alertas") { Column(Modifier.listItem(this)) {
                alerts.forEach { Text(alertText(it).nb(), style = MaterialTheme.typography.bodySmall, color = Nd.Muted) }
            } }
            if (session.hasChanges) item(key = "mudancas") { Text("${session.changes.size} ${if (session.changes.size == 1) "alteração aplicada (ainda não guardada)" else "alterações aplicadas (ainda não guardadas)"}.",
                color = Nd.GreenDark, style = MaterialTheme.typography.bodySmall, modifier = Modifier.listItem(this)) }

            if (suggestions.isEmpty()) item(key = "vazio") {
                InfoBox(Modifier.listItem(this)) {
                    if (checks.all { it.status == Status.OK }) Text("Esta dieta cumpre as tuas metas.", color = Nd.GreenDark, fontWeight = FontWeight.SemiBold)
                    else {
                        Text(if (session.ignored.isEmpty()) "Não há sugestões para esta dieta." else "Não há mais sugestões.", style = MaterialTheme.typography.titleSmall, color = Nd.Ink)
                        Text("Procura na tabela INSA, ou lê o rótulo de um produto novo.",
                            style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
                        SecondaryButton("Procurar na tabela INSA", onOpenDay, Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(50)))
                    }
                    if (session.ignored.isNotEmpty())
                        SecondaryButton("Rever as ignoradas", onRestoreIgnored, Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(50)))
                }
            }
            // Ao aplicar ou ignorar, o cartão desvanece e os outros sobem para o lugar dele.
            // São duas ajudas diferentes: trocar o que não há em casa e chegar às metas.
            val (absent, forGoals) = suggestions.withIndex().partition { it.value.missingIn != null }
            listOf("Não tens em casa" to absent, "Para chegares às metas" to forGoals).forEach { (title, group) ->
              if (group.isNotEmpty()) item(key = "grupo-$title") { SectionLabel(title, Modifier.listItem(this).semantics { heading() }) }
              items(group, key = { keys[it.index] }) { (_, s) ->
                InfoBox(Modifier.listItem(this)) {
                    Tag(s.type.label)
                    s.missingIn?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Nd.Muted) }
                    Text(s.title.nb(), style = MaterialTheme.typography.titleSmall, color = Nd.Ink, fontWeight = FontWeight.Bold)
                    val (main, rest) = s.effectParts()
                    // Verde e grande só quando corrige uma meta; ao trocar o que acabou é apenas a diferença.
                    if (s.reason == null) Text(main.nb(), style = MaterialTheme.typography.titleMedium, color = Nd.GreenDark)
                    else Text(main.nb(), style = MaterialTheme.typography.bodyMedium, color = Nd.Ink)
                    Text((listOf(s.originLabel) + rest).joinToString(" · ").nb(), style = MaterialTheme.typography.labelSmall, color = Nd.Muted)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                        // O verde cheio fica para “Guardar dieta”, que é o passo final.
                        SecondaryButton("Aplicar", {
                            // Só ao adicionar é que a refeição é uma escolha; numa troca é sempre a do alimento.
                            if (s.mealIdx != null && s.result.meals.size > 1) choosingMeal = s else onApply(s)
                        }, Modifier.weight(1f).background(Color.White, RoundedCornerShape(50)))
                        LinkButton("Ignorar", { onIgnore(s) }, Modifier.weight(1f).heightIn(min = 48.dp))
                    }
                }
              }
            }
            // Alimentos em falta para os quais não há (ou já não há) proposta.
            val noOption = session.working.meals.flatMap { m -> m.items.filter { i ->
                catalog.isMissing(i) && (i.origin to i.refId) !in session.chosen && suggestions.none { it.replacedId == i.refId } }.map { catalog.listName(it) to "Não tens ${catalog.listName(it)} em casa · ${m.name}" } }
                .filter { (_, reason) -> suggestions.none { it.reason == reason } }.map { it.first }.distinct()
            if (noOption.isNotEmpty()) item(key = "sem") { Text("Sem mais substitutos parecidos para: ${MessageText.foodNames(noOption)}.".nb(),
                style = MaterialTheme.typography.bodySmall, color = Nd.Muted, modifier = Modifier.listItem(this)) }
            item(key = "fim") {
                Column(Modifier.listItem(this), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton("Comparar antes / depois", onCompare, Modifier.fillMaxWidth())
                    Disclaimer()
                }
            }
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
                Text(suggestion.title.nb(), style = MaterialTheme.typography.bodyMedium, color = Nd.Text, modifier = Modifier.padding(bottom = 8.dp))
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
) {
    val before = catalog.totals(session.original)
    val after = catalog.totals(session.working)
    val afterChecks = Analyzer.analyze(after, targets).associateBy { it.nutrient }
    val beforeChecks = Analyzer.analyze(before, targets).associateBy { it.nutrient }
    val rows = listOf(Nutrient.KCAL, Nutrient.PROTEIN, Nutrient.CARBS, Nutrient.FAT, Nutrient.FIBER, Nutrient.SALT, Nutrient.SUGARS, Nutrient.SATURATES)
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
                    if (showBefore) Text("${fmtUnit(before[n], n.unit)} ${n.unit}".nb(), Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
                    Column(Modifier.weight(1f)) {
                        Text("${fmtUnit(after[n], n.unit)} ${n.unit}".nb(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold,
                            color = if (a != null && a.status != Status.OK) Nd.Orange else if (improved == true) Nd.GreenDark else Nd.Ink)
                        // Em palavras, para não depender só da cor.
                        val state = when (a?.status) { Status.MISSING -> "falta"; Status.EXCESS -> "excede"; else -> null }
                        val note = listOfNotNull(state, improved?.let { if (it) "melhor" else "pior" }).joinToString(" · ").replaceFirstChar { it.uppercase() }
                        if (note.isNotEmpty()) Text(note, style = MaterialTheme.typography.labelSmall,
                            color = if (improved == true) Nd.GreenDark else Nd.Orange)
                    }
                }
                Divider()
            }
            if (session.hasChanges) InfoBox(Modifier.padding(top = 10.dp)) {
                Text("Alterações", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = Nd.Ink)
                session.changes.forEach { Text(it.nb(), style = MaterialTheme.typography.bodySmall, color = Nd.Text) }
            }
        }
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (session.hasChanges) SecondaryButton("Desfazer alterações", onUndo, Modifier.fillMaxWidth())
            // Sem alterações não há nada para guardar.
            if (session.hasChanges) PrimaryButton("Guardar dieta", onSave, Modifier.fillMaxWidth())
            else PrimaryButton("Concluir", onBack, Modifier.fillMaxWidth())
        }
    }
}

/**
 * Depois de guardar as sugestões, quando falta algum alimento em casa. Os alimentos em falta, INSA incluídos,
 * já estão na lista de compras: só se propõe ir vê-la.
 */
@Composable
fun DietSavedDialog(missing: List<String>, onShoppingList: () -> Unit, onDone: () -> Unit) = AlertDialog(
    onDismissRequest = onDone,
    title = { Text("Dieta guardada") },
    text = { Text("Ainda não tens em casa: ${MessageText.foodNames(missing)}.") },
    confirmButton = { TextButton(onClick = onShoppingList) { Text("Ver lista de compras") } },
    dismissButton = { TextButton(onClick = onDone) { Text("Agora não") } },
)
