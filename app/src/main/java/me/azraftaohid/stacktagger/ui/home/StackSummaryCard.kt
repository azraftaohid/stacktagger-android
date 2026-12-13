package me.azraftaohid.stacktagger.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import java.io.File
import java.util.Date
import java.util.Locale
import me.azraftaohid.stacktagger.domain.model.StackSummary
import me.azraftaohid.stacktagger.ui.countOf
import me.azraftaohid.stacktagger.ui.theme.FrostedChip

private const val COLLAGE_HERO_FRACTION = 0.6f
private const val COLLAGE_SIDE_FRACTION = 0.4f
private const val COLLAGE_TILE_LIMIT = 3
private const val SCRIM_BOTTOM_ALPHA = 0.48f
private const val GLASS_BORDER_ALPHA = 0.16f
private const val TABULAR_NUMBERS = "tnum"

@Composable
internal fun StackSummaryCard(stack: StackSummary, onClick: () -> Unit, onDelete: () -> Unit) {
    val locale = Locale.getDefault()
    // Same output as the former "MMM d, HH:mm" pattern, without java.text.
    val formattedDate = remember(stack.createdAt, locale) {
        String.format(locale, "%1${'$'}tb %1${'$'}te, %1${'$'}tH:%1${'$'}tM", Date(stack.createdAt))
    }

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stack_card_${stack.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            CoverCollageHero(
                stack = stack,
                onDelete = onDelete
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = stack.name,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 17.sp,
                            lineHeight = 22.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formattedDate,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                TagCountBadge(tagCount = stack.tagCount)
            }
        }
    }
}

@Composable
private fun CoverCollageHero(stack: StackSummary, onDelete: () -> Unit) {
    val gutter = 2.dp
    val paths = stack.coverImagePaths
    val imageCount = stack.imageCount
    val gutterColor = MaterialTheme.colorScheme.surfaceContainerLow

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(184.dp)
            .background(gutterColor)
    ) {
        when {
            paths.isEmpty() -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            )

            paths.size == 1 -> CoverTile(paths[0], Modifier.fillMaxSize())

            paths.size == 2 -> Row(
                horizontalArrangement = Arrangement.spacedBy(gutter),
                modifier = Modifier.fillMaxSize()
            ) {
                CoverTile(paths[0], Modifier.weight(1f).fillMaxHeight())
                CoverTile(paths[1], Modifier.weight(1f).fillMaxHeight())
            }

            else -> Row(
                horizontalArrangement = Arrangement.spacedBy(gutter),
                modifier = Modifier.fillMaxSize()
            ) {
                CoverTile(paths[0], Modifier.weight(COLLAGE_HERO_FRACTION).fillMaxHeight())
                Column(
                    verticalArrangement = Arrangement.spacedBy(gutter),
                    modifier = Modifier.weight(COLLAGE_SIDE_FRACTION).fillMaxHeight()
                ) {
                    CoverTile(paths[1], Modifier.weight(1f).fillMaxWidth())
                    CoverTile(paths[2], Modifier.weight(1f).fillMaxWidth())
                }
            }
        }

        // Soft bottom scrim ensures photo count and overflow pills stay legible on bright photos.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = SCRIM_BOTTOM_ALPHA)
                        )
                    )
                )
        )

        StackCardMenu(
            stack = stack,
            onDelete = onDelete,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
        )

        FrostedGlassPill(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 12.dp, bottom = 10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.PhotoLibrary,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = countOf(imageCount, "photo"),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = TABULAR_NUMBERS
                ),
                color = Color.White,
                maxLines = 1
            )
        }

        if (imageCount > COLLAGE_TILE_LIMIT) {
            FrostedGlassPill(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 12.dp, bottom = 10.dp)
            ) {
                Text(
                    text = "+${imageCount - COLLAGE_TILE_LIMIT}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = TABULAR_NUMBERS
                    ),
                    color = Color.White,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun FrostedGlassPill(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = modifier
            .clip(CircleShape)
            .background(FrostedChip)
            .border(0.75.dp, Color.White.copy(alpha = GLASS_BORDER_ALPHA), CircleShape)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        content()
    }
}

@Composable
private fun TagCountBadge(tagCount: Int) {
    val hasTags = tagCount > 0
    val container = if (hasTags) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val content = if (hasTags) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(CircleShape)
            .background(container)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.Sell,
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = countOf(tagCount, "tag"),
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = TABULAR_NUMBERS
            ),
            color = content,
            maxLines = 1
        )
    }
}

@Composable
private fun StackCardMenu(
    stack: StackSummary,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Box(modifier = modifier) {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.testTag("stack_menu_${stack.id}")
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(FrostedChip)
                    .border(0.75.dp, Color.White.copy(alpha = GLASS_BORDER_ALPHA), CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Outlined.MoreVert,
                    contentDescription = "Actions for ${stack.name}",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("Delete Stack", color = MaterialTheme.colorScheme.error) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                },
                onClick = {
                    expanded = false
                    onDelete()
                },
                modifier = Modifier.testTag("delete_stack_${stack.id}")
            )
        }
    }
}

@Composable
private fun CoverTile(path: String, modifier: Modifier) {
    Box(modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        AsyncImage(
            model = File(path),
            // Decorative: the card already announces its name and counts.
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}
