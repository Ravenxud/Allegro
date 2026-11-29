package com.ravenxud.allegro.ui.components

import com.ravenxud.allegro.ui.theme.IconSize
import com.ravenxud.allegro.ui.theme.AllegroIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ravenxud.allegro.ui.theme.Dimens
import com.ravenxud.allegro.ui.theme.Shapes
import com.ravenxud.allegro.ui.theme.TypeScale
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.theme.MiuixTheme


@Composable
fun GroupedCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(Shapes.Card)
            .background(MiuixTheme.colorScheme.surface)
            // 1.10.0：与设置页一致的 1dp 淡描边
            .border(1.dp, MiuixTheme.colorScheme.onSurface.copy(alpha = 0.07f), Shapes.Card)
            .padding(vertical = 2.dp),
        content = content,
    )
}

@Composable
fun GroupDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = Dimens.RowStart, end = Dimens.RowEnd)
            .size(width = 1.dp, height = 1.dp)
            .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
    )
}


/** 组标题（Luna 没有，但我们的一页式设置需要；保持 13sp 灰、贴左上）。 */
@Composable
fun SectionLabel(text: String) {
    Text(
        text = text,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 6.dp, top = 6.dp, bottom = 2.dp),
        fontSize = TypeScale.Secondary,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
    )
}

/** 圆形图标按钮（Luna 的返回 / 关闭 / 设置）。 */
@Composable
fun CircleIconButton(
    icon: ImageVector,
    onClick: () -> Unit,
    contentDescription: String? = null,
    size: androidx.compose.ui.unit.Dp = Dimens.CircleButton,
) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.92f))
            .pressScale()
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        // 1.21.5-P2-8：图标尺寸走令牌；contentDescription 由调用方传入（功能性图标必填）
    Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(IconSize.small))
    }
}

/** 胶囊按钮（Luna 的「隐身浏览」「N 个标签页」）。 */
@Composable
fun PillButton(
    label: String,
    onClick: () -> Unit,
    icon: ImageVector? = null,
) {
    Row(
        modifier = Modifier
            .heightIn(min = Dimens.PillHeight)
            .clip(Shapes.Capsule)
            .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.92f))
            .pressScale()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        icon?.let { Icon(it, contentDescription = null, modifier = Modifier.size(18.dp)) }
        Text(
            text = label,
            fontSize = TypeScale.Row,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MiuixTheme.colorScheme.onSurface,
        )
    }
}
