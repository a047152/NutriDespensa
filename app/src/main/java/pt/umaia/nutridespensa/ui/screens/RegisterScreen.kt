package pt.umaia.nutridespensa.ui.screens

import pt.umaia.nutridespensa.ui.SecondaryButton
import pt.umaia.nutridespensa.ui.ErrorBox
import androidx.compose.ui.autofill.ContentType
import com.google.firebase.FirebaseTooManyRequestsException
import android.content.Context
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import pt.umaia.nutridespensa.domain.AccountRules
import pt.umaia.nutridespensa.ui.AppTopBar
import pt.umaia.nutridespensa.ui.Field
import pt.umaia.nutridespensa.ui.LinkButton
import pt.umaia.nutridespensa.ui.PrimaryButton
import pt.umaia.nutridespensa.ui.WarnBox
import pt.umaia.nutridespensa.ui.onLeave
import pt.umaia.nutridespensa.ui.theme.Nd

/** O que correu mal ao criar a conta, e em que campo se mostra. */
data class RegisterError(val email: String? = null, val password: String? = null, val general: String? = null,
    /** Já há uma conta com este e-mail: o ecrã propõe entrar com ele. */
    val taken: Boolean = false)

/**
 * Cria a conta sem entrar nela. O Firebase inicia sessão sozinho depois de um registo; por isso o registo é feito
 * numa segunda ligação ao mesmo projeto, e a sessão da app só começa quando a pessoa entrar no ecrã de login.
 */
fun createAccount(context: Context, email: String, password: String, onResult: (RegisterError?) -> Unit) {
    val main = FirebaseApp.getInstance()
    val app = FirebaseApp.getApps(context).firstOrNull { it.name == "registo" }
        ?: FirebaseApp.initializeApp(context.applicationContext, main.options, "registo")
    val auth = FirebaseAuth.getInstance(app)
    auth.createUserWithEmailAndPassword(email.trim(), password).addOnCompleteListener { t ->
        auth.signOut()
        val e = t.exception
        if (!t.isSuccessful) Log.w("NutriAuth", "register error", e)
        onResult(
            if (t.isSuccessful) null
            else when (e) {
                is FirebaseNetworkException -> RegisterError(general = "É preciso rede para criar conta.")
                // É um caso particular do erro a seguir, por isso vem primeiro.
                is FirebaseAuthWeakPasswordException -> RegisterError(password = "Palavra-passe fraca. Escolhe outra.")
                is FirebaseAuthInvalidCredentialsException -> RegisterError(email = "E-mail inválido.")
                is FirebaseAuthUserCollisionException -> RegisterError(email = "Já existe uma conta com este e-mail.", taken = true)
                is FirebaseTooManyRequestsException -> RegisterError(general = "Demasiadas tentativas. Espera uns minutos e tenta outra vez.")
                else -> RegisterError(general = "Não foi possível criar a conta. Tenta outra vez daqui a pouco.")
            }
        )
    }
}

/** 01b Criar conta — e-mail, palavra-passe e confirmação. Depois volta-se ao login para entrar com esses dados. */
@Composable
fun RegisterScreen(
    online: Boolean,
    initialEmail: String = "",
    onBack: () -> Unit,
    onCreate: (email: String, password: String, onResult: (RegisterError?) -> Unit) -> Unit,
    onCreated: (email: String) -> Unit,
    /** Voltar ao login já com este e-mail escrito. */
    onSignIn: (email: String) -> Unit = {},
) {
    var email by rememberSaveable { mutableStateOf(initialEmail) }
    // As palavras-passe não são guardadas no estado do Android de propósito.
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var emailError by remember { mutableStateOf<String?>(null) }
    var passwordError by remember { mutableStateOf<String?>(null) }
    var confirmError by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var taken by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }

    fun submit() {
        emailError = AccountRules.emailError(email)
        passwordError = AccountRules.passwordError(password)
        confirmError = AccountRules.confirmError(password, confirm)
        message = null; taken = false
        if (emailError != null || passwordError != null || confirmError != null) return
        if (!online) { message = "É preciso rede para criar conta."; return }
        loading = true
        onCreate(email.trim(), password) { error ->
            loading = false
            if (error == null) onCreated(email.trim())
            else { emailError = error.email; passwordError = error.password; taken = error.taken; message = error.general }
        }
    }

    Column(Modifier.fillMaxSize()) {
        AppTopBar("Criar conta", onBack = onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Os erros só aparecem ao sair de um campo já preenchido, ou ao carregar em “Criar conta”.
            Field(
                label = "E-mail", value = email, onValueChange = { email = it; emailError = null; taken = false },
                placeholder = "ana@exemplo.pt", keyboardType = KeyboardType.Email, error = emailError, autofill = ContentType.NewUsername + ContentType.EmailAddress,
                modifier = Modifier.onLeave { if (email.isNotBlank()) emailError = AccountRules.emailError(email) ?: emailError.takeIf { taken } },
            )
            if (taken) SecondaryButton("Entrar com este e-mail", { onSignIn(email.trim()) }, Modifier.fillMaxWidth())
            Field(
                label = "Palavra-passe (mínimo ${AccountRules.MIN_PASSWORD} caracteres)", value = password,
                onValueChange = { password = it; passwordError = null; confirmError = null },
                password = true, error = passwordError, autofill = ContentType.NewPassword,
                modifier = Modifier.onLeave { if (password.isNotEmpty()) passwordError = AccountRules.passwordError(password) },
            )
            Field(
                label = "Confirmar palavra-passe", value = confirm, onValueChange = { confirm = it; confirmError = null },
                password = true, error = confirmError, autofill = ContentType.NewPassword, onDone = { if (!loading) submit() },
                modifier = Modifier.onLeave { if (confirm.isNotEmpty()) confirmError = AccountRules.confirmError(password, confirm) },
            )
            message?.let { ErrorBox(it) }
            PrimaryButton(if (loading) "A criar conta…" else "Criar conta", ::submit, Modifier.fillMaxWidth().padding(top = 6.dp), enabled = !loading, loading = loading)
            LinkButton("Já tenho conta. Entrar", onBack, Modifier.align(Alignment.CenterHorizontally), enabled = !loading)
        }
    }
}
