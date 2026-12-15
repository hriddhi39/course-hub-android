package com.coursehub.hriddhi.lms.feature.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.coursehub.hriddhi.lms.core.config.AppConfig
import com.coursehub.hriddhi.lms.core.designsystem.*
import com.coursehub.hriddhi.lms.data.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AuthUiState(
    val isLoading: Boolean = false,
    val error: String? = null,
    val successMessage: String? = null
)

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()
    val displacedSessionNotice: StateFlow<String?> = authRepository.displacedSessionNotice

    private val _registrationEnabled = MutableStateFlow(true)
    val registrationEnabled: StateFlow<Boolean> = _registrationEnabled.asStateFlow()

    init {
        viewModelScope.launch {
            _registrationEnabled.value = authRepository.isRegistrationEnabled()
        }
    }

    fun dismissDisplacedNotice() {
        authRepository.clearDisplacedSessionNotice()
    }

    fun signIn(email: String, password: String) {
        if (email.isBlank() || password.isBlank()) {
            _uiState.value = AuthUiState(error = "Please enter both email and password.")
            return
        }
        viewModelScope.launch {
            _uiState.value = AuthUiState(isLoading = true)
            authRepository.signIn(email, password)
                .onSuccess { _uiState.value = AuthUiState() }
                .onFailure { _uiState.value = AuthUiState(error = it.message ?: "Sign in failed.") }
        }
    }

    fun signUp(fullName: String, email: String, password: String) {
        if (fullName.isBlank() || email.isBlank() || password.length < 8) {
            _uiState.value = AuthUiState(error = "Provide full name, valid email, and password (min 8 chars).")
            return
        }
        viewModelScope.launch {
            _uiState.value = AuthUiState(isLoading = true)
            authRepository.signUp(fullName, email, password)
                .onSuccess { session ->
                    val msg = if (session == null) {
                        "Account created! Please check your email to verify before signing in."
                    } else {
                        "Account created successfully!"
                    }
                    _uiState.value = AuthUiState(successMessage = msg)
                }
                .onFailure { _uiState.value = AuthUiState(error = it.message ?: "Registration failed.") }
        }
    }

    fun sendPasswordReset(email: String) {
        if (email.isBlank() || !email.contains("@")) {
            _uiState.value = AuthUiState(error = "Enter your email address first to reset password.")
            return
        }
        viewModelScope.launch {
            _uiState.value = AuthUiState(isLoading = true)
            authRepository.sendPasswordResetEmail(email)
                .onSuccess {
                    _uiState.value = AuthUiState(
                        successMessage = "Password reset link sent to $email. Check your inbox."
                    )
                }
                .onFailure { _uiState.value = AuthUiState(error = it.message ?: "Could not send reset email.") }
        }
    }

    fun updateForcedPassword(newPassword: String, confirm: String) {
        if (newPassword.length < 8) {
            _uiState.value = AuthUiState(error = "New password must be at least 8 characters.")
            return
        }
        if (newPassword != confirm) {
            _uiState.value = AuthUiState(error = "Passwords do not match.")
            return
        }
        viewModelScope.launch {
            _uiState.value = AuthUiState(isLoading = true)
            authRepository.updatePasswordAndClearFlag(newPassword)
                .onSuccess { _uiState.value = AuthUiState() }
                .onFailure { _uiState.value = AuthUiState(error = it.message ?: "Failed to update password.") }
        }
    }

    fun signOut() {
        viewModelScope.launch { authRepository.signOut() }
    }

    fun clearMessages() {
        _uiState.value = _uiState.value.copy(error = null, successMessage = null)
    }
}

@Composable
fun LoginScreen(
    onNavigateRegister: () -> Unit,
    viewModel: AuthViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val displacedNotice by viewModel.displacedSessionNotice.collectAsState()
    val glass = LocalGlassColors.current
    val triggerHaptic = rememberSafeHaptic()
    val focusManager = LocalFocusManager.current
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    LiquidAmbientBackground {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp)
        ) {
            CourseHubBrandLockup(height = 118.dp)
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Welcome Back",
                style = MaterialTheme.typography.headlineMedium,
                color = glass.textPrimary
            )
            Text(
                text = "Sign in to access your enrolled courses and portal.",
                style = MaterialTheme.typography.bodyMedium,
                color = glass.textSecondary,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(24.dp))

            if (!AppConfig.isSupabaseConfigured) {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Configuration needed: Add SUPABASE_URL and SUPABASE_ANON_KEY to GitHub Secrets or local.properties.",
                        color = CourseHubPalette.AuroraAmber,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Spacer(Modifier.height(14.dp))
            }

            AnimatedVisibility(visible = !displacedNotice.isNullOrBlank()) {
                Column {
                    LiquidGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Devices,
                                contentDescription = null,
                                tint = CourseHubPalette.AuroraAmber,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Active Session Moved to Another Device",
                                    color = CourseHubPalette.AuroraAmber,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = displacedNotice.orEmpty(),
                                    color = glass.textSecondary,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            IconButton(
                                onClick = { viewModel.dismissDisplacedNotice() },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss",
                                    tint = glass.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }
            }

            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(22.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    GlassTextField(
                        value = email,
                        onValueChange = { email = it; viewModel.clearMessages() },
                        label = "Email address",
                        placeholder = "student@example.com",
                        leadingIcon = Icons.Rounded.Email,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Next
                        ),
                        keyboardActions = KeyboardActions(
                            onNext = { focusManager.moveFocus(FocusDirection.Down) }
                        )
                    )
                    GlassTextField(
                        value = password,
                        onValueChange = { password = it; viewModel.clearMessages() },
                        label = "Password",
                        isPassword = true,
                        leadingIcon = Icons.Rounded.Lock,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                focusManager.clearFocus()
                                viewModel.signIn(email, password)
                            }
                        )
                    )

                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                        Text(
                            text = "Forgot password?",
                            color = glass.accentPrimary,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    triggerHaptic(HapticFeedbackType.TextHandleMove)
                                    viewModel.sendPasswordReset(email)
                                }
                                .padding(horizontal = 6.dp, vertical = 6.dp)
                        )
                    }

                    AnimatedVisibility(visible = state.error != null) {
                        Text(
                            text = state.error.orEmpty(),
                            color = CourseHubPalette.AuroraCoral,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }

                    AnimatedVisibility(visible = state.successMessage != null) {
                        Text(
                            text = state.successMessage.orEmpty(),
                            color = CourseHubPalette.AuroraLime,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }

                    PearlPrimaryButton(
                        text = "Sign In",
                        loading = state.isLoading,
                        icon = Icons.Rounded.Login,
                        onClick = {
                            focusManager.clearFocus()
                            viewModel.signIn(email, password)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                    ) {
                        Text("New to Course Hub? ", color = glass.textSecondary, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "Create an account",
                            color = glass.accentPrimary,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    triggerHaptic(HapticFeedbackType.TextHandleMove)
                                    onNavigateRegister()
                                }
                                .padding(horizontal = 4.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            LiquidBrandingFooter()
        }
    }
}

@Composable
fun RegisterScreen(
    onNavigateLogin: () -> Unit,
    viewModel: AuthViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val registrationEnabled by viewModel.registrationEnabled.collectAsState()
    val glass = LocalGlassColors.current
    val triggerHaptic = rememberSafeHaptic()
    val focusManager = LocalFocusManager.current
    var fullName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    LiquidAmbientBackground {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp)
        ) {
            CourseHubLogoMark(size = 64.dp)
            Spacer(Modifier.height(12.dp))
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(22.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("Create Free Student Account", style = MaterialTheme.typography.titleLarge, color = glass.textPrimary)
                    if (!registrationEnabled) {
                        GlassBadge("Self-registration is currently disabled by administrator", CourseHubPalette.AuroraAmber)
                    }
                    GlassTextField(
                        value = fullName,
                        onValueChange = { fullName = it; viewModel.clearMessages() },
                        label = "Full Name",
                        leadingIcon = Icons.Rounded.Person,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) })
                    )
                    GlassTextField(
                        value = email,
                        onValueChange = { email = it; viewModel.clearMessages() },
                        label = "Email Address",
                        leadingIcon = Icons.Rounded.Email,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) })
                    )
                    GlassTextField(
                        value = password,
                        onValueChange = { password = it; viewModel.clearMessages() },
                        label = "Password (min 8 chars)",
                        isPassword = true,
                        leadingIcon = Icons.Rounded.Lock,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = {
                            focusManager.clearFocus()
                            viewModel.signUp(fullName, email, password)
                        })
                    )
                    state.error?.let {
                        Text(it, color = CourseHubPalette.AuroraCoral, style = MaterialTheme.typography.bodyMedium)
                    }
                    state.successMessage?.let {
                        Text(it, color = CourseHubPalette.AuroraLime, style = MaterialTheme.typography.bodyMedium)
                    }
                    PearlPrimaryButton(
                        text = if (registrationEnabled) "Create Account" else "Registration Closed",
                        loading = state.isLoading,
                        enabled = registrationEnabled,
                        onClick = {
                            focusManager.clearFocus()
                            viewModel.signUp(fullName, email, password)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Already have an account? Sign In",
                        color = glass.accentPrimary,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                triggerHaptic(HapticFeedbackType.TextHandleMove)
                                onNavigateLogin()
                            }
                            .padding(vertical = 8.dp)
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            LiquidBrandingFooter()
        }
    }
}

@Composable
fun ForcePasswordChangeScreen(viewModel: AuthViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsState()
    val glass = LocalGlassColors.current
    var newPassword by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }

    LiquidAmbientBackground {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp)
        ) {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(22.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    GlassBadge("Security Action Required", CourseHubPalette.AuroraAmber)
                    Text("Set a Private Password", style = MaterialTheme.typography.titleLarge, color = glass.textPrimary)
                    Text(
                        "An administrator issued a temporary password for your account. Please choose a new private password to continue.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.textSecondary
                    )
                    GlassTextField(
                        value = newPassword,
                        onValueChange = { newPassword = it },
                        label = "New Password",
                        isPassword = true
                    )
                    GlassTextField(
                        value = confirm,
                        onValueChange = { confirm = it },
                        label = "Confirm New Password",
                        isPassword = true
                    )
                    state.error?.let { Text(it, color = CourseHubPalette.AuroraCoral) }
                    PearlPrimaryButton(
                        text = "Update Password",
                        loading = state.isLoading,
                        onClick = { viewModel.updateForcedPassword(newPassword, confirm) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
fun SuspendedAccountScreen(reason: String?, onSignOut: () -> Unit) {
    val glass = LocalGlassColors.current
    LiquidAmbientBackground {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(24.dp)) {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(24.dp)) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Rounded.GppBad, contentDescription = null, tint = CourseHubPalette.AuroraCoral, modifier = Modifier.size(48.dp))
                    Text("Account Suspended", style = MaterialTheme.typography.headlineMedium, color = glass.textPrimary)
                    Text(
                        reason ?: "Your Course Hub account is currently suspended. Please contact support.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.textSecondary,
                        textAlign = TextAlign.Center
                    )
                    PearlPrimaryButton(text = "Sign Out", onClick = onSignOut, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
fun MaintenanceScreen(message: String, onSignOut: () -> Unit) {
    val glass = LocalGlassColors.current
    LiquidAmbientBackground {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(24.dp)) {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(24.dp)) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Rounded.Construction, contentDescription = null, tint = CourseHubPalette.AuroraAmber, modifier = Modifier.size(48.dp))
                    Text("Scheduled Maintenance", style = MaterialTheme.typography.headlineMedium, color = glass.textPrimary)
                    Text(message, style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary, textAlign = TextAlign.Center)
                    TextButton(onClick = onSignOut) { Text("Sign Out", color = glass.accentPrimary) }
                }
            }
        }
    }
}
