package com.feraxhp.tlr.ui.components.map

import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.NavigationEventInfo
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.rounded.BookmarkRemove
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

import com.feraxhp.tlr.transit.favorites.FavoriteCandidate
import com.feraxhp.tlr.transit.favorites.TransitFavorite
import com.feraxhp.tlr.map.style.TransitOverlayConfig
import com.feraxhp.tlr.map.style.TransitZoneColors


/**
 * Target payload shown inside [FavoriteContextMenuOverlay] after a long-press on any
 * station, route, bus, journey card, or saved favorite.
 */
@Immutable
data class FavoriteContextMenuRequest(
    val candidate: FavoriteCandidate,
    val existingFavorite: TransitFavorite?,
    val replaceTarget: TransitFavorite.Journey? = null,
)

private enum class ContextMenuStage {
    ACTIONS,
    RENAME,
    CONFIRM_DELETE,
    CONFIRM_REPLACE,
}

/**
 * Floating blurred-background context menu for saving, renaming, replacing, or deleting
 * transit favorites. Confirmation steps protect destructive delete and replace actions.
 */
@Composable
fun FavoriteContextMenuOverlay(
    request: FavoriteContextMenuRequest?,
    onDismiss: () -> Unit,
    onAddFavorite: (FavoriteCandidate) -> Unit,
    onRenameFavorite: (favoriteId: String, newName: String) -> Unit,
    onDeleteFavorite: (favoriteId: String) -> Unit,
    onReplaceFavoriteJourney: (favoriteId: String, candidate: FavoriteCandidate.Journey) -> Unit,
    modifier: Modifier = Modifier,
) {
    val backEventState = rememberNavigationEventState(NavigationEventInfo.None)
    NavigationBackHandler(
        state = backEventState,
        isBackEnabled = request != null,
        onBackCompleted = onDismiss,
    )

    // Keep the last non-null request briefly so the exit animation renders smoothly.
    var lastRequest by remember { mutableStateOf(request) }
    if (request != null) {
        lastRequest = request
    }

    AnimatedVisibility(
        visible = request != null,
        enter = fadeIn(animationSpec = tween(durationMillis = 180)),
        exit = fadeOut(animationSpec = tween(durationMillis = 150)),
        modifier = modifier.fillMaxSize(),
    ) {
        val active = lastRequest ?: return@AnimatedVisibility
        val haptic = LocalHapticFeedback.current

        var stage     by remember(active) { mutableStateOf(ContextMenuStage.ACTIONS) }
        var draftName by remember(active) {
            mutableStateOf(active.existingFavorite?.name ?: active.candidate.defaultName)
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.34f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onDismiss()
                    },
                )
                .imePadding()
                .padding(horizontal = 24.dp),
        ) {
            AnimatedVisibility(
                visible = request != null,
                enter = scaleIn(
                    initialScale = 0.90f,
                    animationSpec = spring(
                        dampingRatio = 0.78f,
                        stiffness = 480f,
                    ),
                ) + fadeIn(animationSpec = tween(durationMillis = 160)),
                exit = scaleOut(
                    targetScale = 0.92f,
                    animationSpec = tween(durationMillis = 130, easing = FastOutSlowInEasing),
                ) + fadeOut(animationSpec = tween(durationMillis = 120)),
            ) {
                ContextMenuCard(
                    request = active,
                    stage = stage,
                    draftName = draftName,
                    onDraftNameChange = { draftName = it },
                    onStageChange = { stage = it },
                    onAddFavorite = {
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        onAddFavorite(active.candidate)
                        onDismiss()
                    },
                    onConfirmRename = {
                        val targetId = active.existingFavorite?.id ?: return@ContextMenuCard
                        val clean    = draftName.trim()
                        if (clean.isEmpty()) return@ContextMenuCard
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        onRenameFavorite(targetId, clean)
                        onDismiss()
                    },
                    onConfirmDelete = {
                        val targetId = active.existingFavorite?.id ?: return@ContextMenuCard
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        onDeleteFavorite(targetId)
                        onDismiss()
                    },
                    onConfirmReplace = {
                        val target  = active.replaceTarget ?: return@ContextMenuCard
                        val journey = active.candidate as? FavoriteCandidate.Journey ?: return@ContextMenuCard
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        onReplaceFavoriteJourney(target.id, journey)
                        onDismiss()
                    },
                )
            }
        }
    }
}

@Composable
private fun ContextMenuCard(
    request: FavoriteContextMenuRequest,
    stage: ContextMenuStage,
    draftName: String,
    onDraftNameChange: (String) -> Unit,
    onStageChange: (ContextMenuStage) -> Unit,
    onAddFavorite: () -> Unit,
    onConfirmRename: () -> Unit,
    onConfirmDelete: () -> Unit,
    onConfirmReplace: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val haptic      = LocalHapticFeedback.current

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
        tonalElevation = 6.dp,
        shadowElevation = 16.dp,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.42f)),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 360.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
            ),
    ) {
        AnimatedContent(
            targetState = stage,
            transitionSpec = {
                fadeIn(animationSpec = tween(160)) togetherWith fadeOut(animationSpec = tween(110))
            },
            label = "favorite_context_menu_stage",
        ) { currentStage ->
            when (currentStage) {
                ContextMenuStage.ACTIONS -> ActionsStageContent(
                    request = request,
                    onAddFavorite = onAddFavorite,
                    onStartRename = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onStageChange(ContextMenuStage.RENAME)
                    },
                    onStartDelete = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onStageChange(ContextMenuStage.CONFIRM_DELETE)
                    },
                    onStartReplace = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onStageChange(ContextMenuStage.CONFIRM_REPLACE)
                    },
                )

                ContextMenuStage.RENAME -> RenameStageContent(
                    draftName = draftName,
                    onDraftNameChange = onDraftNameChange,
                    onCancel = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onStageChange(ContextMenuStage.ACTIONS)
                    },
                    onSave = onConfirmRename,
                )

                ContextMenuStage.CONFIRM_DELETE -> ConfirmationStageContent(
                    icon = Icons.Rounded.BookmarkRemove,
                    iconTint = colorScheme.error,
                    iconContainer = colorScheme.errorContainer,
                    title = "¿Eliminar de favoritos?",
                    body = "Se eliminará «${request.existingFavorite?.name.orEmpty()}» de tu lista de favoritos.",
                    confirmLabel = "Eliminar",
                    confirmContainer = colorScheme.error,
                    confirmContent = colorScheme.onError,
                    onCancel = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onStageChange(ContextMenuStage.ACTIONS)
                    },
                    onConfirm = onConfirmDelete,
                )

                ContextMenuStage.CONFIRM_REPLACE -> {
                    val replaceTarget = request.replaceTarget
                    val journey       = request.candidate as? FavoriteCandidate.Journey
                    ConfirmationStageContent(
                        icon = Icons.Rounded.Update,
                        iconTint = colorScheme.primary,
                        iconContainer = colorScheme.primaryContainer,
                        title = "¿Reemplazar favorito?",
                        body = "«${replaceTarget?.name.orEmpty()}» guardará las rutas ${journey?.routeSummary.orEmpty()} en lugar de ${replaceTarget?.routeSummary.orEmpty()}.",
                        confirmLabel = "Reemplazar",
                        confirmContainer = colorScheme.primary,
                        confirmContent = colorScheme.onPrimary,
                        onCancel = {
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            onStageChange(ContextMenuStage.ACTIONS)
                        },
                        onConfirm = onConfirmReplace,
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionsStageContent(
    request: FavoriteContextMenuRequest,
    onAddFavorite: () -> Unit,
    onStartRename: () -> Unit,
    onStartDelete: () -> Unit,
    onStartReplace: () -> Unit,
) {
    val colorScheme   = MaterialTheme.colorScheme
    val existing      = request.existingFavorite
    val replaceTarget = request.replaceTarget
        ?.takeIf { (request.candidate is FavoriteCandidate.Journey) && (it.id != existing?.id) }
    val displayTitle  = existing?.name ?: request.candidate.defaultName

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
        ) {
            CandidateLeadingBadge(candidate = request.candidate)

            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = request.candidate.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (existing != null) {
                Icon(
                    imageVector = Icons.Rounded.Bookmark,
                    contentDescription = "En favoritos",
                    tint = colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.4f))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
        ) {
            if (existing == null) {
                ContextMenuActionRow(
                    icon = Icons.Rounded.BookmarkAdd,
                    label = "Agregar a favoritos",
                    tint = colorScheme.primary,
                    onClick = onAddFavorite,
                )
            } else {
                ContextMenuActionRow(
                    icon = Icons.Rounded.Edit,
                    label = "Renombrar",
                    tint = colorScheme.onSurface,
                    onClick = onStartRename,
                )
                ContextMenuActionRow(
                    icon = Icons.Rounded.BookmarkRemove,
                    label = "Eliminar de favoritos",
                    tint = colorScheme.error,
                    onClick = onStartDelete,
                )
            }

            if (replaceTarget != null) {
                HorizontalDivider(
                    color = colorScheme.outlineVariant.copy(alpha = 0.35f),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                ContextMenuActionRow(
                    icon = Icons.Rounded.Update,
                    label = "Reemplazar «${replaceTarget.name}»",
                    tint = colorScheme.tertiary,
                    onClick = onStartReplace,
                )
            }
        }
    }
}

@Composable
private fun ContextMenuActionRow(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 13.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun RenameStageContent(
    draftName: String,
    onDraftNameChange: (String) -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
    val colorScheme    = MaterialTheme.colorScheme
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(80.milliseconds)
        focusRequester.requestFocus()
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(18.dp),
    ) {
        Text(
            text = "Renombrar favorito",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = colorScheme.onSurface,
        )

        OutlinedTextField(
            value = draftName,
            onValueChange = onDraftNameChange,
            singleLine = true,
            label = { Text("Nombre") },
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onSave() }),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester),
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            modifier = Modifier.fillMaxWidth(),
        ) {
            TextButton(onClick = onCancel) {
                Text("Cancelar")
            }
            Button(
                onClick = onSave,
                enabled = draftName.trim().isNotEmpty(),
                shape = CircleShape,
            ) {
                Text("Guardar")
            }
        }
    }
}

@Composable
private fun ConfirmationStageContent(
    icon: ImageVector,
    iconTint: Color,
    iconContainer: Color,
    title: String,
    body: String,
    confirmLabel: String,
    confirmContainer: Color,
    confirmContent: Color,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(iconContainer),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onSurface,
            )
        }

        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurfaceVariant,
        )

        Spacer(modifier = Modifier.height(2.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            modifier = Modifier.fillMaxWidth(),
        ) {
            TextButton(onClick = onCancel) {
                Text("Cancelar")
            }
            Button(
                onClick = onConfirm,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = confirmContainer,
                    contentColor = confirmContent,
                ),
            ) {
                Text(confirmLabel)
            }
        }
    }
}

@Composable
private fun CandidateLeadingBadge(
    candidate: FavoriteCandidate,
) {
    val colorScheme = MaterialTheme.colorScheme
    when (candidate) {
        is FavoriteCandidate.Station -> {
            val badgeColor = TransitZoneColors.colorForZone(candidate.zoneLetter)
                ?: if (candidate.isTm) {
                    TransitOverlayConfig.TransMilenio.colorSeed
                } else {
                    TransitOverlayConfig.Sitp.colorSeed
                }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(badgeColor),
            ) {
                if (candidate.isTm && candidate.zoneLetter.isNotBlank()) {
                    Text(
                        text = candidate.zoneLetter,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = TransitZoneColors.contrastingInk(badgeColor),
                    )
                } else {
                    Icon(
                        imageVector = if (candidate.isTm) Icons.Rounded.Train else Icons.Rounded.DirectionsBus,
                        contentDescription = null,
                        tint = TransitZoneColors.contrastingInk(badgeColor),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        is FavoriteCandidate.Route -> {
            val pillColor = TransitZoneColors.parseHexColor(
                hex = candidate.colorHex,
                fallback = colorScheme.primary,
            )
            Surface(
                shape = CircleShape,
                color = pillColor,
                contentColor = TransitZoneColors.contrastingInk(pillColor),
                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 28.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = candidate.shortName,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
            }
        }

        is FavoriteCandidate.Journey -> {
            val firstLegColor = candidate.legs.firstOrNull()?.routeColorHex?.let {
                TransitZoneColors.parseHexColor(it, colorScheme.primary)
            } ?: colorScheme.primary
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(
                        if (candidate.isTransfer) colorScheme.tertiaryContainer else firstLegColor,
                    ),
            ) {
                Icon(
                    imageVector = if (candidate.isTransfer) Icons.Rounded.SwapHoriz else Icons.Rounded.DirectionsBus,
                    contentDescription = null,
                    tint = if (candidate.isTransfer) {
                        colorScheme.onTertiaryContainer
                    } else {
                        TransitZoneColors.contrastingInk(firstLegColor)
                    },
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
