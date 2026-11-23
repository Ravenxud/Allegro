package com.ravenxud.allegro.ui.screens

import com.ravenxud.allegro.ui.theme.AllegroIcons
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ravenxud.allegro.R
import com.ravenxud.allegro.ui.glass.GlassSpec
import com.ravenxud.allegro.ui.components.CircleIconButton
import com.ravenxud.allegro.ui.design.AllegroTopBar
import com.ravenxud.allegro.ui.theme.Dimens
import com.ravenxud.allegro.ui.theme.TypeScale
import com.ravenxud.allegro.ui.glass.appGlass
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 二级页面统一外壳：MIUIX SmallTopAppBar + 返回 + 可选操作。
 *
 * 注意（0.34.2 结论）：这里**不做玻璃**。`Scaffold` 的 `topBar` 不覆盖内容，
 * 栏的后面什么都没有，`layerBackdrop` 捕获到的是空白 —— 模糊一块空白等于没效果。
 * 真玻璃需要"内容穿透到栏下"（页面列表改用 contentPadding 留出首项空间），属结构改造。
 */
@Composable
fun ScreenScaffold(
    title: String,
    onBack: () -> Unit,
    /** false 时退回旧 SmallTopAppBar（出问题可一处回退）。 */
    floating: Boolean = true,
    /**
     * true 时内容不再预留顶栏高度，改由页面自己在滚动内容里加 top padding。
     * 只有这样内容才会滚到栏下面，玻璃才采得到东西（否则栏下永远是纯底色）。
     */
    contentUnderBar: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (Modifier) -> Unit,
) {
    if (!floating) {
        Scaffold(
            topBar = {
                SmallTopAppBar(
                    title = title,
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(AllegroIcons.Back, stringResource(R.string.cd_back))
                        }
                    },
                    actions = actions,
                )
            },
        ) { padding ->
            content(Modifier.padding(padding))
        }
        return
    }

    // Luna 形态：内容从屏幕顶部开始（穿透到栏下），顶部只浮一条玻璃栏。
    // 注意 1：必须自己铺一层不透明底色 —— 二级页是叠在首页之上的浮层，
    //         少了这层就会透出下层（0.44 的回归 bug）。
    // 注意 2：layerBackdrop 必须写在 background 外层，底色才会被录进玻璃层。
    val backdrop = rememberLayerBackdrop()
    // 0.98.1：首帧不录制——二级页首次组合要付 LazyColumn 测量 + shader 首编译，
    // 再叠一次整页离屏录制（~10MB）会和"菜单退出"挤在同一帧 → 菜单进二级页几毫秒卡顿。
    // 延后两帧再开录制；这两帧顶栏用实色兜底（见 AllegroTopBar 的 null backdrop 分支）。
    var backdropEnabled by remember { mutableStateOf(false) }
    // 0.98.1：首帧时刻打点（与 nav-push 相减 = 推入到首帧的耗时）
    androidx.compose.runtime.LaunchedEffect(Unit) {
        com.ravenxud.allegro.util.DiagLog.log(
            "nav-frame",
            "$title at=${android.os.SystemClock.uptimeMillis()}",
        )
    }
    LaunchedEffect(Unit) {
        withFrameNanos { }   // 等首帧组合 + 测量完成
        withFrameNanos { }   // 再错开一帧，避开转场首帧
        backdropEnabled = true
        com.ravenxud.allegro.util.DiagLog.log("secondary-backdrop", "on")
    }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .then(if (backdropEnabled) Modifier.layerBackdrop(backdrop) else Modifier)
                .background(MiuixTheme.colorScheme.background),
        ) {
            content(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .then(if (contentUnderBar) Modifier else Modifier.padding(top = Dimens.TopBar)),
            )
        }

        AllegroTopBar(
            title = title,
            onBack = onBack,
            backdrop = if (backdropEnabled) backdrop else null,
            actions = actions,
        )
    }
}

@Composable
fun EmptyHint(text: String) {
    Box(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
    }
}
