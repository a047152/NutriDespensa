package pt.umaia.nutridespensa.ui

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
            Text(title, style = MaterialTheme.typography.titleMedium, color = Nd.Ink, modifier = Modifier.weight(1f), maxLines = 1)
            actions()
        }
        HorizontalDivider(color = Nd.Divider)
    }
}

/** Ação em texto na barra superior (“Editar nome”, “1 de 2”). */
@Composable
fun TopAction(text: String, icon: ImageVector? = null, color: Color = Nd.Label, onClick: (() -> Unit)? = null) {
    if (onClick == null) Text(text, style = MaterialTheme.typography.labelMedium, color = Nd.Muted, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(horizontal = 10.dp))
    else TextButton(onClick = onClick) {
        if (icon != null) Icon(icon, contentDescription = null, tint = color, modifier = Modifier.padding(end = 6.dp).size(18.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = color, fontWeight = FontWeight.SemiBold)
    }
}

/** Faixa “Sem rede” (estado offline transversal). */
@Composable
fun OfflineBanner(pending: Int) {
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            .background(Nd.OfflineBg, RoundedCornerShape(10.dp))
            .border(1.5.dp, Nd.OfflineBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Sem rede. ") }
                append("Podes continuar a usar a app.")
                if (pending > 0) append(" $pending ${if (pending == 1) "alteração sincroniza" else "alterações sincronizam"} quando voltar a ligação.")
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

/** Botão principal: verde cheio, em pílula. */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val source = remember { MutableInteractionSource() }
    Button(
        onClick = onClick, enabled = enabled, modifier = modifier.pressScale(source).heightIn(min = 46.dp),
        interactionSource = source,
        contentPadding = ButtonPadding,
        colors = ButtonDefaults.buttonColors(
            containerColor = Nd.Green, contentColor = Color.White,
            disabledContainerColor = Nd.Divider, disabledContentColor = Nd.Muted,
        ),
    ) { Text(text, style = MaterialTheme.typography.labelLarge) }
}

/** Botão secundário: contorno verde, texto verde-escuro. */
@Composable
fun SecondaryButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    val source = remember { MutableInteractionSource() }
    OutlinedButton(
        onClick = onClick, enabled = enabled, modifier = modifier.pressScale(source).heightIn(min = 44.dp),
        interactionSource = source,
        contentPadding = ButtonPadding,
        border = BorderStroke(1.5.dp, if (enabled) Nd.Green else Nd.Border),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Nd.GreenDark, disabledContentColor = Nd.Muted),
        content = content,
    )
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) =
    SecondaryButton(onClick, modifier, enabled) { Text(text, style = MaterialTheme.typography.labelLarge) }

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
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

/** Ligação em texto verde (ex.: “Esqueci-me da palavra-passe”). */
@Composable
fun LinkButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, color: Color = Nd.GreenDark) {
    TextButton(onClick = onClick, enabled = enabled, modifier = modifier) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = color)
    }
}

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
    /** Último campo de um formulário: a tecla final do teclado faz isto. */
    onDone: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val orange = warning != null || error != null
    var showPassword by remember { mutableStateOf(false) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (label != null) Text(label, style = MaterialTheme.typography.labelSmall, color = Nd.Label)
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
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
                imeAction = if (onDone != null) ImeAction.Done else ImeAction.Unspecified),
            keyboardActions = KeyboardActions(onDone = onDone?.let { { it() } }),
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = Nd.Ink),
            shape = RoundedCornerShape(8.dp),
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = if (orange) Nd.Orange else Nd.Border,
                focusedBorderColor = if (orange) Nd.Orange else Nd.Green,
                errorBorderColor = Nd.Orange,
                unfocusedContainerColor = if (orange) Nd.OrangeField else Color.White,
                focusedContainerColor = if (orange) Nd.OrangeField else Color.White,
                errorContainerColor = Nd.OrangeField,
                cursorColor = Nd.Green,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        val note = error ?: warning
        if (note != null) Text(note, style = MaterialTheme.typography.labelSmall, color = if (error != null) Nd.Orange else Nd.Label)
    }
}

// ---------------------------------------------------------------- Chips e etiquetas

/** Chip em pílula; selecionado fica verde-claro com contorno verde. */
@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50))
            .background(if (selected) Nd.GreenSoft else Color.White)
            .border(1.dp, if (selected) Nd.Green else Nd.Border, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 18.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = if (selected) Nd.GreenDark else Nd.Text)
    }
}

/** Largura para um número curto que cresce com a letra do telemóvel: com largura fixa, “12” aparecia como “1”. */
@Composable
fun scaledWidth(width: Int): Dp = with(LocalDensity.current) { width.sp.toDp() }

/** Contador “−  2  +” para o número de embalagens. */
@Composable
fun Stepper(value: Int, onChange: (Int) -> Unit, range: IntRange = 1..99) {
    @Composable
    fun Step(symbol: String, description: String, target: Int) {
        val on = target in range
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(50))
                .border(1.5.dp, if (on) Nd.Green else Nd.Border, RoundedCornerShape(50))
                .clickable(enabled = on) { onChange(target) }
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) { Text(symbol, style = MaterialTheme.typography.titleMedium, color = if (on) Nd.GreenDark else Nd.Border) }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Step("−", "Menos uma unidade", value - 1)
        Text("$value", style = MaterialTheme.typography.titleMedium, color = Nd.Ink, textAlign = TextAlign.Center,
            maxLines = 1, softWrap = false, modifier = Modifier.width(scaledWidth(32)))
        Step("+", "Mais uma unidade", value + 1)
    }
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

/** Etiqueta verde-clara (ex.: “ativa” na lista de dietas). */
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

/** Título pequeno de secção (ex.: “Pequeno-almoço”, “Adicionar produto”). */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) =
    Text(text, style = MaterialTheme.typography.labelMedium, color = Nd.Label, modifier = modifier)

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
fun Divider() = HorizontalDivider(color = Nd.Box)

// ---------------------------------------------------------------- Progresso

/** Barra fina arredondada. Cresce da primeira vez e quando o valor muda; ao voltar ao ecrã já aparece no sítio. */
@Composable
fun ThinBar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    val target = fraction.coerceIn(0f, 1f)
    var shown by rememberSaveable { mutableFloatStateOf(0f) }
    LaunchedEffect(target) { shown = target }
    val width by animateFloatAsState(shown, tween(250, easing = EaseOut), label = "bar")
    Box(
        modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Nd.Divider).drawBehind {
            if (width > 0f) drawRoundRect(color, size = Size((size.width * width).coerceAtLeast(size.height), size.height),
                cornerRadius = CornerRadius(size.height / 2))
        }
    )
}

/** Linha “Proteína 92 / 110 g ............ Falta 18 g” com barra fina por baixo. */
@Composable
fun ProgressRow(label: String, value: Double, target: Double, unit: String, status: Status?, statusText: String? = null, barColor: Color? = null, statusColor: Color? = null) {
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
        }
        ThinBar(
            fraction = (if (target <= 0) 0.0 else value / target).toFloat(),
            color = barColor ?: status?.let { StatusColors.of(it) } ?: Nd.Green,
        )
    }
}

// ---------------------------------------------------------------- Outros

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
