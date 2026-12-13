package com.example.ui.auth

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.components.AnimatedWaveformVisualizer
import com.example.ui.components.ChimexAmbientBackground
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassSecondaryButton
import com.example.ui.components.GlassStatusBanner
import com.example.ui.components.GlassTextField
import com.example.ui.theme.ChimexMonoFontFamily
import com.example.ui.theme.LocalChimexGlassPalette
import kotlinx.coroutines.launch

@Composable
fun ChimexSplashScreen() {
    ChimexAmbientBackground {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.widthIn(max = 420.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_chimex_emblem_1797084397777),
                    contentDescription = stringResource(R.string.app_name),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(116.dp)
                        .clip(RoundedCornerShape(30.dp))
                )
                Spacer(Modifier.height(24.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.brand_tagline),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(28.dp))
                AnimatedWaveformVisualizer(
                    modifier = Modifier.width(180.dp),
                    barCount = 20,
                    isAnimating = true,
                    height = 34.dp
                )
            }
            Text(
                text = stringResource(R.string.brand_copyright),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}

private data class OnboardingSlide(
    val title: String,
    val description: String,
    val badge: String,
    val drawableRes: Int
)

@Composable
fun OnboardingScreen(
    onFinished: () -> Unit
) {
    val slides = remember {
        listOf(
            OnboardingSlide(
                title = "Studio-Grade AI Voice Craft",
                description = "Design lifelike multilingual narration with expressive pacing, acoustic clarity, and crisp waveform controls.",
                badge = "STUDIO",
                drawableRes = R.drawable.img_onboarding_studio_1797084396875
            ),
            OnboardingSlide(
                title = "Consent-First Voice Identity",
                description = "Every custom voice profile is backed by explicit authorization, verifiable consent records, and strict privacy.",
                badge = "AUTHORIZED CLONING",
                drawableRes = R.drawable.img_chimex_hero_1797084396725
            ),
            OnboardingSlide(
                title = "Private-by-Default Voice Social",
                description = "Connect with creators, follow voice channels, and keep messages and calls locked to people you trust.",
                badge = "SAFE NETWORK",
                drawableRes = R.drawable.img_default_avatar_1797084396568
            )
        )
    }

    val pagerState = rememberPagerState(pageCount = { slides.size })
    val scope = rememberCoroutineScope()
    val glass = LocalChimexGlassPalette.current

    ChimexAmbientBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                TextButton(
                    onClick = onFinished,
                    modifier = Modifier.testTag("onboarding_skip_button")
                ) {
                    Text(stringResource(R.string.onboarding_skip))
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
            ) { page ->
                val slide = slides[page]
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    GlassCard(
                        strong = true,
                        contentPadding = PaddingValues(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Image(
                            painter = painterResource(id = slide.drawableRes),
                            contentDescription = slide.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(240.dp)
                                .clip(RoundedCornerShape(18.dp))
                        )
                    }
                    Spacer(Modifier.height(26.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = slide.badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = slide.title,
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = slide.description,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 20.dp)
            ) {
                repeat(slides.size) { index ->
                    val selected = pagerState.currentPage == index
                    Box(
                        modifier = Modifier
                            .height(8.dp)
                            .width(if (selected) 26.dp else 8.dp)
                            .clip(CircleShape)
                            .background(
                                if (selected) {
                                    Brush.horizontalGradient(listOf(glass.accentGradientStart, glass.accentGradientEnd))
                                } else {
                                    Brush.horizontalGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f),
                                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f)
                                        )
                                    )
                                }
                            )
                    )
                }
            }

            val isLast = pagerState.currentPage == slides.lastIndex
            GlassPrimaryButton(
                text = if (isLast) stringResource(R.string.onboarding_start) else stringResource(R.string.onboarding_next),
                onClick = {
                    if (isLast) {
                        onFinished()
                    } else {
                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                    }
                },
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .padding(bottom = 8.dp),
                testTag = "onboarding_next_button"
            )
        }
    }
}

@Composable
fun LoginScreen(
    uiState: AuthUiState,
    onGoogleSignIn: () -> Unit,
    onEmailSignIn: (String, String) -> Unit,
    onNavigateToRegister: () -> Unit,
    onNavigateToRecovery: () -> Unit
) {
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var showPassword by rememberSaveable { mutableStateOf(false) }

    ChimexAmbientBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(modifier = Modifier.widthIn(max = 520.dp)) {
                GlassCard(
                    strong = true,
                    contentPadding = PaddingValues(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Image(
                            painter = painterResource(id = R.drawable.img_chimex_hero_1797084396725),
                            contentDescription = "Chimex Voice acoustic wave banner",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(148.dp)
                                .clip(RoundedCornerShape(18.dp))
                        )
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(12.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.78f))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))

                Text(
                    text = "Welcome back",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Sign in to access your AI voice studio, personal library, and creator identity.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(18.dp))

                if (uiState.errorMessage != null) {
                    GlassStatusBanner(
                        title = "Sign-In Notice",
                        message = uiState.errorMessage,
                        icon = Icons.Rounded.ErrorOutline,
                        accentColor = MaterialTheme.colorScheme.error
                    )
                    Spacer(Modifier.height(14.dp))
                }

                if (uiState.infoMessage != null) {
                    GlassStatusBanner(
                        title = "Status",
                        message = uiState.infoMessage,
                        icon = Icons.Rounded.CheckCircle,
                        accentColor = MaterialTheme.colorScheme.tertiary
                    )
                    Spacer(Modifier.height(14.dp))
                }

                GlassPrimaryButton(
                    text = stringResource(R.string.auth_google_continue),
                    onClick = onGoogleSignIn,
                    isLoading = uiState.isGoogleLoading,
                    leadingIcon = Icons.Rounded.AccountCircle,
                    testTag = "google_signin_button"
                )

                Spacer(Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HorizontalDivider(modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.outline)
                    Text(
                        text = "  or email account  ",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider(modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.outline)
                }

                Spacer(Modifier.height(16.dp))

                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (!uiState.isEmailBackendConfigured) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f))
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Google Sign-In is active now. Email OTP sign-in activates after deploying backend/functions & setting CHIMEX_FUNCTIONS_BASE_URL.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        GlassTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = "Email address",
                            placeholder = "creator@chimexvoice.com",
                            leadingIcon = Icons.Rounded.Email,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Next
                            ),
                            testTag = "login_email_input"
                        )

                        GlassTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = "Password",
                            leadingIcon = Icons.Rounded.Lock,
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = if (showPassword) "Hide password" else "Show password"
                                    )
                                }
                            },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done
                            ),
                            testTag = "login_password_input"
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = onNavigateToRecovery,
                                modifier = Modifier.testTag("forgot_password_button")
                            ) {
                                Text(stringResource(R.string.auth_forgot_password))
                            }
                        }

                        GlassSecondaryButton(
                            text = stringResource(R.string.auth_sign_in),
                            onClick = { onEmailSignIn(email, password) },
                            isLoading = uiState.isEmailLoading,
                            testTag = "email_signin_button"
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "New to Chimex Voice?",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(
                        onClick = onNavigateToRegister,
                        modifier = Modifier.testTag("create_account_button")
                    ) {
                        Text(stringResource(R.string.auth_create_account), fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.brand_copyright),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
fun RegistrationScreen(
    uiState: AuthUiState,
    onAvatarSelected: (Uri?) -> Unit,
    onSubmitRegistration: (fullName: String, username: String, email: String, password: String, confirmPassword: String) -> Unit,
    onGoogleSignIn: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var fullName by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var confirmPassword by rememberSaveable { mutableStateOf("") }
    var showPassword by rememberSaveable { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onAvatarSelected(uri)
    }

    ChimexAmbientBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(modifier = Modifier.widthIn(max = 520.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("register_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Create Account",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                Spacer(Modifier.height(10.dp))

                if (uiState.errorMessage != null) {
                    GlassStatusBanner(
                        title = "Registration Notice",
                        message = uiState.errorMessage,
                        icon = Icons.Rounded.ErrorOutline,
                        accentColor = MaterialTheme.colorScheme.error,
                        actionLabel = "Continue with Google",
                        onActionClick = onGoogleSignIn
                    )
                    Spacer(Modifier.height(14.dp))
                }

                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Optional Profile Picture via Zero-Permission Photo Picker
                        Box(
                            modifier = Modifier
                                .size(86.dp)
                                .clip(CircleShape)
                                .border(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f), CircleShape)
                                .clickable {
                                    photoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                                .testTag("register_avatar_picker"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (uiState.pendingAvatarUri != null) {
                                AsyncImage(
                                    model = uiState.pendingAvatarUri,
                                    contentDescription = "Selected profile picture",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Image(
                                    painter = painterResource(id = R.drawable.img_default_avatar_1797084396568),
                                    contentDescription = "Optional profile picture",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PhotoCamera,
                                    contentDescription = "Choose photo",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Text(
                            text = "Optional profile photo • Secure 6-digit Email OTP",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        GlassTextField(
                            value = fullName,
                            onValueChange = { fullName = it },
                            label = "Full Name",
                            leadingIcon = Icons.Rounded.Person,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            testTag = "register_fullname_input"
                        )

                        GlassTextField(
                            value = username,
                            onValueChange = { username = it.lowercase().filter { ch -> ch.isLetterOrDigit() || ch == '_' } },
                            label = "Username",
                            placeholder = "chimex_creator",
                            leadingIcon = Icons.Rounded.AlternateEmail,
                            supportingText = "3-30 lowercase letters, numbers, or underscores",
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            testTag = "register_username_input"
                        )

                        GlassTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = "Email",
                            leadingIcon = Icons.Rounded.Email,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Next
                            ),
                            testTag = "register_email_input"
                        )

                        GlassTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = "Password",
                            leadingIcon = Icons.Rounded.Lock,
                            supportingText = "Minimum 8 characters; hashed server-side",
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = "Toggle password"
                                    )
                                }
                            },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Next
                            ),
                            testTag = "register_password_input"
                        )

                        GlassTextField(
                            value = confirmPassword,
                            onValueChange = { confirmPassword = it },
                            label = "Confirm Password",
                            leadingIcon = Icons.Rounded.Lock,
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done
                            ),
                            testTag = "register_confirm_password_input"
                        )

                        Spacer(Modifier.height(4.dp))

                        GlassPrimaryButton(
                            text = "Send 6-Digit Verification Code",
                            onClick = { onSubmitRegistration(fullName, username, email, password, confirmPassword) },
                            isLoading = uiState.isEmailLoading,
                            testTag = "register_submit_button"
                        )

                        GlassSecondaryButton(
                            text = stringResource(R.string.auth_google_continue),
                            onClick = onGoogleSignIn,
                            isLoading = uiState.isGoogleLoading,
                            leadingIcon = Icons.Rounded.AccountCircle,
                            testTag = "register_google_button"
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EmailVerificationScreen(
    uiState: AuthUiState,
    onVerifyOtp: (String) -> Unit,
    onResendOtp: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var otpCode by rememberSaveable { mutableStateOf("") }

    ChimexAmbientBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(modifier = Modifier.widthIn(max = 520.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        text = stringResource(R.string.auth_verify_email_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                Spacer(Modifier.height(16.dp))

                GlassCard(strong = true, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MarkEmailRead,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = "Enter the 6-digit code sent to",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = uiState.pendingOtpEmail.ifBlank { "your email address" },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        if (uiState.errorMessage != null) {
                            GlassStatusBanner(
                                title = "Verification Error",
                                message = uiState.errorMessage,
                                icon = Icons.Rounded.ErrorOutline,
                                accentColor = MaterialTheme.colorScheme.error
                            )
                        }

                        if (uiState.infoMessage != null) {
                            GlassStatusBanner(
                                title = "Code Sent",
                                message = uiState.infoMessage,
                                icon = Icons.Rounded.CheckCircle,
                                accentColor = MaterialTheme.colorScheme.tertiary
                            )
                        }

                        GlassTextField(
                            value = otpCode,
                            onValueChange = { input ->
                                otpCode = input.filter { it.isDigit() }.take(6)
                            },
                            label = "6-Digit Verification Code",
                            placeholder = "000000",
                            leadingIcon = Icons.Rounded.Security,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Done
                            ),
                            testTag = "otp_code_input"
                        )

                        Text(
                            text = otpCode.padEnd(6, '•').chunked(1).joinToString("  "),
                            fontFamily = ChimexMonoFontFamily,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.Center
                        )

                        GlassPrimaryButton(
                            text = stringResource(R.string.auth_verify_code_cta),
                            onClick = { onVerifyOtp(otpCode) },
                            isLoading = uiState.isOtpLoading,
                            enabled = otpCode.length == 6,
                            testTag = "verify_otp_button"
                        )

                        val canResend = uiState.resendSecondsRemaining == 0 && !uiState.isOtpLoading
                        TextButton(
                            onClick = onResendOtp,
                            enabled = canResend,
                            modifier = Modifier.testTag("resend_otp_button")
                        ) {
                            Text(
                                text = if (uiState.resendSecondsRemaining > 0) {
                                    "Resend code in ${uiState.resendSecondsRemaining}s"
                                } else {
                                    stringResource(R.string.auth_resend_code)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PasswordRecoveryScreen(
    uiState: AuthUiState,
    onRequestRecoveryOtp: (String) -> Unit,
    onConfirmReset: (code: String, newPassword: String, confirmPassword: String) -> Unit,
    onBackToLogin: () -> Unit
) {
    BackHandler(onBack = onBackToLogin)
    var email by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    var newPassword by rememberSaveable { mutableStateOf("") }
    var confirmPassword by rememberSaveable { mutableStateOf("") }

    ChimexAmbientBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(modifier = Modifier.widthIn(max = 520.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBackToLogin) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        text = stringResource(R.string.auth_recover_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                Spacer(Modifier.height(14.dp))

                if (uiState.errorMessage != null) {
                    GlassStatusBanner(
                        title = "Recovery Notice",
                        message = uiState.errorMessage,
                        icon = Icons.Rounded.ErrorOutline,
                        accentColor = MaterialTheme.colorScheme.error
                    )
                    Spacer(Modifier.height(12.dp))
                }

                if (uiState.infoMessage != null) {
                    GlassStatusBanner(
                        title = "Recovery Update",
                        message = uiState.infoMessage,
                        icon = Icons.Rounded.CheckCircle,
                        accentColor = MaterialTheme.colorScheme.tertiary
                    )
                    Spacer(Modifier.height(12.dp))
                }

                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (uiState.recoveryStep == RecoveryStep.REQUEST_EMAIL) {
                            Text(
                                text = "Enter your account email to receive a 6-digit recovery code from the backend service.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            GlassTextField(
                                value = email,
                                onValueChange = { email = it },
                                label = "Account Email",
                                leadingIcon = Icons.Rounded.Email,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Email,
                                    imeAction = ImeAction.Done
                                ),
                                testTag = "recovery_email_input"
                            )
                            GlassPrimaryButton(
                                text = stringResource(R.string.auth_send_recovery),
                                onClick = { onRequestRecoveryOtp(email) },
                                isLoading = uiState.isEmailLoading,
                                testTag = "recovery_send_button"
                            )
                        } else if (!uiState.recoveryComplete) {
                            Text(
                                text = "Verify your 6-digit code sent to ${uiState.recoveryEmail} and set a new password.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            GlassTextField(
                                value = code,
                                onValueChange = { code = it.filter { ch -> ch.isDigit() }.take(6) },
                                label = "6-Digit Code",
                                leadingIcon = Icons.Rounded.Security,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                testTag = "recovery_code_input"
                            )
                            GlassTextField(
                                value = newPassword,
                                onValueChange = { newPassword = it },
                                label = "New Password",
                                leadingIcon = Icons.Rounded.Lock,
                                visualTransformation = PasswordVisualTransformation(),
                                testTag = "recovery_new_password_input"
                            )
                            GlassTextField(
                                value = confirmPassword,
                                onValueChange = { confirmPassword = it },
                                label = "Confirm New Password",
                                leadingIcon = Icons.Rounded.Lock,
                                visualTransformation = PasswordVisualTransformation(),
                                testTag = "recovery_confirm_password_input"
                            )
                            GlassPrimaryButton(
                                text = stringResource(R.string.auth_reset_password),
                                onClick = { onConfirmReset(code, newPassword, confirmPassword) },
                                isLoading = uiState.isEmailLoading,
                                testTag = "recovery_confirm_button"
                            )
                        } else {
                            GlassPrimaryButton(
                                text = "Return to Sign In",
                                onClick = onBackToLogin,
                                testTag = "recovery_done_button"
                            )
                        }
                    }
                }
            }
        }
    }
}
