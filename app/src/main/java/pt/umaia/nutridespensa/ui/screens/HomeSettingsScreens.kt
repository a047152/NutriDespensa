package pt.umaia.nutridespensa.ui.screens

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Icon
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pt.umaia.nutridespensa.data.Diet
import pt.umaia.nutridespensa.data.Nutrient
import pt.umaia.nutridespensa.data.Targets
import pt.umaia.nutridespensa.domain.Analyzer
import pt.umaia.nutridespensa.domain.alerts
import pt.umaia.nutridespensa.domain.FoodCatalog
import pt.umaia.nutridespensa.domain.NutrientCheck
import pt.umaia.nutridespensa.domain.Status
import pt.umaia.nutridespensa.ui.AppTopBar
import pt.umaia.nutridespensa.ui.Disclaimer
import pt.umaia.nutridespensa.ui.Divider
import pt.umaia.nutridespensa.ui.InfoBox
import pt.umaia.nutridespensa.ui.PrimaryButton
import pt.umaia.nutridespensa.ui.SecondaryButton
import pt.umaia.nutridespensa.ui.SectionLabel
import pt.umaia.nutridespensa.ui.ThinBar
import pt.umaia.nutridespensa.ui.WarnBox
import pt.umaia.nutridespensa.ui.theme.Nd
import pt.umaia.nutridespensa.ui.fmt
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import pt.umaia.nutridespensa.ui.PT

/** Frase de alerta curta, ex. "Falta proteína: 18 g" ou "Sal acima da meta: +1,2 g". */
fun alertText(c: NutrientCheck): String {
    val name = c.nutrient.label.lowercase()
    val unit = c.nutrient.unit
    val amount = fmt(kotlin.math.abs(c.gap), if (unit == "kcal" || kotlin.math.abs(c.gap) >= 10) 0 else 1)
    return if (c.status == Status.MISSING) "Falta $name: $amount $unit"
    else "${c.nutrient.label} acima da meta: +$amount $unit"
}

/** Verde, ou laranja quando já passa da meta. As faltas ficam verdes: a barra curta já as mostra. */
private fun barColor(checks: List<NutrientCheck>, n: Nutrient) =
    if (checks.any { it.nutrient == n && it.status == Status.EXCESS }) Nd.Orange else Nd.Green

/** 04 Início — estado do dia e atalhos. */
@Composable
fun HomeScreen(
    diet: Diet?,
    targets: Targets,
    catalog: FoodCatalog,
    onSuggestions: (Diet) -> Unit,
    onBuildDay: () -> Unit,
    onReadLabel: () -> Unit,
    onBarcode: () -> Unit,
    onShoppingList: () -> Unit = {},
) {
    Column(Modifier.fillMaxSize()) {
        AppTopBar("Hoje")
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (diet == null || diet.isEmpty) {
                if (diet != null) InfoBox {
                    Text("“${diet.name}” ainda está vazia.", style = MaterialTheme.typography.titleSmall, color = Nd.Ink)
                    Text("Adiciona alimentos para veres como fica face às metas.",
                        style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
                    PrimaryButton("Adicionar alimentos", onBuildDay, Modifier.fillMaxWidth().padding(top = 4.dp))
                } else InfoBox {
                    Text("Ainda não montaste nenhuma dieta.", style = MaterialTheme.typography.titleSmall, color = Nd.Ink)
                    Text("Monta uma dieta com produtos da tua despensa e alimentos genéricos para veres como fica face às metas.",
                        style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
                    PrimaryButton("Montar dieta", onBuildDay, Modifier.fillMaxWidth().padding(top = 4.dp))
                }
            } else {
                val totals = catalog.totals(diet)
                val checks = Analyzer.analyze(totals, targets)
                InfoBox {
                    Text(diet.name, style = MaterialTheme.typography.labelSmall, color = Nd.Label)
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Nd.Ink)) {
                                append(fmt(totals[Nutrient.KCAL], 0))
                            }
                            withStyle(SpanStyle(color = Nd.Label, fontWeight = FontWeight.SemiBold)) {
                                append(" / ${fmt(targets.kcal, 0)} kcal")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                    ThinBar((totals[Nutrient.KCAL] / targets.kcal).toFloat(), barColor(checks, Nutrient.KCAL))
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        listOf(Nutrient.PROTEIN to targets.protein, Nutrient.CARBS to targets.carbs, Nutrient.FAT to targets.fat).forEach { (n, target) ->
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(n.label, style = MaterialTheme.typography.labelSmall, color = Nd.Label, maxLines = 1)
                                ThinBar(if (target <= 0) 0f else (totals[n] / target).toFloat(), barColor(checks, n))
                                Text("${fmt(totals[n], 0)}/${fmt(target, 0)} g", style = MaterialTheme.typography.labelSmall, color = Nd.Muted, maxLines = 1)
                            }
                        }
                    }
                }
                val missing = catalog.missingNames(diet)
                MissingBox(missing, action = "Ver lista de compras", onClick = onShoppingList)
                val alerts = checks.alerts()
                if (alerts.isEmpty()) {
                    InfoBox { Text("Esta dieta cumpre as tuas metas.", color = Nd.GreenDark, fontWeight = FontWeight.SemiBold) }
                } else {
                    WarnBox {
                        Text("${alerts.size} ${if (alerts.size == 1) "alerta" else "alertas"}",
                            fontWeight = FontWeight.Bold, color = Nd.OrangeText, style = MaterialTheme.typography.bodySmall)
                        alerts.forEach { Text(alertText(it), color = Nd.OrangeText, style = MaterialTheme.typography.bodySmall) }
                    }
                }
                if (alerts.isNotEmpty() || diet.allItems.any(catalog::isMissing))
                    SecondaryButton("Ver sugestões", { onSuggestions(diet) }, Modifier.fillMaxWidth())
            }
            SectionLabel("Adicionar produto", Modifier.padding(top = 4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton("Ler rótulo", onReadLabel, Modifier.weight(1f).heightIn(min = 54.dp))
                SecondaryButton("Código de barras", onBarcode, Modifier.weight(1f).heightIn(min = 54.dp))
            }
            Disclaimer(Modifier.padding(top = 8.dp))
        }
    }
}

/** Linha de definições: título e texto secundário, com linha por baixo. */
@Composable
private fun SettingRow(title: String, subtitle: String? = null, trailing: String? = null, onClick: (() -> Unit)? = null) {
    Column {
        Row(
            Modifier.fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, color = Nd.Ink)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
            }
            if (trailing != null) Text(trailing, color = Nd.Muted)
        }
        Divider()
    }
}

/** O que mais se procura nas Definições: maior e a verde, para se ver logo. */
@Composable
private fun ProfileCard(onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.padding(vertical = 10.dp).fillMaxWidth().clip(shape).background(Nd.GreenSoft).border(1.dp, Nd.Green, shape)
            .clickable(role = Role.Button, onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(48.dp).background(Nd.Green, CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
        }
        Column(Modifier.weight(1f)) {
            Text("Perfil e metas", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Nd.GreenDark)
            Text("Os teus dados, o objetivo e as metas diárias", style = MaterialTheme.typography.bodySmall, color = Nd.Text)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Nd.GreenDark)
    }
}

/** 05 Definições — conta, sincronização, limites, sair. */
@Composable
fun SettingsScreen(
    email: String?,
    lastSync: Long?,
    pendingWrites: Int,
    onEditProfile: () -> Unit,
    onSignOut: () -> Unit,
) {
    var showAbout by remember { mutableStateOf(false) }
    var confirmSignOut by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        AppTopBar("Definições")
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SettingRow("Conta", email ?: "(sem e-mail)")
            ProfileCard(onEditProfile)
            SettingRow(
                "Sincronização",
                when {
                    pendingWrites > 0 -> "$pendingWrites ${if (pendingWrites == 1) "alteração por sincronizar" else "alterações por sincronizar"}"
                    lastSync != null -> "Última: ${formatSync(lastSync)}"
                    else -> "A aguardar o servidor"
                },
            )
            SettingRow("Sobre e limites da app", "Não é aconselhamento clínico", onClick = { showAbout = true })
        }
        SecondaryButton(
            "Terminar sessão",
            onClick = { confirmSignOut = true },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        )
    }

    if (showAbout) AlertDialog(
        onDismissRequest = { showAbout = false },
        title = { Text("Sobre a NutriDespensa") },
        text = {
            Text(
                "Protótipo (MVP) para adultos saudáveis em Portugal. Dá informação geral sobre a dieta face às metas que definiste. " +
                    "Não é aconselhamento clínico e não se destina a pessoas com doenças, grávidas ou menores.\n\n" +
                    "Fontes: rótulos confirmados por ti, Open Food Facts (código de barras) e, para os alimentos genéricos, " +
                    "a Tabela da Composição de Alimentos do Instituto Nacional de Saúde Doutor Ricardo Jorge (INSA), v 7.1, 2026. Os valores lidos nunca são guardados sem a tua confirmação."
            )
        },
        confirmButton = { TextButton(onClick = { showAbout = false }) { Text("Fechar") } },
    )

    if (confirmSignOut) AlertDialog(
        onDismissRequest = { confirmSignOut = false },
        title = { Text(if (pendingWrites > 0) "Há dados por sincronizar" else "Terminar sessão?") },
        text = {
            Text(if (pendingWrites > 0) "Tens $pendingWrites ${if (pendingWrites == 1) "alteração que ainda não chegou" else "alterações que ainda não chegaram"} ao servidor. Se terminares a sessão agora, ${if (pendingWrites == 1) "pode perder-se" else "podem perder-se"}."
            else "Os teus dados ficam guardados. Para voltares, tens de entrar outra vez.")
        },
        confirmButton = { TextButton(onClick = { confirmSignOut = false; onSignOut() }) { Text(if (pendingWrites > 0) "Terminar mesmo assim" else "Terminar", color = Nd.Orange) } },
        dismissButton = { TextButton(onClick = { confirmSignOut = false }) { Text("Cancelar") } },
    )
}

private fun formatSync(t: Long): String {
    val c = Calendar.getInstance().apply { timeInMillis = t }
    val now = Calendar.getInstance()
    val sameDay = c.get(Calendar.YEAR) == now.get(Calendar.YEAR) && c.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR)
    val time = SimpleDateFormat("HH:mm", PT).format(Date(t))
    return if (sameDay) "hoje, $time" else SimpleDateFormat("d MMM, HH:mm", PT).format(Date(t))
}
