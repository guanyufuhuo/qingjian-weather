package com.qingjian.weather

import com.qingjian.weather.update.AppUpdater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {
    @Test
    fun 版本号解析支持v前缀与预发布后缀() {
        assertEquals(listOf(1, 0, 1), AppUpdater.parseVersion("v1.0.1"))
        assertEquals(listOf(1, 2), AppUpdater.parseVersion("1.2"))
        assertEquals(listOf(2, 0, 0), AppUpdater.parseVersion("V2.0.0-beta1"))
    }

    @Test
    fun 版本号比较正确判断是否可更新() {
        assertTrue(AppUpdater.isNewer("v1.0.1", "1.0.0"))
        assertTrue(AppUpdater.isNewer("v1.1.0", "1.0.9"))
        assertTrue(AppUpdater.isNewer("v2.0", "1.9.9"))
        assertFalse(AppUpdater.isNewer("v1.0.0", "1.0.0"))
        assertFalse(AppUpdater.isNewer("v1.0.0", "1.0.1"))
        assertFalse(AppUpdater.isNewer("", "1.0.0"))
    }

    @Test
    fun 解析GitHub最新Release并挑选APK资源() {
        val json = """
            {
              "tag_name": "v1.0.1",
              "name": "晴见天气 v1.0.1",
              "body": "支持自动检查更新",
              "prerelease": false,
              "assets": [
                {"name": "README.txt", "size": 120, "browser_download_url": "https://example.com/readme.txt"},
                {"name": "qingjian-weather-debug.apk", "size": 18900590, "browser_download_url": "https://github.com/example/apk"}
              ]
            }
        """.trimIndent()
        val info = AppUpdater.parseRelease(json, "1.0.0")
        assertNotNull(info)
        assertEquals("v1.0.1", info!!.version)
        assertEquals(18900590L, info.sizeBytes)
        assertEquals("https://github.com/example/apk", info.downloadUrl)
        assertEquals("支持自动检查更新", info.notes)
    }

    @Test
    fun 已是最新版本时返回空() {
        val json = """{"tag_name":"v1.0.1","assets":[{"name":"app.apk","browser_download_url":"https://example.com/app.apk"}]}"""
        assertNull(AppUpdater.parseRelease(json, "1.0.1"))
        assertNull(AppUpdater.parseRelease(json, "1.0.2"))
    }

    @Test
    fun 最新版本缺少APK时给出明确提示() {
        val json = """{"tag_name":"v1.0.2","assets":[{"name":"notes.md","browser_download_url":"https://example.com/notes.md"}]}"""
        val err = runCatching { AppUpdater.parseRelease(json, "1.0.0") }.exceptionOrNull()
        assertNotNull(err)
        assertTrue(err!!.message!!.contains("APK"))
    }
}
