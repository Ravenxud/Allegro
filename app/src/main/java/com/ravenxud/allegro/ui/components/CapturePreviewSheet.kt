package com.ravenxud.allegro.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ravenxud.allegro.R
import com.ravenxud.allegro.ui.design.PillButton
import com.ravenxud.allegro.ui.theme.Shapes
import com.ravenxud.allegro.ui.theme.Spacing
import com.ravenxud.allegro.ui.theme.TypeScale
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 1.22.0-P1：**截图预览 Sheet**。
 *
 * 为什么不直接保存：`view.draw()` 可能抓到白屏/视频空白，
 * 先看一眼成本为零，还能顺手选「分享」而不是「保存」。
 */
@Composable
fun CapturePreviewSheet(
    bitmap: Bitmap?,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onCopy: () -> Unit,
) {
    MiuixSheet(
        visible = bitmap != null,
        onDismiss = onDismiss,
        title = stringResource(R.string.menu_capture),
        showClose = true,
        scrollable = false,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.page)) {
            bitmap?.let { bmp ->
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = stringResource(R.string.menu_capture),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp)
                        .clip(Shapes.Tile)
                        .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.05f)),
                )
            }
            Spacer(Modifier.height(Spacing.m))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                PillButton(
                    text = stringResource(R.string.capture_save_gallery),
                    primary = true,
                    onClick = onSave,
                    modifier = Modifier.weight(1f),
                )
                PillButton(
                    text = stringResource(R.string.capture_share),
                    primary = false,
                    onClick = onShare,
                    modifier = Modifier.weight(1f),
                )
                PillButton(
                    text = stringResource(R.string.capture_copy),
                    primary = false,
                    onClick = onCopy,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(Spacing.s))
            Text(
                text = stringResource(
                    R.string.capture_size_hint,
                    bitmap?.width ?: 0,
                    bitmap?.height ?: 0,
                ),
                fontSize = TypeScale.Micro,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(Spacing.m))
        }
    }
}
