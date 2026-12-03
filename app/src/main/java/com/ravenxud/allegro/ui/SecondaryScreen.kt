package com.ravenxud.allegro.ui

/** 二级页面（非浏览主界面）。 */
enum class SecondaryScreen {
    BROWSER, ABOUT, BOOKMARKS, HISTORY, DOWNLOADS, SETTINGS, OFFLINE, READER, USERSCRIPTS, PRIVACY, SITE, SYNC, SITE_RULES, GROUPS, SHADER_SMOKE, LICENSES, NAV_PILOT, READING_LIST, AI_SETTINGS, AI_RESULT,
    // 2.0 设置三级页面：一级=分类列表，二级=分类详情
    SETTINGS_APPEARANCE,   // 外观与主题
    SETTINGS_DISPLAY,      // 显示与动效
    SETTINGS_SEARCH,       // 搜索引擎
    SETTINGS_BROWSING,     // 浏览体验
    SETTINGS_PRIVACY,      // 隐私与拦截
    SETTINGS_SITE,         // 站点与权限
    SETTINGS_DATA,         // 数据与同步
    SETTINGS_ADVANCED,     // 工具与关于
}
