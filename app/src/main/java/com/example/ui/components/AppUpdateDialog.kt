package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.CinemaEmerald
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.ObsidianCardBorder
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.update.AppUpdateDownloadState
import com.example.update.GitHubReleaseInfo

private val UpdateDialogSurface = Color(0xFF14151B)
private val UpdateProgressTrack = Color(0xFF252732)
private val UpdateDisabledPill = Color(0xFF2A2C36)

@Composable
fun AppUpdateDialog(
    release: GitHubReleaseInfo,
    downloadState: AppUpdateDownloadState,
    onSkip: () -> Unit,
    onLater: () -> Unit,
    onUpdate: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenReleasePage: () -> Unit
) {
    val isDownloading = downloadState is AppUpdateDownloadState.Downloading

    Dialog(
        onDismissRequest = {
            if (!isDownloading) onLater()
        },
        properties = DialogProperties(
            dismissOnBackPress = !isDownloading,
            dismissOnClickOutside = !isDownloading,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            color = UpdateDialogSurface,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, ObsidianCardBorder.copy(alpha = 0.85f)),
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .widthIn(max = 400.dp)
                .testTag("app_update_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 22.dp)
            ) {
                // Header: Red Phone-Download Icon + "Update available"
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.SystemUpdate,
                        contentDescription = "Update available",
                        tint = CinemaRed,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Update available",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = TextPrimary
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Version subtitle in red (e.g., "Version 2.3.6")
                Text(
                    text = "Version ${release.versionName}",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = CinemaRed
                )

                Spacer(modifier = Modifier.height(16.dp))

                // "What's new" label
                Text(
                    text = "What's new",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = TextMuted
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Scrollable Release Notes (parsed from GitHub Release Markdown)
                val parsedBlocks = remember(release.releaseTitle, release.changelog) {
                    parseReleaseNotesBlocks(release.releaseTitle, release.changelog)
                }
                val scrollState = rememberScrollState()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .verticalScroll(scrollState),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    parsedBlocks.forEach { block ->
                        when (block) {
                            is ReleaseNoteBlock.Heading -> {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = block.text,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = if (block.isPrimary) 17.sp else 15.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = TextPrimary
                                )
                            }
                            is ReleaseNoteBlock.Paragraph -> {
                                Text(
                                    text = formatInlineMarkdown(block.text),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontSize = 14.5.sp,
                                        lineHeight = 21.sp
                                    ),
                                    color = TextSecondary
                                )
                            }
                            is ReleaseNoteBlock.Bullet -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text(
                                        text = "•",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontSize = 15.sp,
                                            lineHeight = 21.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = TextSecondary,
                                        modifier = Modifier.padding(end = 10.dp)
                                    )
                                    Text(
                                        text = formatInlineMarkdown(block.text),
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontSize = 14.5.sp,
                                            lineHeight = 21.sp
                                        ),
                                        color = TextSecondary,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Download progress bar / completion / error status
                when (downloadState) {
                    is AppUpdateDownloadState.Downloading -> {
                        val animatedFraction by animateFloatAsState(
                            targetValue = (downloadState.progressPercent / 100f).coerceIn(0.03f, 1f),
                            animationSpec = tween(durationMillis = 180),
                            label = "update_download_progress"
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                                .background(UpdateProgressTrack)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(animatedFraction)
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(CinemaRed)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Downloading... ${downloadState.progressPercent}%",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                            color = TextMuted,
                            modifier = Modifier.testTag("update_download_percent_text")
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                    is AppUpdateDownloadState.Completed -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = CinemaEmerald,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Saved to ${downloadState.savedLocationLabel}",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                                color = CinemaEmerald
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                    is AppUpdateDownloadState.Error -> {
                        Text(
                            text = downloadState.message,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                            color = CinemaRed
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                    AppUpdateDownloadState.Idle -> Unit
                }

                // Bottom Action Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    when (downloadState) {
                        is AppUpdateDownloadState.Downloading -> {
                            Button(
                                onClick = {},
                                enabled = false,
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(
                                    disabledContainerColor = UpdateDisabledPill,
                                    disabledContentColor = TextPrimary
                                ),
                                contentPadding = PaddingValues(horizontal = 26.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .height(44.dp)
                                    .testTag("update_downloading_button")
                            ) {
                                Text(
                                    text = "Update",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        }
                        is AppUpdateDownloadState.Completed -> {
                            TextButton(
                                onClick = onLater,
                                modifier = Modifier.testTag("update_close_button")
                            ) {
                                Text(
                                    text = "Close",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = TextSecondary
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Button(
                                onClick = onOpenDownloads,
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CinemaRed,
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .height(44.dp)
                                    .testTag("update_open_downloads_button")
                            ) {
                                Text(
                                    text = "Open Downloads",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        }
                        else -> {
                            TextButton(
                                onClick = onSkip,
                                modifier = Modifier.testTag("update_skip_button")
                            ) {
                                Text(
                                    text = "Skip",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = TextMuted
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            TextButton(
                                onClick = onLater,
                                modifier = Modifier.testTag("update_later_button")
                            ) {
                                Text(
                                    text = "Later",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = TextSecondary
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    if (!release.apkDownloadUrl.isNullOrBlank()) {
                                        onUpdate()
                                    } else {
                                        onOpenReleasePage()
                                    }
                                },
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CinemaRed,
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .height(44.dp)
                                    .testTag("update_confirm_button")
                            ) {
                                Text(
                                    text = "Update",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private sealed interface ReleaseNoteBlock {
    data class Heading(val text: String, val isPrimary: Boolean) : ReleaseNoteBlock
    data class Paragraph(val text: String) : ReleaseNoteBlock
    data class Bullet(val text: String) : ReleaseNoteBlock
}

private fun parseReleaseNotesBlocks(
    releaseTitle: String,
    changelog: String
): List<ReleaseNoteBlock> {
    val blocks = mutableListOf<ReleaseNoteBlock>()
    val lines = changelog.replace("\r\n", "\n").split("\n")
    val firstNonBlank = lines.firstOrNull { it.isNotBlank() }?.trim().orEmpty()
    val firstHeadingText = firstNonBlank.trimStart('#', ' ')

    if (releaseTitle.isNotBlank() &&
        !firstHeadingText.equals(releaseTitle, ignoreCase = true)
    ) {
        blocks.add(ReleaseNoteBlock.Heading(releaseTitle, isPrimary = true))
    }

    var isFirstHeading = blocks.isEmpty()
    val paragraphBuffer = StringBuilder()

    fun flushParagraph() {
        val text = paragraphBuffer.toString().trim()
        if (text.isNotBlank()) {
            blocks.add(ReleaseNoteBlock.Paragraph(text))
        }
        paragraphBuffer.clear()
    }

    for (rawLine in lines) {
        val line = rawLine.trim()
        when {
            line.isBlank() -> flushParagraph()
            line.startsWith("#") -> {
                flushParagraph()
                val heading = line.trimStart('#').trim()
                if (heading.isNotBlank()) {
                    blocks.add(ReleaseNoteBlock.Heading(heading, isPrimary = isFirstHeading))
                    isFirstHeading = false
                }
            }
            line.startsWith("- ") || line.startsWith("* ") || line.startsWith("• ") -> {
                flushParagraph()
                val bulletText = line.substring(2).trim()
                if (bulletText.isNotBlank()) {
                    blocks.add(ReleaseNoteBlock.Bullet(bulletText))
                }
            }
            else -> {
                if (paragraphBuffer.isNotEmpty()) paragraphBuffer.append(' ')
                paragraphBuffer.append(line)
            }
        }
    }
    flushParagraph()

    if (blocks.isEmpty()) {
        blocks.add(ReleaseNoteBlock.Paragraph("Bug fixes, performance enhancements, and general stability improvements."))
    }
    return blocks
}

private fun formatInlineMarkdown(text: String): AnnotatedString {
    return buildAnnotatedString {
        var idx = 0
        while (idx < text.length) {
            val boldStart = text.indexOf("**", idx)
            if (boldStart == -1) {
                append(text.substring(idx).replace("`", ""))
                break
            }
            val boldEnd = text.indexOf("**", boldStart + 2)
            if (boldEnd == -1) {
                append(text.substring(idx).replace("`", ""))
                break
            }
            if (boldStart > idx) {
                append(text.substring(idx, boldStart).replace("`", ""))
            }
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = TextPrimary)) {
                append(text.substring(boldStart + 2, boldEnd).replace("`", ""))
            }
            idx = boldEnd + 2
        }
    }
}
