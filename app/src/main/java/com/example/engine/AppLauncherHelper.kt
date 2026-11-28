package com.example.engine

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build

data class InstalledAppInfo(
    val label: String,
    val packageName: String
)

class AppLauncherHelper(private val context: Context) {

    fun getInstalledLauncherApps(): List<InstalledAppInfo> {
        val pm = context.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(launcherIntent, 0)
        }
        return resolveInfos.mapNotNull { info ->
            val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
            val label = info.loadLabel(pm)?.toString()?.trim().orEmpty()
            if (label.isEmpty() || pkg == context.packageName) null
            else InstalledAppInfo(label = label, packageName = pkg)
        }.distinctBy { it.packageName }
    }

    fun findBestMatchingApp(spokenName: String): InstalledAppInfo? {
        val normalizedQuery = normalize(spokenName)
        if (normalizedQuery.isBlank()) return null

        val apps = getInstalledLauncherApps()
        // 1. Exact label match
        apps.firstOrNull { normalize(it.label) == normalizedQuery }?.let { return it }

        // 2. Starts-with match
        apps.firstOrNull { normalize(it.label).startsWith(normalizedQuery) }?.let { return it }

        // 3. Contains match
        apps.firstOrNull {
            normalize(it.label).contains(normalizedQuery) ||
                normalizedQuery.contains(normalize(it.label))
        }?.let { return it }

        // 4. Token overlap / package segment match
        val queryTokens = normalizedQuery.split(" ").filter { it.length >= 2 }
        return apps.maxByOrNull { app ->
            val labelTokens = normalize(app.label).split(" ")
            val pkgTokens = app.packageName.lowercase().split(".")
            val labelScore = queryTokens.count { q -> labelTokens.any { it.contains(q) } } * 3
            val pkgScore = queryTokens.count { q -> pkgTokens.any { it.contains(q) } }
            labelScore + pkgScore
        }?.takeIf { app ->
            val l = normalize(app.label)
            queryTokens.any { l.contains(it) || app.packageName.lowercase().contains(it) }
        }
    }

    fun openApp(packageName: String): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ?: return false
        return runCatching {
            context.startActivity(launchIntent)
            true
        }.getOrDefault(false)
    }

    fun searchWeb(query: String): Boolean {
        val webSearchIntent = Intent(Intent.ACTION_WEB_SEARCH).apply {
            putExtra(SearchManager.QUERY, query)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launched = runCatching {
            context.startActivity(webSearchIntent)
            true
        }.getOrDefault(false)
        if (launched) return true

        val browserIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.google.com/search?q=${Uri.encode(query)}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(browserIntent)
            true
        }.getOrDefault(false)
    }

    fun searchYouTube(query: String): Boolean {
        val ytAppIntent = Intent(Intent.ACTION_SEARCH).apply {
            setPackage("com.google.android.youtube")
            putExtra("query", query)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launchedApp = runCatching {
            context.startActivity(ytAppIntent)
            true
        }.getOrDefault(false)
        if (launchedApp) return true

        val webYtIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(query)}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(webYtIntent)
            true
        }.getOrDefault(false)
    }

    fun openPlayStoreSearch(appName: String): Boolean {
        val marketIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("market://search?q=${Uri.encode(appName)}&c=apps")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val launchedMarket = runCatching {
            context.startActivity(marketIntent)
            true
        }.getOrDefault(false)
        if (launchedMarket) return true

        val webPlayIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://play.google.com/store/search?q=${Uri.encode(appName)}&c=apps")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(webPlayIntent)
            true
        }.getOrDefault(false)
    }

    private fun normalize(text: String): String {
        return text.lowercase()
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
