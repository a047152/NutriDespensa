package pt.umaia.nutridespensa.ui

import pt.umaia.nutridespensa.data.ItemOrigin
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import pt.umaia.nutridespensa.data.Connectivity
import pt.umaia.nutridespensa.data.Diet
import pt.umaia.nutridespensa.data.DietItem
import pt.umaia.nutridespensa.data.Meal
import pt.umaia.nutridespensa.data.GenericFood
import pt.umaia.nutridespensa.data.GenericFoodTable
import pt.umaia.nutridespensa.data.Goal
import pt.umaia.nutridespensa.data.ManualShoppingItem
import pt.umaia.nutridespensa.data.Nutrient
import pt.umaia.nutridespensa.data.Nutrients
import pt.umaia.nutridespensa.data.Product
import pt.umaia.nutridespensa.data.Profile
import pt.umaia.nutridespensa.data.Repository
import pt.umaia.nutridespensa.data.Source
import pt.umaia.nutridespensa.data.Stock
import pt.umaia.nutridespensa.data.Targets
import pt.umaia.nutridespensa.data.UserDoc
import pt.umaia.nutridespensa.domain.FieldIssue
import pt.umaia.nutridespensa.domain.FoodCatalog
import pt.umaia.nutridespensa.domain.NutrientValidator
import pt.umaia.nutridespensa.domain.PackageSize
import pt.umaia.nutridespensa.domain.StockRules
import pt.umaia.nutridespensa.domain.Suggestion
import pt.umaia.nutridespensa.domain.SuggestionEngine

/** Produto em confirmação (ecrãs 06 → 07/07b). Nada disto vai para o Firestore sem o utilizador carregar em Guardar. */
data class ProductDraft(
    val editingId: String? = null,
    /** Id de um produto novo que tem de ser sempre o mesmo (tabela INSA). Null = um id qualquer. */
    val newId: String? = null,
    val name: String = "",
    val brand: String? = null,
    val barcode: String? = null,
    val values: Nutrients = Nutrients(),
    val source: Source = Source.MANUAL,
    val stock: Stock = Stock.HAVE,
    /** Conteúdo de uma embalagem (g ou ml) e número de embalagens iguais. */
    val packageAmount: Double? = null,
    val packageUnit: String = "g",
    val quantity: Int = 1,
    /** Só com “Já tenho”: embalagens a comprar além das que há em casa. */
    val extraToBuy: Int = 0,
    val inCart: Boolean = false,
    /** true enquanto o peso for o que a app detetou (rótulo ou Open Food Facts). */
    val packageDetected: Boolean = false,
    /** Aviso quando o código lido já existia na despensa. */
    val repeatedNote: String? = null,
    /** Produto como estava antes de o ler outra vez, e para onde vai a nova unidade. */
    val repeatedOf: Product? = null,
    val addingTo: Stock = Stock.HAVE,
    /** Campos marcados na leitura. Os que continuam por resolver estão em [openIssues]. */
    val issues: Map<Nutrient, FieldIssue> = emptyMap(),
    /** Valores suspeitos em que o utilizador tocou em “Está certo”. */
    val confirmed: Set<Nutrient> = emptySet(),
    /** Ao editar: valores já guardados, para um produto antigo não ficar preso por causa deles. */
    val savedValues: Nutrients? = null,
    val perPortionWarning: Boolean = false,
    val readMillis: Long? = null,
    val engine: String? = null,
)

/** O que falta corrigir ou confirmar: valores não lidos no rótulo e valores suspeitos, lidos ou escritos à mão. */
fun ProductDraft.openIssues(): Map<Nutrient, FieldIssue> = NutrientValidator.issues(values).filter { (n, issue) ->
    // Num formulário à mão, um campo vazio só ainda não foi preenchido.
    if (issue == FieldIssue.NOT_READ) n in issues else n !in confirmed
}

/** Embalagens em casa e por comprar, tal como se mostram ao editar. */
val ProductDraft.unitsAtHome get() = if (stock == Stock.HAVE) quantity else 0
val ProductDraft.unitsToBuy get() = if (stock == Stock.HAVE) extraToBuy else quantity

fun ProductDraft.withUnits(have: Int, toBuy: Int): ProductDraft {
    val u = StockRules.withUnits(have, toBuy)
    return copy(stock = u.stock, quantity = u.quantity, extraToBuy = u.extraToBuy)
}

/** O utilizador mudou alguma coisa que se perde se sair sem guardar? Campos vazios contam como iguais. */
fun ProductDraft.changedFrom(start: ProductDraft): Boolean {
    fun ProductDraft.content() = listOf(name, brand.orEmpty(), values, packageAmount, packageUnit, stock, quantity, extraToBuy)
    return content() != start.content()
}

/** Produto novo com os valores genéricos da tabela INSA. São de confiança: não se pede para os confirmar um a um. */
fun GenericFood.toDraft(stock: Stock) = ProductDraft(
    newId = FoodCatalog.insaProductId(id), name = name, values = per100, source = Source.INSA, stock = stock,
    confirmed = NutrientValidator.issues(per100).keys,
)

/** Refaz as contas a partir do produto original: a nova unidade vai para “Tenho” ou para “Por comprar”. */
fun ProductDraft.addAgainTo(stock: Stock): ProductDraft {
    val m = StockRules.addAgain(repeatedOf ?: return this, stock)
    return copy(stock = m.product.stock, quantity = m.product.quantity, extraToBuy = m.product.extraToBuy,
        repeatedNote = m.note, addingTo = stock)
}

/** Cópia de trabalho do dia enquanto se aplicam sugestões (ecrãs 11 → 12). */
data class SuggestionSession(
    val original: Diet,
    val working: Diet,
    val changes: List<String> = emptyList(),
    val ignored: Set<String> = emptySet(),
) {
    val hasChanges get() = changes.isNotEmpty()
}

/** Estado de sessão: null = a carregar, depois o utilizador (ou ausência dele). */
sealed interface Session {
    data object Loading : Session
    data object SignedOut : Session
    data class SignedIn(val user: FirebaseUser, val doc: UserDoc?) : Session
}

/** O que “Compras feitas” mudou: os produtos como estavam antes e os itens à mão que saíram da lista. */
data class FinishedShopping(val message: String, val products: List<Product>, val manual: List<ManualShoppingItem>)

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val auth = FirebaseAuth.getInstance()
    private val firebaseUser = MutableStateFlow(auth.currentUser)
    private val authListener = FirebaseAuth.AuthStateListener { firebaseUser.value = it.currentUser }

    var repo: Repository? = null
        private set

    val generic: List<GenericFood> = GenericFoodTable.load(app)
    val genericById = generic.associateBy { it.id }

    val online: StateFlow<Boolean> = Connectivity.observe(app)
        .stateIn(viewModelScope, SharingStarted.Eagerly, Connectivity.isOnline(app))

    private val _lastSync = MutableStateFlow<Long?>(null)
    val lastSync = _lastSync.asStateFlow()

    private val userPending = MutableStateFlow(0)
    private val productsPending = MutableStateFlow(0)
    private val dietsPending = MutableStateFlow(0)
    val pendingWrites: StateFlow<Int> = combine(userPending, productsPending, dietsPending) { a, b, c -> a + b + c }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    private fun markSync(info: Repository.SyncInfo, pending: MutableStateFlow<Int>) {
        pending.value = info.pending
        if (info.fromServer && info.pending == 0) _lastSync.value = System.currentTimeMillis()
    }

    private val repoFlow = firebaseUser.map { u -> u?.let { Repository(it.uid) }.also { repo = it } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, auth.currentUser?.let { Repository(it.uid) })

    val session: StateFlow<Session> = repoFlow.flatMapLatest { r ->
        val u = firebaseUser.value
        if (r == null || u == null) flowOf(Session.SignedOut)
        else r.user().onEach { markSync(it.second, userPending) }.map { (doc, info) ->
            // Documento inexistente só na cache: ainda não sabemos se existe no servidor.
            if (doc == null && !info.fromServer) Session.Loading else Session.SignedIn(u, doc)
        }.onStart { emit(Session.Loading) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, Session.Loading)

    val userDoc: StateFlow<UserDoc?> = session.map { (it as? Session.SignedIn)?.doc }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val products: StateFlow<List<Product>> = repoFlow.flatMapLatest { r ->
        r?.products()?.onEach { markSync(it.second, productsPending) }?.map { it.first } ?: flowOf(emptyList())
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val diets: StateFlow<List<Diet>> = repoFlow.flatMapLatest { r ->
        r?.diets()?.onEach { markSync(it.second, dietsPending) }?.map { it.first } ?: flowOf(emptyList())
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val manualShopping: StateFlow<List<ManualShoppingItem>> = repoFlow.flatMapLatest { r ->
        r?.shopping() ?: emptyFlow()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val catalog: StateFlow<FoodCatalog> = products.map { list -> FoodCatalog(list.associateBy { it.id }, genericById) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, FoodCatalog(emptyMap(), genericById))

    /** Dieta ativa: a escolhida no perfil, senão a mais recente. */
    val activeDiet: StateFlow<Diet?> = combine(userDoc, diets) { u, list ->
        list.firstOrNull { it.id == u?.activeDietId } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        auth.addAuthStateListener(authListener)
    }

    override fun onCleared() {
        auth.removeAuthStateListener(authListener)
    }

    // ---------------- Perfil e metas (02, 03) ----------------

    /** Perfil preenchido no ecrã 02 e ainda não guardado (só é gravado com as metas no 03). */
    var pendingProfile: Profile? = null

    fun saveProfileAndGoal(profile: Profile, goal: Goal, targets: Targets) {
        val r = repo ?: return
        r.saveProfile(profile, firebaseUser.value?.email)
        r.saveGoal(goal, targets)
        pendingProfile = null
    }

    // ---------------- Produto (06, 07, 08) ----------------

    private val _draft = MutableStateFlow(ProductDraft())
    val draft = _draft.asStateFlow()

    /** Como o formulário estava ao abrir, para saber se há alterações por guardar. */
    private var draftStart = ProductDraft()
    private fun openDraft(d: ProductDraft) { draftStart = d; _draft.value = d }
    fun draftChanged() = _draft.value.changedFrom(draftStart)

    fun startManual(stock: Stock, barcode: String? = null) {
        openDraft(ProductDraft(stock = stock, source = Source.MANUAL, barcode = barcode))
    }

    /**
     * Se o código já estiver na despensa, abre esse produto com mais uma unidade em vez de criar outro.
     * Só fica gravado quando o utilizador carregar em Guardar. Não precisa de rede.
     */
    fun startFromKnownBarcode(code: String, stock: Stock): Boolean {
        val p = products.value.firstOrNull { StockRules.sameBarcode(it.barcode, code) } ?: return false
        startEdit(p)
        openDraft(_draft.value.copy(repeatedOf = p).addAgainTo(stock))
        return true
    }

    /** Se este alimento já for um produto, soma-lhe uma unidade em vez de criar outro igual. */
    fun startFromGeneric(food: GenericFood, stock: Stock) {
        val p = catalog.value.product(DietItem(ItemOrigin.INSA, food.id, food.name, 0.0))
        if (p == null) { openDraft(food.toDraft(stock)); return }
        startEdit(p)
        openDraft(_draft.value.copy(repeatedOf = p).addAgainTo(stock))
    }

    fun startFromReading(values: Nutrients, source: Source, stock: Stock, perPortion: Boolean, millis: Long?, engine: String?,
                         name: String = "", brand: String? = null, barcode: String? = null, packageSize: PackageSize? = null) {
        openDraft(ProductDraft(
            name = name, brand = brand, barcode = barcode, values = values, source = source, stock = stock,
            issues = NutrientValidator.issues(values), perPortionWarning = perPortion,
            readMillis = millis, engine = engine,
            packageAmount = packageSize?.amount, packageUnit = packageSize?.unit ?: "g", packageDetected = packageSize != null,
        ))
    }

    fun startEdit(p: Product) {
        openDraft(ProductDraft(
            editingId = p.id, name = p.name, brand = p.brand, barcode = p.barcode,
            values = p.per100, savedValues = p.per100, source = p.source, stock = p.stock,
            packageAmount = p.packageAmount, packageUnit = p.packageUnit, quantity = p.quantity, extraToBuy = p.extraToBuy, inCart = p.inCart,
        ))
    }

    fun updateDraft(f: (ProductDraft) -> ProductDraft) { _draft.value = f(_draft.value) }

    /** Grava o produto confirmado. Devolve o id. */
    fun saveDraft(): String? {
        val r = repo ?: return null
        val d = _draft.value
        val id = d.editingId ?: d.newId ?: r.newProductId()
        r.saveProduct(
            Product(
                id = id, name = d.name.trim(), brand = d.brand?.trim()?.ifBlank { null }, barcode = d.barcode,
                per100 = d.values, source = d.source, stock = d.stock,
                packageAmount = d.packageAmount, packageUnit = d.packageUnit, quantity = d.quantity,
                extraToBuy = if (d.stock == Stock.HAVE) d.extraToBuy else 0,
                // Mantém a marca da lista, exceto se já não há nada a comprar ou se foi lido outra vez.
                inCart = d.inCart && d.repeatedOf == null && (d.stock == Stock.TO_BUY || d.extraToBuy > 0),
            )
        )
        return id
    }

    /** Parte da quantidade mais recente, para toques seguidos contarem todos. */
    fun changeQuantity(id: String, delta: Int) {
        val p = products.value.firstOrNull { it.id == id } ?: return
        repo?.saveStock(StockRules.changeQuantity(p, delta))
    }

    fun markRanOut(p: Product) = repo?.saveStock(StockRules.ranOut(p))
    fun deleteProduct(id: String) = repo?.deleteProduct(id)
    /** Anular: volta a gravar o produto tal como estava, com o mesmo id (as dietas que o usam continuam certas). */
    fun restoreProduct(p: Product) = repo?.saveProduct(p)

    // ---------------- Dietas (09) ----------------

    /** Cria uma dieta vazia. Só fica ativa se ainda não houver outra: para trocar há o botão na lista de dietas. */
    fun createDiet(name: String): String? {
        val r = repo ?: return null
        val current = activeDiet.value?.id
        val id = r.newDietId()
        r.saveDiet(Diet.empty(id, name))
        r.setActiveDiet(current ?: id)
        return id
    }

    fun saveDiet(d: Diet) = repo?.saveDiet(d)
    fun setActiveDiet(id: String) = repo?.setActiveDiet(id)

    fun deleteDiet(id: String) {
        // Ao apagar a ativa, fixa logo outra: sem isto a ativa passaria a ser sempre a última editada.
        if (activeDiet.value?.id == id) repo?.setActiveDiet(diets.value.firstOrNull { it.id != id }?.id)
        repo?.deleteDiet(id)
    }

    /** Anular: volta a gravar a dieta, e volta a ser a de hoje se já o era. */
    fun restoreDiet(d: Diet, wasActive: Boolean) {
        saveDiet(d)
        if (wasActive) setActiveDiet(d.id)
    }

    fun addItem(diet: Diet, mealIdx: Int, item: DietItem) = saveDiet(
        diet.copy(meals = diet.meals.mapIndexed { i, m -> if (i == mealIdx) m.copy(items = m.items + item) else m })
    )

    fun updateItem(diet: Diet, mealIdx: Int, itemIdx: Int, item: DietItem?) = saveDiet(
        diet.copy(meals = diet.meals.mapIndexed { i, m ->
            if (i != mealIdx) m else m.copy(items = m.items.mapIndexedNotNull { j, it -> if (j == itemIdx) item else it })
        })
    )

    /** Anular: volta a pôr a refeição, com os alimentos, no sítio de onde saiu. */
    fun restoreMeal(dietId: String, index: Int, meal: Meal) {
        diets.value.firstOrNull { it.id == dietId }?.let { saveDiet(it.restoreMeal(index, meal)) }
    }

    /** Anular uma troca: repõe [old] se o substituto [new] ainda estiver no mesmo sítio. */
    fun undoReplace(dietId: String, mealIdx: Int, itemIdx: Int, old: DietItem, new: DietItem) {
        val diet = diets.value.firstOrNull { it.id == dietId } ?: return
        if (diet.meals.getOrNull(mealIdx)?.items?.getOrNull(itemIdx) == new) updateItem(diet, mealIdx, itemIdx, old)
    }

    /** Anular: volta a pôr o alimento na refeição de onde saiu. */
    fun restoreItem(dietId: String, mealIdx: Int, itemIdx: Int, item: DietItem) {
        val diet = diets.value.firstOrNull { it.id == dietId } ?: return
        saveDiet(diet.copy(meals = diet.meals.mapIndexed { i, m ->
            if (i != mealIdx) m else m.copy(items = m.items.toMutableList().apply { add(itemIdx.coerceAtMost(size), item) })
        }))
    }

    // ---------------- Sugestões e comparação (11, 12) ----------------

    private val _suggestionSession = MutableStateFlow<SuggestionSession?>(null)
    val suggestionSession = _suggestionSession.asStateFlow()

    /** Começa (ou continua) uma sessão de sugestões para a dieta indicada. */
    fun openSuggestions(diet: Diet) {
        _suggestionSession.value = sessionFor(diet)
    }

    /** A sessão que [openSuggestions] usaria para esta dieta, sem a abrir. */
    fun sessionFor(diet: Diet): SuggestionSession {
        val s = _suggestionSession.value
        // Recomeça se for outra dieta, ou se ela mudou entretanto e ainda não havia alterações aplicadas.
        val changedMeanwhile = s != null && !s.hasChanges && (s.original.meals != diet.meals || s.original.name != diet.name)
        return if (s == null || s.original.id != diet.id || changedMeanwhile) SuggestionSession(diet, diet) else s
    }

    fun suggestions(): List<Suggestion> {
        val s = _suggestionSession.value ?: return emptyList()
        val targets = userDoc.value?.targets ?: return emptyList()
        return SuggestionEngine(catalog.value, targets).suggest(s.working, s.ignored)
    }

    fun apply(sg: Suggestion) {
        val s = _suggestionSession.value ?: return
        _suggestionSession.value = s.copy(working = sg.result, changes = s.changes + sg.changeText)
    }

    fun ignore(sg: Suggestion) {
        val s = _suggestionSession.value ?: return
        _suggestionSession.value = s.copy(ignored = s.ignored + sg.key)
    }

    fun undoSuggestions() {
        val s = _suggestionSession.value ?: return
        _suggestionSession.value = SuggestionSession(s.original, s.original)
    }

    /** Guarda a versão com sugestões. A sessão passa a ter essa versão como original (sem alterações pendentes). */
    fun saveSuggestionResult() {
        val s = _suggestionSession.value ?: return
        saveDiet(s.working)
        _suggestionSession.value = SuggestionSession(s.working, s.working)
    }

    fun closeSuggestions() { _suggestionSession.value = null }

    // ---------------- Lista de compras (13) ----------------

    fun setInCart(p: Product, on: Boolean) = saveListed(p.copy(inCart = on))

    /** “Já tenho”: passa da lista para a despensa. Devolve como anular. */
    fun haveAtHome(p: Product): () -> Unit {
        val existed = products.value.any { it.id == p.id }
        saveListed(StockRules.bought(p))
        return { if (existed) repo?.saveStock(p) else repo?.deleteProduct(p.id) }
    }

    /** Um alimento INSA só é gravado como produto quando se mexe nele na lista; os outros já existem. */
    private fun saveListed(p: Product) {
        if (products.value.any { it.id == p.id }) repo?.saveStock(p) else repo?.saveProduct(p)
    }

    /** “Compras feitas”: os produtos marcados passam a “Tenho” e os itens à mão marcados saem da lista. Devolve o que mudou, para se poder anular. */
    fun finishShopping(): FinishedShopping? {
        val r = repo ?: return null
        val bought = StockRules.finishShopping(products.value)
        val ids = bought.map { it.id }.toSet()
        val before = products.value.filter { it.id in ids }
        val manual = manualShopping.value.filter { it.checked }
        bought.forEach(r::saveStock)
        manual.forEach { r.deleteShoppingItem(it.id) }
        val message = MessageText.shoppingDone(bought.size, manual.size).ifEmpty { return null }
        return FinishedShopping(message, before, manual)
    }

    /** Anular “Compras feitas”: os produtos voltam à lista, ainda marcados. */
    fun undoFinishShopping(f: FinishedShopping) {
        val r = repo ?: return
        f.products.forEach(r::saveStock)
        f.manual.forEach(r::restoreShoppingItem)
    }

    /** Põe na lista produtos que já há em casa (id → embalagens a comprar), sem os tirar da despensa. Devolve a mensagem a mostrar. */
    fun addFromPantry(units: Map<String, Int>): String? {
        val r = repo ?: return null
        val chosen = products.value.filter { it.id in units && it.stock == Stock.HAVE }
        chosen.forEach { r.saveStock(StockRules.buyMore(it, units.getValue(it.id))) }
        return if (chosen.isEmpty()) null else MessageText.addedToList(chosen)
    }

    /** Tira da lista. Se já houver em casa, o produto continua na despensa. Devolve como anular. */
    fun removeFromList(p: Product): () -> Unit {
        if (p.stock == Stock.HAVE) {
            repo?.saveStock(p.copy(extraToBuy = 0, inCart = false))
            return { repo?.saveStock(p) }
        }
        repo?.deleteProduct(p.id)
        return { restoreProduct(p) }
    }

    fun setShoppingChecked(id: String, checked: Boolean) = repo?.setShoppingChecked(id, checked)
    fun deleteShoppingItem(id: String) = repo?.deleteShoppingItem(id)
    fun restoreShoppingItem(m: ManualShoppingItem) = repo?.restoreShoppingItem(m)

    // ---------------- Sessão ----------------

    fun signOut() {
        _suggestionSession.value = null
        pendingProfile = null
        auth.signOut()
    }
}
