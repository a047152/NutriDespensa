package pt.umaia.nutridespensa

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.launch
import androidx.compose.ui.res.stringResource

/**
 * Ecrã 01 (Entrar / Registar) — versão de teste da ligação ao Firebase.
 * Login com e-mail/palavra-passe ou Google; depois do login grava users/{uid} no Firestore.
 */
@Composable
fun LoginScreen() {
    val auth = remember { FirebaseAuth.getInstance() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    val webClientId = stringResource(R.string.default_web_client_id)

    var user by remember { mutableStateOf(auth.currentUser) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var firestoreStatus by remember { mutableStateOf<String?>(null) }

    fun onError(e: Exception?) {
        loading = false
        message = "Erro: ${e?.localizedMessage ?: "desconhecido"}"
    }

    fun onSignedIn(u: FirebaseUser?) {
        loading = false
        user = u
        message = null
        if (u != null) {
            // Não esperamos pelo servidor: sem rede fica na cache e sincroniza depois.
            firestoreStatus = "A gravar users/${u.uid}…"
            saveTestDocument(u) { firestoreStatus = it }
        }
    }

    fun signInWithEmail(createAccount: Boolean) {
        if (email.isBlank() || password.length < 6) {
            message = "Indica um e-mail e uma palavra-passe com pelo menos 6 caracteres."
            return
        }
        loading = true
        message = null
        val task = if (createAccount) {
            auth.createUserWithEmailAndPassword(email.trim(), password)
        } else {
            auth.signInWithEmailAndPassword(email.trim(), password)
        }
        task.addOnCompleteListener { t ->
            if (t.isSuccessful) onSignedIn(t.result.user) else onError(t.exception)
        }
    }

    fun signInWithGoogle() {
        loading = true
        message = null
        // default_web_client_id é gerado pelo plugin google-services a partir do google-services.json
        val googleOption = GetSignInWithGoogleOption
            .Builder(webClientId)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleOption)
            .build()
        scope.launch {
            try {
                val credential = credentialManager.getCredential(context, request).credential
                if (credential is CustomCredential &&
                    credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                    val firebaseCredential = GoogleAuthProvider.getCredential(idToken, null)
                    auth.signInWithCredential(firebaseCredential).addOnCompleteListener { t ->
                        if (t.isSuccessful) onSignedIn(t.result.user) else onError(t.exception)
                    }
                } else {
                    onError(IllegalStateException("Credencial inesperada: ${credential.type}"))
                }
            } catch (e: GetCredentialCancellationException) {
                loading = false // o utilizador fechou o seletor de contas
            } catch (e: GetCredentialException) {
                onError(e)
            }
        }
    }

    fun signOut() {
        auth.signOut()
        scope.launch { credentialManager.clearCredentialState(ClearCredentialStateRequest()) }
        user = null
        firestoreStatus = null
        message = "Sessão terminada."
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("NutriDespensa", style = MaterialTheme.typography.headlineMedium)

        val current = user
        if (current == null) {
            Text("A tua despensa, as tuas metas", style = MaterialTheme.typography.bodyMedium)
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("E-mail") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Palavra-passe") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = { signInWithEmail(createAccount = false) },
                enabled = !loading,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Entrar") }
            OutlinedButton(
                onClick = { signInWithEmail(createAccount = true) },
                enabled = !loading,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Criar conta") }
            Row(verticalAlignment = Alignment.CenterVertically) {
                HorizontalDivider(Modifier.weight(1f))
                Text("  ou  ", style = MaterialTheme.typography.bodySmall)
                HorizontalDivider(Modifier.weight(1f))
            }
            OutlinedButton(
                onClick = { signInWithGoogle() },
                enabled = !loading,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Continuar com Google") }
        } else {
            Text("Sessão iniciada", style = MaterialTheme.typography.titleMedium)
            Text(current.email ?: "(sem e-mail)")
            Text("uid: ${current.uid}", style = MaterialTheme.typography.bodySmall)
            firestoreStatus?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            OutlinedButton(onClick = { signOut() }, modifier = Modifier.fillMaxWidth()) {
                Text("Terminar sessão")
            }
        }

        if (loading) CircularProgressIndicator()
        message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

/** Grava (ou atualiza) o documento users/{uid} para confirmar que o Firestore está ligado. */
private fun saveTestDocument(user: FirebaseUser, onResult: (String) -> Unit) {
    val providers = user.providerData.map { it.providerId }.filter { it != "firebase" }
    val data = mapOf(
        "email" to user.email,
        "providers" to providers,
        "lastLogin" to FieldValue.serverTimestamp()
    )
    FirebaseFirestore.getInstance()
        .collection("users")
        .document(user.uid)
        .set(data, SetOptions.merge())
        .addOnSuccessListener { onResult("Firestore OK: users/${user.uid} gravado no servidor.") }
        .addOnFailureListener { e -> onResult("Erro no Firestore: ${e.localizedMessage}") }
}
