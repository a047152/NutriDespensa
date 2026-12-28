package pt.umaia.nutridespensa.ui

import pt.umaia.nutridespensa.domain.displayName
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
import pt.umaia.nutridespensa.data.Diet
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

    fun addedToList(products: List<Product>): String =
        if (products.size == 1) "“${short(products[0].displayName)}” adicionado à lista de compras"
        else "${products.size} produtos adicionados à lista de compras"

    fun removedFromList(name: String): String = "“${short(name)}” saiu da lista de compras"

    fun leftList(count: Int): String = "$count produtos saíram da lista de compras"

    fun ranOut(count: Int): String = "$count produtos passaram para a lista de compras"

    fun dietSaved(name: String): String = "Dieta “${short(name)}” guardada"

    fun dietCopied(name: String): String = "“${short(name)}” criada"

    fun suggestionApplied(title: String): String = "Aplicada: ${short(title)}"

    fun suggestionIgnored(title: String): String = "Ignorada: ${short(title)}"

    const val CHANGES_UNDONE = "Alterações desfeitas"
    const val GOALS_SAVED = "Metas guardadas"
    const val PROFILE_SAVED = "Perfil guardado"
    const val PROFILE_SAVED_NEW_GOALS = "Perfil guardado e metas recalculadas"

    fun dietDeleted(name: String): String = "Dieta “${short(name)}” apagada"

    fun dietActive(name: String): String = "“${short(name)}” é a dieta de hoje"

    /** Até 4 nomes; se forem mais, os 3 primeiros “e mais N”. Há nomes com vírgula (“Arroz, cozido”), por isso separa com um ponto. */
    fun foodNames(names: List<String>): String {
        val separator = if (names.any { "," in it }) " · " else ", "
        return if (names.size <= 4) names.joinToString(separator) else names.take(3).joinToString(separator) + " e mais ${names.size - 3}"
    }

    fun removed(name: String): String = "“${short(name)}” removido da dieta"

    fun removedFromDiet(count: Int): String = "$count removidos da dieta"

    fun replaced(old: String, new: String): String = "“${short(old)}” trocado por “${short(new)}”"

    fun deleted(products: List<Product>): String =
        if (products.size == 1) "“${short(products[0].displayName)}” apagado" else "${products.size} produtos apagados"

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
    /** O mesmo para o que saiu da lista de compras: como repor cada um. */
    private val leftList = mutableListOf<() -> Unit>()

    /** E para o que saiu de uma dieta: como a repor, do primeiro ao último. */
    private val dietSteps = mutableListOf<(Diet) -> Diet>()
    private var stepsOf: String? = null

    /** Tira a mensagem do ecrã: o seu “Anular” deixou de fazer sentido. */
    fun clear() {
        job?.cancel()
        deleted.clear()
        leftList.clear()
        dietSteps.clear()
    }

    /** Uma dica não tira do ecrã um “Anular” que ainda se possa usar. */
    fun hint(text: String) { if (host.currentSnackbarData?.visuals?.actionLabel == null) show(text) }

    /** A mensagem à vista propõe adicionar outro produto. */
    private var offering = false

    /** Guardou um produto novo: propõe logo o seguinte. */
    fun showWithNext(text: String, onNext: () -> Unit) {
        clear()
        job = scope.launch {
            offering = true
            try {
                val r = host.showSnackbar(text, actionLabel = "Adicionar outro", duration = SnackbarDuration.Long)
                if (r == SnackbarResult.ActionPerformed) onNext()
            } finally { offering = false }
        }
    }

    /** Já se está a adicionar ou a editar um produto: a proposta deixa de fazer sentido e apagava o que se escreve. */
    fun dropNext() { if (offering) job?.cancel() }

    fun show(text: String) {
        clear()
        job = scope.launch { host.showSnackbar(text) }
    }

    /**
     * Um alimento ou uma refeição saiu de uma dieta. Com vários seguidos, “Anular” repõe-nos a todos.
     * [save] recebe tudo o que há para repor de uma vez: em gravações separadas, a segunda perdia a primeira.
     */
    fun showRemoved(dietId: String, name: String, restore: (Diet) -> Diet, save: ((Diet) -> Diet) -> Unit) {
        job?.cancel()
        deleted.clear()
        leftList.clear()
        if (stepsOf != dietId) dietSteps.clear()
        stepsOf = dietId
        dietSteps += restore
        job = scope.launch {
            val text = if (dietSteps.size == 1) MessageText.removed(name) else MessageText.removedFromDiet(dietSteps.size)
            val r = host.showSnackbar(text, actionLabel = "Anular", duration = SnackbarDuration.Long)
            val steps = dietSteps.asReversed().toList()
            dietSteps.clear()
            if (r == SnackbarResult.ActionPerformed) save { diet -> steps.fold(diet) { d, step -> step(d) } }
        }
    }

    fun showWithUndo(text: String, onUndo: () -> Unit) {
        clear()
        job = scope.launch {
            val r = host.showSnackbar(text, actionLabel = "Anular", duration = SnackbarDuration.Long)
            if (r == SnackbarResult.ActionPerformed) onUndo()
        }
    }

    /** Saiu da lista de compras. Com vários seguidos, “Anular” repõe-nos a todos. */
    fun showLeftList(text: String, onUndo: () -> Unit) = showGroup(text, MessageText::leftList, onUndo)

    /** Acabaram na despensa. Também aqui “Anular” repõe todos os seguidos. */
    fun showRanOut(text: String, onUndo: () -> Unit) = showGroup(text, { n: Int -> MessageText.ranOut(n) }, onUndo, ranOut = true)

    /** Mudanças do mesmo tipo juntam-se; uma de outro tipo começa de novo. */
    private var groupIsRanOut = false
    private fun showGroup(text: String, many: (Int) -> String, onUndo: () -> Unit, ranOut: Boolean = false) {
        job?.cancel()
        deleted.clear()
        dietSteps.clear()
        if (groupIsRanOut != ranOut) leftList.clear()
        groupIsRanOut = ranOut
        leftList += onUndo
        job = scope.launch {
            val r = host.showSnackbar(if (leftList.size == 1) text else many(leftList.size), actionLabel = "Anular", duration = SnackbarDuration.Long)
            if (r == SnackbarResult.ActionPerformed) leftList.asReversed().forEach { it() }
            leftList.clear()
        }
    }

    fun showDeleted(product: Product, onUndo: (Product) -> Unit) {
        job?.cancel()
        leftList.clear()
        dietSteps.clear()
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
