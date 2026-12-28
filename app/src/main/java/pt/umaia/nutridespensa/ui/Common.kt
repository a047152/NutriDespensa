package pt.umaia.nutridespensa.ui

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.SheetState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.FlowRow
import pt.umaia.nutridespensa.domain.Measure
import androidx.compose.foundation.LocalIndication
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import kotlinx.coroutines.delay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import pt.umaia.nutridespensa.R
import pt.umaia.nutridespensa.data.Nutrient
import pt.umaia.nutridespensa.data.Stock
import pt.umaia.nutridespensa.domain.Status
import pt.umaia.nutridespensa.ui.theme.Nd
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

val PT: Locale = Locale.forLanguageTag("pt-PT")

/** "1 650", "6,2", "92". Inteiro a partir de 10, uma casa decimal abaixo. */
fun fmt(v: Double, decimals: Int = if (kotlin.math.abs(v) >= 10) 0 else 1): String {
    val nf = NumberFormat.getNumberInstance(PT)
    nf.maximumFractionDigits = decimals
    nf.minimumFractionDigits = 0
    return nf.format(if (decimals == 0) v.roundToInt().toDouble() else v)
}

/** Para campos editáveis: sem separador de milhares, para o utilizador poder editar e voltarmos a ler. */
fun fmtInput(v: Double, decimals: Int = 2): String {
    val nf = NumberFormat.getNumberInstance(PT)
    nf.isGroupingUsed = false
    nf.maximumFractionDigits = decimals
    return nf.format(v)
}

fun fmtUnit(v: Double, unit: String) = fmt(v, if (unit == "kcal" || kotlin.math.abs(v) >= 10) 0 else 1)

fun fmtNutrient(n: Nutrient, v: Double) = if (n == Nutrient.KCAL) "${fmt(v, 0)} kcal" else "${fmt(v)} g"

/** Peso ou volume: "500 g", "1,5 kg", "750 ml", "1,5 L". */
fun fmtAmount(v: Double, unit: String): String =
    if (v >= 1000) "${fmt(v / 1000, 2)} ${if (unit == "ml") "L" else "kg"}" else "${fmt(v)} $unit"

private val beforeUnit = Regex("(?<=\\d) (?=(?:g|kg|ml|L|kcal|cm)\\b|%)")

/** Cola o número à unidade, para “30” e “g” nunca ficarem em linhas diferentes. O mesmo com “2 × 1 kg”. */
fun String.nb(): String = replace(beforeUnit, "\u00A0").replace(" × ", "\u00A0×\u00A0").replace("kcal /100", "kcal\u00A0/100")

/** Peso de um alimento numa dieta: “2,5”, “30”, “250”. Arredondar às unidades mudava o que a pessoa escreveu. */
fun fmtGrams(v: Double): String = fmt(v, 1)

/** Converte texto escrito pelo utilizador ("6,2" ou "6.2") em número. */
fun parseNum(s: String): Double? = s.trim().replace(',', '.').toDoubleOrNull()

/**
 * Cores de estado. No desenho, faltas e excessos são laranja e o OK é verde;
 * o texto (Falta/OK/Excede) aparece sempre junto, para não depender só da cor.
 */
object StatusColors {
    val missing = Nd.Orange
    val ok = Nd.Green
    val excess = Nd.Orange
    val warning = Nd.Orange
    val warningBg = Nd.OrangeBg

    fun of(s: Status) = when (s) {
        Status.MISSING -> missing
        Status.OK -> ok
        Status.EXCESS -> excess
    }
}

// ---------------------------------------------------------------- Barras

/** Barra superior: título a negrito à esquerda, ação em texto à direita, linha por baixo. */
@Composable
fun AppTopBar(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Column {
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(start = if (onBack != null) 4.dp else 18.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar", tint = Nd.Ink)
            }
            Text(title, style = MaterialTheme.typography.titleMedium, color = Nd.Ink, modifier = Modifier.weight(1f).semantics { heading() },
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            actions()
        }
        HorizontalDivider(color = Nd.Divider)
    }
}

/** Ação em texto na barra superior (“Editar nome”, “1 de 2”). */
@Composable
fun TopAction(text: String, icon: ImageVector? = null, color: Color = Nd.Green, onClick: (() -> Unit)? = null) {
    if (onClick == null) Text(text, style = MaterialTheme.typography.labelMedium, color = Nd.Muted, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(horizontal = 10.dp))
    else TextButton(onClick = onClick) {
        if (icon != null) Icon(icon, contentDescription = null, tint = color, modifier = Modifier.padding(end = 6.dp).size(18.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = color, fontWeight = FontWeight.SemiBold)
    }
}

/** Faixa “Sem rede” (estado offline transversal). Sem sessão iniciada não se pode usar a app: só diz como entrar. */
@Composable
fun OfflineBanner(pending: Int, signedIn: Boolean = true) {
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            .background(Nd.OfflineBg, RoundedCornerShape(10.dp))
            .border(1.5.dp, Nd.OfflineBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Sem rede. ") }
                append(if (signedIn) "Podes continuar a usar a app." else "Liga-te à internet para entrar.")
                if (signedIn && pending > 0) append(" $pending ${if (pending == 1) "alteração sincroniza" else "alterações sincronizam"} quando voltar a ligação.")
            },
            color = Nd.OfflineText, style = MaterialTheme.typography.bodySmall,
        )
    }
}

// ---------------------------------------------------------------- Botões

/** Curva rápida no início: a resposta ao toque nota-se logo. */
internal val EaseOut = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

/** Encolhe um pouco enquanto o dedo carrega. Desliga-se se o utilizador desativar as animações no Android. */
@Composable
fun Modifier.pressScale(source: InteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, tween(150, easing = EaseOut), label = "press")
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

private val ButtonPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)

/** Botão principal: verde cheio, em pílula. Com [loading] mostra uma roda ao lado do texto. */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, loading: Boolean = false) {
    val source = remember { MutableInteractionSource() }
    Button(
        onClick = onClick, enabled = enabled, modifier = modifier.pressScale(source).heightIn(min = 46.dp),
        interactionSource = source,
        contentPadding = ButtonPadding,
        colors = ButtonDefaults.buttonColors(
            containerColor = Nd.Green, contentColor = Color.White,
            disabledContainerColor = Nd.Divider, disabledContentColor = Nd.Muted,
        ),
    ) {
        if (loading) CircularProgressIndicator(Modifier.padding(end = 10.dp).size(18.dp), color = Nd.Muted, strokeWidth = 2.dp)
        Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}

/** Botão secundário: contorno verde, texto verde-escuro. */
@Composable
fun SecondaryButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    val source = remember { MutableInteractionSource() }
    OutlinedButton(
        onClick = onClick, enabled = enabled, modifier = modifier.pressScale(source).heightIn(min = 44.dp),
        interactionSource = source,
        contentPadding = ButtonPadding,
        border = BorderStroke(1.5.dp, if (enabled) Nd.Green else Nd.Off),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Nd.GreenDark, disabledContentColor = Nd.Muted),
        content = content,
    )
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) =
    SecondaryButton(onClick, modifier, enabled) { Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center) }

/** Botão neutro (ex.: “Continuar com Google”): contorno cinzento, texto escuro. */
@Composable
fun NeutralButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, leading: (@Composable () -> Unit)? = null) {
    val source = remember { MutableInteractionSource() }
    OutlinedButton(
        onClick = onClick, enabled = enabled, modifier = modifier.pressScale(source).heightIn(min = 44.dp),
        interactionSource = source,
        contentPadding = ButtonPadding,
        border = BorderStroke(1.5.dp, Nd.Border),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Nd.Ink, disabledContentColor = Nd.Muted),
    ) {
        if (leading != null) { leading(); Spacer(Modifier.width(10.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}

/** Ligação em texto verde (ex.: “Esqueci-me da palavra-passe”). */
@Composable
fun LinkButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, color: Color = Nd.GreenDark,
    contentPadding: PaddingValues = ButtonDefaults.TextButtonContentPadding) {
    TextButton(onClick = onClick, enabled = enabled, modifier = modifier, contentPadding = contentPadding) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = color)
    }
}

/** Botão das janelas que apaga ou faz perder alguma coisa: sempre vermelho. */
@Composable
fun DangerButton(text: String, onClick: () -> Unit, enabled: Boolean = true) =
    TextButton(onClick = onClick, enabled = enabled) { Text(text, color = if (enabled) Nd.Red else Nd.Muted) }

// ---------------------------------------------------------------- Campos

/** Chama [action] quando o utilizador sai do campo, para só mostrar erros depois de ele acabar de escrever. */
@Composable
fun Modifier.onLeave(action: () -> Unit): Modifier {
    var hadFocus by remember { mutableStateOf(false) }
    return onFocusChanged { if (it.hasFocus) hadFocus = true else if (hadFocus) { hadFocus = false; action() } }
}

/**
 * Campo de texto com a etiqueta por cima (como no desenho).
 * [warning] pinta o campo a laranja e mostra o motivo por baixo (campos por confirmar, 07b).
 */
@Composable
fun Field(
    label: String?,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    suffix: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    password: Boolean = false,
    warning: String? = null,
    error: String? = null,
    readOnly: Boolean = false,
    /** Nomes começam com maiúscula. */
    capitalize: Boolean = false,
    /** O que o campo pede, para o telemóvel o poder preencher sozinho. */
    autofill: ContentType? = null,
    focus: FocusRequester? = null,
    /** Último campo de um formulário: a tecla final do teclado faz isto. Sem isto, a tecla é “Seguinte”. */
    onDone: (() -> Unit)? = null,
    /** Para onde vai a tecla “Seguinte”, se não for o campo que vem logo depois. */
    onNext: (() -> Unit)? = null,
    /** Mostra uma lupa na tecla final, em vez do visto. */
    search: Boolean = false,
    /** Janelas com um só campo: abre já com o teclado. */
    autoFocus: Boolean = false,
    /** Ao entrar no campo fica tudo selecionado: escrever substitui o que lá estava. */
    selectAll: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val tint = if (error != null) Nd.Red else if (warning != null) Nd.Orange else null
    val fill = if (error != null) Nd.RedBg else if (warning != null) Nd.OrangeField else Color.White
    var showPassword by remember { mutableStateOf(false) }
    // O cursor e a seleção guardam-se aqui; o texto é sempre o de quem chama, que o pode filtrar.
    // Numa janela que já abre com texto, o cursor começa no fim, pronto a continuar ou a apagar.
    var state by remember { mutableStateOf(TextFieldValue(value, if (autoFocus) TextRange(value.length) else TextRange.Zero)) }
    val shown = state.copy(text = value)
    SideEffect { if (shown.selection != state.selection || shown.composition != state.composition) state = shown }
    var last by remember(value) { mutableStateOf(value) }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(focused) { if (focused && selectAll) state = state.copy(text = value, selection = TextRange(0, value.length)) }
    val ownFocus = remember { FocusRequester() }
    val requester = focus ?: ownFocus
    if (autoFocus) LaunchedEffect(Unit) { requester.requestFocus() }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (label != null) Text(label, style = MaterialTheme.typography.labelSmall, color = Nd.Label)
        OutlinedTextField(
            value = shown,
            onValueChange = { s ->
                state = s
                val changed = last != s.text
                last = s.text
                if (changed) onValueChange(s.text)
            },
            singleLine = true,
            readOnly = readOnly,
            placeholder = placeholder?.let { { Text(it, color = Nd.Muted) } },
            suffix = suffix?.let { { Text(it, color = Nd.Ink) } },
            leadingIcon = leading,
            trailingIcon = if (password) {
                {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            painterResource(if (showPassword) R.drawable.ic_visibility_off else R.drawable.ic_visibility),
                            contentDescription = if (showPassword) "Esconder palavra-passe" else "Mostrar palavra-passe",
                            tint = Nd.Muted,
                        )
                    }
                }
            } else trailing,
            isError = error != null,
            visualTransformation = if (password && !showPassword) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboardType,
                capitalization = if (capitalize) KeyboardCapitalization.Sentences else KeyboardCapitalization.Unspecified,
                imeAction = if (search) ImeAction.Search else if (onDone != null) ImeAction.Done else ImeAction.Next),
            keyboardActions = KeyboardActions(onDone = onDone?.let { { it() } }, onSearch = onDone?.let { { it() } }, onNext = onNext?.let { { it() } }),
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = Nd.Ink),
            shape = RoundedCornerShape(8.dp),
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = tint ?: Nd.Border,
                focusedBorderColor = tint ?: Nd.Green,
                errorBorderColor = Nd.Red,
                unfocusedContainerColor = fill,
                focusedContainerColor = fill,
                errorContainerColor = Nd.RedBg,
                cursorColor = Nd.Green,
            ),
            modifier = Modifier.fillMaxWidth()
                .focusRequester(requester).onFocusChanged { focused = it.isFocused }
                .then(if (autofill != null) Modifier.semantics { contentType = autofill } else Modifier),
        )
        val note = error ?: warning
        if (note != null) Text(note, style = MaterialTheme.typography.labelSmall, color = if (error != null) Nd.Red else Nd.Label)
    }
}

/** Campo de pesquisa, com um “X” para o limpar. */
@Composable
fun SearchField(query: String, onQuery: (String) -> Unit, modifier: Modifier = Modifier, placeholder: String = "Pesquisar") = Field(
    null, query, onQuery, modifier, placeholder = placeholder, search = true,
    // Os resultados já estão à vista: a lupa só fecha o teclado.
    onDone = LocalFocusManager.current.let { { it.clearFocus() } },
    leading = { Icon(Icons.Filled.Search, null, tint = Nd.Muted) },
    trailing = if (query.isEmpty()) null else ({
        IconButton(onClick = { onQuery("") }) { Icon(Icons.Filled.Close, contentDescription = "Limpar pesquisa", tint = Nd.Muted) }
    }),
)

/** O máximo que se pode pôr na lista de compras de um alimento a peso. */
private const val MAX_GRAMS = 99_000.0

/**
 * Janela para mudar uma quantidade: com − e +, ou a escrever o número.
 * Com [onSaveGrams], também se pode escolher um peso em g ou kg; [grams] é o que já estava escolhido.
 */
@Composable
fun QuantityDialog(
    title: String, name: String, value: Int, onDismiss: () -> Unit, max: Int = 99, min: Int = 1,
    grams: Double? = null, onSaveGrams: ((Double) -> Unit)? = null, onSave: (Int) -> Unit,
) {
    /** Null = em unidades. */
    var measure by remember { mutableStateOf(if (onSaveGrams != null && grams != null) Measure.forAmount(grams, "g") else null) }
    var text by remember { mutableStateOf(measure?.let { fmtInput(grams!! / it.factor, 3) } ?: "$value") }
    val m = measure
    val n = if (m == null) text.toIntOrNull()?.takeIf { it in min..max } else null
    val weight = if (m != null) parseNum(text)?.times(m.factor)?.takeIf { it > 0 && it <= MAX_GRAMS } else null
    fun save() { if (weight != null) onSaveGrams?.invoke(weight) else if (n != null) onSave(n) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(name, style = MaterialTheme.typography.bodyMedium, color = Nd.Text)
                if (onSaveGrams != null) FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill("Unidades", m == null, padding = 14.dp) { if (m != null) { measure = null; text = "1" } }
                    listOf(Measure.G, Measure.KG).forEach { to ->
                        // De g para kg o peso é o mesmo; de unidades para peso não há conta possível.
                        Pill(to.label, m == to, padding = 14.dp) { if (m != to) { text = weight?.let { fmtInput(it / to.factor, 3) } ?: ""; measure = to } }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (m == null) StepButton(R.drawable.ic_remove, "Menos uma unidade", n != null && n > min) { text = "${n!! - 1}" }
                    Field(null, text, { t -> text = if (m == null) t.filter(Char::isDigit).take(2) else t.filter { it.isDigit() || it in ",." }.take(6) },
                        Modifier.weight(1f), suffix = m?.label, keyboardType = if (m == null) KeyboardType.Number else KeyboardType.Decimal,
                        onDone = ::save, autoFocus = true, selectAll = true)
                    if (m == null) StepButton(R.drawable.ic_add, "Mais uma unidade", n != null && n < max) { text = "${n!! + 1}" }
                }
                if (m == null && n == null) Text("Escreve um número de $min a $max.", style = MaterialTheme.typography.labelSmall, color = Nd.Red)
                if (m != null && weight == null && text.isNotEmpty()) Text("Escreve um peso até 99 kg.".nb(), style = MaterialTheme.typography.labelSmall, color = Nd.Red)
            }
        },
        confirmButton = { TextButton(enabled = n != null || weight != null, onClick = ::save) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

// ---------------------------------------------------------------- Chips e etiquetas

/** Chip em pílula; selecionado fica verde-claro com contorno verde. */
@Composable
fun Pill(text: String, selected: Boolean, padding: Dp = 18.dp, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier.pressScale(source).clip(RoundedCornerShape(50))
            .background(if (selected) Nd.GreenSoft else Color.White)
            .border(1.dp, if (selected) Nd.Green else Nd.Border, RoundedCornerShape(50))
            // O leitor de ecrã diz qual está escolhida.
            .selectable(selected, source, LocalIndication.current, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = padding, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = if (selected) Nd.GreenDark else Nd.Text)
    }
}

/** Largura para um número curto que cresce com a letra do telemóvel: com largura fixa, “12” aparecia como “1”. */
@Composable
fun scaledWidth(width: Int): Dp = with(LocalDensity.current) { width.sp.toDp() }

/** Contador “−  2  +” para o número de embalagens. Tocar no número deixa escrevê-lo, numa janela com a pergunta [question]. */
@Composable
fun Stepper(value: Int, onChange: (Int) -> Unit, question: String, name: String, range: IntRange = 1..99) {
    var typing by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        StepButton(R.drawable.ic_remove, "Menos uma unidade", value - 1 in range) { onChange(value - 1) }
        Box(Modifier.width(scaledWidth(32)).heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp))
            .clickable(onClickLabel = "Escrever a quantidade", role = Role.Button) { typing = true }, contentAlignment = Alignment.Center) {
            Text("$value", style = MaterialTheme.typography.titleMedium, color = Nd.Ink, textAlign = TextAlign.Center, maxLines = 1, softWrap = false)
        }
        StepButton(R.drawable.ic_add, "Mais uma unidade", value + 1 in range) { onChange(value + 1) }
    }
    if (typing) QuantityDialog(question, name, value, onDismiss = { typing = false }, max = range.last, min = range.first) { typing = false; onChange(it) }
}

@Composable
private fun StepButton(icon: Int, description: String, on: Boolean, onClick: () -> Unit) {
        val source = remember { MutableInteractionSource() }
        Box(
            Modifier.size(48.dp).pressScale(source).clip(RoundedCornerShape(50))
                .border(1.5.dp, if (on) Nd.Green else Nd.Off, RoundedCornerShape(50))
                .clickable(source, LocalIndication.current, enabled = on, role = Role.Button, onClick = onClick)
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) { Icon(painterResource(icon), contentDescription = null, tint = if (on) Nd.GreenDark else Nd.Off) }
}

/** Etiqueta em pílula com contorno (origem, estado na despensa, tipo de sugestão). */
@Composable
fun Tag(text: String, color: Color = Nd.Text, border: Color = Nd.Border, background: Color = Color.White) {
    Box(
        Modifier.background(background, RoundedCornerShape(50))
            .border(1.dp, border, RoundedCornerShape(50))
            .padding(horizontal = 9.dp, vertical = 3.dp)
    ) {
        Text(text, color = color, style = MaterialTheme.typography.labelSmall)
    }
}

/** Etiqueta verde-clara (ex.: “hoje” na lista de dietas). */
@Composable
fun SoftTag(text: String) = Tag(text, color = Nd.GreenDark, border = Nd.Border, background = Nd.GreenSoft)

@Composable
fun StockTag(stock: Stock) =
    if (stock == Stock.HAVE) Tag(stock.label) else Tag(stock.label, color = Nd.Orange, border = Nd.Orange)

// ---------------------------------------------------------------- Caixas

/** Caixa cinzenta arredondada (cartões e blocos de informação). */
@Composable
fun InfoBox(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Nd.Box)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        content = content,
    )
}

/** Caixa de aviso laranja (alertas, leitura fraca, sem rede no código de barras). */
@Composable
fun WarnBox(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth()
            .background(Nd.OrangeBg, RoundedCornerShape(10.dp))
            .border(1.5.dp, Nd.Orange, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        content = content,
    )
}

/** Caixa vermelha para dizer que alguma coisa falhou. */
@Composable
fun ErrorBox(text: String, modifier: Modifier = Modifier) = Text(
    text, color = Nd.RedText, style = MaterialTheme.typography.bodySmall,
    modifier = modifier.fillMaxWidth()
        .background(Nd.RedBg, RoundedCornerShape(10.dp))
        .border(1.5.dp, Nd.Red, RoundedCornerShape(10.dp))
        .padding(horizontal = 12.dp, vertical = 10.dp)
        .semantics { liveRegion = LiveRegionMode.Polite },
)

/** Caixa verde para dizer que correu bem (ex.: e-mail de recuperação enviado). */
@Composable
fun SuccessBox(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth()
            .background(Nd.GreenSoft, RoundedCornerShape(10.dp))
            .border(1.5.dp, Nd.Green, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        content = content,
    )
}

/** Texto de aviso com a primeira parte a negrito: “3 campos por confirmar. A foto…”. */
@Composable
fun WarnText(bold: String, rest: String) = Text(
    buildAnnotatedString {
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(bold) }
        append(" ")
        append(rest)
    },
    color = Nd.OrangeText, style = MaterialTheme.typography.bodySmall,
)

/** O botão flutuante mostra o texto no topo da lista. Ao deslizar fica só o “+”, para não tapar os botões das linhas. */
@Composable
fun LazyListState.atTop(): Boolean {
    val top by remember(this) { derivedStateOf { firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset < 8 } }
    return top
}

/**
 * Fecha um painel com um botão: primeiro desce, como quando se arrasta, e só depois faz a ação.
 * Um segundo toque enquanto desce não conta.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberSheetClose(state: SheetState): (() -> Unit) -> Unit {
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    return { action ->
        if (!closing) {
            closing = true
            scope.launch {
                // Se um toque fora do painel interromper a descida, a ação faz-se na mesma.
                try { state.hide() } catch (_: CancellationException) { ensureActive() }
                action()
            }
        }
    }
}

/** Título pequeno de secção (ex.: “Pequeno-almoço”, “Adicionar produto”). */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) =
    Text(text, style = MaterialTheme.typography.labelMedium, color = Nd.Label, modifier = modifier.semantics { heading() })

/**
 * Mantém a lista onde está quando a ordem ou o número de linhas ([keys]) muda. Sem isto, se a primeira linha
 * visível mudar de lugar, a lista salta atrás dela.
 */
@Composable
fun KeepScroll(state: LazyListState, keys: List<Any>) {
    val last = remember { arrayOf(keys) }
    SideEffect {
        if (last[0] != keys) {
            last[0] = keys
            state.requestScrollToItem(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset)
        }
    }
}

/** Uma linha que sai desvanece e as outras deslizam para o lugar dela. */
fun Modifier.listItem(scope: LazyItemScope): Modifier = with(scope) {
    animateItem(fadeInSpec = tween(200, easing = EaseOut), placementSpec = tween(220, easing = EaseOut), fadeOutSpec = tween(180, easing = EaseOut))
}

/** Chaves únicas e estáveis: a segunda vez que aparece o mesmo nome leva “#1”, a terceira “#2”... */
fun uniqueKeys(names: List<String>): List<String> {
    val seen = mutableMapOf<String, Int>()
    return names.map { n -> val i = seen.getOrDefault(n, 0); seen[n] = i + 1; "$n#$i" }
}

@Composable
fun Divider() = HorizontalDivider(color = Nd.Divider)

// ---------------------------------------------------------------- Progresso

/** Barra fina arredondada. Cresce da primeira vez e quando o valor muda; ao voltar ao ecrã já aparece no sítio. */
@Composable
fun ThinBar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    val target = fraction.coerceIn(0f, 1f)
    var shown by rememberSaveable { mutableFloatStateOf(0f) }
    LaunchedEffect(target) { shown = target }
    val width by animateFloatAsState(shown, tween(250, easing = EaseOut), label = "bar")
    Box(
        modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Nd.Track).drawBehind {
            if (width > 0f) drawRoundRect(color, size = Size((size.width * width).coerceAtLeast(size.height), size.height),
                cornerRadius = CornerRadius(size.height / 2))
        }
    )
}

/** Linha “Proteína 92 / 110 g ............ Falta 18 g” com barra fina por baixo. */
@Composable
fun ProgressRow(label: String, value: Double, target: Double, unit: String, status: Status?, statusText: String? = null, barColor: Color? = null, statusColor: Color? = null,
    /** Linha que se abre: mostra uma seta, virada para cima quando está aberta. Null = não abre. */
    expanded: Boolean? = null) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                buildAnnotatedString {
                    append(label)
                    withStyle(SpanStyle(color = Nd.Muted, fontSize = MaterialTheme.typography.bodySmall.fontSize)) {
                        append("  ${fmtUnit(value, unit)} / ${fmtUnit(target, unit)} $unit")
                    }
                },
                style = MaterialTheme.typography.bodyMedium, color = Nd.Ink, modifier = Modifier.weight(1f),
            )
            if (status != null) Text(
                statusText ?: status.label,
                color = statusColor ?: StatusColors.of(status),
                style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
            )
            if (expanded != null) ExpandArrow(expanded)
        }
        ThinBar(
            fraction = (if (target <= 0) 0.0 else value / target).toFloat(),
            color = barColor ?: status?.let { StatusColors.of(it) } ?: Nd.Green,
        )
    }
}

/** Seta de uma linha que se abre. */
@Composable
fun ExpandArrow(expanded: Boolean) {
    val turn by animateFloatAsState(if (expanded) 180f else 0f, tween(if (expanded) 200 else 150, easing = EaseOut), label = "arrow")
    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = Nd.Muted,
        modifier = Modifier.padding(start = 4.dp).size(20.dp).graphicsLayer { rotationZ = turn })
}

// ---------------------------------------------------------------- Outros

/** Enquanto os dados não chegam. O texto só aparece se demorar, para não piscar. */
@Composable
fun LoadingScreen(title: String? = null) {
    var late by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(300); late = true }
    Column(Modifier.fillMaxSize()) {
        if (title != null) AppTopBar(title)
        if (late) Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = Nd.Green)
            Text("A carregar…", style = MaterialTheme.typography.bodyMedium, color = Nd.Muted)
        }
    }
}

@Composable
fun EmptyState(text: String, action: @Composable () -> Unit = {}) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = Nd.Muted)
        action()
    }
}

@Composable
fun Disclaimer(modifier: Modifier = Modifier) {
    Text(
        "Informação geral, não é aconselhamento clínico.",
        style = MaterialTheme.typography.bodySmall,
        color = Nd.Muted,
        modifier = modifier,
    )
}
