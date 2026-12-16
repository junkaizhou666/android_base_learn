package com.example.myapplication

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.widget.Toast
import androidx.annotation.StringRes
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

// 搜索接口提供的链接只允许交给系统打开 HTTP(S) 网页。
internal fun articleWebUrl(value: String?): HttpUrl? {
    val text = value?.trim() ?: return null
    if (!text.startsWith("https://", true) && !text.startsWith("http://", true)) return null
    if (text.substringAfter("://").startsWith('/') || '\\' in text) return null
    return text.toHttpUrlOrNull()?.takeIf { it.username.isEmpty() && it.password.isEmpty() }
}

internal fun articleViewIntent(url: HttpUrl): Intent =
    Intent(Intent.ACTION_VIEW, Uri.parse(url.toString())).addCategory(Intent.CATEGORY_BROWSABLE)

internal fun openOriginalArticle(context: Context, url: HttpUrl) {
    val manager = context.getSystemService(ConnectivityManager::class.java)
    val network = manager?.getNetworkCapabilities(manager.activeNetwork)
    val online = network?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    val error = tryOpenArticle(online) { context.startActivity(articleViewIntent(url)) }
    if (error != null) {
        Toast.makeText(context, error, Toast.LENGTH_SHORT).show()
    }
}

// 点击时判断网络，恢复连接后可直接再点。成功时无需提示。
@StringRes
internal fun tryOpenArticle(online: Boolean, launch: () -> Unit): Int? {
    if (!online) return R.string.article_offline
    return try {
        launch()
        null
    } catch (_: ActivityNotFoundException) {
        R.string.article_no_browser
    } catch (_: SecurityException) {
        R.string.article_open_failed
    }
}
