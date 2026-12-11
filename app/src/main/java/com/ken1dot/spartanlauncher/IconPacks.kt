package com.ken1dot.spartanlauncher

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.util.concurrent.ConcurrentHashMap

internal data class IconPackInfo(val packageName: String, val label: String)

/** Standard ADW/Nova/GO style icon packs: appfilter.xml maps ComponentInfo{pkg/cls} to a drawable. */
internal object IconPacks {
    private const val PREFS = "spartan_icon_pack"
    private val intents = listOf(
        "org.adw.launcher.THEMES", "com.novalauncher.THEME", "com.gau.go.launcherex.theme",
        "com.teslacoilsw.launcher.THEME", "com.anddoes.launcher.THEME", "com.fede.launcher.THEME_ICONPACK",
        "com.dlto.atom.launcher.THEME", "ginlemon.smartlauncher.THEMES"
    )
    /** Empty = default icons. */
    var current by mutableStateOf("")
        private set
    var version by mutableStateOf(0)
        private set
    @Volatile private var filterFor = ""
    @Volatile private var filter: Map<String, String> = emptyMap()
    // First drawable per package: the old per-app scan of every mapping cost seconds.
    @Volatile private var filterByPackage: Map<String, String> = emptyMap()
    private val cache = ConcurrentHashMap<String, ImageBitmap>()
    private val missing = ConcurrentHashMap.newKeySet<String>()

    /** The pack icon already resolved for this activity, if the chosen pack has one. */
    fun resolved(packageName: String, activityName: String): ImageBitmap? =
        if (current.isEmpty() || version < 0) null else cache["$packageName/$activityName"]

    fun load(context: Context) {
        current = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("pack", "").orEmpty()
    }

    fun save(context: Context, pack: String) {
        if (pack == current) return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("pack", pack).apply()
        current = pack
        cache.clear(); missing.clear(); filterFor = ""; filter = emptyMap(); filterByPackage = emptyMap()
        // shortcut: disk icons only refresh when a pack is (re)chosen, not when the pack app updates.
        java.io.File(context.cacheDir, "pack-icons").deleteRecursively()
        version++
        runCatching { context.contentResolver.notifyChange(AccentColorProvider.ICON_PACK_URI, null) }
    }

    fun installed(context: Context): List<IconPackInfo> {
        val pm = context.packageManager
        return intents.flatMap { action ->
            runCatching { pm.queryIntentActivities(Intent(action), 0) }.getOrDefault(emptyList())
        }.mapNotNull { it.activityInfo?.applicationInfo }
            .distinctBy { it.packageName }
            .filter { it.packageName != context.packageName }
            .map { IconPackInfo(it.packageName, it.loadLabel(pm).toString()) }
            .sortedBy { it.label.lowercase() }
    }

    // One system lookup per process, not one per app (it was hundreds at cold start).
    @Volatile private var smsPackage: String? = null
    @Volatile private var smsLooked = false

    /** True for the messaging app, which always keeps its Spartan icon. */
    fun excluded(context: Context, packageName: String): Boolean {
        if (!smsLooked) {
            smsPackage = runCatching { android.provider.Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()
            smsLooked = true
        }
        val sms = smsPackage
        return packageName == sms || packageName.contains("messaging") || packageName.endsWith(".mms")
    }

    /** The pack's icon for an activity, or null to fall back to the app's own icon. */
    fun iconFor(context: Context, packageName: String, activityName: String): ImageBitmap? {
        val pack = current
        if (pack.isEmpty() || excluded(context, packageName)) return null
        val key = "$packageName/$activityName"
        cache[key]?.let { return it }
        if (key in missing) return null
        // Disk copy from an earlier start: resolving pack icons by name was most of the cold start.
        val diskFile = diskCacheFile(context, pack, key)
        val missFile = java.io.File(diskFile.path + ".miss")
        if (missFile.exists()) { missing += key; return null }
        runCatching { android.graphics.BitmapFactory.decodeFile(diskFile.absolutePath) }.getOrNull()?.let {
            val bmp = it.asImageBitmap()
            cache[key] = bmp
            return bmp
        }
        val res = runCatching { context.packageManager.getResourcesForApplication(pack) }
            .onFailure { android.util.Log.w("IconPack", "no resources for $pack", it) }.getOrNull() ?: return null
        val map = filterOf(context, pack, res)
        val name = map[key] ?: filterByPackage[packageName]
        val id = name?.let { res.getIdentifier(it, "drawable", pack) }?.takeIf { it != 0 }
        val bitmap = id?.let {
            runCatching { res.getDrawable(it, null).toBitmap(144, 144, Bitmap.Config.ARGB_8888) }.getOrNull()
        }
        if (bitmap == null) { missing += key; runCatching { missFile.createNewFile() }; return null }
        runCatching {
            java.io.FileOutputStream(diskFile).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        val bmp = bitmap.asImageBitmap()
        cache[key] = bmp
        return bmp
    }

    /** Keyed by pack too, so switching packs never shows the old pack's icon. */
    private fun diskCacheFile(context: Context, pack: String, key: String): java.io.File {
        val dir = java.io.File(context.cacheDir, "pack-icons").apply { mkdirs() }
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest("$pack|$key".toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
        return java.io.File(dir, "$digest.png")
    }

    /** Bitmap bridge for SpartanBar's recent-app switcher; null falls back to the app icon. */
    fun iconBitmap(context: Context, packageName: String, activityName: String): Bitmap? {
        val pack = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("pack", "").orEmpty()
        if (pack.isEmpty() || excluded(context, packageName)) return null
        val resources = runCatching { context.packageManager.getResourcesForApplication(pack) }.getOrNull()
            ?: return null
        val map = filterOf(context, pack, resources)
        val name = map["$packageName/$activityName"] ?: filterByPackage[packageName]
        val id = name?.let { resources.getIdentifier(it, "drawable", pack) }?.takeIf { it != 0 }
            ?: return null
        return runCatching {
            resources.getDrawable(id, null).toBitmap(144, 144, Bitmap.Config.ARGB_8888)
        }.getOrNull()
    }

    @Synchronized
    private fun filterOf(context: Context, pack: String, res: android.content.res.Resources): Map<String, String> {
        if (filterFor == pack) return filter
        val map = HashMap<String, String>()
        val byPackage = HashMap<String, String>()
        val parser: XmlPullParser? = runCatching {
            val p = XmlPullParserFactory.newInstance().newPullParser()
            p.setInput(res.assets.open("appfilter.xml"), "UTF-8"); p
        }.getOrNull() ?: res.getIdentifier("appfilter", "xml", pack).takeIf { it != 0 }?.let { res.getXml(it) }
        runCatching {
            parser?.let { p ->
                while (p.next() != XmlPullParser.END_DOCUMENT) {
                    if (p.eventType != XmlPullParser.START_TAG || p.name != "item") continue
                    val comp = p.getAttributeValue(null, "component") ?: continue
                    val drawable = p.getAttributeValue(null, "drawable") ?: continue
                    val inner = comp.substringAfter("ComponentInfo{", "").substringBefore("}")
                    if (inner.isEmpty()) continue
                    val pkg = inner.substringBefore("/")
                    var cls = inner.substringAfter("/", "")
                    if (cls.startsWith(".")) cls = pkg + cls
                    map.putIfAbsent("$pkg/$cls", drawable)
                    byPackage.putIfAbsent(pkg, drawable)
                }
            }
        }
        android.util.Log.d("IconPack", "parsed $pack: ${map.size} mappings")
        filterByPackage = byPackage
        filterFor = pack; filter = map
        return map
    }
}
