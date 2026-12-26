package pt.umaia.nutridespensa.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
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
fun ProfileScreen(initial: Profile?, onBack: (() -> Unit)?, editing: Boolean = false, onNext: (Profile) -> Unit) {
    var age by remember { mutableStateOf(initial?.age?.toString() ?: "") }
    var sex by remember { mutableStateOf(initial?.sex ?: Sex.FEMALE) }
    var height by remember { mutableStateOf(initial?.heightCm?.let { fmtInput(it, 1) } ?: "") }
    var weight by remember { mutableStateOf(initial?.weightKg?.let { fmtInput(it, 1) } ?: "") }
    var activity by remember { mutableStateOf(initial?.activity ?: Activity.LIGHT) }
    var accepted by remember { mutableStateOf(initial != null) }
    var menuOpen by remember { mutableStateOf(false) }

    val ageN = age.toIntOrNull()
    // Cada erro só aparece depois de sair do campo, ou ao tocar em «Seguinte».
    var ageLeft by remember { mutableStateOf(false) }
    var heightLeft by remember { mutableStateOf(false) }
    var weightLeft by remember { mutableStateOf(false) }
    val valid = ProfileValidator.validate(ageN, parseNum(height), parseNum(weight)) == null

    Column(Modifier.fillMaxSize()) {
        AppTopBar("Perfil", onBack = onBack) { if (!editing) TopAction("1 de 2") }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Field("Idade", age, { age = it.filter(Char::isDigit).take(3) }, keyboardType = KeyboardType.Number,
                error = if (ageLeft) ProfileValidator.ageError(ageN) else null, modifier = Modifier.onLeave { ageLeft = true })
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Sexo", style = MaterialTheme.typography.labelSmall, color = Nd.Label)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill("Feminino", sex == Sex.FEMALE) { sex = Sex.FEMALE }
                    Pill("Masculino", sex == Sex.MALE) { sex = Sex.MALE }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field("Altura (cm)", height, { height = it }, keyboardType = KeyboardType.Decimal,
                    error = if (heightLeft) ProfileValidator.heightError(parseNum(height)) else null,
                    modifier = Modifier.weight(1f).onLeave { heightLeft = true })
                Field("Peso (kg)", weight, { weight = it }, keyboardType = KeyboardType.Decimal,
                    error = if (weightLeft) ProfileValidator.weightError(parseNum(weight)) else null,
                    modifier = Modifier.weight(1f).onLeave { weightLeft = true })
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Nível de atividade", style = MaterialTheme.typography.labelSmall, color = Nd.Label)
                ExposedDropdownMenuBox(expanded = menuOpen, onExpandedChange = { menuOpen = it }) {
                    OutlinedTextField(
                        value = activity.label, onValueChange = {}, readOnly = true, singleLine = true,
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
            }
            InfoBox(onClick = { accepted = !accepted }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = accepted, onCheckedChange = { accepted = it },
                        colors = CheckboxDefaults.colors(checkedColor = Nd.Green, uncheckedColor = Nd.Label),
                    )
                    Text(
                        "Sou adulto e saudável. Percebo que a app dá informação geral e não aconselhamento clínico.",
                        style = MaterialTheme.typography.bodySmall, color = Nd.Text,
                    )
                }
            }
        }
        PrimaryButton(
            "Seguinte",
            onClick = {
                if (valid) onNext(Profile(ageN!!, sex, parseNum(height)!!, parseNum(weight)!!, activity))
                else { ageLeft = true; heightLeft = true; weightLeft = true }
            },
            enabled = accepted,
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        )
    }
}

/** 03 Objetivo e metas — metas calculadas (Mifflin-St Jeor) e editáveis. */
@Composable
fun GoalsScreen(
    profile: Profile,
    initialGoal: Goal?,
    initialTargets: Targets?,
    onBack: () -> Unit,
    editing: Boolean = false,
    onSave: (Goal, Targets) -> Unit,
) {
    var goal by remember { mutableStateOf(initialGoal ?: Goal.MAINTAIN) }
    val start = initialTargets ?: GoalCalculator.targets(profile, goal)
    val fields = remember { mutableStateOf(start.toMap().mapValues { fmtInput(it.value, 1) }) }
    var editingKey by remember { mutableStateOf<String?>(null) }

    fun recalc(g: Goal) {
        goal = g
        editingKey = null
        fields.value = GoalCalculator.targets(profile, g).toMap().mapValues { fmtInput(it.value, 1) }
    }

    // (chave, nome, prefixo, unidade)
    val rows = listOf(
        listOf("kcal", "Energia", "", "kcal"),
        listOf("protein", "Proteína", "", "g"),
        listOf("carbs", "Carboidratos", "", "g"),
        listOf("fat", "Gordura", "", "g"),
        listOf("fiber", "Fibra", "≥ ", "g"),
        listOf("salt", "Sal", "≤ ", "g"),
    )
    val parsed = fields.value.mapValues { parseNum(it.value) }
    val allValid = parsed.values.all { it != null && it > 0 }

    Column(Modifier.fillMaxSize()) {
        AppTopBar("Objetivo e metas", onBack = onBack) { if (!editing) TopAction("2 de 2") }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SectionLabel("Qual é o teu objetivo?")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Goal.entries.forEach { g ->
                    val selected = g == goal
                    Box(
                        Modifier.weight(1f).heightIn(min = 60.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) Nd.GreenSoft else Nd.Box)
                            .border(2.dp, if (selected) Nd.Green else Color.Transparent, RoundedCornerShape(10.dp))
                            .clickable { recalc(g) }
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
            Text(goal.description, style = MaterialTheme.typography.bodySmall, color = Nd.Muted)

            SectionLabel("Metas diárias (calculadas, podes editar)", Modifier.padding(top = 6.dp))
            rows.forEach { (key, label, prefix, unit) ->
                val v = parsed[key]
                val range = GoalCalculator.reasonable[key]
                val warn = v != null && range != null && v !in range
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable { editingKey = key },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(label, style = MaterialTheme.typography.bodyMedium, color = Nd.Text, modifier = Modifier.weight(1f))
                    if (editingKey == key) {
                        OutlinedTextField(
                            value = fields.value[key] ?: "",
                            onValueChange = { nv -> fields.value = fields.value + (key to nv) },
                            singleLine = true,
                            suffix = { Text(unit) },
                            isError = v == null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            textStyle = MaterialTheme.typography.bodyMedium,
                            shape = RoundedCornerShape(8.dp),
                            colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Nd.Border, focusedBorderColor = Nd.Green),
                            modifier = Modifier.width(130.dp),
                        )
                    } else {
                        Text(
                            "$prefix${v?.let { fmt(it, if (it >= 10) 0 else 1) } ?: "?"} $unit",
                            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = Nd.Ink,
                        )
                    }
                }
                if (warn && range != null) Text(
                    "Fora do intervalo habitual (${fmt(range.start, 0)}–${fmt(range.endInclusive, 0)} $unit). Podes guardar na mesma.",
                    color = StatusColors.warning, style = MaterialTheme.typography.bodySmall,
                )
                Divider()
            }
            Text(
                "Gasto estimado: ${fmt(GoalCalculator.tdee(profile), 0)} kcal (Mifflin-St Jeor × atividade). Toca numa meta para a editar.",
                style = MaterialTheme.typography.bodySmall, color = Nd.Muted,
            )
        }
        PrimaryButton(
            if (editing) "Guardar alterações" else "Guardar e começar",
            onClick = {
                onSave(goal, Targets(parsed["kcal"]!!, parsed["protein"]!!, parsed["carbs"]!!, parsed["fat"]!!, parsed["fiber"]!!, parsed["salt"]!!))
            },
            enabled = allValid,
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        )
    }
}
