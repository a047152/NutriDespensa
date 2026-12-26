package pt.umaia.nutridespensa.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import pt.umaia.nutridespensa.data.Product
import pt.umaia.nutridespensa.data.Stock
import pt.umaia.nutridespensa.ui.theme.Nd

/** Textos das mensagens curtas que confirmam o que a app acabou de fazer. */
object MessageText {
    private fun short(name: String) = name.trim().let { if (it.length > 40) it.take(39).trimEnd() + "…" else it }

    fun saved(name: String, stock: Stock, editing: Boolean): String = when {
        editing -> "Alterações guardadas em “${short(name)}”"
        stock == Stock.HAVE -> "“${short(name)}” guardado na despensa"
        else -> "“${short(name)}” guardado na lista de compras"
    }

    fun ranOut(name: String): String = "“${short(name)}” passou para a lista de compras"

    fun removed(name: String): String = "“${short(name)}” removido da dieta"

    fun replaced(old: String, new: String): String = "“${short(old)}” trocado por “${short(new)}”"

    fun deleted(products: List<Product>): String =
        if (products.size == 1) "“${short(products[0].name)}” apagado" else "${products.size} produtos apagados"

    /** Os itens à mão não vão para a despensa: só saem da lista. */
    fun shoppingDone(products: Int, manual: Int): String = listOfNotNull(
        when (products) {
            0 -> null
            1 -> "1 produto passou para a despensa"
            else -> "$products produtos passaram para a despensa"
        },
        when (manual) {
            0 -> null
            1 -> "1 item à mão saiu da lista"
            else -> "$manual itens à mão saíram da lista"
        },
    ).joinToString(". ")
}

/** Mostra uma mensagem de cada vez; a mais recente substitui a anterior, sem fila de espera. */
class Messages(val host: SnackbarHostState, private val scope: CoroutineScope) {
    private var job: Job? = null
    /** Apagados enquanto a mensagem está visível: “Anular” repõe todos, não só o último. */
    private val deleted = mutableListOf<Product>()

    fun show(text: String) {
        job?.cancel()
        deleted.clear()
        job = scope.launch { host.showSnackbar(text) }
    }

    /** Para outras remoções (ex.: um alimento de uma dieta). */
    fun showRemoved(name: String, onUndo: () -> Unit) = showWithUndo(MessageText.removed(name), onUndo)

    fun showWithUndo(text: String, onUndo: () -> Unit) {
        job?.cancel()
        deleted.clear()
        job = scope.launch {
            val r = host.showSnackbar(text, actionLabel = "Anular", duration = SnackbarDuration.Long)
            if (r == SnackbarResult.ActionPerformed) onUndo()
        }
    }

    fun showDeleted(product: Product, onUndo: (Product) -> Unit) {
        job?.cancel()
        deleted += product
        job = scope.launch {
            val r = host.showSnackbar(MessageText.deleted(deleted), actionLabel = "Anular", duration = SnackbarDuration.Long)
            if (r == SnackbarResult.ActionPerformed) deleted.forEach(onUndo)
            deleted.clear()
        }
    }
}

@Composable
fun rememberMessages(): Messages {
    val scope = rememberCoroutineScope()
    return remember { Messages(SnackbarHostState(), scope) }
}

@Composable
fun MessageHost(messages: Messages, modifier: Modifier = Modifier) = SnackbarHost(messages.host, modifier) {
    Snackbar(it, Modifier.padding(horizontal = 4.dp), shape = RoundedCornerShape(10.dp),
        containerColor = Nd.Ink, contentColor = Color.White, actionColor = Nd.GreenSoft)
}
