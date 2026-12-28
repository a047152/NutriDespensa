package pt.umaia.nutridespensa.data

import kotlinx.coroutines.tasks.await
import pt.umaia.nutridespensa.domain.Search
import pt.umaia.nutridespensa.domain.FoodCatalog
import android.util.Log
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Acesso ao Cloud Firestore. Estrutura:
 *   users/{uid}                  perfil, objetivo, metas, consentimento, dieta ativa
 *   users/{uid}/products/{id}    despensa
 *   users/{uid}/diets/{id}       dias guardados (dietas com nome)
 *   users/{uid}/shopping/{id}    itens à mão da lista de compras
 *
 * As escritas não esperam pelo servidor: o Firestore guarda-as na cache local e envia-as
 * quando houver rede. Os listeners usam MetadataChanges.INCLUDE para saber, por documento,
 * se ainda há escritas pendentes (hasPendingWrites → “Por sincronizar”).
 */
class Repository(private val uid: String, private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    private val userRef get() = db.collection("users").document(uid)
    private val products get() = userRef.collection("products")
    private val diets get() = userRef.collection("diets")
    private val shopping get() = userRef.collection("shopping")

    /** Estado de sincronização vindo dos snapshots: (há escritas pendentes, veio do servidor). */
    data class SyncInfo(val pending: Int, val fromServer: Boolean)

    // ---------------- Utilizador ----------------

    /** Emite null enquanto o documento não existe (primeira utilização). */
    fun user(): Flow<Pair<UserDoc?, SyncInfo>> = callbackFlow {
        val reg = userRef.addSnapshotListener(MetadataChanges.INCLUDE) { snap, err ->
            if (err != null) { Log.w(TAG, "user listener", err); return@addSnapshotListener }
            if (snap == null) return@addSnapshotListener
            val info = SyncInfo(if (snap.metadata.hasPendingWrites()) 1 else 0, !snap.metadata.isFromCache)
            trySend((if (snap.exists()) parseUser(snap) else null) to info)
        }
        awaitClose { reg.remove() }
    }

    fun saveProfile(profile: Profile, email: String?) {
        userRef.set(
            mapOf(
                "email" to email,
                "profile" to mapOf(
                    "age" to profile.age,
                    "sex" to profile.sex.name,
                    "heightCm" to profile.heightCm,
                    "weightKg" to profile.weightKg,
                    "activity" to profile.activity.name,
                ),
                "updatedAt" to FieldValue.serverTimestamp(),
            ),
            SetOptions.merge()
        )
    }

    fun saveGoal(goal: Goal, targets: Targets) {
        userRef.set(mapOf("goal" to goal.name, "targets" to targets.toMap()), SetOptions.merge())
    }

    fun setActiveDiet(id: String?) = userRef.set(mapOf("activeDietId" to id), SetOptions.merge())

    private fun parseUser(s: DocumentSnapshot): UserDoc {
        val p = s.get("profile") as? Map<*, *>
        val profile = p?.let {
            runCatching {
                Profile(
                    age = (it["age"] as Number).toInt(),
                    sex = Sex.valueOf(it["sex"] as String),
                    heightCm = (it["heightCm"] as Number).toDouble(),
                    weightKg = (it["weightKg"] as Number).toDouble(),
                    activity = Activity.valueOf(it["activity"] as String),
                )
            }.getOrNull()
        }
        return UserDoc(
            profile = profile,
            goal = (s.getString("goal"))?.let { runCatching { Goal.valueOf(it) }.getOrNull() },
            targets = Targets.fromMap(s.get("targets") as? Map<*, *>),
            activeDietId = s.getString("activeDietId"),
        )
    }

    // ---------------- Despensa ----------------

    fun products(): Flow<Pair<List<Product>, SyncInfo>> = callbackFlow {
        val reg = products.addSnapshotListener(MetadataChanges.INCLUDE) { snap, err ->
            if (err != null) { Log.w(TAG, "products listener", err); return@addSnapshotListener }
            if (snap == null) return@addSnapshotListener
            val list = snap.documents.mapNotNull(::parseProduct).sortedBy { Search.sortKey(it.name) }
            trySend(list to SyncInfo(list.count { it.pendingSync }, !snap.metadata.isFromCache))
        }
        awaitClose { reg.remove() }
    }

    fun newProductId(): String = products.document().id

    fun saveProduct(p: Product) {
        products.document(p.id).set(
            mapOf(
                "name" to p.name,
                "brand" to p.brand,
                "barcode" to p.barcode,
                "per100" to p.per100.toMap(),
                "source" to p.source.name,
                "stock" to p.stock.name,
                "country" to p.country,
                "unit" to p.unit,
                "packageAmount" to p.packageAmount,
                "packageUnit" to p.packageUnit,
                "quantity" to p.quantity,
                "extraToBuy" to p.extraToBuy,
                "unitsChosen" to p.unitsChosen,
                "inCart" to p.inCart,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        )
    }

    /** Grava só o estado e as quantidades de [p]. */
    fun saveStock(p: Product) {
        products.document(p.id).update(mapOf("stock" to p.stock.name, "quantity" to p.quantity, "extraToBuy" to p.extraToBuy, "inCart" to p.inCart, "unitsChosen" to p.unitsChosen,
            "packageAmount" to p.packageAmount, "packageUnit" to p.packageUnit))
    }

    fun deleteProduct(id: String) {
        products.document(id).delete()
    }

    private fun parseProduct(s: DocumentSnapshot): Product? = runCatching {
        Product(
            id = s.id,
            name = s.getString("name") ?: return null,
            brand = s.getString("brand"),
            barcode = s.getString("barcode"),
            per100 = Nutrients.fromMap(s.get("per100") as? Map<*, *>),
            source = runCatching { Source.valueOf(s.getString("source")!!) }.getOrDefault(Source.MANUAL)
                // Os que a lista de compras criou a partir da tabela INSA ficavam gravados como “à mão”.
                .let { if (it == Source.MANUAL && FoodCatalog.isInsaProduct(s.id)) Source.INSA else it },
            stock = runCatching { Stock.valueOf(s.getString("stock")!!) }.getOrDefault(Stock.HAVE),
            country = s.getString("country") ?: "PT",
            unit = s.getString("unit") ?: "100g",
            // Produtos guardados antes destes campos existirem: peso desconhecido, 1 unidade.
            packageAmount = (s.get("packageAmount") as? Number)?.toDouble(),
            packageUnit = s.getString("packageUnit") ?: "g",
            quantity = (s.get("quantity") as? Number)?.toInt()?.coerceAtLeast(1) ?: 1,
            unitsChosen = s.getBoolean("unitsChosen") ?: false,
            extraToBuy = (s.get("extraToBuy") as? Number)?.toInt()?.coerceAtLeast(0) ?: 0,
            inCart = s.getBoolean("inCart") ?: false,
            pendingSync = s.metadata.hasPendingWrites(),
        )
    }.getOrNull()

    // ---------------- Dietas ----------------

    fun diets(): Flow<Pair<List<Diet>, SyncInfo>> = callbackFlow {
        val reg = diets.addSnapshotListener(MetadataChanges.INCLUDE) { snap, err ->
            if (err != null) { Log.w(TAG, "diets listener", err); return@addSnapshotListener }
            if (snap == null) return@addSnapshotListener
            val list = snap.documents.mapNotNull(::parseDiet).sortedByDescending { it.updatedAt }
            trySend(list to SyncInfo(list.count { it.pendingSync }, !snap.metadata.isFromCache))
        }
        awaitClose { reg.remove() }
    }

    fun newDietId(): String = diets.document().id

    fun saveDiet(d: Diet) {
        diets.document(d.id).set(
            mapOf(
                "name" to d.name,
                "updatedAt" to System.currentTimeMillis(),
                "meals" to d.meals.map { m ->
                    mapOf(
                        "name" to m.name,
                        "items" to m.items.map {
                            mapOf("origin" to it.origin.name, "refId" to it.refId, "name" to it.name, "grams" to it.grams)
                        }
                    )
                },
            )
        )
    }

    fun deleteDiet(id: String) {
        diets.document(id).delete()
    }

    private fun parseDiet(s: DocumentSnapshot): Diet? = runCatching {
        val meals = (s.get("meals") as? List<*>)?.mapNotNull { m ->
            val mm = m as? Map<*, *> ?: return@mapNotNull null
            Meal(
                name = mm["name"] as? String ?: "",
                items = (mm["items"] as? List<*>)?.mapNotNull { i ->
                    val im = i as? Map<*, *> ?: return@mapNotNull null
                    DietItem(
                        origin = ItemOrigin.valueOf(im["origin"] as String),
                        refId = im["refId"] as String,
                        name = im["name"] as? String ?: "",
                        grams = (im["grams"] as Number).toDouble(),
                    )
                } ?: emptyList()
            )
        } ?: emptyList()
        Diet(
            id = s.id,
            name = s.getString("name") ?: "Dieta",
            meals = meals,
            updatedAt = s.getLong("updatedAt") ?: 0L,
            pendingSync = s.metadata.hasPendingWrites(),
        )
    }.getOrNull()

    // ---------------- Lista de compras (itens à mão) ----------------

    fun shopping(): Flow<List<ManualShoppingItem>> = callbackFlow {
        val reg = shopping.addSnapshotListener { snap, err ->
            if (err != null) { Log.w(TAG, "shopping listener", err); return@addSnapshotListener }
            if (snap == null) return@addSnapshotListener
            trySend(snap.documents.map {
                ManualShoppingItem(it.id, it.getString("name") ?: "", it.getBoolean("checked") ?: false)
            }.sortedBy { it.checked })
        }
        awaitClose { reg.remove() }
    }

    fun setShoppingChecked(id: String, checked: Boolean) {
        shopping.document(id).update("checked", checked)
    }

    fun restoreShoppingItem(m: ManualShoppingItem) {
        shopping.document(m.id).set(mapOf("name" to m.name, "checked" to m.checked))
    }

    fun deleteShoppingItem(id: String) {
        shopping.document(id).delete()
    }

    // ---------------- Apagar a conta ----------------

    /** Apaga do servidor tudo o que é deste utilizador. O perfil é o último: se falhar a meio, pode repetir-se. */
    suspend fun deleteEverything() {
        for (c in listOf(products, diets, shopping))
            c.get(com.google.firebase.firestore.Source.SERVER).await().documents.chunked(400).forEach { docs ->
                db.batch().apply { docs.forEach { delete(it.reference) } }.commit().await()
            }
        userRef.delete().await()
    }

    companion object { private const val TAG = "NutriRepo" }
}
