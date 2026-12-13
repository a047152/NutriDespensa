package pt.umaia.nutridespensa.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import pt.umaia.nutridespensa.data.Activity
import pt.umaia.nutridespensa.data.Goal
import pt.umaia.nutridespensa.data.Profile
import pt.umaia.nutridespensa.data.Sex
import pt.umaia.nutridespensa.data.Targets
import pt.umaia.nutridespensa.domain.GoalCalculator
import pt.umaia.nutridespensa.domain.ProfileValidator
import pt.umaia.nutridespensa.ui.AppTopBar
import pt.umaia.nutridespensa.ui.StatusColors
import pt.umaia.nutridespensa.ui.fmt
import pt.umaia.nutridespensa.ui.fmtInput
import pt.umaia.nutridespensa.ui.parseNum

/** 02 Perfil — o mínimo para calcular as metas. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(initial: Profile?, onBack: (() -> Unit)?, onNext: (Profile) -> Unit) {
    var age by remember { mutableStateOf(initial?.age?.toString() ?: "") }
    var sex by remember { mutableStateOf(initial?.sex ?: Sex.FEMALE) }
    var height by remember { mutableStateOf(initial?.heightCm?.let { fmtInput(it, 1) } ?: "") }
    var weight by remember { mutableStateOf(initial?.weightKg?.let { fmtInput(it, 1) } ?: "") }
    var activity by remember { mutableStateOf(initial?.activity ?: Activity.LIGHT) }
    var accepted by remember { mutableStateOf(initial != null) }
    var menuOpen by remember { mutableStateOf(false) }

    val ageN = age.toIntOrNull()
    val error = if (age.isBlank() && height.isBlank() && weight.isBlank()) null
    else ProfileValidator.validate(ageN, parseNum(height), parseNum(weight))
    val valid = ProfileValidator.validate(ageN, parseNum(height), parseNum(weight)) == null && accepted

    Column(Modifier.fillMaxSize()) {
        AppTopBar("Perfil", onBack = onBack) { Text("1 de 2  ", style = MaterialTheme.typography.labelLarge) }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = age, onValueChange = { age = it.filter(Char::isDigit).take(3) }, label = { Text("Idade") },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            Text("Sexo", style = MaterialTheme.typography.labelLarge)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                Sex.entries.forEachIndexed { i, s ->
                    SegmentedButton(
                        selected = sex == s, onClick = { sex = s },
                        shape = SegmentedButtonDefaults.itemShape(i, Sex.entries.size),
                    ) { Text(if (s == Sex.FEMALE) "Feminino" else "Masculino") }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = height, onValueChange = { height = it }, label = { Text("Altura (cm)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = weight, onValueChange = { weight = it }, label = { Text("Peso (kg)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f),
                )
            }
            ExposedDropdownMenuBox(expanded = menuOpen, onExpandedChange = { menuOpen = it }) {
                OutlinedTextField(
                    value = activity.label, onValueChange = {}, readOnly = true, label = { Text("Nível de atividade") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(menuOpen) },
                    modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                )
                ExposedDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    Activity.entries.forEach { a ->
                        DropdownMenuItem(text = { Text(a.label) }, onClick = { activity = a; menuOpen = false })
                    }
                }
            }
            Row(Modifier.clickable { accepted = !accepted }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = accepted, onCheckedChange = { accepted = it })
                Text(
                    "Sou adulto e saudável. Percebo que a app dá informação geral e não aconselhamento clínico.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
        Button(
            onClick = { onNext(Profile(ageN!!, sex, parseNum(height)!!, parseNum(weight)!!, activity)) },
            enabled = valid,
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        ) { Text("Seguinte") }
    }
}

/** 03 Objetivo e metas — metas calculadas (Mifflin-St Jeor) e editáveis. */
@Composable
fun GoalsScreen(
    profile: Profile,
    initialGoal: Goal?,
    initialTargets: Targets?,
    onBack: () -> Unit,
    onSave: (Goal, Targets) -> Unit,
) {
    var goal by remember { mutableStateOf(initialGoal ?: Goal.MAINTAIN) }
    val start = initialTargets ?: GoalCalculator.targets(profile, goal)
    val fields = remember { mutableStateOf(start.toMap().mapValues { fmtInput(it.value, 1) }) }

    fun recalc(g: Goal) {
        goal = g
        fields.value = GoalCalculator.targets(profile, g).toMap().mapValues { fmtInput(it.value, 1) }
    }

    val rows = listOf(
        Triple("kcal", "Energia", "kcal"),
        Triple("protein", "Proteína", "g"),
        Triple("carbs", "Hidratos", "g"),
        Triple("fat", "Gordura", "g"),
        Triple("fiber", "Fibra (mínimo)", "g"),
        Triple("salt", "Sal (máximo)", "g"),
    )
    val parsed = fields.value.mapValues { parseNum(it.value) }
    val allValid = parsed.values.all { it != null && it > 0 }

    Column(Modifier.fillMaxSize()) {
        AppTopBar("Objetivo e metas", onBack = onBack) { Text("2 de 2  ", style = MaterialTheme.typography.labelLarge) }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Qual é o teu objetivo?", style = MaterialTheme.typography.titleMedium)
            Goal.entries.forEach { g ->
                val selected = g == goal
                Card(
                    onClick = { recalc(g) },
                    border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                    colors = CardDefaults.cardColors(
                        containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text(g.label, fontWeight = FontWeight.SemiBold)
                        Text(g.description, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Text("Metas diárias (calculadas, podes editar)", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            Text(
                "Gasto estimado: ${fmt(GoalCalculator.tdee(profile), 0)} kcal (Mifflin-St Jeor × atividade).",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            rows.forEach { (key, label, unit) ->
                val v = parsed[key]
                val range = GoalCalculator.reasonable[key]
                val warn = v != null && range != null && v !in range
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(label, modifier = Modifier.weight(1f))
                    OutlinedTextField(
                        value = fields.value[key] ?: "",
                        onValueChange = { nv -> fields.value = fields.value + (key to nv) },
                        singleLine = true,
                        suffix = { Text(unit) },
                        isError = v == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.width(140.dp),
                    )
                }
                if (warn) Text(
                    "Fora do intervalo habitual (${fmt(range.start, 0)}–${fmt(range.endInclusive, 0)} $unit). Podes guardar na mesma.",
                    color = StatusColors.warning, style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        Button(
            onClick = {
                onSave(goal, Targets(parsed["kcal"]!!, parsed["protein"]!!, parsed["carbs"]!!, parsed["fat"]!!, parsed["fiber"]!!, parsed["salt"]!!))
            },
            enabled = allValid,
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        ) { Text("Guardar e começar") }
    }
}
