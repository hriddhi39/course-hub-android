package com.coursehub.hriddhi.lms.feature.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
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
                .onSuccess { _uiState.value = AuthUiState(successMessage = "Account created successfully!") }
                .onFailure { _uiState.value = AuthUiState(error = it.message ?: "Registration failed.") }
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

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }
}

@Composable
fun LoginScreen(
    onNavigateRegister: () -> Unit,
    viewModel: AuthViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val glass = LocalGlassColors.current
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
                .verticalScroll(rememberScrollState())
                .padding(24.dp)
        ) {
            PrismaticAvatarRing(initials = "CH", size = 68.dp)
            Spacer(Modifier.height(16.dp))
            Text(
                text = "Course Hub",
                style = MaterialTheme.typography.headlineLarge,
                color = glass.textPrimary
            )
            Text(
                text = "Liquid Glass Native Learning Portal",
                style = MaterialTheme.typography.bodyMedium,
                color = glass.textSecondary
            )

            Spacer(Modifier.height(28.dp))

            if (!AppConfig.isSupabaseConfigured) {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Configuration needed: Add SUPABASE_URL and SUPABASE_ANON_KEY to local.properties before signing in.",
                        color = CourseHubPalette.AuroraAmber,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Spacer(Modifier.height(16.dp))
            }

            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(20.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(
                        text = "Sign In",
                        style = MaterialTheme.typography.titleLarge,
                        color = glass.textPrimary
                    )
                    GlassTextField(
                        value = email,
                        onValueChange = { email = it; viewModel.clearError() },
                        label = "Email Address",
                        placeholder = "student@example.com",
                        leadingIcon = Icons.Rounded.Email
                    )
                    GlassTextField(
                        value = password,
                        onValueChange = { password = it; viewModel.clearError() },
                        label = "Password",
                        isPassword = true,
                        leadingIcon = Icons.Rounded.Lock
                    )

                    AnimatedVisibility(visible = state.error != null) {
                        Text(
                            text = state.error.orEmpty(),
                            color = CourseHubPalette.AuroraCoral,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }

                    PrismaticPillButton(
                        text = "Sign In",
                        loading = state.isLoading,
                        icon = Icons.Rounded.Login,
                        onClick = { viewModel.signIn(email, password) },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("New to Course Hub? ", color = glass.textSecondary, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "Create Account",
                            color = CourseHubPalette.AuroraAqua,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.clickable { onNavigateRegister() }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun RegisterScreen(
    onNavigateLogin: () -> Unit,
    viewModel: AuthViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val glass = LocalGlassColors.current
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
                .verticalScroll(rememberScrollState())
                .padding(24.dp)
        ) {
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(20.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("Create Student Account", style = MaterialTheme.typography.titleLarge, color = glass.textPrimary)
                    GlassTextField(
                        value = fullName,
                        onValueChange = { fullName = it },
                        label = "Full Name",
                        leadingIcon = Icons.Rounded.Person
                    )
                    GlassTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = "Email Address",
                        leadingIcon = Icons.Rounded.Email
                    )
                    GlassTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = "Password (min 8 chars)",
                        isPassword = true,
                        leadingIcon = Icons.Rounded.Lock
                    )
                    state.error?.let {
                        Text(it, color = CourseHubPalette.AuroraCoral, style = MaterialTheme.typography.bodyMedium)
                    }
                    state.successMessage?.let {
                        Text(it, color = CourseHubPalette.AuroraLime, style = MaterialTheme.typography.bodyMedium)
                    }
                    PrismaticPillButton(
                        text = "Register",
                        loading = state.isLoading,
                        onClick = { viewModel.signUp(fullName, email, password) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Already have an account? Sign In",
                        color = CourseHubPalette.AuroraAqua,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onNavigateLogin() }
                            .padding(top = 6.dp)
                    )
                }
            }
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
                .padding(24.dp)
        ) {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(20.dp)) {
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
                    PrismaticPillButton(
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
                    PrismaticPillButton(text = "Sign Out", onClick = onSignOut, modifier = Modifier.fillMaxWidth())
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
                    TextButton(onClick = onSignOut) { Text("Sign Out", color = CourseHubPalette.AuroraAqua) }
                }
            }
        }
    }
}
