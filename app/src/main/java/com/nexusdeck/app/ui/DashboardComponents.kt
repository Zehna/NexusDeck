package com.nexusdeck.app.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexusdeck.app.NexusDeckTheme
import com.nexusdeck.app.core.downloader.SniffedDownload
import com.nexusdeck.app.core.engine.InAppRomLoader
import com.nexusdeck.app.core.model.CompatibilityTier
import com.nexusdeck.app.core.model.EngineExecutionMode
import com.nexusdeck.app.core.model.GameItem
import com.nexusdeck.app.core.model.GameState
import com.nexusdeck.app.core.model.HardwareSpec
import com.nexusdeck.app.ui.components.GameCoverArt
import com.nexusdeck.app.ui.components.NexusBottomTab
import com.nexusdeck.app.ui.components.consoleCardFocus
import com.nexusdeck.app.ui.components.platformBadgeColor
import com.nexusdeck.app.ui.theme.NexusPalette



@Composable
internal fun FullRoidHeader(
    hardwareSpec: HardwareSpec,
    onSettingsClick: () -> Unit = {}
) {
    val haptic = LocalHapticFeedback.current

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = Color(0xEB0D0C13),
        border = BorderStroke(
            1.dp,
            androidx.compose.ui.graphics.Brush.horizontalGradient(
                listOf(
                    Color(0x337C3AED),
                    Color(0x11C084FC),
                    Color(0x337C3AED)
                )
            )
        ),
        shadowElevation = 8.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(brush = NexusPalette.VerticalVioletGradient),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "N",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = Color.White
                    )
                }

                Column {
                    Text(
                        text = "NexusDeck",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = Color.White
                    )
                    Text(
                        text = "Universal Cloud & Console Hub",
                        style = MaterialTheme.typography.labelSmall,
                        color = NexusPalette.TextSecondary
                    )
                }
            }

            // Badge Status Hardware Tipis di Pojok Kanan
            Surface(
                shape = RoundedCornerShape(50),
                color = NexusPalette.SurfaceCard,
                border = BorderStroke(1.dp, NexusPalette.CardBorder),
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSettingsClick()
                    }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(NexusPalette.SecondaryPurple)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${hardwareSpec.socModel.take(16)} • ${hardwareSpec.totalRamGb}GB",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = NexusPalette.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
internal fun FullRoidSearchBar(
    query: String,
    isSearching: Boolean,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        shape = RoundedCornerShape(50),
        color = NexusPalette.SurfaceCard,
        border = BorderStroke(
            width = 1.dp,
            color = if (query.isNotEmpty()) NexusPalette.PrimaryViolet else NexusPalette.CardBorder
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = "Search",
                tint = NexusPalette.SecondaryPurple,
                modifier = Modifier.size(20.dp)
            )

            Spacer(modifier = Modifier.width(10.dp))

            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = "Search games across PS2, PSP, PC, PS3...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = NexusPalette.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = Color.White,
                        fontWeight = FontWeight.Medium
                    ),
                    cursorBrush = SolidColor(NexusPalette.SecondaryPurple),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (isSearching) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = NexusPalette.SecondaryPurple
                )
                Spacer(modifier = Modifier.width(6.dp))
            }

            if (query.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(NexusPalette.ElevatedBackground)
                        .clickable(onClick = onClear),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Clear search",
                        tint = NexusPalette.TextSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun PosterGameCard(
    game: GameItem,
    compatibilityTier: CompatibilityTier,
    gameState: GameState,
    isFavorite: Boolean,
    isFocused: Boolean = false,
    focusRequester: FocusRequester = remember { FocusRequester() },
    onFocusChanged: (Boolean) -> Unit = {},
    onToggleFavorite: () -> Unit = {},
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val springScale by animateFloatAsState(
        targetValue = when {
            isPressed -> 1.035f
            isFocused -> 1.045f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "card_spring_bounce"
    )

    val platformColor = platformBadgeColor(game.platform)
    val isInstalled = gameState is GameState.Installed
    val borderColor = when {
        isFocused -> NexusPalette.SecondaryPurple
        isPressed -> platformColor
        isInstalled -> Color(0xFF22C55E).copy(alpha = 0.7f)
        else -> NexusPalette.CardBorder
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(0.71f)
            .scale(springScale)
            .shadow(
                elevation = if (isFocused || isPressed) 14.dp else 6.dp,
                shape = RoundedCornerShape(16.dp),
                ambientColor = if (isFocused || isPressed) platformColor.copy(alpha = 0.4f) else Color.Transparent,
                spotColor = if (isFocused || isPressed) NexusPalette.PrimaryViolet.copy(alpha = 0.4f) else Color.Transparent
            )
            .consoleCardFocus(
                isFocused = isFocused,
                focusRequester = focusRequester,
                onFocusChanged = onFocusChanged,
                onSelectAction = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onClick()
                },
                glowColor = platformColor
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onClick()
                }
            ),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = NexusPalette.SurfaceCard
        ),
        border = BorderStroke(
            width = if (isFocused || isPressed) 2.dp else 1.dp,
            color = borderColor
        )
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Full Vertical Poster Artwork
            GameCoverArt(
                coverUrl = game.coverUrl,
                title = game.title,
                platform = game.platform,
                modifier = Modifier.fillMaxSize()
            )

            // Pojok Kiri Atas: Tombol Favorite Kecil
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color(0xAA0B0B0E))
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onToggleFavorite()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = "Favorite",
                    tint = if (isFavorite) Color(0xFFEC4899) else Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }

            // Pojok Kanan Atas: Floating Badge Platform (PSP, PS2, PC, PS3)
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xD90B0B0E),
                border = BorderStroke(1.dp, platformColor.copy(alpha = 0.85f)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
            ) {
                Text(
                    text = game.platform.displayName,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp
                    ),
                    color = platformColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            // Bagian Bawah Poster: Info Judul, Ukuran File, Status Unduhan & Kompatibilitas
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(12.dp)
            ) {
                // Status Pill jika sedang diunduh atau sudah terinstal
                if (gameState !is GameState.NotInstalled) {
                    PosterInstallBadge(gameState = gameState)
                    Spacer(modifier = Modifier.height(4.dp))
                }

                // Dual-Engine Execution Indicator Tag
                val isActuallyInApp = game.executionMode == EngineExecutionMode.IN_APP_PLAYABLE &&
                    (gameState !is GameState.Installed || InAppRomLoader.isSupportedRomName(gameState.romPath))
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = if (isActuallyInApp)
                        Color(0xFF22C55E).copy(alpha = 0.2f)
                    else
                        NexusPalette.PrimaryViolet.copy(alpha = 0.2f)
                ) {
                    Text(
                        text = if (isActuallyInApp)
                            "• In-App Playable"
                        else
                            "• Native Handoff",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = if (isActuallyInApp)
                            Color(0xFF22C55E)
                        else
                            NexusPalette.SecondaryPurple,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = game.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        lineHeight = 18.sp
                    ),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = game.fileSizeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = NexusPalette.SecondaryPurple
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(compatibilityTier.badgeColor)
                        )
                        Text(
                            text = when (compatibilityTier) {
                                CompatibilityTier.VERIFIED_60FPS -> "60 FPS"
                                CompatibilityTier.PLAYABLE_TWEAKED -> "30-45 FPS"
                                CompatibilityTier.UNSUPPORTED -> "Low Spec"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            color = compatibilityTier.badgeColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun PosterInstallBadge(gameState: GameState) {
    val (text, color) = when (gameState) {
        is GameState.Downloading -> {
            val pct = (gameState.progress * 100).toInt().coerceIn(0, 100)
            "Downloading $pct%" to NexusPalette.SecondaryPurple
        }
        is GameState.Extracting -> "Optimizing..." to Color(0xFFFACC15)
        is GameState.Installed -> "✓ INSTALLED" to Color(0xFF22C55E)
        is GameState.Failed -> "✕ DOWNLOAD GAGAL" to Color(0xFFEF4444)
        is GameState.NotInstalled -> "" to Color.Transparent
    }

    Surface(
        shape = RoundedCornerShape(6.dp),
        color = Color(0xDD0B0B0E),
        border = BorderStroke(1.dp, color.copy(alpha = 0.7f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.ExtraBold
            ),
            color = color,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}

/**
 * Baris kelola pustaka lokal di tab Library (Fase 1): jumlah folder
 * dan game lokal, tombol tambah folder, pindai ulang, dan panduan BIOS.
 */
@Composable
internal fun LibraryManagementRow(
    folderCount: Int,
    localGameCount: Int,
    isScanning: Boolean,
    onAddFolder: () -> Unit,
    onRescan: () -> Unit,
    onOpenBiosGuide: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = if (folderCount == 0) {
                "Belum ada folder pustaka — tambahkan folder game milikmu (PS1, PS2, PSP, dst.)."
            } else {
                "$folderCount folder pustaka • $localGameCount game lokal"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onAddFolder,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
            ) {
                Text(text = "Tambah Folder", style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
            Button(
                onClick = onRescan,
                enabled = !isScanning,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
            ) {
                Text(
                    text = if (isScanning) "Memindai…" else "Pindai Ulang",
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1
                )
            }
            Button(
                onClick = onOpenBiosGuide,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
            ) {
                Text(text = "Panduan BIOS", style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Arsip .zip/.7z tidak dipindai (kecuali zip game PC) — ekstrak dulu. " +
                "File game tetap milikmu; NexusDeck hanya membaca.",
            style = MaterialTheme.typography.bodySmall,
            color = NexusPalette.TextMuted
        )
    }
}

@Composable
internal fun SectionTabBanner(
    tab: NexusBottomTab,
    itemCount: Int
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = NexusPalette.SurfaceCard,
        border = BorderStroke(1.dp, NexusPalette.CardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = when (tab) {
                        NexusBottomTab.FAVORITES -> "Favorite Games"
                        NexusBottomTab.LIBRARY -> "Local Library"
                        else -> tab.label
                    },
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = Color.White
                )
                Text(
                    text = when (tab) {
                        NexusBottomTab.FAVORITES -> "Koleksi game pilihan yang kamu tandai"
                        NexusBottomTab.LIBRARY -> "Tersimpan di /games/[platform]/ & siap dimainkan"
                        else -> ""
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = NexusPalette.TextSecondary
                )
            }

            Surface(
                shape = RoundedCornerShape(50),
                color = NexusPalette.ElevatedBackground,
                border = BorderStroke(1.dp, NexusPalette.PrimaryViolet.copy(alpha = 0.5f))
            ) {
                Text(
                    text = "$itemCount Games",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = NexusPalette.SecondaryPurple,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
internal fun EmptyTabPlaceholder(
    tab: NexusBottomTab,
    onExploreCatalog: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(32.dp)
        ) {
            Text(
                text = if (tab == NexusBottomTab.FAVORITES) "Belum Ada Game Favorit" else "Library Masih Kosong",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.ExtraBold
                ),
                color = Color.White
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (tab == NexusBottomTab.FAVORITES) {
                    "Ketuk ikon hati pada poster game untuk menyimpannya ke daftar favorit."
                } else {
                    "Tambahkan folder game milikmu lewat tombol Tambah Folder di atas — NexusDeck akan memindai file game di HP-mu."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = NexusPalette.TextSecondary
            )
            Spacer(modifier = Modifier.height(18.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(brush = NexusPalette.VioletGradient)
                    .clickable(onClick = onExploreCatalog)
                    .padding(horizontal = 20.dp, vertical = 11.dp)
            ) {
                Text(
                    text = if (tab == NexusBottomTab.LIBRARY) "Tambah Folder Game" else "Jelajahi Katalog Game",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = Color.White
                )
            }
        }
    }
}

@Composable
fun CompatibilityBadge(
    tier: CompatibilityTier,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = tier.containerColor,
        border = BorderStroke(1.dp, tier.badgeColor.copy(alpha = 0.6f))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(tier.badgeColor)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = tier.label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold
                ),
                color = tier.badgeColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SniffedGameDownloadDialog(
    sniffed: SniffedDownload,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val platformColor = platformBadgeColor(sniffed.platform)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NexusPalette.SurfaceCard,
        titleContentColor = Color.White,
        textContentColor = NexusPalette.TextSecondary,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(brush = NexusPalette.VerticalVioletGradient),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "🎮",
                        fontSize = 18.sp
                    )
                }
                Text(
                    text = "Game Terdeteksi!",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = Color.White
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF13121A),
                    border = BorderStroke(1.dp, NexusPalette.CardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = sniffed.fileName,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            ),
                            maxLines = 2
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = platformColor.copy(alpha = 0.2f),
                                border = BorderStroke(1.dp, platformColor.copy(alpha = 0.5f))
                            ) {
                                Text(
                                    text = sniffed.platform.displayName,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = platformColor,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = NexusPalette.CardBorder
                            ) {
                                Text(
                                    text = sniffed.fileSizeLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = NexusPalette.TextSecondary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }

                            Text(
                                text = "•  ${sniffed.targetEmulator.displayName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = NexusPalette.TextMuted
                            )
                        }
                    }
                }

                // Banner Rekomendasi Hemat Storage (.chd / .cso) jika file raw ISO besar
                if (sniffed.compressionAdvice.shouldRecommend) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF141320),
                        border = BorderStroke(1.dp, NexusPalette.NeonCyan.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = sniffed.compressionAdvice.adviceHeadline,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = NexusPalette.NeonCyan
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Format ${sniffed.compressionAdvice.recommendedFormat} menghemat ~${sniffed.compressionAdvice.estimatedSavingsPercent}% penyimpanan (${sniffed.compressionAdvice.formattedSavings}) tanpa penurunan kualitas grafis.",
                                style = MaterialTheme.typography.labelSmall,
                                color = NexusPalette.TextSecondary
                            )
                        }
                    }
                }

                Text(
                    text = "Simpan langsung file game ini ke NexusDeck dan unduh di latar belakang?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = NexusPalette.TextSecondary
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = NexusPalette.PrimaryViolet,
                    contentColor = Color.White
                )
            ) {
                Text(
                    text = "Simpan ke NexusDeck",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "Batal",
                    color = NexusPalette.TextSecondary
                )
            }
        }
    )
}

@Preview(
    showBackground = true,
    widthDp = 412,
    heightDp = 892
)
@Composable
fun DashboardScreenPortraitPreview() {
    NexusDeckTheme {
        DashboardScreen(
            hardwareSpec = HardwareSpec(
                socModel = "Snapdragon 8 Gen 2",
                gpuModel = "Adreno 740",
                totalRamGb = 8,
                vulkanVersion = "Vulkan 1.3"
            )
        )
    }
}
