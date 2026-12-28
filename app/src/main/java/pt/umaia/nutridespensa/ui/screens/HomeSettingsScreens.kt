package pt.umaia.nutridespensa.ui.screens

import pt.umaia.nutridespensa.ui.pressScale
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.offset
import pt.umaia.nutridespensa.ui.Field
import pt.umaia.nutridespensa.ui.ErrorBox
import pt.umaia.nutridespensa.ui.DangerButton
import pt.umaia.nutridespensa.R
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.graphics.painter.Painter
import pt.umaia.nutridespensa.ui.nb
import pt.umaia.nutridespensa.ui.LinkButton
import pt.umaia.nutridespensa.data.GenericFood
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.TextAutoSize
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
    val amount = fmt(c.shownGap, if (unit == "kcal" || c.shownGap >= 10) 0 else 1)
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
    onManual: () -> Unit = {},
    generic: List<GenericFood> = emptyList(),
    onGeneric: (GenericFood) -> Unit = {},
    onChooseOther: (Diet) -> Unit = {},
) {
    var otherWays by remember { mutableStateOf(false) }
    var choosingGeneric by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        AppTopBar("Início")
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
                    Text("Ainda não tens nenhuma dieta.", style = MaterialTheme.typography.titleSmall, color = Nd.Ink)
                    Text("Cria uma dieta com produtos da tua despensa e alimentos genéricos para veres como fica face às metas.",
                        style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
                    PrimaryButton("Nova dieta", onBuildDay, Modifier.fillMaxWidth().padding(top = 4.dp))
                }
            } else {
                val totals = catalog.totals(diet)
                val checks = Analyzer.analyze(totals, targets)
                InfoBox(onClick = onBuildDay) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Dieta de hoje: ${diet.name}", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = Nd.Label,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Abrir a dieta", tint = Nd.Muted, modifier = Modifier.size(20.dp))
                    }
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
                                FitText(n.label, Nd.Label)
                                ThinBar(if (target <= 0) 0f else (totals[n] / target).toFloat(), barColor(checks, n))
                                FitText("${fmt(totals[n], 0)}/${fmt(target, 0)} g", Nd.Muted)
                            }
                        }
                    }
                }
                NoValuesBox(catalog.withoutValues(diet)) { onChooseOther(diet) }
                val missing = catalog.missingNames(diet)
                MissingBox(missing, action = "Ver lista de compras", onClick = onShoppingList)
                val alerts = checks.alerts()
                if (alerts.isEmpty()) {
                    InfoBox { Text("Esta dieta cumpre as tuas metas.", color = Nd.GreenDark, fontWeight = FontWeight.SemiBold) }
                } else {
                    WarnBox {
                        Text("${alerts.size} ${if (alerts.size == 1) "alerta" else "alertas"}",
                            fontWeight = FontWeight.Bold, color = Nd.OrangeText, style = MaterialTheme.typography.bodySmall)
                        alerts.forEach { Text(alertText(it).nb(), color = Nd.OrangeText, style = MaterialTheme.typography.bodySmall) }
                    }
                }
                if (alerts.isNotEmpty() || diet.allItems.any(catalog::isMissing))
                    PrimaryButton("Ver sugestões", { onSuggestions(diet) }, Modifier.fillMaxWidth())
            }
            SectionLabel("Adicionar produto", Modifier.padding(top = 4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton("Ler rótulo", onReadLabel, Modifier.weight(1f).heightIn(min = 54.dp))
                SecondaryButton("Código de barras", onBarcode, Modifier.weight(1f).heightIn(min = 54.dp))
            }
            LinkButton("Outras formas", { otherWays = true }, Modifier.align(Alignment.CenterHorizontally))
            Disclaimer()
        }
    }
    if (otherWays) OtherWaysSheet(onDismiss = { otherWays = false }, onManual = { otherWays = false; onManual() },
        onGeneric = { otherWays = false; choosingGeneric = true })
    if (choosingGeneric) GenericFoodSheet(generic, onDismiss = { choosingGeneric = false },
        onManual = { choosingGeneric = false; onManual() }) { choosingGeneric = false; onGeneric(it) }
}

/** Uma linha só: com letra grande encolhe em vez de perder a última letra. */
@Composable
private fun FitText(text: String, color: Color) = Text(text, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1,
    autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = MaterialTheme.typography.labelSmall.fontSize, stepSize = 0.5.sp))

/** Linha de definições: título e texto secundário, com linha por baixo. */
@Composable
private fun SettingRow(title: String, subtitle: String? = null, onClick: (() -> Unit)? = null) {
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
            // Só as linhas que abrem alguma coisa têm seta.
            if (onClick != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Nd.Muted)
        }
        Divider()
    }
}

/** O que mais se procura nas Definições: maior e a verde, para se ver logo. */
@Composable
private fun MainCard(icon: Painter, title: String, text: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().pressScale(source).clip(shape).background(Nd.GreenSoft).border(1.dp, Nd.Green, shape)
            .clickable(source, LocalIndication.current, role = Role.Button, onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(48.dp).background(Nd.Green, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Nd.GreenDark)
            Text(text, style = MaterialTheme.typography.bodySmall, color = Nd.Text)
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
    onEditGoals: () -> Unit = {},
    online: Boolean = true,
    /** A conta tem palavra-passe? Se não, confirma-se com o Google. */
    usesPassword: Boolean = true,
    onDeleteAccount: (password: String?) -> Unit = {},
) {
    var deletingAccount by remember { mutableStateOf(false) }
    var showAccount by remember { mutableStateOf(false) }
    var showData by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var confirmSignOut by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        AppTopBar("Definições")
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MainCard(rememberVectorPainter(Icons.Filled.Person), "Perfil", "Idade, altura, peso e atividade", onEditProfile)
                MainCard(painterResource(R.drawable.ic_flag), "Metas", "Objetivo e metas diárias", onEditGoals)
            }
            Divider()
            SettingRow("Conta", email ?: "(sem e-mail)", onClick = { showAccount = true })
            SettingRow(
                "Sincronização",
                when {
                    pendingWrites > 0 -> "$pendingWrites ${if (pendingWrites == 1) "alteração por sincronizar" else "alterações por sincronizar"}"
                    lastSync != null -> "Última: ${formatSync(lastSync)}"
                    else -> "A aguardar o servidor"
                },
            )
            SettingRow("Os teus dados", "O que fica guardado e para quê", onClick = { showData = true })
            SettingRow("Sobre e limites da app", "Não é aconselhamento clínico", onClick = { showAbout = true })
        }
        SecondaryButton(
            "Terminar sessão",
            onClick = { confirmSignOut = true },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        )
    }

    if (showAccount) AlertDialog(
        onDismissRequest = { showAccount = false },
        title = { Text("Conta") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(email ?: "(sem e-mail)", color = Nd.Ink)
                Text(if (usesPassword) "Entras com e-mail e palavra-passe." else "Entras com a conta Google.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            // Na mesma linha, mas em lados opostos, para não se carregar num pelo outro.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                // Recua a margem de dentro do botão: o texto fica alinhado com o resto da janela.
                TextButton(onClick = { showAccount = false; deletingAccount = true }, Modifier.offset(x = (-12).dp)) { Text("Apagar conta", color = Nd.Red) }
                TextButton(onClick = { showAccount = false }) { Text("Fechar") }
            }
        },
    )

    if (showData) AlertDialog(
        onDismissRequest = { showData = false },
        title = { Text("Os teus dados") },
        text = {
            Text(
                "Ficam guardados na tua conta, na internet (Firebase, da Google): o e-mail, o perfil, as metas, a despensa, as dietas e a lista de compras. " +
                    "Outros utilizadores da app não os podem ver.\n\n" +
                    "A idade, o sexo, a altura, o peso e a atividade servem só para calcular as metas.\n\n" +
                    "As fotos dos rótulos são lidas no telemóvel e a app não as guarda. Os códigos de barras são procurados no Open Food Facts.\n\n" +
                    "Para apagar tudo, abre “Conta” e toca em “Apagar conta”.",
                Modifier.verticalScroll(rememberScrollState()),
            )
        },
        confirmButton = { TextButton(onClick = { showData = false }) { Text("Fechar") } },
    )

    if (deletingAccount) DeleteAccountDialog(online, usesPassword, onDismiss = { deletingAccount = false }) { deletingAccount = false; onDeleteAccount(it) }

    if (showAbout) AlertDialog(
        onDismissRequest = { showAbout = false },
        title = { Text("Sobre a NutriDespensa") },
        text = {
            Text(
                "App para adultos saudáveis em Portugal, feita num projeto académico. Dá informação geral sobre a dieta face às metas que definiste. " +
                    "Não é aconselhamento clínico e não se destina a pessoas com doenças, grávidas ou menores.\n\n" +
                    "Fontes: rótulos confirmados por ti, Open Food Facts (código de barras) e, para os alimentos genéricos, " +
                    "a Tabela da Composição de Alimentos do Instituto Nacional de Saúde Doutor Ricardo Jorge (INSA), v 7.1, 2026. Os valores lidos nunca são guardados sem a tua confirmação.",
                Modifier.verticalScroll(rememberScrollState()),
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
        confirmButton = {
            val leave = { confirmSignOut = false; onSignOut() }
            if (pendingWrites > 0) DangerButton("Terminar mesmo assim", leave) else TextButton(onClick = leave) { Text("Terminar") }
        },
        dismissButton = { TextButton(onClick = { confirmSignOut = false }) { Text("Cancelar") } },
    )
}

/** Apagar a conta não se pode anular: explica o que se perde e confirma quem é. */
@Composable
private fun DeleteAccountDialog(online: Boolean, usesPassword: Boolean, onDismiss: () -> Unit, onConfirm: (password: String?) -> Unit) {
    var password by remember { mutableStateOf("") }
    val ready = online && (!usesPassword || password.isNotEmpty())
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Apagar a conta?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("São apagados para sempre a conta, o perfil, as metas, a despensa, as dietas e a lista de compras. Não se pode anular.")
                if (!online) ErrorBox("É preciso rede para apagar a conta.")
                else if (usesPassword) Field("Escreve a palavra-passe para confirmar", password, { password = it }, password = true,
                    autofill = ContentType.Password, onDone = { if (ready) onConfirm(password) })
                else Text("A seguir, escolhe a tua conta Google para confirmar.", style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
            }
        },
        confirmButton = { DangerButton("Apagar para sempre", { onConfirm(password.takeIf { usesPassword }) }, enabled = ready) },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

private fun formatSync(t: Long): String {
    val c = Calendar.getInstance().apply { timeInMillis = t }
    val now = Calendar.getInstance()
    val sameDay = c.get(Calendar.YEAR) == now.get(Calendar.YEAR) && c.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR)
    val time = SimpleDateFormat("HH:mm", PT).format(Date(t))
    return if (sameDay) "hoje, $time" else SimpleDateFormat("d MMM, HH:mm", PT).format(Date(t))
}
