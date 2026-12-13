package pt.umaia.nutridespensa.ui.screens

import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.launch
import pt.umaia.nutridespensa.R

/**
 * 01 Entrar / Registar — Firebase Authentication com e-mail/palavra-passe ou conta Google
 * (Credential Manager). A sessão fica guardada; nas aberturas seguintes a app vai direto ao Início.
 */
@Composable
fun LoginScreen(online: Boolean) {
    val auth = remember { FirebaseAuth.getInstance() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    // default_web_client_id é gerado pelo plugin google-services a partir do google-services.json
    val webClientId = stringResource(R.string.default_web_client_id)

    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var emailError by remember { mutableStateOf<String?>(null) }
    var passwordError by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }

    fun showError(e: Exception?, creating: Boolean) {
        loading = false
        Log.w("NutriAuth", "auth error", e)
        when (e) {
            is FirebaseNetworkException ->
                message = if (creating) "É preciso rede para criar conta." else "Sem rede. Liga-te à internet para entrar."
            is FirebaseAuthWeakPasswordException -> passwordError = "Palavra-passe fraca (mínimo 6 caracteres)."
            is FirebaseAuthUserCollisionException -> emailError = "Já existe uma conta com este e-mail. Usa «Entrar»."
            is FirebaseAuthInvalidUserException, is FirebaseAuthInvalidCredentialsException ->
                passwordError = "E-mail ou palavra-passe errados."
            else -> message = "Erro: ${e?.localizedMessage ?: "desconhecido"}"
        }
    }

    fun withEmail(create: Boolean) {
        emailError = null; passwordError = null; message = null
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()) { emailError = "E-mail inválido."; return }
        if (password.length < 6) { passwordError = "Mínimo 6 caracteres."; return }
        if (create && !online) { message = "É preciso rede para criar conta."; return }
        loading = true
        val task = if (create) auth.createUserWithEmailAndPassword(email.trim(), password)
        else auth.signInWithEmailAndPassword(email.trim(), password)
        task.addOnCompleteListener { t -> if (t.isSuccessful) loading = false else showError(t.exception, create) }
    }

    fun withGoogle() {
        message = null
        if (!online) { message = "É preciso rede para entrar com a conta Google."; return }
        loading = true
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(GetSignInWithGoogleOption.Builder(webClientId).build())
            .build()
        scope.launch {
            try {
                val credential = credentialManager.getCredential(context, request).credential
                if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                    // Na primeira vez cria a conta no Firebase; o perfil (02) é pedido a seguir.
                    auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null))
                        .addOnCompleteListener { t -> if (t.isSuccessful) loading = false else showError(t.exception, true) }
                } else {
                    loading = false
                    message = "Credencial inesperada: ${credential.type}"
                }
            } catch (_: GetCredentialCancellationException) {
                loading = false
            } catch (e: GetCredentialException) {
                loading = false
                message = "Não foi possível entrar com o Google: ${e.localizedMessage}"
            }
        }
    }

    fun resetPassword() {
        emailError = null; message = null
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()) {
            emailError = "Escreve o teu e-mail para recuperar a palavra-passe."; return
        }
        auth.sendPasswordResetEmail(email.trim()).addOnCompleteListener { t ->
            message = if (t.isSuccessful) "Enviámos um e-mail para recuperares a palavra-passe."
            else "Não foi possível enviar o e-mail: ${t.exception?.localizedMessage}"
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("NutriDespensa", style = MaterialTheme.typography.headlineMedium)
        Text("A tua despensa, as tuas metas", style = MaterialTheme.typography.bodyMedium)
        OutlinedTextField(
            value = email, onValueChange = { email = it; emailError = null },
            label = { Text("E-mail") }, singleLine = true,
            isError = emailError != null, supportingText = emailError?.let { { Text(it) } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = password, onValueChange = { password = it; passwordError = null },
            label = { Text("Palavra-passe") }, singleLine = true,
            isError = passwordError != null, supportingText = passwordError?.let { { Text(it) } },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
        )
        Button(onClick = { withEmail(false) }, enabled = !loading, modifier = Modifier.fillMaxWidth()) { Text("Entrar") }
        OutlinedButton(onClick = { withEmail(true) }, enabled = !loading, modifier = Modifier.fillMaxWidth()) { Text("Criar conta") }
        Row(verticalAlignment = Alignment.CenterVertically) {
            HorizontalDivider(Modifier.weight(1f))
            Text("  ou  ", style = MaterialTheme.typography.bodySmall)
            HorizontalDivider(Modifier.weight(1f))
        }
        OutlinedButton(onClick = { withGoogle() }, enabled = !loading, modifier = Modifier.fillMaxWidth()) {
            Text("Continuar com Google")
        }
        TextButton(onClick = { resetPassword() }, enabled = !loading) { Text("Esqueci-me da palavra-passe") }
        if (loading) CircularProgressIndicator()
        message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}
