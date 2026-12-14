package pt.umaia.nutridespensa.ui.screens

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import pt.umaia.nutridespensa.data.CloudLabelReader
import pt.umaia.nutridespensa.data.Nutrient
import pt.umaia.nutridespensa.data.Source
import pt.umaia.nutridespensa.data.Stock
import pt.umaia.nutridespensa.domain.FieldIssue
import pt.umaia.nutridespensa.domain.NutrientValidator
import pt.umaia.nutridespensa.ui.AppTopBar
import pt.umaia.nutridespensa.ui.ProductDraft
import pt.umaia.nutridespensa.ui.StatusColors
import pt.umaia.nutridespensa.ui.Tag
import pt.umaia.nutridespensa.ui.fmtInput
import pt.umaia.nutridespensa.ui.parseNum

/**
 * 07 Confirmar valores / 07b Leitura fraca.
 * O utilizador confirma ou corrige tudo antes de guardar: nada é gravado sem confirmação.
 * Campos não lidos ou suspeitos ficam a laranja com o motivo; Guardar só fica ativo quando
 * todos estiverem confirmados (editados ou marcados como certos).
 */
@Composable
fun ConfirmScreen(
    draft: ProductDraft,
    online: Boolean,
    cloudConsent: Boolean,
    onChange: ((ProductDraft) -> ProductDraft) -> Unit,
    onBack: () -> Unit,
    onRetakePhoto: () -> Unit,
    onSave: () -> Unit,
) {
    // Texto de cada campo (mantém o que o utilizador escreve, mesmo incompleto).
    val texts = remember(draft.editingId, draft.readMillis, draft.source) {
        mutableStateMapOf<Nutrient, String>().apply {
            Nutrient.entries.forEach { n -> put(n, draft.values[n]?.let { fmtInput(it) } ?: "") }
        }
    }
    var portion by remember { mutableStateOf("") }
    var cloudDialog by remember { mutableStateOf(false) }
    var cloudMessage by remember { mutableStateOf<String?>(null) }

    val pending = draft.issues.keys - draft.confirmed
    val missingRequired = NutrientValidator.required.filter { draft.values[it] == null }
    val canSave = draft.name.isNotBlank() && pending.isEmpty() && missingRequired.isEmpty()

    fun setValue(n: Nutrient, text: String) {
        texts[n] = text
        val v = parseNum(text)
        onChange { it.copy(values = it.values.with(n, v), confirmed = if (v != null) it.confirmed + n else it.confirmed - n) }
    }

    Column(Modifier.fillMaxSize()) {
        AppTopBar(if (draft.editingId != null) "Editar produto" else "Confirmar valores", onBack = onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Tag("${draft.source.label} · por 100 g")
                if (draft.readMillis != null) Text(
                    "${draft.engine ?: ""} · ${draft.readMillis} ms",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (pending.isNotEmpty()) {
                Surface(color = StatusColors.warningBg, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "${pending.size} ${if (pending.size == 1) "campo por confirmar" else "campos por confirmar"}. " +
                            (if (draft.source == Source.LABEL) "A foto pode estar desfocada ou com reflexos. Corrige à mão ou repete a foto."
                            else "Corrige à mão ou confirma os valores."),
                        color = StatusColors.warning, modifier = Modifier.padding(12.dp),
                    )
                }
            }
            if (draft.perPortionWarning) {
                Surface(color = StatusColors.warningBg, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("O rótulo parece ter só valores por porção. A app guarda tudo por 100 g.", color = StatusColors.warning)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = portion, onValueChange = { portion = it }, label = { Text("Porção (g)") }, singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.width(140.dp),
                            )
                            OutlinedButton(
                                enabled = (parseNum(portion) ?: 0.0) > 0,
                                onClick = {
                                    val f = 100.0 / parseNum(portion)!!
                                    Nutrient.entries.forEach { n -> draft.values[n]?.let { setValue(n, fmtInput(it * f)) } }
                                    onChange { it.copy(perPortionWarning = false) }
                                },
                            ) { Text("Converter para 100 g") }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = draft.name, onValueChange = { v -> onChange { it.copy(name = v) } },
                label = { Text("Nome") }, singleLine = true, isError = draft.name.isBlank(),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = draft.brand ?: "", onValueChange = { v -> onChange { it.copy(brand = v) } },
                label = { Text("Marca (opcional)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )

            Nutrient.entries.forEach { n ->
                val issue = draft.issues[n]?.takeIf { n !in draft.confirmed }
                val optional = n !in NutrientValidator.required
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = texts[n] ?: "",
                        onValueChange = { setValue(n, it) },
                        label = { Text(n.label + if (optional) " (opcional)" else "") },
                        suffix = { Text(n.unit) },
                        singleLine = true,
                        supportingText = issue?.let { { Text(it.label, color = StatusColors.warning) } },
                        colors = if (issue != null) OutlinedTextFieldDefaults.colors(
                            unfocusedBorderColor = StatusColors.warning, focusedBorderColor = StatusColors.warning,
                        ) else OutlinedTextFieldDefaults.colors(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    if (issue == FieldIssue.SUSPICIOUS) {
                        TextButton(onClick = { onChange { it.copy(confirmed = it.confirmed + n) } }) { Text("Está certo") }
                    }
                }
            }

            Text("Na despensa", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = draft.stock == Stock.HAVE, onClick = { onChange { it.copy(stock = Stock.HAVE) } }, label = { Text("Já tenho") })
                FilterChip(selected = draft.stock == Stock.TO_BUY, onClick = { onChange { it.copy(stock = Stock.TO_BUY) } }, label = { Text("Por comprar") })
            }

            if (draft.source == Source.LABEL && (pending.isNotEmpty() || draft.editingId == null)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onRetakePhoto) { Text("Repetir foto") }
                    // Decisão 6: o botão só aparece com rede e com o consentimento ligado nas Definições.
                    if (online && cloudConsent && pending.isNotEmpty()) {
                        OutlinedButton(onClick = { cloudDialog = true }) { Text("Tentar na nuvem") }
                    }
                }
            }
            cloudMessage?.let { Text(it, color = StatusColors.warning, style = MaterialTheme.typography.bodySmall) }
        }

        val label = when {
            pending.isNotEmpty() -> "Guardar (falta confirmar ${pending.size})"
            missingRequired.isNotEmpty() -> "Guardar (faltam ${missingRequired.size} valores)"
            draft.name.isBlank() -> "Guardar (falta o nome)"
            draft.editingId != null -> "Guardar alterações"
            else -> "Guardar na despensa"
        }
        Button(onClick = onSave, enabled = canSave, modifier = Modifier.fillMaxWidth().padding(16.dp)) { Text(label) }
    }

    if (cloudDialog) AlertDialog(
        onDismissRequest = { cloudDialog = false },
        title = { Text("Enviar a foto para a nuvem?") },
        text = { Text("A foto deste rótulo vai ser enviada a um modelo multimodal externo para ler os valores. Continuas a ter de os confirmar.") },
        confirmButton = {
            TextButton(onClick = {
                cloudDialog = false
                cloudMessage = if (!CloudLabelReader.isConfigured)
                    "O modelo na nuvem ainda não está configurado nesta versão. Corrige os valores à mão ou repete a foto."
                else null
            }) { Text("Enviar") }
        },
        dismissButton = { TextButton(onClick = { cloudDialog = false }) { Text("Cancelar") } },
    )
}
