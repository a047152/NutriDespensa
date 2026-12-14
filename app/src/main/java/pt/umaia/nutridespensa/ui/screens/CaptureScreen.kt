package pt.umaia.nutridespensa.ui.screens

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
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            CaptureMode.entries.forEachIndexed { i, m ->
                SegmentedButton(
                    selected = mode == m, onClick = { mode = m; message = null; offlineBarcode = false },
                    shape = SegmentedButtonDefaults.itemShape(i, CaptureMode.entries.size),
                ) { Text(if (m == CaptureMode.LABEL) "Rótulo" else "Código de barras") }
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
            if (hasPermission) {
                AndroidView(
                    factory = { ctx -> PreviewView(ctx).also { it.controller = controller } },
                    modifier = Modifier.fillMaxSize(),
                )
                // Guia de enquadramento
                Box(
                    Modifier.fillMaxWidth(if (mode == CaptureMode.LABEL) 0.85f else 0.75f)
                        .fillMaxSize(if (mode == CaptureMode.LABEL) 0.7f else 0.3f)
                        .border(2.dp, Color.White, RoundedCornerShape(12.dp))
                )
                Surface(color = Color.Black.copy(alpha = 0.55f), shape = RoundedCornerShape(8.dp), modifier = Modifier.align(Alignment.TopCenter).padding(8.dp)) {
                    Text(
                        if (mode == CaptureMode.LABEL) "Enquadra a tabela nutricional" else "Aponta para o código de barras",
                        color = Color.White, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                if (busy) CircularProgressIndicator()
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("A app precisa da câmara para ler rótulos e códigos de barras. Também podes escolher uma foto ou introduzir os valores à mão.")
                    if (askedOnce) OutlinedButton(onClick = {
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                    }) { Text("Abrir definições") }
                    Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) { Text("Permitir câmara") }
                }
            }
        }

        if (offlineBarcode) {
            Surface(color = StatusColors.warningBg, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Não foi possível procurar este código (sem rede). Lê o rótulo ou introduz os valores à mão.",
                        color = StatusColors.warning,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { offlineBarcode = false; mode = CaptureMode.LABEL }) { Text("Ler rótulo") }
                        OutlinedButton(onClick = onManual) { Text("À mão") }
                    }
                }
            }
        }
        message?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp)) }

        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TextButton(onClick = onManual) { Text("Introduzir à mão") }
            if (mode == CaptureMode.LABEL && hasPermission) {
                FilledIconButton(onClick = { takePhoto() }, enabled = !busy, shape = CircleShape, modifier = Modifier.size(64.dp)) {
                    Box(Modifier.size(28.dp).background(Color.White, CircleShape))
                }
            }
            TextButton(
                onClick = { galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                enabled = !busy && mode == CaptureMode.LABEL,
            ) { Text("Galeria") }
        }
    }
}
