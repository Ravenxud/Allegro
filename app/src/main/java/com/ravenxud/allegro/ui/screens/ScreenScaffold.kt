package com.ravenxud.allegro.ui.screens

import com.ravenxud.allegro.ui.theme.Motion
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
import androidx.compose.ui.graphics.graphicsLayer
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
    // 0.99.1：**二级页统一不录制玻璃**（与设置页 0.99.0 同一结论）。
    //
    // 0.98.1 的"延后两帧录制"只是把整页离屏录制（~10MB）从首帧挪到第 3 帧——
    // 录制只要发生就会顿一下，用户感知不变。而 14 个二级页都是长列表 + 大面积正文，
    // ANIMATION_RULES 明确要求这类页面用实色 surface，玻璃只服务悬浮 chrome 与首页卡。
    //
    // 因此这里彻底不录制：顶栏实色 + 栏下渐隐（AllegroTopBar 的 null backdrop 分支）。
    // 代价是没有折射玻璃，收益是**零录制成本、转场不顿、滚动不卡**。
    androidx.compose.runtime.LaunchedEffect(Unit) {
        com.ravenxud.allegro.util.DiagLog.log(
            "nav-frame",
            "$title at=${android.os.SystemClock.uptimeMillis()}",
        )
    }
    // 1.3.3：页面内容入场——淡入 + 上浮 12dp。
    //
    // 为什么不做真正的"共享元素"（书签卡飞进详情）：miuix-nav 不暴露
    // AnimatedVisibilityScope，而 Compose 的 sharedElement/sharedBounds 强制要求它，
    // 跨页共享元素在当前导航库上无法实现（详见 docs/reviews/UI_UNIFICATION_RESEARCH.md）。
    // 这里退一步给"整页内容入场"：14 个二级页统一受益，零导航改动、零风险。
    val context = androidx.compose.ui.platform.LocalContext.current
    val reduceMotion = com.ravenxud.allegro.ui.theme.Motion.reduceMotion(context)
    var entered by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        androidx.compose.runtime.withFrameNanos { }   // 等首帧，避免和转场抢
        entered = true
    }
    val enter by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = if (reduceMotion) {
            androidx.compose.animation.core.tween(0)
        } else {
            androidx.compose.animation.core.tween(
                durationMillis = Motion.Duration.Screen,
                easing = androidx.compose.animation.core.FastOutSlowInEasing,
            )
        },
        label = "pageEnter",
    )
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(MiuixTheme.colorScheme.background),
        ) {
            // 只对内容做透明度/位移；底色保持立即不透明，避免"透出下层"（0.44 的回归）
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = enter
                        translationY = (1f - enter) * 12.dp.toPx()
                    },
            ) {
                content(
                    Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .then(if (contentUnderBar) Modifier else Modifier.padding(top = Dimens.TopBar)),
                )
            }
        }

        AllegroTopBar(
            title = title,
            onBack = onBack,
            // 0.99.1：不传 backdrop → 实色顶栏（无录制、无卡顿）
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
