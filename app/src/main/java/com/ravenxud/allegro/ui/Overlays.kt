package com.ravenxud.allegro.ui

import com.ravenxud.allegro.ui.theme.AllegroIcons
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ravenxud.allegro.R
import com.ravenxud.allegro.action.ActionRegistry
import com.ravenxud.allegro.action.toActionContext
import com.ravenxud.allegro.action.toGroup
import com.ravenxud.allegro.browser.BrowserController
import com.ravenxud.allegro.browser.BrowserState
import com.ravenxud.allegro.browser.MenuRequest
import com.ravenxud.allegro.browser.TabState
import com.ravenxud.allegro.data.model.ThemeMode
import com.ravenxud.allegro.ui.components.MiuixSheet
import com.ravenxud.allegro.ui.components.SheetCircleButton
import com.ravenxud.allegro.ui.components.SheetPagedGrid
import com.ravenxud.allegro.ui.components.MiuixSheetDialog
import com.ravenxud.allegro.ui.components.SheetItem
import com.ravenxud.allegro.ui.components.SheetRow
import com.ravenxud.allegro.ui.components.SheetSection
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Blocklist
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Edit
import top.yukonga.miuix.kmp.icon.extended.Hide
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Download
import top.yukonga.miuix.kmp.icon.extended.Favorites
import top.yukonga.miuix.kmp.icon.extended.Folder
import top.yukonga.miuix.kmp.icon.extended.GridView
import top.yukonga.miuix.kmp.icon.extended.Recent
import top.yukonga.miuix.kmp.icon.extended.ListView
import top.yukonga.miuix.kmp.icon.extended.Background
import top.yukonga.miuix.kmp.icon.extended.Home
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Share
import top.yukonga.miuix.kmp.icon.extended.Play
import top.yukonga.miuix.kmp.icon.extended.Search
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.icon.extended.Theme

/** 长按链接/图片的菜单（与主菜单同一套 Sheet）。 */
@Composable
fun ContextMenu(
    visibleState: MutableTransitionState<Boolean>,
    request: MenuRequest,
    controller: BrowserController,
    onDismiss: () -> Unit,
    backdrop: com.kyant.backdrop.Backdrop? = null,
    snapshot: android.graphics.Bitmap? = null,
) {
    MiuixSheet(
        state = visibleState,
        onDismiss = onDismiss,
        title = request.url,
        backdrop = backdrop,
        snapshot = snapshot,
    ) {
        val context = request.toActionContext(controller)
        ActionRegistry.forGroup(request.toGroup(), context).forEach { action ->
            SheetRow(
                icon = action.icon,
                title = stringResource(action.titleRes),
                onClick = {
                    action.execute(context)
                    onDismiss()
                },
            )
        }
    }
}

/** 主菜单：分组 Sheet。 */
@Composable
fun AppMenu(
    visibleState: MutableTransitionState<Boolean>,
    themeMode: ThemeMode,
    pageDark: Boolean,
    onHome: () -> Unit,
    onBookmark: () -> Unit,
    onNavigate: (SecondaryScreen) -> Unit,
    onCycleTheme: () -> Unit,
    onTogglePageDark: () -> Unit,
    onReader: () -> Unit,
    onReadAloud: () -> Unit,
    onSaveOffline: () -> Unit,
    onSharePage: () -> Unit,
    // 1.22.0：新增功能入口
    onPrint: () -> Unit = {},
    onCapture: () -> Unit = {},
    onFindInPage: () -> Unit = {},
    onAiSummary: () -> Unit = {},
    onAiTranslate: () -> Unit = {},
    onSaveToReadingList: () -> Unit = {},
    onAddToHome: () -> Unit = {},
    onOfflinePages: () -> Unit,
    onUserScripts: () -> Unit,
    onPrivacyReport: () -> Unit,
    onPickElement: () -> Unit,
    onSiteSettings: () -> Unit,
    onTabGroups: () -> Unit,
    backdrop: com.kyant.backdrop.Backdrop? = null,
    snapshot: android.graphics.Bitmap? = null,
    /** 0.99.2：菜单项跳页时瞬时退场（无下滑动画）。 */
    instantDismiss: Boolean = false,
    desktopSite: Boolean,
    onToggleDesktopSite: () -> Unit,
    adBlockPaused: Boolean,
    onToggleAdBlockSite: () -> Unit,
    onDismiss: () -> Unit,
    /** 网页场景：走独立 Dialog 窗口 + 系统跨窗口模糊（唯一能真模糊网页的路径）。 */
    useDialogWindow: Boolean = false,
    /** 网页滚动位移（px）：玻璃平移，零延迟跟手。 */
    scrollOffsetPx: () -> Int = { 0 },
) {
    val barActions: @Composable RowScope.() -> Unit = {
        SheetCircleButton(
            AllegroIcons.Settings,
            onClick = { onNavigate(SecondaryScreen.SETTINGS) },
            contentDescription = stringResource(R.string.screen_settings),
        )
    }
    val body: @Composable ColumnScope.() -> Unit = {
        val surface = MiuixTheme.colorScheme.surface
        val primary = MiuixTheme.colorScheme.primary.copy(alpha = 0.08f)
        Box(
            Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawRect(
                        brush = Brush.verticalGradient(
                            listOf(primary, Color.Transparent),
                            startY = 0f,
                            endY = 120.dp.toPx()
                        )
                    )
                    drawLine(
                        color = surface.copy(alpha = 0.35f),
                        start = androidx.compose.ui.geometry.Offset(24.dp.toPx(), 0f),
                        end = androidx.compose.ui.geometry.Offset(size.width - 24.dp.toPx(), 0f),
                        strokeWidth = 1.dp.toPx()
                    )
                }
        ) {
        Column {
        SheetPagedGrid(
            listOf(
                // ---- 第 1 页：对当前页做的事 ----
                SheetItem(AllegroIcons.Search, stringResource(R.string.menu_reader), onClick = onReader),
                SheetItem(AllegroIcons.Play, stringResource(R.string.menu_read_aloud), onClick = onReadAloud),
                SheetItem(AllegroIcons.Search, stringResource(R.string.menu_find_in_page), onClick = onFindInPage),
                SheetItem(AllegroIcons.Background, stringResource(R.string.menu_capture), onClick = onCapture),
                SheetItem(AllegroIcons.Share, stringResource(R.string.menu_share_page), onClick = onSharePage),
                SheetItem(AllegroIcons.Theme, stringResource(R.string.menu_print_page), onClick = onPrint),
                SheetItem(AllegroIcons.Favorites, stringResource(R.string.menu_ai_summary), onClick = onAiSummary),
                SheetItem(AllegroIcons.Copy, stringResource(R.string.menu_ai_translate), onClick = onAiTranslate),
                SheetItem(AllegroIcons.Download, stringResource(R.string.menu_save_offline), onClick = onSaveOffline),
                SheetItem(AllegroIcons.ListView, stringResource(R.string.menu_save_reading), onClick = onSaveToReadingList),
                SheetItem(AllegroIcons.Home, stringResource(R.string.menu_add_home), onClick = onAddToHome),
                SheetItem(AllegroIcons.Settings, stringResource(R.string.menu_site_settings), onClick = onSiteSettings),
                SheetItem(AllegroIcons.Blocklist, stringResource(R.string.menu_privacy_report), onClick = onPrivacyReport),
                // ---- 第 2 页：去别处 ----
                SheetItem(AllegroIcons.Hide, stringResource(R.string.menu_pick_element), onClick = onPickElement),
                SheetItem(AllegroIcons.Home, stringResource(R.string.menu_home), onClick = onHome),
                SheetItem(AllegroIcons.Favorites, stringResource(R.string.app_menu_bookmark), onClick = onBookmark),
                SheetItem(AllegroIcons.ListView, stringResource(R.string.screen_bookmarks)) {
                    onNavigate(SecondaryScreen.BOOKMARKS)
                },
                SheetItem(AllegroIcons.Recent, stringResource(R.string.screen_history)) {
                    onNavigate(SecondaryScreen.HISTORY)
                },
                SheetItem(AllegroIcons.Download, stringResource(R.string.screen_downloads)) {
                    onNavigate(SecondaryScreen.DOWNLOADS)
                },
                SheetItem(AllegroIcons.Theme, stringResource(R.string.settings_theme), active = true, onClick = onCycleTheme),
                // ---- 第 3 页：开关 ----
                SheetItem(
                    AllegroIcons.Theme,
                    stringResource(R.string.menu_desktop_site),
                    active = desktopSite,
                    onClick = onToggleDesktopSite,
                ),
                SheetItem(
                    AllegroIcons.Blocklist,
                    stringResource(R.string.menu_adblock_site),
                    active = !adBlockPaused,
                    onClick = onToggleAdBlockSite,
                ),
                SheetItem(
                    AllegroIcons.Background,
                    stringResource(R.string.menu_page_dark),
                    active = pageDark,
                    onClick = onTogglePageDark,
                ),
            ),
        )
        // 底栏浮在页面之上，面板底部要留出它的高度，否则最后一行被盖住
        Spacer(Modifier.height(104.dp))
        }
        }
    }

    if (useDialogWindow) {
        MiuixSheetDialog(
            visible = visibleState.targetState,
            onDismiss = onDismiss,
            showClose = true,
            scrollable = false,
            actions = barActions,
            content = body,
        )
    } else {
        MiuixSheet(
            state = visibleState,
            onDismiss = onDismiss,
            backdrop = backdrop,
            snapshot = snapshot,
            instantDismiss = instantDismiss,
            showClose = true,
            scrollable = false,
            scrollOffsetPx = scrollOffsetPx,
            actions = barActions,
            content = body,
        )
    }
}

private fun themeLabelRes(mode: ThemeMode): Int = when (mode) {
    ThemeMode.LIGHT -> R.string.settings_theme_light
    ThemeMode.DARK -> R.string.settings_theme_dark
    ThemeMode.SYSTEM -> R.string.settings_theme_system
    ThemeMode.AUTO -> R.string.settings_theme_auto
}
