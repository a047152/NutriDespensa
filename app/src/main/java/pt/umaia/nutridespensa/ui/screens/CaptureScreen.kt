package pt.umaia.nutridespensa.ui.screens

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
    onLabelRead: (LabelReading) -> Unit,
    onBarcodeFound: (barcode: String, found: OpenFoodFacts.Lookup.Found, millis: Long) -> Unit,
    onManual: () -> Unit,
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

    val currentOnLabel by rememberUpdatedState(onLabelRead)
    val currentOnBarcode by rememberUpdatedState(onBarcodeFound)
    val currentOnline by rememberUpdatedState(online)
    val currentMode by rememberUpdatedState(mode)

    fun processImage(image: InputImage, after: () -> Unit = {}) {
        busy = true; message = null
        scope.launch {
            try {
                val reading = MlKitLabelReader.read(image)
                currentOnLabel(reading)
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
                        if (code != null && handlingBarcode.compareAndSet(false, true)) {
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
                        .clickable { mode = m; message = null; offlineBarcode = false }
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
                        "A app precisa da câmara para ler rótulos e códigos de barras. Também podes escolher uma foto ou introduzir os valores à mão.",
                        color = Color.White, style = MaterialTheme.typography.bodySmall,
                    )
                    PrimaryButton("Permitir câmara", { permissionLauncher.launch(Manifest.permission.CAMERA) })
                    if (askedOnce) LinkButton("Abrir definições", {
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                    })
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
                    SecondaryButton("À mão", onManual, Modifier.weight(1f))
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
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            LinkButton("Introduzir valores à mão", onManual)
            if (mode == CaptureMode.LABEL) LinkButton(
                "Escolher da galeria",
                { galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                enabled = !busy,
            )
        }
    }
}
