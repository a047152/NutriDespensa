package pt.umaia.nutridespensa.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import org.json.JSONObject
import pt.umaia.nutridespensa.domain.PackageSize
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Tabela de alimentos genéricos empacotada na app (assets/alimentos_genericos.json). Funciona sem rede. */
object GenericFoodTable {
    @Volatile private var cache: List<GenericFood>? = null

    fun load(context: Context): List<GenericFood> = cache ?: synchronized(this) {
        cache ?: run {
            val json = context.assets.open("alimentos_genericos.json").bufferedReader().use { it.readText() }
            parse(json).also { cache = it }
        }
    }

    fun parse(json: String): List<GenericFood> {
        val arr = JSONObject(json).getJSONArray("alimentos")
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            fun d(k: String) = if (o.has(k) && !o.isNull(k)) o.getDouble(k) else null
            GenericFood(
                id = o.getString("id"),
                name = o.getString("nome"),
                category = o.getString("categoria"),
                per100 = Nutrients(
                    kcal = d("kcal"), fat = d("fat"), saturates = d("saturates"), carbs = d("carbs"),
                    sugars = d("sugars"), fiber = d("fiber"), protein = d("protein"), salt = d("salt"),
                ),
            )
        }
    }
}

/** Pesquisa de produtos por código de barras na API pública do Open Food Facts. */
object OpenFoodFacts {
    sealed interface Lookup {
        data class Found(val name: String, val brand: String?, val per100: Nutrients, val packageSize: PackageSize? = null) : Lookup
        data object NotFound : Lookup
        data object NoNetwork : Lookup
        data class Error(val message: String) : Lookup
    }

    private const val FIELDS = "product_name,product_name_pt,brands,nutriments,quantity,product_quantity,product_quantity_unit"

    suspend fun lookup(barcode: String): Lookup = withContext(Dispatchers.IO) {
        val url = URL("https://world.openfoodfacts.org/api/v2/product/$barcode.json?fields=$FIELDS")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 8000
            // O OFF pede um User-Agent que identifique a app.
            setRequestProperty("User-Agent", "NutriDespensa/1.0 (Android; projeto academico)")
        }
        try {
            val code = conn.responseCode
            if (code == 404) return@withContext Lookup.NotFound
            if (code !in 200..299) return@withContext Lookup.Error("O Open Food Facts não está a responder. Tenta outra vez ou lê o rótulo.")
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            parse(body)
        } catch (e: IOException) {
            Log.w("NutriOFF", "lookup $barcode", e)
            Lookup.NoNetwork
        } finally {
            conn.disconnect()
        }
    }

    fun parse(body: String): Lookup {
        val root = JSONObject(body)
        if (root.optInt("status", 0) != 1) return Lookup.NotFound
        val p = root.getJSONObject("product")
        val n = p.optJSONObject("nutriments") ?: JSONObject()
        fun d(k: String) = if (n.has(k) && !n.isNull(k)) n.optDouble(k).takeIf { !it.isNaN() } else null
        val name = p.optString("product_name_pt").ifBlank { p.optString("product_name") }.ifBlank { "Produto sem nome" }
        // "quantity" é texto livre ("4 x 125 g"); "product_quantity" é o total já calculado pelo OFF.
        val fromText = PackageSize.parse(p.optString("quantity"))
        val total = p.optDouble("product_quantity").takeIf { !it.isNaN() && it > 0 }
        val unit = p.optString("product_quantity_unit").takeIf { it == "g" || it == "ml" } ?: fromText?.unit
        return Lookup.Found(
            name = name,
            brand = p.optString("brands").ifBlank { null },
            per100 = Nutrients(
                kcal = d("energy-kcal_100g"), fat = d("fat_100g"), saturates = d("saturated-fat_100g"),
                carbs = d("carbohydrates_100g"), sugars = d("sugars_100g"), fiber = d("fiber_100g"),
                protein = d("proteins_100g"), salt = d("salt_100g"),
            ),
            packageSize = if (total != null && unit != null) PackageSize(total, unit) else fromText,
        )
    }
}

/** Observa a ligação à internet (ConnectivityManager) para a faixa “Sem rede”. */
object Connectivity {
    fun isOnline(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        return cm.getNetworkCapabilities(cm.activeNetwork)?.hasInternet() ?: false
    }

    private fun NetworkCapabilities.hasInternet() =
        hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)

    fun observe(context: Context): Flow<Boolean> = callbackFlow {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val cb = object : ConnectivityManager.NetworkCallback() {
            // Usa só o que o Android manda no aviso: perguntar-lhe aqui dentro podia dar ainda o estado anterior.
            override fun onLost(network: Network) { trySend(false) }
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) { trySend(caps.hasInternet()) }
        }
        trySend(isOnline(context))
        // Rede ativa: ao passar de Wi-Fi para dados móveis não conta como perda.
        cm.registerDefaultNetworkCallback(cb)
        awaitClose { cm.unregisterNetworkCallback(cb) }
    }.distinctUntilChanged()
}
