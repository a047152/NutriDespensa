package pt.umaia.nutridespensa.ui.screens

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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import pt.umaia.nutridespensa.ui.TopAction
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
    onSettings: () -> Unit,
    onSuggestions: (Diet) -> Unit,
    onBuildDay: () -> Unit,
    onReadLabel: () -> Unit,
    onBarcode: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        AppTopBar("Hoje") { TopAction("Definições", onClick = onSettings) }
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
                MissingBox(missing)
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
                if (alerts.isNotEmpty() || missing.isNotEmpty())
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

/** 05 Definições — conta, consentimento do modelo na nuvem, sincronização, limites, sair. */
@Composable
fun SettingsScreen(
    email: String?,
    cloudConsent: Boolean,
    lastSync: Long?,
    pendingWrites: Int,
    onBack: () -> Unit,
    onEditProfile: () -> Unit,
    onCloudConsent: (Boolean) -> Unit,
    onSignOut: () -> Unit,
) {
    var confirmCloud by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var confirmSignOut by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        AppTopBar("Definições", onBack = onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SettingRow("Conta", email ?: "(sem e-mail)")
            SettingRow("Perfil e metas", trailing = "›", onClick = onEditProfile)
            InfoBox(Modifier.padding(vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Leitura com modelo na nuvem", style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold, color = Nd.Ink, modifier = Modifier.weight(1f))
                    Switch(
                        checked = cloudConsent,
                        onCheckedChange = { on -> if (on) confirmCloud = true else onCloudConsent(false) },
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = Nd.Green,
                            uncheckedTrackColor = Nd.Border, uncheckedThumbColor = Color.White, uncheckedBorderColor = Nd.Border,
                        ),
                    )
                }
                Text(
                    (if (cloudConsent) "Ligado. " else "Desligado. ") +
                        "Se ligares, as fotos de rótulos difíceis são enviadas a um serviço externo. Pedimos sempre antes de cada envio.",
                    style = MaterialTheme.typography.bodySmall, color = Nd.Muted,
                )
            }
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
            onClick = { if (pendingWrites > 0) confirmSignOut = true else onSignOut() },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        )
    }

    if (confirmCloud) AlertDialog(
        onDismissRequest = { confirmCloud = false },
        title = { Text("Ligar a leitura na nuvem?") },
        text = {
            Text(
                "Quando a leitura no telemóvel falhar, poderás enviar a foto do rótulo a um modelo multimodal externo. " +
                    "A foto sai do telemóvel e é tratada por terceiros. Pedimos confirmação antes de cada envio e podes desligar a qualquer momento."
            )
        },
        confirmButton = { TextButton(onClick = { confirmCloud = false; onCloudConsent(true) }) { Text("Ligar") } },
        dismissButton = { TextButton(onClick = { confirmCloud = false }) { Text("Cancelar") } },
    )

    if (showAbout) AlertDialog(
        onDismissRequest = { showAbout = false },
        title = { Text("Sobre a NutriDespensa") },
        text = {
            Text(
                "Protótipo (MVP) para adultos saudáveis em Portugal. Dá informação geral sobre a dieta face às metas que definiste. " +
                    "Não é aconselhamento clínico e não se destina a pessoas com doenças, grávidas ou menores.\n\n" +
                    "Fontes: rótulos confirmados por ti, Open Food Facts (código de barras) e uma tabela de alimentos genéricos " +
                    "baseada na Tabela da Composição de Alimentos do INSA. Os valores lidos nunca são guardados sem a tua confirmação."
            )
        },
        confirmButton = { TextButton(onClick = { showAbout = false }) { Text("Fechar") } },
    )

    if (confirmSignOut) AlertDialog(
        onDismissRequest = { confirmSignOut = false },
        title = { Text("Há dados por sincronizar") },
        text = { Text("Tens $pendingWrites alterações que ainda não chegaram ao servidor. Se terminares a sessão agora, podem perder-se.") },
        confirmButton = { TextButton(onClick = { confirmSignOut = false; onSignOut() }) { Text("Terminar mesmo assim") } },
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
