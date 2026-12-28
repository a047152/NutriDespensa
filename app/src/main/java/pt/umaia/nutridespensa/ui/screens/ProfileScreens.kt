package pt.umaia.nutridespensa.ui.screens

import pt.umaia.nutridespensa.ui.pressScale
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.LocalIndication
import kotlinx.coroutines.launch
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalFocusManager
import pt.umaia.nutridespensa.ui.nb
import pt.umaia.nutridespensa.ui.LinkButton
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import pt.umaia.nutridespensa.data.Activity
import pt.umaia.nutridespensa.data.Goal
import pt.umaia.nutridespensa.data.Profile
import pt.umaia.nutridespensa.data.Sex
import pt.umaia.nutridespensa.data.Targets
import pt.umaia.nutridespensa.domain.GoalCalculator
import pt.umaia.nutridespensa.domain.ProfileValidator
import pt.umaia.nutridespensa.ui.AppTopBar
import pt.umaia.nutridespensa.ui.Divider
import pt.umaia.nutridespensa.ui.Field
import pt.umaia.nutridespensa.ui.InfoBox
import pt.umaia.nutridespensa.ui.Pill
import pt.umaia.nutridespensa.ui.PrimaryButton
import pt.umaia.nutridespensa.ui.SectionLabel
import pt.umaia.nutridespensa.ui.StatusColors
import pt.umaia.nutridespensa.ui.TopAction
import pt.umaia.nutridespensa.ui.fmt
import pt.umaia.nutridespensa.ui.fmtInput
import pt.umaia.nutridespensa.ui.parseNum
import pt.umaia.nutridespensa.ui.onLeave
import pt.umaia.nutridespensa.ui.theme.Nd

/** 02 Perfil — o mínimo para calcular as metas. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(initial: Profile?, onBack: (() -> Unit)?, editing: Boolean = false,
    /** Há alterações por guardar? */
    onChanged: (Boolean) -> Unit = {},
    /** Na primeira vez: sair, para quem entrou com a conta errada. */
    onSignOut: (() -> Unit)? = null,
    email: String? = null,
    onNext: (Profile) -> Unit) {
    var leaving by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    var age by rememberSaveable { mutableStateOf(initial?.age?.toString() ?: "") }
    // Na primeira vez nada vem escolhido: um valor de origem passava despercebido e dava metas erradas.
    var sex by rememberSaveable { mutableStateOf(initial?.sex) }
    var height by rememberSaveable { mutableStateOf(initial?.heightCm?.let { fmtInput(it, 1) } ?: "") }
    var weight by rememberSaveable { mutableStateOf(initial?.weightKg?.let { fmtInput(it, 1) } ?: "") }
    var activity by rememberSaveable { mutableStateOf(initial?.activity) }
    var tried by rememberSaveable { mutableStateOf(false) }
    var accepted by rememberSaveable { mutableStateOf(initial != null) }
    var menuOpen by remember { mutableStateOf(false) }

    val changed = age != (initial?.age?.toString() ?: "") || sex != initial?.sex || activity != initial?.activity ||
        height != (initial?.heightCm?.let { fmtInput(it, 1) } ?: "") || weight != (initial?.weightKg?.let { fmtInput(it, 1) } ?: "")
    LaunchedEffect(changed) { onChanged(changed) }

    val ageN = age.toIntOrNull()
    // Cada erro só aparece depois de sair do campo, ou ao tocar em “Seguinte”.
    var ageLeft by rememberSaveable { mutableStateOf(false) }
    var heightLeft by rememberSaveable { mutableStateOf(false) }
    var weightLeft by rememberSaveable { mutableStateOf(false) }
    // Ao tocar em “Seguinte” com algo em falta, vai ao primeiro campo por preencher.
    val scope = rememberCoroutineScope()
    val (ageFocus, heightFocus, weightFocus) = remember { List(3) { FocusRequester() } }
    val (sexView, activityView, acceptView) = remember { List(3) { BringIntoViewRequester() } }
    fun goToFirstMissing() {
        fun show(v: BringIntoViewRequester) { focusManager.clearFocus(); scope.launch { v.bringIntoView() } }
        when {
            ProfileValidator.ageError(ageN) != null -> ageFocus.requestFocus()
            sex == null -> show(sexView)
            ProfileValidator.heightError(parseNum(height)) != null -> heightFocus.requestFocus()
            ProfileValidator.weightError(parseNum(weight)) != null -> weightFocus.requestFocus()
            activity == null -> show(activityView)
            else -> show(acceptView)
        }
    }
    val valid = ProfileValidator.validate(ageN, parseNum(height), parseNum(weight)) == null && sex != null && activity != null

    Column(Modifier.fillMaxSize()) {
        AppTopBar("Perfil", onBack = onBack) {
            if (!editing) TopAction("1 de 2")
            if (onSignOut != null) TopAction("Terminar sessão") { leaving = true }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Usamos estes dados só para calcular as tuas metas.", style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
            Field("Idade (anos)", age, { age = it.filter(Char::isDigit).take(3) }, keyboardType = KeyboardType.Number,
                error = if (ageLeft) ProfileValidator.ageError(ageN) else null, modifier = Modifier.onLeave { ageLeft = true }, focus = ageFocus)
            Column(Modifier.bringIntoViewRequester(sexView), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Sexo", style = MaterialTheme.typography.labelSmall, color = Nd.Label)
                Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill("Feminino", sex == Sex.FEMALE) { sex = Sex.FEMALE }
                    Pill("Masculino", sex == Sex.MALE) { sex = Sex.MALE }
                }
                if (tried && sex == null) ChooseNote()
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field("Altura (cm)", height, { height = it }, keyboardType = KeyboardType.Decimal,
                    error = if (heightLeft) ProfileValidator.heightError(parseNum(height)) else null,
                    modifier = Modifier.weight(1f).onLeave { heightLeft = true }, focus = heightFocus)
                Field("Peso (kg)", weight, { weight = it }, keyboardType = KeyboardType.Decimal, onDone = { focusManager.clearFocus() },
                    error = if (weightLeft) ProfileValidator.weightError(parseNum(weight)) else null,
                    modifier = Modifier.weight(1f).onLeave { weightLeft = true }, focus = weightFocus)
            }
            Column(Modifier.bringIntoViewRequester(activityView), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Nível de atividade", style = MaterialTheme.typography.labelSmall, color = Nd.Label)
                ExposedDropdownMenuBox(expanded = menuOpen, onExpandedChange = { menuOpen = it }) {
                    OutlinedTextField(
                        value = activity?.label ?: "Escolher", onValueChange = {}, readOnly = true, singleLine = true,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(menuOpen) },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = Nd.Ink),
                        shape = RoundedCornerShape(8.dp),
                        colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Nd.Border, focusedBorderColor = Nd.Green),
                        modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                    )
                    ExposedDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        Activity.entries.forEach { a ->
                            DropdownMenuItem(text = { Text(a.label) }, onClick = { activity = a; menuOpen = false })
                        }
                    }
                }
                if (tried && activity == null) ChooseNote()
            }
            InfoBox(Modifier.bringIntoViewRequester(acceptView).clip(RoundedCornerShape(10.dp)).toggleable(accepted, role = Role.Checkbox) { accepted = it }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = accepted, onCheckedChange = null, modifier = Modifier.size(48.dp),
                        colors = CheckboxDefaults.colors(checkedColor = Nd.Green, uncheckedColor = Nd.Label),
                    )
                    Text(
                        "Sou adulto e saudável. Percebo que a app dá informação geral e não aconselhamento clínico.",
                        style = MaterialTheme.typography.bodySmall, color = Nd.Text,
                    )
                }
                if (tried && !accepted) Text("Marca esta caixa para continuares.", style = MaterialTheme.typography.labelSmall, color = Nd.Red)
            }
        }
        PrimaryButton(
            if (editing) "Guardar alterações" else "Seguinte",
            onClick = {
                if (valid && accepted) onNext(Profile(ageN!!, sex!!, parseNum(height)!!, parseNum(weight)!!, activity!!))
                else { tried = true; ageLeft = true; heightLeft = true; weightLeft = true; goToFirstMissing() }
            },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        )
    }
    if (leaving && onSignOut != null) AlertDialog(
        onDismissRequest = { leaving = false },
        title = { Text("Terminar sessão?") },
        text = { Text((if (email != null) "Entraste com $email. " else "") + "O que escreveste aqui não fica guardado.") },
        confirmButton = { TextButton(onClick = { leaving = false; onSignOut() }) { Text("Terminar") } },
        dismissButton = { TextButton(onClick = { leaving = false }) { Text("Cancelar") } },
    )
}

@Composable
private fun ChooseNote() = Text("Escolhe uma opção.", style = MaterialTheme.typography.labelSmall, color = Nd.Red)

/** 03 Objetivo e metas — metas calculadas (Mifflin-St Jeor) e editáveis. */
@Composable
fun GoalsScreen(
    profile: Profile,
    initialGoal: Goal?,
    initialTargets: Targets?,
    onBack: () -> Unit,
    editing: Boolean = false,
    /** Há alterações por guardar? */
    onChanged: (Boolean) -> Unit = {},
    onSave: (Goal, Targets) -> Unit,
) {
    var goal by rememberSaveable { mutableStateOf(initialGoal ?: Goal.MAINTAIN) }
    fun texts(t: Targets) = t.toMap().mapValues { fmtInput(it.value, 1) }
    val firstGoal = initialGoal ?: Goal.MAINTAIN
    val start = texts(initialTargets ?: GoalCalculator.targets(profile, firstGoal))
    val fields = rememberSaveable { mutableStateOf(start) }
    val changed = goal != firstGoal || fields.value != start
    LaunchedEffect(changed) { onChanged(changed) }
    // Trocar de objetivo refaz as metas: se houver números escritos à mão, pergunta primeiro.
    var switchingTo by rememberSaveable { mutableStateOf<Goal?>(null) }
    var editingKey by rememberSaveable { mutableStateOf<String?>(null) }

    // Muda a cada pedido, para o campo voltar a receber o teclado mesmo que já estivesse aberto.
    var focusAsk by remember { mutableIntStateOf(0) }

    fun recalc(g: Goal) {
        goal = g
        editingKey = null
        fields.value = texts(GoalCalculator.targets(profile, g))
    }
    fun choose(g: Goal) {
        if (g == goal) return
        if (fields.value != texts(GoalCalculator.targets(profile, goal))) switchingTo = g else recalc(g)
    }

    // (chave, nome, unidade)
    val rows = listOf(
        listOf("kcal", "Energia", "kcal"),
        listOf("protein", "Proteína", "g"),
        listOf("carbs", "Carboidratos", "g"),
        listOf("fat", "Gordura", "g"),
        listOf("fiber", "Fibra (mín.)", "g"),
        listOf("salt", "Sal (máx.)", "g"),
    )
    val parsed = fields.value.mapValues { parseNum(it.value) }

    Column(Modifier.fillMaxSize()) {
        AppTopBar("Metas", onBack = onBack) { if (!editing) TopAction("2 de 2") }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SectionLabel("Qual é o teu objetivo?")
            Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Goal.entries.forEach { g ->
                    val selected = g == goal
                    val source = remember { MutableInteractionSource() }
                    Box(
                        Modifier.weight(1f).pressScale(source).heightIn(min = 60.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) Nd.GreenSoft else Color.White)
                            .border(1.dp, if (selected) Nd.Green else Nd.Border, RoundedCornerShape(10.dp))
                            .selectable(selected, source, LocalIndication.current, role = Role.RadioButton) { choose(g) }
                            .padding(8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            g.label, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall,
                            color = if (selected) Nd.GreenDark else Nd.Text,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
            val computed = texts(GoalCalculator.targets(profile, goal))
            val calculated = fields.value == computed
            // “Comes o mesmo que gastas” só é verdade enquanto a energia for a calculada.
            if (fields.value["kcal"] == computed["kcal"]) Text(goal.description.nb(), style = MaterialTheme.typography.bodySmall, color = Nd.Muted)

            SectionLabel(if (calculated) "Metas diárias (calculadas, podes editar)" else "Metas diárias (podes editar)", Modifier.padding(top = 6.dp))
            rows.forEach { (key, label, unit) ->
                val v = parsed[key]
                val invalid = v == null || v <= 0
                val range = GoalCalculator.reasonable[key]
                val warn = v != null && range != null && v !in range
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(onClickLabel = "Editar") { editingKey = key },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(label, style = MaterialTheme.typography.bodyMedium, color = Nd.Text, modifier = Modifier.weight(1f))
                    if (editingKey == key) {
                        // Abre já com o teclado e o número selecionado: escrever substitui-o.
                        val focus = remember(key) { FocusRequester() }
                        var input by remember(key) { mutableStateOf((fields.value[key] ?: "").let { TextFieldValue(it, TextRange(0, it.length)) }) }
                        LaunchedEffect(key, focusAsk) { focus.requestFocus() }
                        OutlinedTextField(
                            value = input,
                            onValueChange = { nv -> input = nv; fields.value = fields.value + (key to nv.text) },
                            singleLine = true,
                            suffix = { Text(unit) },
                            isError = invalid,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { if (!invalid) editingKey = null }),
                            textStyle = MaterialTheme.typography.bodyMedium,
                            shape = RoundedCornerShape(8.dp),
                            colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Nd.Border, focusedBorderColor = Nd.Green),
                            modifier = Modifier.width(130.dp).focusRequester(focus),
                        )
                    } else {
                        Text(
                            "${v?.let { fmt(it, if (it >= 10) 0 else 1) } ?: "?"} $unit".nb(),
                            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = Nd.Ink,
                        )
                        Icon(Icons.Filled.Edit, null, Modifier.padding(start = 10.dp).size(18.dp), tint = Nd.Muted)
                    }
                }
                if (invalid) Text("Escreve um número maior do que 0.", Modifier.padding(bottom = 6.dp), style = MaterialTheme.typography.labelSmall, color = Nd.Red)
                else if (warn) Text(
                    "Fora do intervalo habitual (${fmt(range.start, 0)}–${fmt(range.endInclusive, 0)} $unit). Podes guardar na mesma.",
                    color = StatusColors.warning, style = MaterialTheme.typography.bodySmall,
                )
                Divider()
            }
            val (kcal, protein, carbs, fat) = listOf("kcal", "protein", "carbs", "fat").map { parsed[it] }
            if (kcal != null && protein != null && carbs != null && fat != null) GoalCalculator.energyMismatch(kcal, protein, carbs, fat)?.let {
                Text("A proteína, os carboidratos e a gordura dão cerca de ${fmt(it, 0)} kcal, ${if (it > kcal) "mais" else "menos"} do que a meta de energia. Podes guardar na mesma.",
                    color = StatusColors.warning, style = MaterialTheme.typography.bodySmall)
            }
            if (!calculated)
                LinkButton("Repor valores calculados", { recalc(goal) }, contentPadding = PaddingValues(vertical = 8.dp))
            Text(
                "Gastas cerca de ${fmt(GoalCalculator.tdee(profile), 0)} kcal por dia, pelo teu perfil (fórmula de Mifflin-St Jeor).".nb(),
                style = MaterialTheme.typography.bodySmall, color = Nd.Muted,
            )
        }
        PrimaryButton(
            if (editing) "Guardar alterações" else "Guardar e começar",
            onClick = {
                // Com uma meta errada, abre-a em vez de guardar.
                rows.firstOrNull { (key) -> parsed[key].let { it == null || it <= 0 } }?.let { (key) -> editingKey = key; focusAsk++; return@PrimaryButton }
                onSave(goal, Targets(parsed["kcal"]!!, parsed["protein"]!!, parsed["carbs"]!!, parsed["fat"]!!, parsed["fiber"]!!, parsed["salt"]!!))
            },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        )
    }
    switchingTo?.let { g ->
        AlertDialog(
            onDismissRequest = { switchingTo = null },
            title = { Text("Refazer as metas?") },
            text = { Text("As metas que tens agora são trocadas pelas calculadas para “${g.label}”.") },
            confirmButton = { TextButton(onClick = { switchingTo = null; recalc(g) }) { Text("Refazer") } },
            dismissButton = { TextButton(onClick = { switchingTo = null }) { Text("Cancelar") } },
        )
    }
}
