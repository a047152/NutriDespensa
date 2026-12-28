package pt.umaia.nutridespensa.ui.screens

import pt.umaia.nutridespensa.domain.Search
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.platform.LocalFocusManager
import pt.umaia.nutridespensa.ui.DangerButton
import pt.umaia.nutridespensa.ui.nb
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.saveable.rememberSaveable
import pt.umaia.nutridespensa.ui.InfoBox
import pt.umaia.nutridespensa.ui.addAgainTo
import pt.umaia.nutridespensa.ui.unitsAtHome
import pt.umaia.nutridespensa.ui.unitsToBuy
import pt.umaia.nutridespensa.ui.withUnits
import pt.umaia.nutridespensa.domain.StockRules
import pt.umaia.nutridespensa.domain.Measure
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.shape.RoundedCornerShape
import pt.umaia.nutridespensa.ui.Field
import pt.umaia.nutridespensa.ui.LinkButton
import pt.umaia.nutridespensa.ui.Pill
import pt.umaia.nutridespensa.ui.PrimaryButton
import pt.umaia.nutridespensa.ui.SecondaryButton
import pt.umaia.nutridespensa.ui.SectionLabel
import pt.umaia.nutridespensa.ui.Stepper
import pt.umaia.nutridespensa.ui.fmtAmount
import pt.umaia.nutridespensa.ui.WarnBox
import pt.umaia.nutridespensa.ui.WarnText
import pt.umaia.nutridespensa.ui.onLeave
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import kotlinx.coroutines.delay
import pt.umaia.nutridespensa.ui.openIssues
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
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
    var packageText by rememberSaveable(draft.editingId, draft.readMillis, draft.source) {
        mutableStateOf(draft.packageAmount?.let { fmtInput(it / Measure.forAmount(it, draft.packageUnit).factor, 5) } ?: "")
    }
    var measure by rememberSaveable(draft.editingId, draft.readMillis, draft.source) {
        mutableStateOf(Measure.forAmount(draft.packageAmount, draft.packageUnit))
    }
    fun setPackage(text: String, m: Measure) = onChange {
        it.copy(packageAmount = parseNum(text)?.takeIf { v -> v > 0 }?.times(m.factor), packageUnit = m.base, packageDetected = false)
    }
    // O peso é opcional, mas se for escrito tem de ser um número válido.
    val packageInvalid = packageText.isNotBlank() && (parseNum(packageText) ?: 0.0) <= 0
    // “Falta o nome” só aparece depois de mexer no campo (o botão de guardar já o diz desde o início).
    var nameTouched by rememberSaveable { mutableStateOf(false) }
    var portion by rememberSaveable { mutableStateOf("") }
    // Rótulo só com valores por porção, copiado à mão: escrevem-se assim e a app converte-os antes de se poder guardar.
    var byPortion by rememberSaveable { mutableStateOf(false) }
    // “Falta o tamanho da porção” só aparece depois de se tentar converter.
    var portionAsked by rememberSaveable { mutableStateOf(false) }
    // Produto novo à mão: abre já a escrever o nome.
    val startsOnName = remember { draft.editingId == null && draft.source == Source.MANUAL && draft.name.isBlank() }

    // Escrito à mão ou lido, a verificação é a mesma. Ao editar, só trava o Guardar se os valores tiverem mudado.
    val open = draft.openIssues()
    val blocked = open.isNotEmpty() && draft.values != draft.savedValues
    // Um aviso novo espera que se pare de escrever, para não piscar a meio de um número.
    var settled by remember { mutableStateOf(open.keys) }
    LaunchedEffect(open.keys) { delay(700); settled = open.keys }
    val pending = open.filterKeys { it in settled }
    val missingRequired = NutrientValidator.required.filter { draft.values[it] == null }
    // Ao tocar em Guardar com alguma coisa em falta, marca o que falta e leva ao primeiro campo.
    var tried by rememberSaveable { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val nameFocus = remember { FocusRequester() }
    val portionFocus = remember { FocusRequester() }
    val packageFocus = remember { FocusRequester() }
    val valueFocus = remember { Nutrient.entries.associateWith { FocusRequester() } }
    val canSave = draft.name.isNotBlank() && !blocked && missingRequired.isEmpty() && !packageInvalid

    fun setValue(n: Nutrient, text: String) {
        texts[n] = text
        val v = parseNum(text)
        onChange { it.copy(values = it.values.with(n, v), confirmed = it.confirmed - n) }
    }

    /** Passa os valores escritos de uma porção para 100 g. */
    fun convertPortion(): Boolean {
        val f = 100.0 / (parseNum(portion)?.takeIf { it > 0 } ?: return false)
        Nutrient.entries.forEach { n -> draft.values[n]?.let { setValue(n, fmtInput(it * f)) } }
        portion = ""
        return true
    }

    fun submit() {
        if (byPortion) {
            // Os valores convertidos ficam à vista: só o toque seguinte é que guarda.
            if (Nutrient.entries.none { draft.values[it] != null }) valueFocus.getValue(Nutrient.KCAL).requestFocus()
            else if (convertPortion()) { byPortion = false; focusManager.clearFocus() }
            else { portionAsked = true; portionFocus.requestFocus() }
            return
        }
        if (canSave) return onSave()
        tried = true
        settled = open.keys
        when {
            draft.name.isBlank() -> nameFocus.requestFocus()
            packageInvalid -> packageFocus.requestFocus()
            else -> Nutrient.entries.firstOrNull { it in missingRequired || (blocked && it in open) }?.let { valueFocus.getValue(it).requestFocus() }
        }
    }

    Column(Modifier.fillMaxSize()) {
        AppTopBar(when {
            draft.editingId != null -> "Editar produto"
            // Só há valores para confirmar quando a app os foi buscar à foto ou ao código.
            draft.source == Source.LABEL || draft.source == Source.OFF -> "Confirmar valores"
            else -> "Novo produto"
        }, onBack = onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (draft.editingId != null) Text(draft.source.addedText, style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
            draft.repeatedNote?.let {
                InfoBox {
                    Text(it, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = Nd.GreenDark)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Pill("Já tenho", draft.addingTo == Stock.HAVE) { onChange { d -> d.addAgainTo(Stock.HAVE) } }
                        Pill("Por comprar", draft.addingTo == Stock.TO_BUY) { onChange { d -> d.addAgainTo(Stock.TO_BUY) } }
                    }
                }
            }
            // Só para o que a leitura não apanhou bem; ao escrever à mão basta o aviso no campo.
            if (draft.issues.keys.any { it in pending }) {
                WarnBox {
                    WarnText(
                        "${pending.size} ${if (pending.size == 1) "campo por confirmar." else "campos por confirmar."}",
                        if (draft.source == Source.LABEL) "A foto parece desfocada ou com reflexos. Corrige à mão ou repete a foto."
                        else "Corrige à mão ou confirma os valores.",
                    )
                }
            }
            if (draft.perPortionWarning) {
                WarnBox {
                    Text("O rótulo parece ter só valores por porção. A app guarda tudo por 100 g.",
                        color = Nd.OrangeText, style = MaterialTheme.typography.bodySmall)
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field("Porção (g)", portion, { portion = it }, keyboardType = KeyboardType.Decimal, modifier = Modifier.width(110.dp),
                            onDone = { focusManager.clearFocus() })
                        SecondaryButton(
                            "Converter para 100 g",
                            enabled = (parseNum(portion) ?: 0.0) > 0,
                            onClick = {
                                convertPortion()
                                onChange { it.copy(perPortionWarning = false) }
                            },
                        )
                    }
                }
            }

            Field("Nome", draft.name, { v -> nameTouched = true; onChange { it.copy(name = Search.limitName(it.name, v)) } },
                capitalize = true, focus = nameFocus, autoFocus = startsOnName,
                error = if ((nameTouched || tried) && draft.name.isBlank()) "Falta o nome" else null,
                modifier = Modifier.onLeave { if (!startsOnName) nameTouched = true })
            Field("Marca (opcional)", draft.brand ?: "", { v -> onChange { it.copy(brand = v) } }, capitalize = true)

            // Peso da embalagem (detetado ou escrito) e número de embalagens iguais.
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
                Field(
                    "Peso ou volume da embalagem (opcional)", packageText, { t -> packageText = t; setPackage(t, measure) },
                    keyboardType = KeyboardType.Decimal, modifier = Modifier.weight(1f), focus = packageFocus,
                    // Salta a lista de medidas, que não se escreve.
                    onNext = { valueFocus.getValue(Nutrient.KCAL).requestFocus() },
                )
                // Mudar a medida mantém o número escrito: "1" com kg passa a ser 1 kg.
                MeasureDropdown(measure, { m -> measure = m; setPackage(packageText, m) }, Modifier.width(110.dp))
            }
            if (packageInvalid) Text("Escreve um número válido ou deixa vazio.", style = MaterialTheme.typography.labelSmall, color = Nd.Red)
            else if (draft.packageDetected) Text((if (draft.packageUnit == "ml") "Volume detetado." else "Peso detetado.") + " Confirma se está certo.", style = MaterialTheme.typography.labelSmall, color = Nd.Label)
            // Vem antes da quantidade, porque muda a pergunta. Só num produto novo: ao editar bastam as duas quantidades.
            if (draft.editingId == null) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Onde fica?", style = MaterialTheme.typography.labelSmall, color = Nd.Label)
                Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill("Já tenho", draft.stock == Stock.HAVE) { onChange { it.copy(stock = Stock.HAVE) } }
                    Pill("Por comprar", draft.stock == Stock.TO_BUY) { onChange { it.copy(stock = Stock.TO_BUY) } }
                }
            }
            if (draft.editingId != null) {
                // Ao editar, as duas quantidades dizem tudo: com 0 em casa, o produto fica só na lista de compras.
                Units("Quantos tens?", draft.unitsAtHome, draft, (if (draft.unitsToBuy > 0) 0 else 1)..StockRules.MAX) { n ->
                    onChange { it.withUnits(n, it.unitsToBuy) }
                }
                Units("Quantos queres comprar?", draft.unitsToBuy, draft, (if (draft.unitsAtHome > 0) 0 else 1)..StockRules.MAX) { n ->
                    onChange { it.withUnits(it.unitsAtHome, n) }
                }
            } else Units(if (draft.stock == Stock.HAVE) "Quantos tens?" else "Quantos vais comprar?", draft.quantity, draft, 1..StockRules.MAX) { n ->
                onChange { it.copy(quantity = n) }
            }

            Text(if (byPortion) "Valores por porção" else "Valores por 100 ${draft.packageUnit}".nb(), style = MaterialTheme.typography.titleMedium, color = Nd.Ink,
                modifier = Modifier.padding(top = 14.dp).semantics { heading() })
            if (draft.editingId == null && draft.source == Source.MANUAL) {
                if (byPortion) {
                    Text("Escreve os valores de uma porção, como estão no rótulo. A app converte-os para 100 ${draft.packageUnit}.".nb(),
                        style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
                    Field("Tamanho da porção (${draft.packageUnit})", portion, { portion = it }, keyboardType = KeyboardType.Decimal, focus = portionFocus,
                        error = if (portionAsked && (parseNum(portion) ?: 0.0) <= 0) "Falta o tamanho da porção" else null)
                }
                LinkButton(if (byPortion) "Os valores são por 100 ${draft.packageUnit}".nb() else "O rótulo só tem valores por porção",
                    { byPortion = !byPortion }, contentPadding = PaddingValues(vertical = 8.dp))
            }
            // Pela ordem do rótulo, com os saturados ao lado da gordura e os açúcares ao lado dos carboidratos.
            (listOf(listOf(Nutrient.KCAL)) + (Nutrient.entries - Nutrient.KCAL).chunked(2)).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { n ->
                        // Os valores de uma porção só se verificam depois de convertidos.
                        val issue = if (byPortion) null else pending[n]
                        val optional = n !in NutrientValidator.required
                        Column(Modifier.weight(1f)) {
                            Field(
                                label = n.label + if (optional) " (opcional)" else "",
                                value = texts[n] ?: "",
                                onValueChange = { setValue(n, it) },
                                suffix = n.unit,
                                keyboardType = KeyboardType.Decimal,
                                warning = issue?.let { NutrientValidator.reason(n, draft.values) },
                                error = if (tried && n in missingRequired) (if (texts[n].isNullOrBlank()) "Falta o valor" else "Escreve um número") else null,
                                focus = valueFocus.getValue(n),
                                // O último só fecha o teclado: guardar é sempre no botão.
                                onDone = if (n == Nutrient.entries.last()) ({ focusManager.clearFocus() }) else null,
                            )
                            if (issue == FieldIssue.SUSPICIOUS) LinkButton("Está certo", { onChange { it.copy(confirmed = it.confirmed + n) } })
                        }
                    }
                }
            }

            if (draft.source == Source.LABEL && draft.editingId == null) {
                SecondaryButton("Repetir foto", onRetakePhoto, Modifier.fillMaxWidth())
            }
        }

        val missing = missingRequired.size + if (draft.name.isBlank()) 1 else 0
        val label = when {
            byPortion -> "Converter para 100 ${draft.packageUnit}".nb()
            blocked && pending.isNotEmpty() -> "Guardar (falta confirmar ${pending.size})"
            missing > 0 -> if (missing == 1) "Guardar (falta 1 campo)" else "Guardar (faltam $missing campos)"
            packageInvalid -> if (draft.packageUnit == "ml") "Guardar (corrige o volume)" else "Guardar (corrige o peso)"
            draft.editingId != null -> "Guardar alterações"
            draft.stock == Stock.TO_BUY -> "Guardar na lista de compras"
            else -> "Guardar na despensa"
        }
        PrimaryButton(label, ::submit, Modifier.fillMaxWidth().padding(16.dp))
    }
}

/** Pergunta com − e +, e o peso total quando se sabe o da embalagem. */
@Composable
private fun Units(question: String, units: Int, draft: ProductDraft, range: IntRange, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(question, style = MaterialTheme.typography.bodyMedium, color = Nd.Ink)
            draft.packageAmount?.takeIf { units > 0 }?.let {
                Text("Total: ${fmtAmount(it * units, draft.packageUnit)}".nb(), style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
            }
        }
        Stepper(units, onChange, question, draft.name, range)
    }
}

/** Aviso ao sair do formulário com alterações por guardar. */
@Composable
internal fun LeaveFormDialog(onStay: () -> Unit, onLeave: () -> Unit, text: String = "O que escreveste neste produto perde-se.",
    stay: String = "Continuar a editar") = AlertDialog(
    onDismissRequest = onStay,
    title = { Text("Sair sem guardar?") },
    text = { Text(text) },
    confirmButton = { DangerButton("Sair", onLeave) },
    dismissButton = { TextButton(onClick = onStay) { Text(stay) } },
)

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
