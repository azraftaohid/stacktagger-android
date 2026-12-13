package me.azraftaohid.stacktagger.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlinx.coroutines.launch
import me.azraftaohid.stacktagger.ui.theme.MonoTypography

private const val MIN_SEGMENTS = 2
private const val MAX_SEGMENTS = 3
private const val SEQUENCE_SEPARATOR = " → "

/**
 * Pill-shaped segmented control with 2 or 3 mutually exclusive options. Each option spans the
 * full control height (at least 48dp) as its touch target; the active option shows a primary pill.
 *
 * [trackColor] fills the track and unselected segments; pass a color that contrasts with the
 * surrounding surface (e.g. `surfaceContainer` inside a `surfaceContainerHigh` card).
 * [borderColor] draws a 1dp hairline around the track; `null` omits it.
 */
@Composable
fun StudioSegmentedToggle(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    optionTestTags: List<String> = emptyList(),
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    borderColor: Color? = MaterialTheme.colorScheme.outlineVariant
) {
    require(options.size in MIN_SEGMENTS..MAX_SEGMENTS) {
        "StudioSegmentedToggle needs 2 or 3 options"
    }
    require(optionTestTags.isEmpty() || optionTestTags.size == options.size) {
        "optionTestTags must be empty or match options"
    }
    val borderModifier = if (borderColor != null) {
        Modifier.border(1.dp, borderColor, CircleShape)
    } else {
        Modifier
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(trackColor)
            .then(borderModifier)
            .selectableGroup(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEachIndexed { index, label ->
            SegmentOption(
                label = label,
                selected = index == selectedIndex,
                onClick = { onSelect(index) },
                testTag = optionTestTags.getOrNull(index),
                unselectedColor = trackColor
            )
        }
    }
}

@Composable
private fun RowScope.SegmentOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String?,
    unselectedColor: Color
) {
    val colors = MaterialTheme.colorScheme
    val pillColor by animateColorAsState(
        targetValue = if (selected) colors.primary else unselectedColor,
        label = "segmentPill"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) colors.onPrimary else colors.onSurfaceVariant,
        label = "segmentText"
    )
    val tagModifier = if (testTag != null) Modifier.testTag(testTag) else Modifier
    Box(
        modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .selectable(selected = selected, onClick = onClick, role = Role.Tab)
            .then(tagModifier),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(4.dp)
                .clip(CircleShape)
                .background(pillColor)
        )
        Text(
            text = label,
            color = textColor,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
    }
}

/**
 * Consistent header for modal bottom sheets: a [title], an optional [trailing] badge/action
 * slot, and an optional circular tonal close button shown when [onClose] is non-null.
 */
@Composable
fun StudioSheetHeader(
    title: String,
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null,
    closeTestTag: String? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        trailing?.invoke(this)
        if (onClose != null) {
            val tagModifier = if (closeTestTag != null) Modifier.testTag(closeTestTag) else Modifier
            // 40dp visible circle; minimumInteractiveComponentSize keeps a 48dp touch target.
            FilledTonalIconButton(
                onClick = onClose,
                shape = CircleShape,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = tagModifier
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close",
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/**
 * Small uppercase section label (e.g. "ANNOTATED IMAGES"). Uppercases with [Locale.ROOT] so the
 * text stays ASCII under every device locale.
 */
@Composable
fun StudioSectionOverline(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    Text(
        text = text.uppercase(Locale.ROOT),
        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

/**
 * Shared modal bottom sheet shell: fully expanded, 28dp top corners, `surfaceContainer` fill
 * and Material's default window insets. When [dismissible] is false, swipe-down, scrim taps and
 * back presses are all ignored (e.g. while an export is rendering).
 *
 * Back first drops focus from a focused field (closing the keyboard) and only a later press
 * dismisses. When the keyboard consumes the back press itself, the focus is dropped as it hides.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StudioModalSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    scrimColor: Color = BottomSheetDefaults.ScrimColor,
    dismissible: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    val currentDismissible by rememberUpdatedState(dismissible)
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        // Only veto hiding; vetoing Expanded would strand a partially dragged sheet.
        confirmValueChange = { target -> target != SheetValue.Hidden || currentDismissible }
    )
    val scope = rememberCoroutineScope()
    var contentHasFocus by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = { if (currentDismissible) onDismissRequest() },
        modifier = modifier.onFocusChanged { contentHasFocus = it.hasFocus },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        scrimColor = scrimColor,
        // Material's own back callback outranks the keyboard on API 33+ and would dismiss the
        // sheet while typing, so back is handled below through the sheet's dispatcher instead.
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false)
    ) {
        val focusManager = LocalFocusManager.current
        val imeVisible = WindowInsets.isImeVisible
        var imeWasVisible by remember { mutableStateOf(false) }
        // API 29 can report a brief phantom keyboard while the sheet opens; only a keyboard
        // raised for a focused field counts, so that blip never clears a fresh autofocus.
        var imeRoseWhileFocused by remember { mutableStateOf(false) }
        LaunchedEffect(imeVisible) {
            if (imeVisible && !imeWasVisible) imeRoseWhileFocused = contentHasFocus
            if (!imeVisible && imeWasVisible) {
                if (imeRoseWhileFocused && contentHasFocus) focusManager.clearFocus()
                imeRoseWhileFocused = false
            }
            imeWasVisible = imeVisible
        }
        val inputModeManager = LocalInputModeManager.current
        BackHandler {
            when {
                // Outside touch mode a cleared focus lands on the next focusable, so dropping
                // it there would trap D-pad and hardware-keyboard users in the sheet.
                contentHasFocus && inputModeManager.inputMode == InputMode.Touch ->
                    focusManager.clearFocus()

                currentDismissible -> scope.launch { sheetState.hide() }.invokeOnCompletion {
                    if (!sheetState.isVisible) onDismissRequest()
                }
            }
        }
        content()
    }
}

/**
 * Preview stage showing upcoming tag [labels] as primary pills joined by arrows, under a
 * [title] overline. [useFlowLayout] wraps pills onto new lines instead of scrolling
 * horizontally. [mergedSemantics] replaces the pill row's semantics with one joined string
 * (`"a → b → c"`) so TalkBack reads the chain once; [previewTestTag] tags that row.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SequencePreviewStrip(
    title: String,
    labels: List<String>,
    modifier: Modifier = Modifier,
    previewTestTag: String? = null,
    useFlowLayout: Boolean = false,
    mergedSemantics: Boolean = false,
    labelStyle: TextStyle = MonoTypography.medium
) {
    val colors = MaterialTheme.colorScheme
    val stageShape = RoundedCornerShape(14.dp)
    val tagModifier = if (previewTestTag != null) Modifier.testTag(previewTestTag) else Modifier
    val semanticsModifier = if (mergedSemantics) {
        Modifier.clearAndSetSemantics {
            text = AnnotatedString(labels.joinToString(SEQUENCE_SEPARATOR))
        }
    } else {
        Modifier
    }
    val rowModifier = tagModifier.then(semanticsModifier)
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(stageShape)
            .background(colors.surfaceContainerLowest)
            .border(1.dp, colors.outlineVariant, stageShape)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        StudioSectionOverline(text = title)
        if (useFlowLayout) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .then(rowModifier)
            ) {
                SequencePills(
                    labels = labels,
                    labelStyle = labelStyle,
                    arrowModifier = Modifier.align(Alignment.CenterVertically)
                )
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .then(rowModifier)
            ) {
                SequencePills(labels = labels, labelStyle = labelStyle, arrowModifier = Modifier)
            }
        }
    }
}

@Composable
private fun SequencePills(labels: List<String>, labelStyle: TextStyle, arrowModifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    labels.forEachIndexed { index, label ->
        if (index > 0) {
            Text(
                text = "→",
                style = labelStyle,
                color = colors.onSurfaceVariant,
                modifier = arrowModifier
            )
        }
        Text(
            text = label,
            style = labelStyle,
            color = colors.onPrimary,
            maxLines = 1,
            modifier = Modifier
                .clip(CircleShape)
                .background(colors.primary)
                .padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

/**
 * Full-width pill call-to-action. Filled primary by default; [outlined] gives the quieter
 * secondary variant. Height is a minimum ([minHeight]) so labels never clip at large font scales.
 */
@Composable
fun StudioPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    outlined: Boolean = false,
    icon: ImageVector? = null,
    minHeight: Dp = 52.dp
) {
    val buttonModifier = modifier
        .fillMaxWidth()
        .heightIn(min = minHeight)
    val contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp)
    val label: @Composable RowScope.() -> Unit = {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center
        )
    }
    if (outlined) {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            shape = CircleShape,
            contentPadding = contentPadding,
            modifier = buttonModifier,
            content = label
        )
    } else {
        Button(
            onClick = onClick,
            enabled = enabled,
            shape = CircleShape,
            contentPadding = contentPadding,
            modifier = buttonModifier,
            content = label
        )
    }
}
