package pt.umaia.nutridespensa.ui.screens

import pt.umaia.nutridespensa.ui.ErrorBox
import androidx.compose.ui.platform.LocalAutofillManager
import androidx.compose.ui.autofill.ContentType
import com.google.firebase.auth.AuthCredential
import android.content.Context
import com.google.firebase.FirebaseTooManyRequestsException
import androidx.compose.ui.res.painterResource
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.Image
import androidx.activity.compose.BackHandler
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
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
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.launch
import pt.umaia.nutridespensa.R
import pt.umaia.nutridespensa.ui.Field
import pt.umaia.nutridespensa.ui.LinkButton
import pt.umaia.nutridespensa.ui.NeutralButton
import pt.umaia.nutridespensa.ui.PrimaryButton
import pt.umaia.nutridespensa.ui.SecondaryButton
import pt.umaia.nutridespensa.ui.SuccessBox
import pt.umaia.nutridespensa.ui.WarnBox
import pt.umaia.nutridespensa.ui.theme.Nd

/** Entrada na app sem sessão iniciada: login (01) e criar conta (01b). Depois do registo volta ao login. */
@Composable
fun SignedOutScreens(online: Boolean, accountDeleted: Boolean = false) {
    val context = LocalContext.current
    var registering by rememberSaveable { mutableStateOf(false) }
    var email by rememberSaveable { mutableStateOf("") }
    var created by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = registering) { registering = false }
    if (registering) RegisterScreen(
        online = online, initialEmail = email,
        onBack = { registering = false },
        onCreate = { e, p, onResult -> createAccount(context, e, p, onResult) },
        onCreated = { email = it; created = true; registering = false },
        onSignIn = { email = it; created = false; registering = false },
    )
    else LoginScreen(online, initialEmail = email, accountCreated = created, accountDeleted = accountDeleted) { email = it; created = false; registering = true }
}

private enum class Working { EMAIL, GOOGLE, RESET }

/** Pede ao Android a conta Google e devolve a credencial para o Firebase (null se vier outra coisa). */
internal suspend fun googleCredential(context: Context, webClientId: String): AuthCredential? {
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(GetSignInWithGoogleOption.Builder(webClientId).build())
        .build()
    val credential = CredentialManager.create(context).getCredential(context, request).credential
    if (credential !is CustomCredential || credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        Log.w("NutriAuth", "credencial inesperada: ${credential.type}")
        return null
    }
    return GoogleAuthProvider.getCredential(GoogleIdTokenCredential.createFrom(credential.data).idToken, null)
}

/**
 * 01 Entrar — Firebase Authentication com e-mail/palavra-passe ou conta Google
 * (Credential Manager). A sessão fica guardada; nas aberturas seguintes a app vai direto ao Início.
 */
@Composable
fun LoginScreen(online: Boolean, initialEmail: String = "", accountCreated: Boolean = false, accountDeleted: Boolean = false, onRegister: (email: String) -> Unit) {
    val auth = remember { FirebaseAuth.getInstance() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // default_web_client_id é gerado pelo plugin google-services a partir do google-services.json
    val webClientId = stringResource(R.string.default_web_client_id)

    var email by rememberSaveable { mutableStateOf(initialEmail) }
    var password by remember { mutableStateOf("") }
    var emailError by remember { mutableStateOf<String?>(null) }
    var passwordError by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var emailSent by remember { mutableStateOf(false) }
    // Null = parado; senão, o que o botão carregado está a fazer.
    var working by remember { mutableStateOf<Working?>(null) }
    val loading = working != null
    val autofill = LocalAutofillManager.current

    fun showError(e: Exception?) {
        working = null
        Log.w("NutriAuth", "auth error", e)
        when (e) {
            is FirebaseNetworkException -> message = "Sem rede. Liga-te à internet para entrar."
            is FirebaseAuthUserCollisionException -> emailError = "Já existe uma conta com este e-mail. Entra com a palavra-passe."
            is FirebaseAuthInvalidUserException, is FirebaseAuthInvalidCredentialsException ->
                passwordError = "E-mail ou palavra-passe errados. Se criaste a conta com o Google, toca em “Continuar com Google”."
            is FirebaseTooManyRequestsException -> message = "Demasiadas tentativas. Espera uns minutos e tenta outra vez."
            else -> message = "Não foi possível entrar. Tenta outra vez daqui a pouco."
        }
    }

    fun withEmail() {
        emailError = null; passwordError = null; message = null; emailSent = false
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()) { emailError = "E-mail inválido."; return }
        if (password.length < 6) { passwordError = "Mínimo 6 caracteres."; return }
        working = Working.EMAIL
        // Deixa o telemóvel propor guardar a palavra-passe.
        autofill?.commit()
        auth.signInWithEmailAndPassword(email.trim(), password)
            .addOnCompleteListener { t -> if (t.isSuccessful) working = null else showError(t.exception) }
    }

    fun withGoogle() {
        message = null; emailSent = false
        if (!online) { message = "É preciso rede para entrar com a conta Google."; return }
        working = Working.GOOGLE
        scope.launch {
            try {
                val credential = googleCredential(context, webClientId)
                if (credential != null) {
                    // Na primeira vez cria a conta no Firebase; o perfil (02) é pedido a seguir.
                    auth.signInWithCredential(credential)
                        .addOnCompleteListener { t -> if (t.isSuccessful) working = null else showError(t.exception) }
                } else {
                    working = null
                    message = "Não foi possível entrar com o Google. Tenta outra vez."
                }
            } catch (_: GetCredentialCancellationException) {
                working = null
            } catch (e: GetCredentialException) {
                working = null
                Log.w("NutriAuth", "google error", e)
                message = "Não foi possível entrar com o Google. Vê se tens uma conta Google no telemóvel e tenta outra vez."
            }
        }
    }

    fun resetPassword() {
        emailError = null; message = null; emailSent = false
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()) {
            emailError = "Escreve o teu e-mail para recuperar a palavra-passe."; return
        }
        // O Firebase não diz se o e-mail tem conta; por isso a mensagem de sucesso também não o afirma.
        working = Working.RESET
        auth.setLanguageCode("pt")
        auth.sendPasswordResetEmail(email.trim()).addOnCompleteListener { t ->
            working = null
            if (t.isSuccessful) emailSent = true
            else {
                Log.w("NutriAuth", "reset error", t.exception)
                message = when (t.exception) {
                    is FirebaseNetworkException -> "Sem rede. Liga-te à internet para recuperar a palavra-passe."
                    is FirebaseTooManyRequestsException -> "Demasiados pedidos. Espera uns minutos e tenta outra vez."
                    else -> "Não foi possível enviar o e-mail. Tenta outra vez daqui a pouco."
                }
            }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
    ) {
        Column(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(R.drawable.ic_logo), contentDescription = null, modifier = Modifier.size(136.dp))
            Text("NutriDespensa", style = MaterialTheme.typography.headlineMedium)
            Text("A tua despensa, as tuas metas", style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
        }
        if (accountDeleted && message == null && !emailSent) SuccessBox {
            Text("A tua conta e os teus dados foram apagados.", color = Nd.GreenDark, style = MaterialTheme.typography.bodySmall)
        }
        if (accountCreated && message == null && !emailSent) SuccessBox {
            Text("Conta criada. Entra com o teu e-mail e palavra-passe.", color = Nd.GreenDark, style = MaterialTheme.typography.bodySmall)
        }
        Field(
            label = "E-mail", value = email, onValueChange = { email = it; emailError = null },
            placeholder = "ana@exemplo.pt", keyboardType = KeyboardType.Email, error = emailError, autofill = ContentType.Username + ContentType.EmailAddress,
        )
        Field(
            label = "Palavra-passe", value = password, onValueChange = { password = it; passwordError = null },
            password = true, error = passwordError, autofill = ContentType.Password, onDone = { if (!loading) withEmail() },
        )
        LinkButton(if (working == Working.RESET) "A enviar…" else "Esqueci-me da palavra-passe", onClick = { resetPassword() }, enabled = !loading, modifier = Modifier.align(Alignment.End))
        // Junto dos botões, para se verem mesmo com o teclado aberto.
        if (emailSent) SuccessBox {
            Text("Se este e-mail tiver conta, vais receber um link para recuperares a palavra-passe. Vê também o spam.", color = Nd.GreenDark, style = MaterialTheme.typography.bodySmall)
        }
        message?.let { ErrorBox(it) }
        PrimaryButton(if (working == Working.EMAIL) "A entrar…" else "Entrar", onClick = { withEmail() }, enabled = !loading,
            loading = working == Working.EMAIL, modifier = Modifier.fillMaxWidth())
        SecondaryButton("Criar conta", onClick = { onRegister(email.trim()) }, enabled = !loading, modifier = Modifier.fillMaxWidth())
        Text("ou", style = MaterialTheme.typography.bodySmall, color = Nd.Muted, modifier = Modifier.align(Alignment.CenterHorizontally))
        NeutralButton(if (working == Working.GOOGLE) "A entrar com o Google…" else "Continuar com Google", onClick = { withGoogle() }, enabled = !loading, modifier = Modifier.fillMaxWidth(),
            leading = { Image(painterResource(R.drawable.ic_google), contentDescription = null, modifier = Modifier.size(20.dp)) })
    }
}
