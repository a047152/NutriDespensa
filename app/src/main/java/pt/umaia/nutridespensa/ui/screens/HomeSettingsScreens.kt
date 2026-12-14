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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pt.umaia.nutridespensa.data.Diet
import pt.umaia.nutridespensa.data.Nutrient
import pt.umaia.nutridespensa.data.Targets
import pt.umaia.nutridespensa.domain.Analyzer
import pt.umaia.nutridespensa.domain.FoodCatalog
import pt.umaia.nutridespensa.domain.NutrientCheck
import pt.umaia.nutridespensa.domain.Status
import pt.umaia.nutridespensa.ui.AppTopBar
import pt.umaia.nutridespensa.ui.Disclaimer
import pt.umaia.nutridespensa.ui.ProgressRow
import pt.umaia.nutridespensa.ui.StatusColors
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
        AppTopBar("Hoje") {
            IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, contentDescription = "Definições") }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (diet == null || diet.isEmpty) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Ainda não montaste nenhum dia.", style = MaterialTheme.typography.titleMedium)
                        Text("Monta um dia com produtos da tua despensa e alimentos genéricos para veres como fica face às metas.",
                            style = MaterialTheme.typography.bodySmall)
                        Button(onClick = onBuildDay) { Text("Montar dia") }
                    }
                }
            } else {
                val totals = catalog.totals(diet)
                val checks = Analyzer.analyze(totals, targets)
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Dieta: ${diet.name}", style = MaterialTheme.typography.titleMedium)
                        ProgressRow("Energia", totals[Nutrient.KCAL], targets.kcal, "kcal", null)
                        Text(
                            "P ${fmt(totals[Nutrient.PROTEIN], 0)}/${fmt(targets.protein, 0)} g · " +
                                "H ${fmt(totals[Nutrient.CARBS], 0)}/${fmt(targets.carbs, 0)} g · " +
                                "G ${fmt(totals[Nutrient.FAT], 0)}/${fmt(targets.fat, 0)} g",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                val alerts = checks.filter { it.status != Status.OK && it.nutrient != Nutrient.KCAL }
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (alerts.isEmpty()) {
                            Text("Este dia cumpre as tuas metas.", color = StatusColors.ok, fontWeight = FontWeight.SemiBold)
                        } else {
                            Text("${alerts.size} ${if (alerts.size == 1) "alerta" else "alertas"}", fontWeight = FontWeight.SemiBold)
                            alerts.forEach { Text(alertText(it), color = StatusColors.of(it.status)) }
                            Button(onClick = { onSuggestions(diet) }) { Text("Ver sugestões") }
                        }
                    }
                }
            }
            Text("Adicionar produto", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onReadLabel, modifier = Modifier.weight(1f)) { Text("Ler rótulo") }
                OutlinedButton(onClick = onBarcode, modifier = Modifier.weight(1f)) { Text("Código de barras") }
            }
            Disclaimer()
        }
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
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            ListItem(headlineContent = { Text("Conta") }, supportingContent = { Text(email ?: "(sem e-mail)") })
            HorizontalDivider()
            ListItem(
                headlineContent = { Text("Perfil e metas") },
                trailingContent = { Text("›") },
                modifier = Modifier.clickable(onClick = onEditProfile),
            )
            HorizontalDivider()
            ListItem(
                headlineContent = { Text("Leitura com modelo na nuvem") },
                supportingContent = {
                    Text(
                        (if (cloudConsent) "Ligado. " else "Desligado. ") +
                            "Se ligares, as fotos de rótulos difíceis são enviadas a um serviço externo. Pedimos sempre antes de cada envio."
                    )
                },
                trailingContent = {
                    Switch(checked = cloudConsent, onCheckedChange = { on -> if (on) confirmCloud = true else onCloudConsent(false) })
                },
            )
            HorizontalDivider()
            ListItem(
                headlineContent = { Text("Sincronização") },
                supportingContent = {
                    Text(
                        when {
                            pendingWrites > 0 -> "$pendingWrites ${if (pendingWrites == 1) "alteração por sincronizar" else "alterações por sincronizar"}"
                            lastSync != null -> "Última: ${formatSync(lastSync)}"
                            else -> "A aguardar o servidor"
                        }
                    )
                },
            )
            HorizontalDivider()
            ListItem(
                headlineContent = { Text("Sobre e limites da app") },
                supportingContent = { Text("Não é aconselhamento clínico") },
                modifier = Modifier.clickable { showAbout = true },
            )
        }
        OutlinedButton(
            onClick = { if (pendingWrites > 0) confirmSignOut = true else onSignOut() },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        ) { Text("Terminar sessão") }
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
