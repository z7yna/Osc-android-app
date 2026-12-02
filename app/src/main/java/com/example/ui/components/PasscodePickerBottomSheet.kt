package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.ValidPasscodes
import com.example.ui.haptics.HapticEventType
import com.example.ui.haptics.liquidGlassClickable
import com.example.ui.theme.*

@Composable
fun PasscodePickerBottomSheet(
    isVisible: Boolean,
    currentPasscode: Int,
    onSelectPasscode: (Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val metrics = LocalPopupMetrics.current
    val passcodes = remember { ValidPasscodes.LIST.sorted() }

    BackHandler(enabled = isVisible) {
        onDismiss()
    }

    AnimatedVisibility(
        visible = isVisible,
        enter = slideInVertically(
            initialOffsetY = { it },
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        ) + fadeIn(),
        exit = slideOutVertically(
            targetOffsetY = { it },
            animationSpec = spring(stiffness = Spring.StiffnessMedium)
        ) + fadeOut(),
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .testTag("passcode_drawer")
                .background(AmoledBlack.copy(alpha = 0.78f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onDismiss() },
            contentAlignment = Alignment.BottomCenter
        ) {
            val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            val sheetHeightFraction = if (metrics.isCompactHeight) 0.90f else 0.75f

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .fillMaxHeight(sheetHeightFraction)
                    .shadow(
                        elevation = 40.dp,
                        shape = sheetShape,
                        ambientColor = AmoledBlack,
                        spotColor = LiveRed.copy(alpha = 0.7f)
                    )
                    .clip(sheetShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xF2120408),
                                Color(0xF8080204),
                                Color(0xFF000000)
                            )
                        )
                    )
                    .border(
                        width = 1.2.dp,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                HighlightWhite.copy(alpha = 0.6f),
                                LiveRed.copy(alpha = 0.7f),
                                Color.Transparent
                            )
                        ),
                        shape = sheetShape
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {} // Consume clicks inside sheet
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(
                        horizontal = if (metrics.isCompactWidth) 12.dp else 20.dp,
                        vertical = if (metrics.isCompactHeight) 10.dp else 16.dp
                    )
            ) {
                Column(
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Drag Handle
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(42.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(HighlightWhite.copy(alpha = 0.5f))
                    )

                    Spacer(modifier = Modifier.height(if (metrics.isCompactHeight) 8.dp else 14.dp))

                    // Header Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(if (metrics.isCompactWidth) 30.dp else 36.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x38FF1744))
                                    .border(1.dp, LiveRed, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.VpnKey,
                                    contentDescription = null,
                                    tint = HighlightWhite,
                                    modifier = Modifier.size(if (metrics.isCompactWidth) 15.dp else 18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "SELECT REDSTONE PASSCODE",
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontSize = if (metrics.isCompactWidth) 14.sp else MaterialTheme.typography.titleLarge.fontSize
                                    ),
                                    color = HighlightWhite,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "222 VERIFIED ZERO-MISFIRE CODES",
                                    style = OscTextStyles.MicroLabel,
                                    fontSize = if (metrics.isVeryNarrowWidth) 8.5.sp else OscTextStyles.MicroLabel.fontSize,
                                    color = LiveRed,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        // Close Button (>=48dp touch target)
                        val closeInteraction = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color(0x22FFFFFF))
                                .border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape)
                                .testTag("close_passcode_drawer")
                                .liquidGlassClickable(
                                    interactionSource = closeInteraction,
                                    indication = ripple(color = HighlightWhite),
                                    role = Role.Button,
                                    tapHapticType = HapticEventType.TAP,
                                    onClick = onDismiss
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close passcodes drawer",
                                tint = HighlightWhite,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(if (metrics.isCompactHeight) 10.dp else 16.dp))

                    // Adaptive Grid of Passcodes (no cramped fixed columns on narrow/wide windows)
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = if (metrics.isCompactWidth) 78.dp else 94.dp),
                        horizontalArrangement = Arrangement.spacedBy(if (metrics.isCompactWidth) 8.dp else 10.dp),
                        verticalArrangement = Arrangement.spacedBy(if (metrics.isCompactHeight) 8.dp else 10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .testTag("passcode_grid")
                    ) {
                        items(passcodes) { code ->
                            val isSelected = code == currentPasscode
                            PasscodeCell(
                                passcode = code,
                                isSelected = isSelected,
                                onClick = {
                                    onSelectPasscode(code)
                                    onDismiss()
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
private fun PasscodeCell(
    passcode: Int,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.93f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "PasscodeCellScale"
    )

    val shape = RoundedCornerShape(16.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = if (isSelected) 10.dp else 2.dp,
                shape = shape,
                spotColor = if (isSelected) LiveRed else AmoledBlack
            )
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = if (isSelected) {
                        listOf(Color(0xE659081B), Color(0xF22B020B))
                    } else {
                        listOf(Color(0xD918181F), Color(0xEB0C0C10))
                    }
                )
            )
            .border(
                width = if (isSelected) 1.3.dp else 0.8.dp,
                brush = Brush.verticalGradient(
                    colors = if (isSelected) {
                        listOf(HighlightWhite.copy(alpha = 0.75f), LiveRed)
                    } else {
                        listOf(Color(0x33FFFFFF), Color(0x18FFFFFF))
                    }
                ),
                shape = shape
            )
            .liquidGlassClickable(
                interactionSource = interactionSource,
                indication = ripple(color = LiveRed),
                role = Role.Button,
                tapHapticType = HapticEventType.SELECTION,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 6.dp)
        ) {
            if (isSelected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = HighlightWhite,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            Text(
                text = passcode.toString(),
                style = OscTextStyles.NumericInput,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                color = if (isSelected) HighlightWhite else SecondaryText,
                textAlign = TextAlign.Center
            )
        }
    }
}
