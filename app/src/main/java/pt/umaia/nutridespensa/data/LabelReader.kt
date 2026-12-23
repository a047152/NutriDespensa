package pt.umaia.nutridespensa.data

import android.util.Log
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await
import pt.umaia.nutridespensa.domain.LabelParser

/** Resultado de uma leitura de rótulo, com o tempo gasto (evidência para a nota técnica). */
data class LabelReading(
    val result: LabelParser.Result,
    val millis: Long,
    val engine: String,
)

/**
 * Leitura local com o ML Kit Text Recognition (modelo no telemóvel, funciona sem rede).
 * O texto lido e o tempo ficam no Logcat com a etiqueta "NutriOCR".
 */
object MlKitLabelReader {
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    suspend fun read(image: InputImage): LabelReading {
        val start = System.currentTimeMillis()
        val text = recognizer.process(image).await()
        val lines = text.textBlocks.flatMap { b -> b.lines }.map { l ->
            val r = l.boundingBox
            LabelParser.Line(l.text, r?.left ?: 0, r?.top ?: 0, r?.right ?: 0, r?.bottom ?: 0)
        }.sortedWith(compareBy({ it.top }, { it.left }))
        val parsed = LabelParser.parse(lines)
        val ms = System.currentTimeMillis() - start
        Log.i("NutriOCR", "ML Kit: ${ms} ms, ${lines.size} linhas\n--- texto ---\n${parsed.rawText}\n--- valores ---\n${parsed.values}\npeso: ${parsed.packageSize}")
        return LabelReading(parsed, ms, "ML Kit (no telemóvel)")
    }
}

/** Leitura de códigos de barras de produtos (EAN-13, EAN-8, UPC). */
object BarcodeReader {
    val scanner: BarcodeScanner by lazy {
        BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E)
                .build()
        )
    }
}

/**
 * Segunda opção: modelo multimodal na nuvem (decisão 6: fica na app por agora, em Definições
 * e no botão «Tentar na nuvem» do ecrã 07b; decidir mais tarde se fica funcional ou sai).
 *
 * Nesta versão não há nenhum serviço configurado: [isConfigured] é false e a app diz isso
 * ao utilizador em vez de enviar a imagem. Para ligar, implementar [read] com o serviço
 * escolhido, sem pôr chaves de API no código (usar um backend próprio).
 */
object CloudLabelReader {
    const val isConfigured = false

    @Suppress("UNUSED_PARAMETER")
    suspend fun read(image: InputImage): LabelReading {
        throw UnsupportedOperationException("Modelo na nuvem não configurado nesta versão.")
    }
}
