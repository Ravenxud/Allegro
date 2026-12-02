package com.ravenxud.allegro.data.site

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SiteRulesBundleTest {

    private val bundle = SiteRulesBundle(
        exportedAt = 1000,
        sites = listOf(
            SiteSettings("bilibili.com", javaScript = false),
            SiteSettings("zhihu.com", images = false, desktopUa = true),
        ),
    )

    @Test
    fun `encode decode roundtrip`() {
        val decoded = SiteRulesBundle.decode(bundle.encode())
        assertEquals(bundle.sites, decoded?.sites)
        assertEquals(1000L, decoded?.exportedAt)
    }

    @Test
    fun `skips default entries and normalizes hosts`() {
        val text = """
            {"schema":1,"exportedAt":1,
             "sites":[{"host":"  A.Test ","js":true,"img":true,"ua":false},
                      {"host":"b.test","js":false}]}
        """.trimIndent()
        val decoded = SiteRulesBundle.decode(text)!!
        assertEquals(1, decoded.sites.size)          // 全默认的 A.Test 被丢弃
        assertEquals("b.test", decoded.sites.first().host)
    }

    /** 3.0：广告过滤已移除，旧备份里的 "adblock" 字段必须被**忽略**而不是导致解析失败。 */
    @Test
    fun `legacy backup with adblock field still decodes`() {
        val legacy = """
            {"schema":1,"exportedAt":1,
             "sites":[{"host":"b.test","js":false}],
             "adblock":["c.test"]}
        """.trimIndent()
        val decoded = SiteRulesBundle.decode(legacy)
        assertEquals(1, decoded?.sites?.size)
        assertEquals("b.test", decoded?.sites?.first()?.host)
    }

    @Test
    fun `rejects unknown schema and garbage`() {
        assertNull(SiteRulesBundle.decode("""{"schema":99}"""))
        assertNull(SiteRulesBundle.decode("not json"))
        assertNull(SiteRulesBundle.decode(""))
    }

    @Test
    fun `empty export is still valid json`() {
        val empty = SiteRulesBundle(exportedAt = 0, sites = emptyList())
        val decoded = SiteRulesBundle.decode(empty.encode())!!
        assertTrue(decoded.sites.isEmpty())
    }
}
