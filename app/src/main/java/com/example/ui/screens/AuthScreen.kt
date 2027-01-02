package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.example.FriendBookApp
import com.example.R
import com.example.data.model.AppLanguage
import com.example.ui.components.FriendBookLogoMark
import com.example.ui.localization.LocalStrings
import com.example.ui.theme.FriendBluePrimary
import com.example.ui.theme.FriendEmeraldOnline
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

private enum class AuthMode { SIGN_IN, SIGN_UP, FORGOT_PASSWORD }

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

suspend fun attemptAutoSignIn(context: Context): Boolean {
    val activity = context.findActivity() ?: return false
    val credentialManager = CredentialManager.create(context)
    val webClientIdRes = context.resources.getIdentifier(
    "default_web_client_id", "string", context.packageName
)
if (webClientIdRes == 0) return false
val webClientId = context.getString(webClientIdRes)
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(webClientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()
    return try {
        val result = credentialManager.getCredential(context = activity, request = request)
        val credential = result.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
            Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
            true
        } else {
            false
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: GetCredentialCancellationException) {
        Log.w("Auth", "Silent Google auto sign-in cancelled", e)
        false
    } catch (e: GetCredentialException) {
        Log.i("Auth", "No authorized Google credential for silent sign-in: ${e.message}")
        false
    } catch (e: Exception) {
        Log.e("Auth", "Silent Google sign-in error", e)
        false
    }
}

private fun formatFirebaseAuthError(error: Exception, language: AppLanguage): String {
    val code = (error as? FirebaseAuthException)?.errorCode.orEmpty()
    val isBn = language == AppLanguage.BENGALI
    return when (code) {
        "ERROR_OPERATION_NOT_ALLOWED" -> if (isBn) {
            "Firebase Console-এ Email/Password লগইন এখনও চালু করা হয়নি। Authentication → Sign-in method → Email/Password চালু করুন।"
        } else {
            "Email/Password sign-in is not enabled in Firebase Console yet. Enable it under Authentication → Sign-in method → Email/Password."
        }
        "ERROR_EMAIL_ALREADY_IN_USE" -> if (isBn) {
            "এই ইমেইল দিয়ে আগেই একটি অ্যাকাউন্ট খোলা হয়েছে।"
        } else {
            "An account with this email already exists."
        }
        "ERROR_INVALID_CREDENTIAL", "ERROR_WRONG_PASSWORD", "ERROR_USER_NOT_FOUND" -> if (isBn) {
            "ইমেইল অথবা পাসওয়ার্ড সঠিক নয়।"
        } else {
            "Invalid email or password."
        }
        "ERROR_WEAK_PASSWORD" -> if (isBn) {
            "পাসওয়ার্ড অন্তত ৬ অক্ষরের হতে হবে।"
        } else {
            "Password must be at least 6 characters."
        }
        "ERROR_INVALID_EMAIL" -> if (isBn) {
            "সঠিক ইমেইল ঠিকানা লিখুন।"
        } else {
            "Please enter a valid email address."
        }
        "ERROR_TOO_MANY_REQUESTS" -> if (isBn) {
            "অনেক বেশি চেষ্টা করা হয়েছে। কিছুক্ষণ পরে আবার চেষ্টা করুন।"
        } else {
            "Too many attempts. Please try again later."
        }
        "ERROR_NETWORK_REQUEST_FAILED" -> if (isBn) {
            "ইন্টারনেট সংযোগ পরীক্ষা করে আবার চেষ্টা করুন।"
        } else {
            "Network error. Check your internet connection and try again."
        }
        else -> {
            val msg = error.localizedMessage.orEmpty()
            if (msg.contains("Default FirebaseApp is not initialized", ignoreCase = true)) {
                if (isBn) {
                    "এই APK-তে Firebase কনফিগারেশন (google-services.json) যুক্ত করা হয়নি। অনুগ্রহ করে app/google-services.json সহ অ্যাপটি আবার বিল্ড করুন।"
                } else {
                    "Firebase config (google-services.json) is missing in this APK build. Rebuild with app/google-services.json included."
                }
            } else {
                msg.ifBlank { if (isBn) "লগইন সম্পন্ন হয়নি।" else "Authentication failed." }
            }
        }
    }
}

@Composable
fun AuthScreen(
    language: AppLanguage,
    onToggleLanguage: () -> Unit,
    onSignUpProfileReady: (fullName: String, username: String) -> Unit,
    onSignUpFailed: () -> Unit = {},
) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var mode by rememberSaveable { mutableStateOf(AuthMode.SIGN_IN) }
    var fullName by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }

    var busy by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }

    fun clearNotices() {
        authError = null
        infoMessage = null
    }

    fun ensureFirebaseOrShowError(): Boolean {
        if (FriendBookApp.isFirebaseReady(context)) return true
        authError = if (language == AppLanguage.BENGALI) {
            "এই APK-তে Firebase কনফিগারেশন (google-services.json) যুক্ত করা হয়নি। অনুগ্রহ করে app/google-services.json সহ অ্যাপটি আবার বিল্ড করুন।"
        } else {
            "Firebase config (google-services.json) is missing in this APK build. Rebuild with app/google-services.json included."
        }
        return false
    }

    fun launchEmailSignIn() {
        if (busy) return
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || password.isBlank()) {
            authError = if (language == AppLanguage.BENGALI) {
                "ইমেইল এবং পাসওয়ার্ড উভয়ই লিখুন।"
            } else {
                "Please enter both email and password."
            }
            return
        }
        if (!ensureFirebaseOrShowError()) return
        scope.launch {
            busy = true
            clearNotices()
            try {
                Firebase.auth.signInWithEmailAndPassword(cleanEmail, password).await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("Auth", "Email sign-in error", e)
                authError = formatFirebaseAuthError(e, language)
            } finally {
                busy = false
            }
        }
    }

    fun launchEmailSignUp() {
        if (busy) return
        val cleanName = fullName.trim()
        val cleanUser = username.trim().lowercase()
        val cleanEmail = email.trim()
        if (cleanName.isBlank() || cleanUser.length < 3 || !cleanEmail.contains("@") || password.length < 6) {
            authError = if (language == AppLanguage.BENGALI) {
                "পুরো নাম, ৩+ অক্ষরের ইউজারনেম, সঠিক ইমেইল এবং ৬+ অক্ষরের পাসওয়ার্ড দিন।"
            } else {
                "Enter full name, 3+ character username, valid email, and 6+ character password."
            }
            return
        }
        if (!ensureFirebaseOrShowError()) return
        scope.launch {
            busy = true
            clearNotices()
            try {
                // Save intended name/username before account creation so the authenticated
                // screen's ViewModel completes Firestore profile setup, Auth displayName,
                // and email verification without being cancelled when AuthScreen unmounts.
                onSignUpProfileReady(cleanName, cleanUser)
                Firebase.auth.createUserWithEmailAndPassword(cleanEmail, password).await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onSignUpFailed()
                Log.e("Auth", "Email sign-up error", e)
                authError = formatFirebaseAuthError(e, language)
            } finally {
                busy = false
            }
        }
    }

    fun launchPasswordReset() {
        val cleanEmail = email.trim()
        if (!cleanEmail.contains("@")) {
            authError = if (language == AppLanguage.BENGALI) {
                "সঠিক ইমেইল ঠিকানা লিখুন।"
            } else {
                "Please enter a valid email address."
            }
            return
        }
        if (!ensureFirebaseOrShowError()) return
        scope.launch {
            busy = true
            clearNotices()
            try {
                Firebase.auth.sendPasswordResetEmail(cleanEmail).await()
                infoMessage = strings.resetPasswordSent
                mode = AuthMode.SIGN_IN
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("Auth", "Password reset error", e)
                authError = formatFirebaseAuthError(e, language)
            } finally {
                busy = false
            }
        }
    }

    fun launchGoogleSignIn() {
        val activity = context.findActivity()
        if (activity == null) {
            authError = if (language == AppLanguage.BENGALI) {
                "সাইন-ইন শুরু করতে একটি অ্যাক্টিভিটি উইন্ডো পাওয়া যায়নি।"
            } else {
                "Unable to launch Google Sign-In from this context."
            }
            return
        }
        if (!ensureFirebaseOrShowError()) return
        scope.launch {
            busy = true
            clearNotices()
            try {
                val credentialManager = CredentialManager.create(context)
                val webClientIdRes = context.resources.getIdentifier(
    "default_web_client_id", "string", context.packageName
)
if (webClientIdRes == 0) {
    authError = if (language == AppLanguage.BENGALI) {
        "Google Sign-In কনফিগারেশন পাওয়া যায়নি।"
    } else {
        "Google Sign-In is not configured."
    }
    return@launch
}
val webClientId = context.getString(webClientIdRes)
                val signInOption = GetSignInWithGoogleOption.Builder(webClientId).build()
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(signInOption)
                    .build()
                val result = credentialManager.getCredential(context = activity, request = request)
                val credential = result.credential
                if (credential is CustomCredential &&
                    credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                    Firebase.auth
                        .signInWithCredential(GoogleAuthProvider.getCredential(googleCred.idToken, null))
                        .await()
                } else {
                    authError = if (language == AppLanguage.BENGALI) {
                        "গুগল থেকে অসমর্থিত ক্রেডেনশিয়াল পাওয়া গেছে।"
                    } else {
                        "Unsupported credential returned by Google."
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: GetCredentialCancellationException) {
                Log.w("Auth", "Google Sign-In cancelled by user", e)
            } catch (e: GetCredentialException) {
                Log.e("Auth", "Google Sign-In credential error", e)
                authError = e.localizedMessage ?: "Google Sign-In failed. Please try again."
            } catch (e: Exception) {
                Log.e("Auth", "Google Sign-In error", e)
                authError = e.localizedMessage ?: "Google Sign-In failed."
            } finally {
                busy = false
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            // Hero Header Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_auth_hero),
                    contentDescription = "FriendBook Messenger Welcome Banner",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    FriendBluePrimary.copy(alpha = 0.25f),
                                    MaterialTheme.colorScheme.background.copy(alpha = 0.94f),
                                )
                            )
                        )
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Surface(
                        onClick = onToggleLanguage,
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                        shadowElevation = 2.dp,
                        modifier = Modifier.testTag("auth_language_toggle"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Language,
                                contentDescription = "Switch language",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (language == AppLanguage.ENGLISH) "বাংলা" else "English",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FriendBookLogoMark(size = 48.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = strings.appTitle,
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = strings.appTagline,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    AnimatedContent(targetState = mode, label = "auth_mode") { currentMode ->
                        Column(
                            modifier = Modifier.padding(22.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (currentMode == AuthMode.FORGOT_PASSWORD) {
                                    IconButton(onClick = {
                                        clearNotices()
                                        mode = AuthMode.SIGN_IN
                                    }) {
                                        Icon(
                                            Icons.AutoMirrored.Rounded.ArrowBack,
                                            contentDescription = strings.backToSignIn,
                                        )
                                    }
                                }
                                Text(
                                    text = when (currentMode) {
                                        AuthMode.SIGN_IN -> strings.welcomeBack
                                        AuthMode.SIGN_UP -> strings.joinFriendBook
                                        AuthMode.FORGOT_PASSWORD -> strings.resetPasswordTitle
                                    },
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }

                            if (currentMode == AuthMode.SIGN_UP) {
                                OutlinedTextField(
                                    value = fullName,
                                    onValueChange = { fullName = it; clearNotices() },
                                    label = { Text(strings.fullName) },
                                    leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth().testTag("signup_fullname_input"),
                                )
                                OutlinedTextField(
                                    value = username,
                                    onValueChange = {
                                        username = it.lowercase().filter { c -> c.isLetterOrDigit() || c == '_' || c == '.' }
                                        clearNotices()
                                    },
                                    label = { Text(strings.username) },
                                    prefix = { Text("@") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth().testTag("signup_username_input"),
                                )
                            }

                            OutlinedTextField(
                                value = email,
                                onValueChange = { email = it; clearNotices() },
                                label = { Text(strings.email) },
                                leadingIcon = { Icon(Icons.Rounded.Email, contentDescription = null) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().testTag("auth_email_input"),
                            )

                            if (currentMode != AuthMode.FORGOT_PASSWORD) {
                                OutlinedTextField(
                                    value = password,
                                    onValueChange = { password = it; clearNotices() },
                                    label = { Text(strings.password) },
                                    leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                                    trailingIcon = {
                                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                            Icon(
                                                imageVector = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                contentDescription = "Toggle password visibility",
                                            )
                                        }
                                    },
                                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth().testTag("auth_password_input"),
                                )
                            }

                            if (currentMode == AuthMode.SIGN_IN) {
                                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                                    TextButton(onClick = { clearNotices(); mode = AuthMode.FORGOT_PASSWORD }) {
                                        Text(strings.forgotPassword)
                                    }
                                }
                            }

                            if (!infoMessage.isNullOrBlank()) {
                                Surface(
                                    color = FriendEmeraldOnline.copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = infoMessage.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = FriendEmeraldOnline,
                                        modifier = Modifier.padding(12.dp),
                                    )
                                }
                            }

                            if (!authError.isNullOrBlank()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.1f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = authError.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.padding(12.dp),
                                    )
                                }
                            }

                            Button(
                                onClick = {
                                    when (currentMode) {
                                        AuthMode.SIGN_IN -> launchEmailSignIn()
                                        AuthMode.SIGN_UP -> launchEmailSignUp()
                                        AuthMode.FORGOT_PASSWORD -> launchPasswordReset()
                                    }
                                },
                                enabled = !busy,
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = Color.White,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("auth_submit_button"),
                            ) {
                                if (busy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = Color.White,
                                    )
                                } else {
                                    Text(
                                        text = when (currentMode) {
                                            AuthMode.SIGN_IN -> strings.signIn
                                            AuthMode.SIGN_UP -> strings.createAccount
                                            AuthMode.FORGOT_PASSWORD -> strings.sendResetLink
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                }
                            }

                            if (currentMode != AuthMode.FORGOT_PASSWORD) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(vertical = 2.dp),
                                ) {
                                    HorizontalDivider(modifier = Modifier.weight(1f))
                                    Text(
                                        text = "  OR  ",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    HorizontalDivider(modifier = Modifier.weight(1f))
                                }

                                OutlinedButton(
                                    onClick = { launchGoogleSignIn() },
                                    enabled = !busy,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("google_signin_button"),
                                ) {
                                    Text(
                                        text = "G",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(strings.continueWithGoogle)
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    TextButton(
                                        onClick = {
                                            clearNotices()
                                            mode = if (currentMode == AuthMode.SIGN_IN) AuthMode.SIGN_UP else AuthMode.SIGN_IN
                                        },
                                        modifier = Modifier.testTag("auth_mode_switch_button"),
                                    ) {
                                        Text(
                                            text = if (currentMode == AuthMode.SIGN_IN)
                                                "${strings.createAccount} →"
                                            else
                                                strings.backToSignIn,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
