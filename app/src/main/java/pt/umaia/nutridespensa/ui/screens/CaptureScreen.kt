package pt.umaia.nutridespensa.ui.screens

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
import pt.umaia.nutridespensa.ui.LinkButton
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
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(initialMode) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var offlineBarcode by remember { mutableStateOf(false) }

    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var askedOnce by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasPermission = it; askedOnce = true
    }
    LaunchedEffect(Unit) { if (!hasPermission) permissionLauncher.launch(Manifest.permission.CAMERA) }

    // Código que não deu resultado: fica guardado com o produto, para o reconhecer da próxima vez.
    var pendingBarcode by remember { mutableStateOf<String?>(null) }
    val currentOnKnown by rememberUpdatedState(onKnownBarcode)
    val currentOnLabel by rememberUpdatedState(onLabelRead)
    val currentOnBarcode by rememberUpdatedState(onBarcodeFound)
    val currentOnline by rememberUpdatedState(online)
    val currentMode by rememberUpdatedState(mode)

    fun processImage(image: InputImage, after: () -> Unit = {}) {
        busy = true; message = null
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
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val handlingBarcode = remember { AtomicBoolean(false) }
    // Escrever o código à mão, quando a câmara não o consegue ler.
    var typing by remember { mutableStateOf(false) }
    val currentTyping by rememberUpdatedState(typing)

    /** Procura o código (lido pela câmara ou escrito à mão) no Open Food Facts. */
    fun lookupBarcode(code: String) {
        if (!handlingBarcode.compareAndSet(false, true)) return
        // Já existe na despensa: soma a esse produto (o ecrã muda, por isso não se lê mais nada).
        if (currentOnKnown(code)) return
        pendingBarcode = code
        scope.launch {
            if (!currentOnline) {
                offlineBarcode = true
                handlingBarcode.set(false)
                mode = CaptureMode.LABEL
                return@launch
            }
            busy = true; message = null
            val start = System.currentTimeMillis()
            val r = OpenFoodFacts.lookup(code)
            val ms = System.currentTimeMillis() - start
            Log.i("NutriOFF", "código $code → $r em $ms ms")
            busy = false
            when (r) {
                is OpenFoodFacts.Lookup.Found -> currentOnBarcode(code, r, ms)
                OpenFoodFacts.Lookup.NotFound -> {
                    message = "Código $code não encontrado no Open Food Facts. Fotografa o rótulo."
                    mode = CaptureMode.LABEL
                }
                OpenFoodFacts.Lookup.NoNetwork -> { offlineBarcode = true; mode = CaptureMode.LABEL }
                is OpenFoodFacts.Lookup.Error -> message = r.message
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
                        if (code != null && !currentTyping) lookupBarcode(code)
                    }
                    .addOnCompleteListener { proxy.close() }
            }
            controller.bindToLifecycle(lifecycleOwner)
        }
        onDispose { controller.unbind() }
    }
    DisposableEffect(Unit) { onDispose { analysisExecutor.shutdown() } }

    fun takePhoto() {
        busy = true; message = null
        controller.takePicture(ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val media = image.image
                if (media == null) { image.close(); busy = false; return }
                processImage(InputImage.fromMediaImage(media, image.imageInfo.rotationDegrees)) { image.close() }
            }

            override fun onError(exception: ImageCaptureException) {
                busy = false
                message = "Erro na câmara: ${exception.localizedMessage}"
            }
        })
    }

    Column(Modifier.fillMaxSize()) {
        AppTopBar("Adicionar produto", onBack = onBack)
        // Seletor Rótulo / Código de barras em pílula, como no desenho.
        Row(
            Modifier.fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(50))
                .border(1.5.dp, Nd.Green, RoundedCornerShape(50)),
        ) {
            CaptureMode.entries.forEach { m ->
                val on = mode == m
                Box(
                    Modifier.weight(1f).background(if (on) Nd.Green else Color.White)
                        .clickable { mode = m; message = null; offlineBarcode = false; pendingBarcode = null }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (m == CaptureMode.LABEL) "Rótulo" else "Código de barras",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (on) Color.White else Nd.GreenDark,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }

        Box(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(10.dp)).background(Color(0xFF26332A)),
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
                        modifier = Modifier.padding(10.dp),
                    )
                }
                if (busy) CircularProgressIndicator(color = Color.White)
            } else {
                Column(
                    Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        "A app precisa da câmara para ler rótulos e códigos de barras. Também podes escrever o código de barras ou introduzir os valores à mão.",
                        color = Color.White, style = MaterialTheme.typography.bodySmall,
                    )
                    PrimaryButton("Permitir câmara", { permissionLauncher.launch(Manifest.permission.CAMERA) })
                    if (askedOnce) LinkButton("Abrir definições", {
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                    }, color = Color.White)
                }
            }
        }

        if (offlineBarcode) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                WarnBox {
                    Text(
                        "Não foi possível procurar este código (sem rede). Lê o rótulo ou introduz os valores à mão.",
                        color = Nd.OrangeText, style = MaterialTheme.typography.bodySmall,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton("Ler rótulo", { offlineBarcode = false; mode = CaptureMode.LABEL }, Modifier.weight(1f))
                    SecondaryButton("À mão", { onManual(pendingBarcode) }, Modifier.weight(1f))
                }
            }
        }
        message?.let {
            Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
                WarnBox { Text(it, color = Nd.OrangeText, style = MaterialTheme.typography.bodySmall) }
            }
        }

        Box(Modifier.fillMaxWidth().padding(top = 12.dp), contentAlignment = Alignment.Center) {
            if (mode == CaptureMode.LABEL && hasPermission) {
                // Botão de disparo: círculo com contorno verde.
                Box(
                    Modifier.size(64.dp).clip(CircleShape)
                        .border(4.dp, if (busy) Nd.Border else Nd.Green, CircleShape)
                        .clickable(enabled = !busy) { takePhoto() }
                        .semantics { contentDescription = "Tirar foto" },
                )
            }
            if (mode == CaptureMode.BARCODE) SecondaryButton(
                "Não lê? Escrever o código", { typing = true }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), enabled = !busy,
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            LinkButton("Introduzir valores à mão", { onManual(pendingBarcode) })
            if (mode == CaptureMode.LABEL) LinkButton(
                "Escolher da galeria",
                { galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                enabled = !busy,
            )
        }
    }
    if (typing) BarcodeDialog(onDismiss = { typing = false }) { code -> typing = false; lookupBarcode(code) }
}

/** Escrever à mão os números que estão por baixo das barras. */
@Composable
private fun BarcodeDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var code by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Escrever o código de barras") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Escreve todos os números que estão por baixo das barras.", style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
                Field(
                    "Código de barras", code, { t -> code = t.filter { it in '0'..'9' }.take(13); error = null },
                    placeholder = "Ex.: 5601234567890", keyboardType = KeyboardType.Number, error = error,
                )
            }
        },
        confirmButton = {
            TextButton(enabled = code.isNotEmpty(), onClick = {
                error = BarcodeValidator.validate(code)
                if (error == null) onConfirm(code)
            }) { Text("Procurar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
