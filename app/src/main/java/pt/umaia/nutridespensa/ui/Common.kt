package pt.umaia.nutridespensa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pt.umaia.nutridespensa.data.ItemOrigin
import pt.umaia.nutridespensa.data.Nutrient
import pt.umaia.nutridespensa.data.Stock
import pt.umaia.nutridespensa.domain.Status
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

/** Converte texto escrito pelo utilizador ("6,2" ou "6.2") em número. */
fun parseNum(s: String): Double? = s.trim().replace(',', '.').toDoubleOrNull()

/** Cores de estado. O texto (Falta/OK/Excede) aparece sempre junto, para não depender só da cor. */
object StatusColors {
    val missing = Color(0xFFE08A00)
    val ok = Color(0xFF2E7D32)
    val excess = Color(0xFFC62828)
    val warning = Color(0xFFE65100)
    val warningBg = Color(0xFFFFF3E0)

    fun of(s: Status) = when (s) {
        Status.MISSING -> missing
        Status.OK -> ok
        Status.EXCESS -> excess
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppTopBar(title: String, onBack: (() -> Unit)? = null, actions: @Composable () -> Unit = {}) {
    TopAppBar(
        title = { Text(title) },
        navigationIcon = {
            if (onBack != null) IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
            }
        },
        actions = { actions() },
    )
}

/** Faixa no topo quando não há rede (estado offline transversal). */
@Composable
fun OfflineBanner(pending: Int) {
    Surface(color = StatusColors.warningBg, modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Sem rede. Podes continuar a usar a app." +
                if (pending > 0) " $pending ${if (pending == 1) "alteração sincroniza" else "alterações sincronizam"} quando voltar a ligação." else "",
            color = StatusColors.warning,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

/** Pequena etiqueta arredondada (origem do alimento, estado na despensa, etc.). */
@Composable
fun Tag(text: String, color: Color = MaterialTheme.colorScheme.secondary) {
    Box(
        Modifier
            .background(color.copy(alpha = 0.12f), RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Text(text, color = color, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
fun StockTag(stock: Stock) = Tag(stock.label, if (stock == Stock.HAVE) StatusColors.ok else StatusColors.missing)

@Composable
fun OriginTag(origin: ItemOrigin, stock: Stock?) = when {
    origin == ItemOrigin.INSA -> Tag("INSA", MaterialTheme.colorScheme.tertiary)
    stock == Stock.TO_BUY -> Tag("Por comprar", StatusColors.missing)
    else -> Tag("Despensa", StatusColors.ok)
}

/** Linha "Proteína  92 / 110 g" com barra de progresso e estado. */
@Composable
fun ProgressRow(label: String, value: Double, target: Double, unit: String, status: Status?, statusText: String? = null) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text("${fmtUnit(value, unit)} / ${fmtUnit(target, unit)} $unit", style = MaterialTheme.typography.bodyMedium)
            if (status != null) {
                Text(
                    "  " + (statusText ?: status.label),
                    color = StatusColors.of(status),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        LinearProgressIndicator(
            progress = { (if (target <= 0) 0.0 else value / target).toFloat().coerceIn(0f, 1f) },
            color = status?.let { StatusColors.of(it) } ?: MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        )
    }
}

@Composable
fun EmptyState(text: String, action: @Composable () -> Unit = {}) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        action()
    }
}

@Composable
fun Disclaimer() {
    Text(
        "Informação geral, não é aconselhamento clínico.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
