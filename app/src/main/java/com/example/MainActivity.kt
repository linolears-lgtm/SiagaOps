package com.example

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.ai.configureAppCheck
import com.example.data.auth.GoogleAuthHelper
import com.example.domain.UserRole
import com.example.ui.screens.AdminShellScreen
import com.example.ui.screens.AuthRoleScreen
import com.example.ui.screens.EmployeeShellScreen
import com.example.ui.theme.TimbangGudangTheme
import com.example.viewmodel.TimbangViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {

    private var pendingSharedImageUri by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1 (MANDATORY): Configure Firebase App Check with launch intent BEFORE UI, ViewModels, or Firebase ops
        configureAppCheck(this, intent)

        handleIncomingShareIntent(intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            TimbangGudangTheme {
                TimbangGudangAppRoot(
                    activity = this,
                    sharedImageUri = pendingSharedImageUri,
                    onConsumeSharedImageUri = { pendingSharedImageUri = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShareIntent(intent)
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type?.startsWith("image/") == true) {
            val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            if (uri != null) {
                pendingSharedImageUri = uri
            }
        }
    }
}

@Composable
private fun TimbangGudangAppRoot(
    activity: ComponentActivity,
    sharedImageUri: Uri?,
    onConsumeSharedImageUri: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    // Silent auto-sign-in attempt on startup (single GetGoogleIdOption per request)
    LaunchedEffect(Unit) {
        if (currentUser == null) {
            GoogleAuthHelper.attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                onUnauthenticated = { },
                scope = scope
            )
        }
    }

    val user = currentUser
    if (user == null || user.uid.isBlank()) {
        AuthRoleScreen(
            signedInEmail = null,
            isBusy = false,
            onGoogleSignedIn = { currentUser = Firebase.auth.currentUser },
            onEnterAdmin = {},
            onPairEmployee = { _, _, _, _ -> },
            onSignOutClick = {}
        )
    } else {
        val uid = user.uid
        // Strictly scope ViewModel and Firestore listeners to authenticated UID
        key(uid) {
            val viewModel: TimbangViewModel = viewModel(
                key = uid,
                factory = TimbangViewModel.provideFactory(context, uid)
            )
            val session by viewModel.sessionConfig.collectAsStateWithLifecycle()
            val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
            val pendingDriveConsent by viewModel.pendingDriveConsent.collectAsStateWithLifecycle()

            val driveConsentLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartIntentSenderForResult()
            ) { result ->
                viewModel.onDriveConsentResult(activity, result.data)
            }

            LaunchedEffect(pendingDriveConsent) {
                val pi = pendingDriveConsent
                if (pi != null) {
                    driveConsentLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                }
            }

            // Deliver shared external invoice image into Admin Quick-Forward sheet
            LaunchedEffect(sharedImageUri, session.role) {
                val uri = sharedImageUri
                if (uri != null) {
                    when (session.role) {
                        UserRole.ADMIN -> {
                            onConsumeSharedImageUri()
                            viewModel.onSharedInvoiceUriReceived(uri)
                        }
                        UserRole.EMPLOYEE -> {
                            onConsumeSharedImageUri()
                            viewModel.postStatus("Fitur meneruskan gambar nota hanya tersedia di mode Admin.")
                        }
                        UserRole.NONE -> Unit // Keep waiting until Admin enters Admin mode
                    }
                }
            }

            val performSignOut: () -> Unit = {
                GoogleAuthHelper.signOut(
                    credentialManager = credentialManager,
                    scope = scope,
                    onBeforeFirebaseSignOut = { viewModel.clearSessionBeforeSignOut() },
                    onSignOutComplete = { currentUser = null }
                )
            }

            when (session.role) {
                UserRole.ADMIN -> {
                    AdminShellScreen(
                        viewModel = viewModel,
                        onSignOut = performSignOut
                    )
                }
                UserRole.EMPLOYEE -> {
                    if (session.pairedAdminUid.isNotBlank()) {
                        EmployeeShellScreen(
                            viewModel = viewModel,
                            onSignOut = performSignOut
                        )
                    } else {
                        AuthRoleScreen(
                            signedInEmail = user.email ?: user.displayName ?: "Akun Google",
                            isBusy = isBusy,
                            onGoogleSignedIn = {},
                            onEnterAdmin = { viewModel.enterAdminMode() },
                            onPairEmployee = { email, pin, label, onErr ->
                                viewModel.pairAsEmployee(email, pin, label, onErr)
                            },
                            onSignOutClick = performSignOut
                        )
                    }
                }
                UserRole.NONE -> {
                    AuthRoleScreen(
                        signedInEmail = user.email ?: user.displayName ?: "Akun Google",
                        isBusy = isBusy,
                        onGoogleSignedIn = {},
                        onEnterAdmin = { viewModel.enterAdminMode() },
                        onPairEmployee = { email, pin, label, onErr ->
                            viewModel.pairAsEmployee(email, pin, label, onErr)
                        },
                        onSignOutClick = performSignOut
                    )
                }
            }
        }
    }
}
