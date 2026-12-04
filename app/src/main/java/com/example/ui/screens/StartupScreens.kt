package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.MidnightBlue
import com.example.ui.theme.SubtleSilver
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    onFinished: () -> Unit
) {
    val letters = listOf("M", "A", "M", "O")
    var revealedLetters by remember { mutableIntStateOf(0) }
    var showSubtitle by remember { mutableStateOf(false) }
    var showTagline by remember { mutableStateOf(false) }
    val lineProgress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        lineProgress.animateTo(1f, animationSpec = tween(550, easing = FastOutSlowInEasing))
        for (i in 1..letters.size) {
            revealedLetters = i
            delay(130L)
        }
        delay(180L)
        showSubtitle = true
        delay(220L)
        showTagline = true
        delay(750L)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(DeepNavy, MidnightBlue, DeepNavy)))
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center
    ) {
        // Subtle geometric background frame
        Canvas(modifier = Modifier.size(260.dp)) {
            val p = lineProgress.value
            val inset = 18f
            drawRect(
                color = CyanAccent.copy(alpha = 0.22f * p),
                topLeft = Offset(inset, inset),
                size = Size((size.width - inset * 2) * p, (size.height - inset * 2) * p),
                style = Stroke(width = 2.5f)
            )
            drawLine(
                color = CyanAccent.copy(alpha = 0.4f * p),
                start = Offset(0f, size.height * 0.5f),
                end = Offset(size.width * 0.16f * p, size.height * 0.5f),
                strokeWidth = 3f
            )
            drawLine(
                color = CyanAccent.copy(alpha = 0.4f * p),
                start = Offset(size.width, size.height * 0.5f),
                end = Offset(size.width - size.width * 0.16f * p, size.height * 0.5f),
                strokeWidth = 3f
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 32.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                letters.forEachIndexed { idx, ch ->
                    val visible = idx < revealedLetters
                    Text(
                        text = ch,
                        fontFamily = CairoFontFamily,
                        fontSize = 46.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (idx == 0) CyanAccent else Color.White,
                        modifier = Modifier.alpha(if (visible) 1f else 0.06f)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            AnimatedVisibility(
                visible = showSubtitle,
                enter = fadeIn(tween(350)) + slideInVertically { it / 3 }
            ) {
                Text(
                    text = stringResource(R.string.brand_subtitle),
                    style = MaterialTheme.typography.titleLarge,
                    color = CyanAccent,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(Modifier.height(8.dp))
            AnimatedVisibility(
                visible = showTagline,
                enter = fadeIn(tween(350))
            ) {
                Text(
                    text = stringResource(R.string.brand_tagline),
                    style = MaterialTheme.typography.bodyMedium,
                    color = SubtleSilver,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun OnboardingScreen(
    onComplete: () -> Unit
) {
    var page by remember { mutableIntStateOf(0) }
    val slides = listOf(
        Triple(
            stringResource(R.string.onboarding_title_1),
            stringResource(R.string.onboarding_desc_1),
            Icons.Default.Shield
        ),
        Triple(
            stringResource(R.string.onboarding_title_2),
            stringResource(R.string.onboarding_desc_2),
            Icons.Default.DocumentScanner
        ),
        Triple(
            stringResource(R.string.onboarding_title_3),
            stringResource(R.string.onboarding_desc_3),
            Icons.Default.AutoAwesome
        )
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .padding(24.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "MAMO",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            TextButton(
                onClick = onComplete,
                modifier = Modifier.testTag("onboarding_skip")
            ) {
                Text(stringResource(R.string.action_skip))
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_onboarding_vault_1796384089071),
                contentDescription = stringResource(R.string.app_name),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(24.dp)),
                contentScale = ContentScale.Crop
            )
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = slides[page].third,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = slides[page].first,
                        style = MaterialTheme.typography.headlineSmall,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = slides[page].second,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(slides.size) { idx ->
                    val active = idx == page
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .height(8.dp)
                            .width(if (active) 28.dp else 8.dp)
                            .clip(CircleShape)
                            .background(
                                if (active) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outline
                            )
                    )
                }
            }
            Button(
                onClick = {
                    if (page < slides.lastIndex) page++ else onComplete()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("onboarding_next_btn"),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text(
                    text = if (page < slides.lastIndex) stringResource(R.string.action_next)
                    else stringResource(R.string.action_get_started),
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }
    }
}
