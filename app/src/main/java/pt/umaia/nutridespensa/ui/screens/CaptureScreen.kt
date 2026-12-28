package pt.umaia.nutridespensa.ui.screens

import pt.umaia.nutridespensa.ui.rememberSheetClose
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.animation.animateColorAsState
import androidx.activity.compose.LocalActivity
import pt.umaia.nutridespensa.ui.nb
import pt.umaia.nutridespensa.ui.SearchField
import pt.umaia.nutridespensa.ui.ErrorBox
import pt.umaia.nutridespensa.ui.SectionLabel
import pt.umaia.nutridespensa.ui.InfoBox
import pt.umaia.nutridespensa.ui.EaseOut
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import pt.umaia.nutridespensa.ui.fmt
import pt.umaia.nutridespensa.ui.Divider
import pt.umaia.nutridespensa.domain.Search
import pt.umaia.nutridespensa.data.GenericFood
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import pt.umaia.nutridespensa.R
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.runtime.saveable.rememberSaveable
import pt.umaia.nutridespensa.ui.Field
import pt.umaia.nutridespensa.domain.BarcodeValidator
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import pt.umaia.nutridespensa.ui.PrimaryButton
import pt.umaia.nutridespensa.ui.SecondaryButton
import pt.umaia.nutridespensa.ui.WarnBox
import pt.umaia.nutridespensa.ui.theme.Nd
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.launch
import pt.umaia.nutridespensa.data.BarcodeReader
import pt.umaia.nutridespensa.data.LabelReading
import pt.umaia.nutridespensa.data.MlKitLabelReader
import pt.umaia.nutridespensa.data.OpenFoodFacts
import pt.umaia.nutridespensa.ui.AppTopBar
import pt.umaia.nutridespensa.ui.StatusColors
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

enum class CaptureMode { LABEL, BARCODE }

/**
 * 06 Captura — foto do rótulo (ML Kit Text Recognition, no telemóvel) ou código de barras
 * (ML Kit Barcode → Open Food Facts). Qualquer resultado segue para 07 para ser confirmado.
 */
@androidx.annotation.OptIn(ExperimentalGetImage::class)
@Composable
fun CaptureScreen(
    initialMode: CaptureMode,
    online: Boolean,
    onBack: () -> Unit,
    /** Devolve true se o código já existir na despensa (e nesse caso já abriu o produto). */
    onKnownBarcode: (String) -> Boolean,
    /** O 2.º valor é o código lido antes, se não foi encontrado no Open Food Facts. */
    onLabelRead: (LabelReading, String?) -> Unit,
    onBarcodeFound: (barcode: String, found: OpenFoodFacts.Lookup.Found, millis: Long) -> Unit,
    onManual: (String?) -> Unit,
    generic: List<GenericFood> = emptyList(),
    onGeneric: (GenericFood) -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var mode by rememberSaveable { mutableStateOf(initialMode) }
    var busy by remember { mutableStateOf(false) }
    // O que se está a fazer: ao tentar outra vez um código, o separador já é o do rótulo.
    var searching by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var offlineBarcode by remember { mutableStateOf(false) }

    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    // O Android deixou de perguntar (acontece depois de duas recusas): só se muda nas definições do telemóvel.
    var blocked by rememberSaveable { mutableStateOf(false) }
    val activity = LocalActivity.current
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasPermission = it
        blocked = !it && activity != null && !activity.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)
    }
    val haptics = LocalHapticFeedback.current
    var light by remember { mutableStateOf(false) }
    val hasLight = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH) }

    // Código que não deu resultado: fica guardado com o produto, para o reconhecer da próxima vez.
    var pendingBarcode by rememberSaveable { mutableStateOf<String?>(null) }
    // Código cuja procura falhou. A câmara continua a vê-lo: sem isto procurava-o sem parar e o erro piscava.
    var failedBarcode by remember { mutableStateOf<String?>(null) }
    // Código que não existe no Open Food Facts. Pode ser só um número mal escrito: dá para o corrigir sem recomeçar.
    var notFound by remember { mutableStateOf<String?>(null) }
    val currentOnKnown by rememberUpdatedState(onKnownBarcode)
    val currentOnLabel by rememberUpdatedState(onLabelRead)
    val currentOnBarcode by rememberUpdatedState(onBarcodeFound)
    val currentOnline by rememberUpdatedState(online)
    val currentMode by rememberUpdatedState(mode)

    fun processImage(image: InputImage, after: () -> Unit = {}) {
        busy = true; searching = false; message = null
        scope.launch {
            try {
                val reading = MlKitLabelReader.read(image)
                currentOnLabel(reading, pendingBarcode)
            } catch (e: Exception) {
                Log.w("NutriOCR", "falha na leitura", e)
                message = "Não foi possível ler o rótulo. Tenta outra vez ou introduz os valores à mão."
            } finally {
                busy = false
                after()
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) runCatching { InputImage.fromFilePath(context, uri) }
            .onSuccess { processImage(it) }
            .onFailure { message = "Não foi possível abrir a imagem." }
    }

    val controller = remember { LifecycleCameraController(context) }
    // Ao voltar das definições do Android, a câmara abre logo se a permissão já tiver sido dada.
    LifecycleResumeEffect(Unit) {
        hasPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        onPauseOrDispose { if (light) { light = false; controller.enableTorch(false) } }
    }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val handlingBarcode = remember { AtomicBoolean(false) }
    // Escrever o código à mão, quando a câmara não o consegue ler.
    var typing by remember { mutableStateOf(false) }
    var otherWays by remember { mutableStateOf(false) }
    var choosingGeneric by remember { mutableStateOf(false) }
    val currentTyping by rememberUpdatedState(typing || choosingGeneric || otherWays)

    /** Procura o código (lido pela câmara ou escrito à mão) no Open Food Facts. */
    fun lookupBarcode(code: String) {
        if (!handlingBarcode.compareAndSet(false, true)) return
        // Já existe na despensa: soma a esse produto (o ecrã muda, por isso não se lê mais nada).
        if (currentOnKnown(code)) return
        pendingBarcode = code
        failedBarcode = null
        notFound = null
        scope.launch {
            if (!currentOnline) {
                offlineBarcode = true
                handlingBarcode.set(false)
                mode = CaptureMode.LABEL
                return@launch
            }
            busy = true; searching = true; message = null; offlineBarcode = false
            val start = System.currentTimeMillis()
            val r = OpenFoodFacts.lookup(code)
            val ms = System.currentTimeMillis() - start
            Log.i("NutriOFF", "código $code → $r em $ms ms")
            busy = false
            when (r) {
                is OpenFoodFacts.Lookup.Found -> currentOnBarcode(code, r, ms)
                OpenFoodFacts.Lookup.NotFound -> {
                    notFound = code
                    // Sem câmara não há rótulo para fotografar: fica-se onde se pode corrigir o código.
                    if (hasPermission) mode = CaptureMode.LABEL
                }
                OpenFoodFacts.Lookup.NoNetwork -> { offlineBarcode = true; mode = CaptureMode.LABEL }
                is OpenFoodFacts.Lookup.Error -> { message = r.message; failedBarcode = code }
            }
            handlingBarcode.set(false)
        }
    }

    DisposableEffect(hasPermission) {
        if (hasPermission) {
            controller.setEnabledUseCases(CameraController.IMAGE_CAPTURE or CameraController.IMAGE_ANALYSIS)
            controller.setImageAnalysisAnalyzer(analysisExecutor) { proxy: ImageProxy ->
                val media = proxy.image
                if (currentMode != CaptureMode.BARCODE || media == null || handlingBarcode.get()) {
                    proxy.close(); return@setImageAnalysisAnalyzer
                }
                val input = InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees)
                BarcodeReader.scanner.process(input)
                    .addOnSuccessListener { codes ->
                        val code = codes.firstOrNull()?.rawValue
                        if (code != null && code != failedBarcode && !currentTyping && !handlingBarcode.get()) {
                            // Sente-se que já leu e pode-se baixar o telemóvel. Só uma vez por código.
                            if (code != pendingBarcode) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            lookupBarcode(code)
                        }
                    }
                    .addOnCompleteListener { proxy.close() }
            }
            controller.bindToLifecycle(lifecycleOwner)
        }
        onDispose { controller.unbind() }
    }
    DisposableEffect(Unit) { onDispose { analysisExecutor.shutdown() } }

    fun takePhoto() {
        busy = true; searching = false; message = null
        controller.takePicture(ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val media = image.image
                if (media == null) { image.close(); busy = false; return }
                processImage(InputImage.fromMediaImage(media, image.imageInfo.rotationDegrees)) { image.close() }
            }

            override fun onError(exception: ImageCaptureException) {
                busy = false
                Log.w("NutriOCR", "erro na câmara", exception)
                message = "Não foi possível tirar a foto. Tenta outra vez."
            }
        })
    }

    Column(Modifier.fillMaxSize()) {
        AppTopBar("Adicionar produto", onBack = onBack)
        // Seletor Rótulo / Código de barras em pílula, como no desenho.
        Row(
            Modifier.fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(50))
                .border(1.5.dp, Nd.Green, RoundedCornerShape(50)).selectableGroup(),
        ) {
            CaptureMode.entries.forEach { m ->
                val on = mode == m
                val fill by animateColorAsState(if (on) Nd.Green else Color.White, tween(150), label = "mode")
                val ink by animateColorAsState(if (on) Color.White else Nd.GreenDark, tween(150), label = "modeText")
                Box(
                    Modifier.weight(1f).heightIn(min = 48.dp).background(fill)
                        .selectable(selected = on, role = Role.Tab) { mode = m; message = null; offlineBarcode = false; pendingBarcode = null; failedBarcode = null; notFound = null }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (m == CaptureMode.LABEL) "Rótulo" else "Código de barras",
                        style = MaterialTheme.typography.labelMedium,
                        color = ink,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }

        val manual = { onManual(pendingBarcode) }
        val gallery = { galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
        Box(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(10.dp))
                .background(if (hasPermission) Color(0xFF26332A) else Color.White),
            contentAlignment = Alignment.Center,
        ) {
            if (hasPermission) {
                AndroidView(
                    factory = { ctx -> PreviewView(ctx).also { it.controller = controller } },
                    modifier = Modifier.fillMaxSize(),
                )
                // Guia de enquadramento tracejada
                Box(
                    Modifier.fillMaxWidth(if (mode == CaptureMode.LABEL) 0.72f else 0.75f)
                        .fillMaxSize(if (mode == CaptureMode.LABEL) 0.78f else 0.3f)
                        .drawBehind {
                            drawRoundRect(
                                // Por baixo do branco, para se ver também num rótulo claro.
                                color = Color.Black.copy(alpha = 0.45f),
                                cornerRadius = CornerRadius(4.dp.toPx()),
                                style = Stroke(width = 4.dp.toPx()),
                            )
                            drawRoundRect(
                                color = Color.White,
                                cornerRadius = CornerRadius(4.dp.toPx()),
                                style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))),
                            )
                        },
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Text(
                        if (mode == CaptureMode.LABEL) "Enquadra a tabela nutricional" else "Aponta para o código de barras",
                        color = Color.White, style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(10.dp).background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
                if (hasLight) IconButton(
                    onClick = { light = !light; controller.enableTorch(light) },
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).background(Color.Black.copy(alpha = 0.45f), CircleShape),
                ) {
                    Icon(painterResource(if (light) R.drawable.ic_flash_on else R.drawable.ic_flash_off),
                        contentDescription = if (light) "Desligar a luz" else "Ligar a luz", tint = Color.White)
                }
            } else {
                // Sem câmara não há nada para enquadrar: o espaço serve para explicar e para as outras formas.
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    InfoBox {
                        Text(if (mode == CaptureMode.LABEL) "Ler o rótulo com a câmara" else "Ler o código com a câmara",
                            style = MaterialTheme.typography.titleSmall, color = Nd.Ink)
                        Text(if (blocked) "O acesso à câmara está desligado. Liga-o em Permissões, nas definições do telemóvel, ou usa uma das formas em baixo."
                            else "A app usa a câmara só para ler rótulos e códigos de barras. Se preferires, usa uma das formas em baixo.",
                            style = MaterialTheme.typography.bodySmall, color = Nd.Text)
                        // O Android só pergunta depois deste toque, quando já se sabe para que serve.
                        if (!blocked) PrimaryButton("Permitir câmara", { permissionLauncher.launch(Manifest.permission.CAMERA) }, Modifier.fillMaxWidth().padding(top = 4.dp))
                        else PrimaryButton("Abrir definições do telemóvel", {
                            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                        }, Modifier.fillMaxWidth().padding(top = 4.dp))
                    }
                    SectionLabel("Outras formas")
                    OtherWays(onManual = manual, onGeneric = { choosingGeneric = true }, onGallery = gallery.takeIf { mode == CaptureMode.LABEL },
                        onTypeCode = { typing = true }.takeIf { mode == CaptureMode.BARCODE }, enabled = !busy)
                }
            }
            // Por cima de tudo: também se vê com uma foto da galeria e sem acesso à câmara.
            if (busy) BusyOverlay(if (searching) "A procurar o produto…" else "A ler o rótulo…")
        }

        if (offlineBarcode) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                WarnBox {
                    Text(
                        "Não foi possível procurar este código (sem rede). " + (if (hasPermission) "Lê o rótulo ou introduz os valores à mão." else "Introduz os valores à mão.") +
                            " Quando a rede voltar, podes tentar outra vez.",
                        color = Nd.OrangeText, style = MaterialTheme.typography.bodySmall,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pendingBarcode?.let { SecondaryButton("Tentar outra vez", { lookupBarcode(it) }, Modifier.weight(1f), enabled = online && !busy) }
                    // Sem câmara, já está nas “Outras formas”, lá em cima.
                    if (hasPermission) SecondaryButton("Introduzir à mão", manual, Modifier.weight(1f))
                }
            }
        }
        message?.let { ErrorBox(it, Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) }
        notFound?.let { NotFoundBox(it, canPhotograph = hasPermission) { typing = true } }
        failedBarcode?.let { code ->
            SecondaryButton("Tentar outra vez", { lookupBarcode(code) }, Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp), enabled = !busy)
        }

        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (mode == CaptureMode.LABEL && hasPermission) ShutterButton(enabled = !busy) { takePhoto() }
            // Sem câmara, escrever o código é a primeira das “Outras formas”, lá em cima.
            if (mode == CaptureMode.BARCODE && hasPermission) SecondaryButton(
                "Escrever o código de barras", { typing = true }, Modifier.fillMaxWidth(), enabled = !busy,
            )
            if (hasPermission) SecondaryButton("Outras formas", { otherWays = true }, Modifier.fillMaxWidth(), enabled = !busy)
        }
    }
    if (otherWays) {
        fun pick(action: () -> Unit) { otherWays = false; action() }
        OtherWaysSheet(onDismiss = { otherWays = false }, onManual = { pick { onManual(pendingBarcode) } }, onGeneric = { pick { choosingGeneric = true } },
            onGallery = if (mode == CaptureMode.LABEL) ({
                pick { galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            }) else null)
    }
    if (choosingGeneric) GenericFoodSheet(generic, onDismiss = { choosingGeneric = false },
        onManual = { choosingGeneric = false; onManual(pendingBarcode) }) { choosingGeneric = false; onGeneric(it) }
    if (typing) BarcodeDialog(notFound.orEmpty(), onDismiss = { typing = false }) { code -> typing = false; lookupBarcode(code) }
}

/** O código não está no Open Food Facts: não é um erro, por isso é laranja, e diz por onde continuar. */
@Composable
internal fun NotFoundBox(code: String, canPhotograph: Boolean, onCorrect: () -> Unit) =
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        WarnBox(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            Text("O código $code não está no Open Food Facts. Confirma os números ou " + if (canPhotograph) "fotografa o rótulo." else "escreve os valores do rótulo.",
                color = Nd.OrangeText, style = MaterialTheme.typography.bodySmall)
        }
        // “Introduzir à mão” já está nas “Outras formas”.
        SecondaryButton("Corrigir o código", onCorrect, Modifier.fillMaxWidth())
    }

/** Botão de tirar a foto: anel verde com o centro cheio, que encolhe enquanto se carrega. */
@Composable
private fun ShutterButton(enabled: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.88f else 1f, tween(120, easing = EaseOut), label = "shutter")
    val color = if (enabled) Nd.Green else Nd.Off
    Box(
        Modifier.size(68.dp).clip(CircleShape).border(4.dp, color, CircleShape)
            .clickable(source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Tirar foto" },
        contentAlignment = Alignment.Center,
    ) { Box(Modifier.size(50.dp).graphicsLayer { scaleX = scale; scaleY = scale }.background(color, CircleShape)) }
}

/** As formas de adicionar um produto sem a câmara, cada uma com o que faz. */
@Composable
internal fun OtherWays(onManual: () -> Unit, onGeneric: () -> Unit, onGallery: (() -> Unit)? = null, onTypeCode: (() -> Unit)? = null, enabled: Boolean = true) {
    @Composable
    fun Way(icon: Int, title: String, text: String, onClick: () -> Unit) {
        Row(
            Modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Button, onClick = onClick).heightIn(min = 56.dp).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(painterResource(icon), contentDescription = null, tint = Nd.Green)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = Nd.Ink)
                Text(text, style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Nd.Muted)
        }
        Divider()
    }
    Column {
        if (onTypeCode != null) Way(R.drawable.ic_barcode, "Escrever o código de barras", "Os números que estão por baixo das barras", onTypeCode)
        Way(R.drawable.ic_list, "Tabela INSA", "Valores genéricos, para fruta, legumes, carne ou peixe", onGeneric)
        Way(R.drawable.ic_edit, "Introduzir à mão", "Copias os valores do rótulo", onManual)
        if (onGallery != null) Way(R.drawable.ic_photo, "Escolher da galeria", "Lê uma foto do rótulo que já tenhas", onGallery)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OtherWaysSheet(onDismiss: () -> Unit, onManual: () -> Unit, onGeneric: () -> Unit, onGallery: (() -> Unit)? = null) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val close = rememberSheetClose(sheet)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = Color.White) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Outras formas de adicionar", style = MaterialTheme.typography.titleMedium, color = Nd.Ink, modifier = Modifier.semantics { heading() })
            OtherWays({ close(onManual) }, { close(onGeneric) }, onGallery?.let { { close(it) } })
        }
    }
}

/** Diz o que a app está a fazer e segura os toques enquanto não acaba. */
@Composable
internal fun BusyOverlay(text: String) = Column(
    Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).pointerInput(Unit) { detectTapGestures { } }
        .semantics { liveRegion = LiveRegionMode.Polite },
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
) {
    CircularProgressIndicator(color = Color.White)
    Text(text, color = Color.White, style = MaterialTheme.typography.titleSmall)
}

/** Escolher um alimento genérico da tabela INSA. Os valores ainda se confirmam no ecrã seguinte. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GenericFoodSheet(foods: List<GenericFood>, onDismiss: () -> Unit, onManual: (() -> Unit)? = null, onPick: (GenericFood) -> Unit) {
    var query by remember { mutableStateOf("") }
    val rows = Search.ranked(foods.filter { Search.matches(query, it.name) }, query) { it.name }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val close = rememberSheetClose(sheet)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = Color.White) {
        // Sempre com a mesma altura: ao pesquisar, os resultados não fogem do dedo.
        Column(Modifier.fillMaxHeight(0.92f).padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Tabela INSA", style = MaterialTheme.typography.titleMedium, color = Nd.Ink, modifier = Modifier.semantics { heading() })
            Text("Valores genéricos, para alimentos sem rótulo, como fruta ou legumes.", style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
            SearchField(query, { query = it })
            LazyColumn(Modifier.weight(1f)) {
                foodGroups(rows, query, { it.category }, { it.id }) { f ->
                    Column(Modifier.fillMaxWidth().clickable { close { onPick(f) } }.padding(vertical = 10.dp)) {
                        Text(Search.displayName(f.name).nb(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Nd.Ink)
                        Text("${f.per100.kcal?.let { fmt(it, 0) } ?: "?"} kcal /100 g".nb(), style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
                    }
                    Divider()
                }
                if (rows.isEmpty()) item {
                    Text("Nada encontrado com “${query.trim()}”.", Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
                    if (onManual != null) SecondaryButton("Introduzir à mão", { close(onManual) }, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

/** Alimentos separados por grupo (Cereais, Carne, Fruta…). Ao pesquisar, uma lista só, com os mais prováveis em cima. */
internal fun <T> LazyListScope.foodGroups(rows: List<T>, query: String, group: (T) -> String, id: (T) -> String, row: @Composable (T) -> Unit) {
    if (query.isNotBlank()) { items(rows, key = id) { row(it) }; return }
    rows.groupBy(group).forEach { (name, foods) ->
        item(key = "grupo-$name") { SectionLabel(name, Modifier.padding(top = 14.dp, bottom = 2.dp)) }
        items(foods, key = id) { row(it) }
    }
}

/** Escrever à mão os números que estão por baixo das barras. */
@Composable
private fun BarcodeDialog(initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var code by remember { mutableStateOf(initial) }
    var error by remember { mutableStateOf<String?>(null) }
    fun submit() {
        error = BarcodeValidator.validate(code)
        if (error == null) onConfirm(code)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Escrever o código de barras") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Escreve todos os números que estão por baixo das barras.", style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
                Field(
                    "Código de barras", code, { t -> code = t.filter { it in '0'..'9' }.take(13); error = null },
                    placeholder = "Ex.: 5601234567890", keyboardType = KeyboardType.Number, error = error, onDone = ::submit, autoFocus = true,
                )
            }
        },
        confirmButton = {
            TextButton(enabled = code.isNotEmpty(), onClick = ::submit) { Text("Procurar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
