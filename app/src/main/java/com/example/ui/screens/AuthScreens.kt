package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.AppStrings
import com.example.ui.components.DisclaimerBanner
import com.example.ui.components.GoogleSignInButton
import com.example.ui.components.TerminalCard
import com.example.ui.theme.CardBorder
import com.example.ui.theme.CardBorderGold
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SellRed
import com.example.ui.theme.SellRedContainer
import com.example.ui.theme.TextOnGold
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import kotlinx.coroutines.delay

// Screen 1: Splash Screen
@Composable
fun SplashScreen(
    strings: AppStrings,
    onFinished: () -> Unit
) {
    var started by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (started) 1f else 0.85f,
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "splash_scale"
    )
    val alpha by animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = tween(800),
        label = "splash_alpha"
    )

    LaunchedEffect(Unit) {
        started = true
        delay(1400L)
        onFinished()
    }

    Box(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
        Image(
            painter = painterResource(R.drawable.splash_hero_bg_1798626620528),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().alpha(0.55f)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            ObsidianBlack.copy(alpha = 0.65f),
                            ObsidianBlack.copy(alpha = 0.82f),
                            ObsidianBlack
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .safeDrawingPadding()
                .padding(24.dp)
                .alpha(alpha)
                .scale(scale),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_art_1798626619297),
                contentDescription = strings.appTitle,
                modifier = Modifier
                    .size(104.dp)
                    .clip(RoundedCornerShape(24.dp))
            )
            Text(
                text = strings.appTitle,
                style = MaterialTheme.typography.headlineLarge,
                color = GoldBright,
                textAlign = TextAlign.Center
            )
            Text(
                text = strings.appTagline,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(10.dp))
            CircularProgressIndicator(
                color = GoldPrimary,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(28.dp)
            )
            Text(
                text = strings.splashInitializing,
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiary
            )
        }
    }
}

// Screen 2: Login Screen
@Composable
fun LoginScreen(
    strings: AppStrings,
    currentLanguage: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    onAuthSuccess: () -> Unit,
    onNavigateToRegister: () -> Unit
) {
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Box(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
        Image(
            painter = painterResource(R.drawable.splash_hero_bg_1798626620528),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().alpha(0.35f)
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Column(
                modifier = Modifier.widthIn(max = 460.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Quick Language Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    LanguageQuickSwitch(currentLanguage, onLanguageChange)
                }

                Image(
                    painter = painterResource(R.drawable.ic_launcher_art_1798626619297),
                    contentDescription = strings.appTitle,
                    modifier = Modifier
                        .size(84.dp)
                        .clip(RoundedCornerShape(20.dp))
                )

                Text(
                    text = strings.appTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    color = GoldBright,
                    textAlign = TextAlign.Center
                )
                Surface(
                    shape = RoundedCornerShape(50.dp),
                    color = GoldContainer,
                    border = BorderStroke(1.dp, CardBorderGold)
                ) {
                    Text(
                        text = strings.signalsOnlyBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = GoldBright,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }

                TerminalCard(goldBorder = true) {
                    Text(
                        text = strings.loginTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = strings.loginSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Spacer(Modifier.height(20.dp))

                    GoogleSignInButton(
                        label = strings.signInWithGoogle,
                        onAuthSuccess = onAuthSuccess,
                        onAuthError = { errorMessage = it }
                    )

                    if (errorMessage != null) {
                        Spacer(Modifier.height(12.dp))
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = SellRedContainer,
                            border = BorderStroke(1.dp, SellRed.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = SellRed,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Default.Shield,
                            contentDescription = null,
                            tint = GoldPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = strings.authSecurityNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextTertiary
                        )
                    }
                }

                TextButton(
                    onClick = onNavigateToRegister,
                    modifier = Modifier.testTag("go_to_register_button")
                ) {
                    Text(strings.goToRegister, color = GoldBright)
                }

                DisclaimerBanner(strings)
            }
        }
    }
}

// Screen 3: Registration & Initial Setup Screen
@Composable
fun RegistrationScreen(
    strings: AppStrings,
    currentLanguage: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    onInitialRiskSelected: (Double) -> Unit,
    onAuthSuccess: () -> Unit,
    onBackToLogin: () -> Unit
) {
    var selectedBalance by remember { mutableDoubleStateOf(25.0) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Box(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Column(
                modifier = Modifier.widthIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = strings.registerTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    color = GoldBright,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = strings.registerSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )

                TerminalCard(goldBorder = true) {
                    Text(
                        text = strings.languageTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AppLanguage.entries.forEach { lang ->
                            val selected = lang == currentLanguage
                            FilterChip(
                                selected = selected,
                                onClick = { onLanguageChange(lang) },
                                label = { Text("${lang.flagLabel} • ${lang.nativeName}") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = GoldPrimary,
                                    selectedLabelColor = TextOnGold
                                ),
                                modifier = Modifier.testTag("register_lang_${lang.code}")
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = strings.referenceBalance,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(10.0, 20.0, 25.0, 50.0).forEach { amt ->
                            FilterChip(
                                selected = selectedBalance == amt,
                                onClick = {
                                    selectedBalance = amt
                                    onInitialRiskSelected(amt)
                                },
                                label = { Text("$${amt.toInt()}") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = GoldPrimary,
                                    selectedLabelColor = TextOnGold
                                )
                            )
                        }
                    }

                    Spacer(Modifier.height(20.dp))
                    GoogleSignInButton(
                        label = strings.signInWithGoogle,
                        onAuthSuccess = {
                            onInitialRiskSelected(selectedBalance)
                            onAuthSuccess()
                        },
                        onAuthError = { errorMessage = it }
                    )

                    if (errorMessage != null) {
                        Spacer(Modifier.height(10.dp))
                        Text(errorMessage.orEmpty(), color = SellRed, style = MaterialTheme.typography.bodySmall)
                    }
                }

                TextButton(
                    onClick = onBackToLogin,
                    modifier = Modifier.testTag("back_to_login_button")
                ) {
                    Text(strings.backToLogin, color = GoldBright)
                }

                DisclaimerBanner(strings)
            }
        }
    }
}

@Composable
private fun LanguageQuickSwitch(
    currentLanguage: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50.dp),
        color = GoldContainer,
        border = BorderStroke(1.dp, CardBorder),
        modifier = Modifier
            .clip(RoundedCornerShape(50.dp))
            .clickable {
                onLanguageChange(if (currentLanguage == AppLanguage.PT) AppLanguage.EN else AppLanguage.PT)
            }
            .testTag("auth_language_toggle")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Default.Language, contentDescription = null, tint = GoldBright, modifier = Modifier.size(16.dp))
            Text(
                text = currentLanguage.flagLabel,
                style = MaterialTheme.typography.labelSmall,
                color = GoldBright,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
