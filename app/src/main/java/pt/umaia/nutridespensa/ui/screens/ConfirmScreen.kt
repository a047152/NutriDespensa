package pt.umaia.nutridespensa.ui.screens

import pt.umaia.nutridespensa.ui.InfoBox
import pt.umaia.nutridespensa.ui.addAgainTo
import pt.umaia.nutridespensa.domain.Measure
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import pt.umaia.nutridespensa.ui.Field
import pt.umaia.nutridespensa.ui.LinkButton
import pt.umaia.nutridespensa.ui.Pill
import pt.umaia.nutridespensa.ui.PrimaryButton
import pt.umaia.nutridespensa.ui.SecondaryButton
import pt.umaia.nutridespensa.ui.SectionLabel
import pt.umaia.nutridespensa.ui.SoftTag
import pt.umaia.nutridespensa.ui.Stepper
import pt.umaia.nutridespensa.ui.fmtAmount
import pt.umaia.nutridespensa.ui.WarnBox
import pt.umaia.nutridespensa.ui.WarnText
import pt.umaia.nutridespensa.ui.theme.Nd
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
    var packageText by remember(draft.editingId, draft.readMillis, draft.source) {
        mutableStateOf(draft.packageAmount?.let { fmtInput(it / Measure.forAmount(it, draft.packageUnit).factor, 5) } ?: "")
    }
    var measure by remember(draft.editingId, draft.readMillis, draft.source) {
        mutableStateOf(Measure.forAmount(draft.packageAmount, draft.packageUnit))
    }
    fun setPackage(text: String, m: Measure) = onChange {
        it.copy(packageAmount = parseNum(text)?.takeIf { v -> v > 0 }?.times(m.factor), packageUnit = m.base, packageDetected = false)
    }
    // O peso é opcional, mas se for escrito tem de ser um número válido.
    val packageInvalid = packageText.isNotBlank() && (parseNum(packageText) ?: 0.0) <= 0
    var portion by remember { mutableStateOf("") }
    var cloudDialog by remember { mutableStateOf(false) }
    var cloudMessage by remember { mutableStateOf<String?>(null) }

    val pending = draft.issues.keys - draft.confirmed
    val missingRequired = NutrientValidator.required.filter { draft.values[it] == null }
    val canSave = draft.name.isNotBlank() && pending.isEmpty() && missingRequired.isEmpty() && !packageInvalid

    fun setValue(n: Nutrient, text: String) {
        texts[n] = text
        val v = parseNum(text)
        onChange { it.copy(values = it.values.with(n, v), confirmed = if (v != null) it.confirmed + n else it.confirmed - n) }
    }

    Column(Modifier.fillMaxSize()) {
        AppTopBar(if (draft.editingId != null) "Editar produto" else "Confirmar valores", onBack = onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            draft.repeatedNote?.let {
                InfoBox {
                    Text(it, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = Nd.GreenDark)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Pill("Já tenho", draft.addingTo == Stock.HAVE) { onChange { d -> d.addAgainTo(Stock.HAVE) } }
                        Pill("Por comprar", draft.addingTo == Stock.TO_BUY) { onChange { d -> d.addAgainTo(Stock.TO_BUY) } }
                    }
                }
            }
            if (pending.isNotEmpty()) {
                WarnBox {
                    WarnText(
                        "${pending.size} ${if (pending.size == 1) "campo por confirmar." else "campos por confirmar."}",
                        if (draft.source == Source.LABEL) "A foto parece desfocada ou com reflexos. Corrige à mão ou repete a foto."
                        else "Corrige à mão ou confirma os valores.",
                    )
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    SoftTag("${draft.source.label} · por 100 ${draft.packageUnit}")
                    if (draft.readMillis != null) Text(
                        "${draft.engine ?: ""} · ${draft.readMillis} ms",
                        style = MaterialTheme.typography.labelSmall, color = Nd.Muted,
                    )
                }
            }
            if (draft.perPortionWarning) {
                WarnBox {
                    Text("O rótulo parece ter só valores por porção. A app guarda tudo por 100 g.",
                        color = Nd.OrangeText, style = MaterialTheme.typography.bodySmall)
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field("Porção (g)", portion, { portion = it }, keyboardType = KeyboardType.Decimal, modifier = Modifier.width(110.dp))
                        SecondaryButton(
                            "Converter para 100 g",
                            enabled = (parseNum(portion) ?: 0.0) > 0,
                            onClick = {
                                val f = 100.0 / parseNum(portion)!!
                                Nutrient.entries.forEach { n -> draft.values[n]?.let { setValue(n, fmtInput(it * f)) } }
                                onChange { it.copy(perPortionWarning = false) }
                            },
                        )
                    }
                }
            }

            Field("Nome", draft.name, { v -> onChange { it.copy(name = v) } },
                error = if (draft.name.isBlank()) "Falta o nome" else null)
            Field("Marca (opcional)", draft.brand ?: "", { v -> onChange { it.copy(brand = v) } })

            // Peso da embalagem (detetado ou escrito) e número de embalagens iguais.
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(
                    "Peso da embalagem (opcional)", packageText, { t -> packageText = t; setPackage(t, measure) },
                    keyboardType = KeyboardType.Decimal, modifier = Modifier.weight(1f),
                )
                // Mudar a medida mantém o número escrito: "1" com kg passa a ser 1 kg.
                MeasureDropdown(measure, { m -> measure = m; setPackage(packageText, m) }, Modifier.width(110.dp))
            }
            if (packageInvalid) Text("Escreve um peso válido ou deixa vazio.", style = MaterialTheme.typography.labelSmall, color = Nd.Orange)
            else if (draft.packageDetected) Text("Peso detetado. Confirma se está certo.", style = MaterialTheme.typography.labelSmall, color = Nd.Label)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (draft.stock == Stock.HAVE) "Quantos tens?" else "Quantos vais comprar?",
                        style = MaterialTheme.typography.bodyMedium, color = Nd.Ink)
                    draft.packageAmount?.let {
                        Text("Total: ${fmtAmount(it * draft.quantity, draft.packageUnit)}", style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
                    }
                }
                Stepper(draft.quantity, { q -> onChange { it.copy(quantity = q) } })
            }
            // Um produto que já existe em casa também pode estar por comprar.
            if (draft.stock == Stock.HAVE && (draft.editingId != null || draft.extraToBuy > 0)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Quantos queres comprar?", style = MaterialTheme.typography.bodyMedium, color = Nd.Ink, modifier = Modifier.weight(1f))
                    Stepper(draft.extraToBuy, { q -> onChange { it.copy(extraToBuy = q) } }, range = 0..99)
                }
            }

            SectionLabel("Valores por 100 ${draft.packageUnit}", Modifier.padding(top = 4.dp))
            // Grelha de 2 colunas, como no desenho.
            Nutrient.entries.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { n ->
                        val issue = draft.issues[n]?.takeIf { n !in draft.confirmed }
                        val optional = n !in NutrientValidator.required
                        Column(Modifier.weight(1f)) {
                            Field(
                                label = n.label + if (optional) " (opc.)" else "",
                                value = texts[n] ?: "",
                                onValueChange = { setValue(n, it) },
                                suffix = n.unit,
                                keyboardType = KeyboardType.Decimal,
                                warning = issue?.label,
                            )
                            if (issue == FieldIssue.SUSPICIOUS) LinkButton("Está certo", { onChange { it.copy(confirmed = it.confirmed + n) } })
                        }
                    }
                    if (pair.size == 1) Box(Modifier.weight(1f))
                }
            }

            // Num produto lido outra vez, esta escolha está no aviso do topo.
            if (draft.repeatedOf == null) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                Pill("Já tenho", draft.stock == Stock.HAVE) { onChange { it.copy(stock = Stock.HAVE) } }
                Pill("Por comprar", draft.stock == Stock.TO_BUY) {
                    // Deixa de haver em casa: as unidades passam a ser as que faltam comprar.
                    onChange { it.copy(stock = Stock.TO_BUY, quantity = if (it.extraToBuy > 0) it.extraToBuy else it.quantity, extraToBuy = 0) }
                }
            }

            if (draft.source == Source.LABEL && (pending.isNotEmpty() || draft.editingId == null)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton("Repetir foto", onRetakePhoto, Modifier.weight(1f))
                    // Decisão 6: o botão só aparece com rede e com o consentimento ligado nas Definições.
                    if (online && cloudConsent && pending.isNotEmpty()) {
                        SecondaryButton("Tentar na nuvem", { cloudDialog = true }, Modifier.weight(1f))
                    }
                }
            }
            cloudMessage?.let { WarnBox { Text(it, color = Nd.OrangeText, style = MaterialTheme.typography.bodySmall) } }
        }

        val label = when {
            pending.isNotEmpty() -> "Guardar (falta confirmar ${pending.size})"
            missingRequired.isNotEmpty() -> "Guardar (faltam ${missingRequired.size} valores)"
            draft.name.isBlank() -> "Guardar (falta o nome)"
            packageInvalid -> "Guardar (corrige o peso)"
            draft.editingId != null -> "Guardar alterações"
            draft.stock == Stock.TO_BUY -> "Guardar na lista de compras"
            else -> "Guardar na despensa"
        }
        PrimaryButton(label, onSave, Modifier.fillMaxWidth().padding(16.dp), enabled = canSave)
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

/** Lista de medidas do peso da embalagem: g, kg, ml, L. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MeasureDropdown(selected: Measure, onSelect: (Measure) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Medida", style = MaterialTheme.typography.labelSmall, color = Nd.Label)
        ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }) {
            OutlinedTextField(
                value = selected.label, onValueChange = {}, readOnly = true, singleLine = true,
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = Nd.Ink),
                shape = RoundedCornerShape(8.dp),
                colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Nd.Border, focusedBorderColor = Nd.Green),
                modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
            )
            ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                Measure.entries.forEach { m ->
                    DropdownMenuItem(text = { Text(m.label) }, onClick = { onSelect(m); open = false })
                }
            }
        }
    }
}
