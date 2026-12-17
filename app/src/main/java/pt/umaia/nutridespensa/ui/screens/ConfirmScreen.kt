package pt.umaia.nutridespensa.ui.screens

import androidx.compose.foundation.layout.Box
import pt.umaia.nutridespensa.ui.Field
import pt.umaia.nutridespensa.ui.LinkButton
import pt.umaia.nutridespensa.ui.Pill
import pt.umaia.nutridespensa.ui.PrimaryButton
import pt.umaia.nutridespensa.ui.SecondaryButton
import pt.umaia.nutridespensa.ui.SoftTag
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
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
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
                    SoftTag("${draft.source.label} · por 100 g")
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

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                Pill("Já tenho", draft.stock == Stock.HAVE) { onChange { it.copy(stock = Stock.HAVE) } }
                Pill("Por comprar", draft.stock == Stock.TO_BUY) { onChange { it.copy(stock = Stock.TO_BUY) } }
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
            draft.editingId != null -> "Guardar alterações"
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
