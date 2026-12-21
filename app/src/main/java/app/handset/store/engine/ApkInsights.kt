package app.handset.store.engine

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import android.os.Build
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.Locale
import java.util.zip.ZipFile

/**
 * Handset offline APK analyzer for inspect sheets: native ABIs, 16 KB ELF alignment,
 * framework fingerprinting, embedded tracker packages, permissions, and signer SHA-256.
 */
object ApkInsights {

    const val PAGE_16K = 16_384L
    val ABI64 = setOf("arm64-v8a", "x86_64")

    data class Lib(
        val name: String,
        val abi: String,
        val size: Long,
        val align: Long?,
        val known: String?,
    )

    data class Perm(
        val name: String,
        val dangerous: Boolean,
        val isNew: Boolean,
    )

    data class Component(
        val kind: String,
        val total: Int,
        val exported: Int,
    )

    data class Report(
        val packageName: String,
        val versionName: String,
        val frameworks: List<String>,
        val abis: List<String>,
        val runsHere: Boolean,
        val libs: List<Lib>,
        val pageReady: Boolean?,
        val trackers: List<Pair<String, String>>,
        val dexCount: Int,
        val classCount: Int,
        val sizes: List<Pair<String, Long>>,
        val minSdk: Int,
        val targetSdk: Int,
        val compileSdk: Int,
        val perms: List<Perm>,
        val components: List<Component>,
        val signer: String?,
        val debugSigned: Boolean,
        val debuggable: Boolean,
        val testOnly: Boolean,
    ) {
        val newPerms: List<Perm> get() = perms.filter { it.isNew }
        val unaligned: List<Lib> get() = libs.filter { it.abi in ABI64 && it.align != null && it.align < PAGE_16K }
    }

    private val libraryLabels = linkedMapOf(
        "libflutter" to "Flutter engine",
        "libapp.so" to "Flutter app code",
        "libhermes" to "Hermes JS engine",
        "libjsc" to "JavaScriptCore",
        "libreactnative" to "React Native",
        "libunity" to "Unity engine",
        "libil2cpp" to "Unity IL2CPP",
        "libmonodroid" to ".NET runtime",
        "libc++_shared" to "C++ stdlib",
        "libsqlcipher" to "SQLCipher",
        "libsqlite" to "SQLite",
        "librealm" to "Realm DB",
        "libmmkv" to "MMKV",
        "libtensorflowlite" to "TensorFlow Lite",
        "libonnxruntime" to "ONNX Runtime",
        "libopencv" to "OpenCV",
        "libavcodec" to "FFmpeg",
        "libavformat" to "FFmpeg",
        "libffmpeg" to "FFmpeg",
        "libvlc" to "VLC media engine",
        "libmpv" to "mpv player",
        "libsentry" to "Sentry",
        "libcrashlytics" to "Crashlytics",
        "libconscrypt" to "Conscrypt TLS",
        "libcronet" to "Cronet",
        "libssl" to "OpenSSL",
        "libcrypto" to "OpenSSL",
        "libwebp" to "WebP",
        "libaria2" to "aria2",
        "libtor" to "Tor",
        "libwg-go" to "WireGuard",
        "libsodium" to "libsodium",
        "libzstd" to "Zstandard",
        "libsurface_util_jni" to "CameraX",
        "libmlkit" to "ML Kit",
        "libmain" to "Native entry point",
    )

    private data class TrackerRule(
        val prefix: String,
        val displayName: String,
        val kind: String,
    )

    private val trackerRules = listOf(
        TrackerRule("com/google/firebase/analytics", "Google Firebase Analytics", "Analytics"),
        TrackerRule("com/google/android/gms/analytics", "Google Analytics", "Analytics"),
        TrackerRule("com/google/android/gms/tagmanager", "Google Tag Manager", "Analytics"),
        TrackerRule("com/google/firebase/crashlytics", "Firebase Crashlytics", "Crash reporting"),
        TrackerRule("com/crashlytics", "Firebase Crashlytics", "Crash reporting"),
        TrackerRule("com/google/firebase/perf", "Firebase Performance", "Profiling"),
        TrackerRule("com/google/android/gms/ads", "Google AdMob", "Ads"),
        TrackerRule("com/facebook/appevents", "Facebook Analytics", "Analytics"),
        TrackerRule("com/facebook/ads", "Facebook Audience Network", "Ads"),
        TrackerRule("com/appsflyer", "AppsFlyer", "Attribution"),
        TrackerRule("com/adjust/sdk", "Adjust", "Attribution"),
        TrackerRule("io/branch", "Branch", "Attribution"),
        TrackerRule("com/kochava", "Kochava", "Attribution"),
        TrackerRule("com/amplitude", "Amplitude", "Analytics"),
        TrackerRule("com/mixpanel", "Mixpanel", "Analytics"),
        TrackerRule("com/segment/analytics", "Segment", "Analytics"),
        TrackerRule("com/flurry", "Flurry", "Analytics"),
        TrackerRule("io/sentry", "Sentry", "Crash reporting"),
        TrackerRule("com/bugsnag", "Bugsnag", "Crash reporting"),
        TrackerRule("com/instabug", "Instabug", "Crash reporting"),
        TrackerRule("com/microsoft/appcenter", "Microsoft App Center", "Analytics"),
        TrackerRule("com/microsoft/clarity", "Microsoft Clarity", "Profiling"),
        TrackerRule("com/newrelic", "New Relic", "Profiling"),
        TrackerRule("com/datadog", "Datadog", "Profiling"),
        TrackerRule("com/onesignal", "OneSignal", "Notifications"),
        TrackerRule("com/clevertap", "CleverTap", "Profiling"),
        TrackerRule("com/braze", "Braze", "Profiling"),
        TrackerRule("com/applovin", "AppLovin", "Ads"),
        TrackerRule("com/unity3d/ads", "Unity Ads", "Ads"),
        TrackerRule("com/ironsource", "ironSource", "Ads"),
        TrackerRule("com/vungle", "Vungle", "Ads"),
        TrackerRule("com/bytedance/sdk/openadsdk", "Pangle", "Ads"),
        TrackerRule("com/yandex/metrica", "Yandex AppMetrica", "Analytics"),
        TrackerRule("org/matomo", "Matomo", "Analytics"),
        TrackerRule("com/posthog", "PostHog", "Analytics"),
        TrackerRule("io/heap", "Heap", "Analytics"),
    )

    private val flaggedPermissions = setOf(
        "android.permission.SYSTEM_ALERT_WINDOW",
        "android.permission.MANAGE_EXTERNAL_STORAGE",
        "android.permission.REQUEST_INSTALL_PACKAGES",
        "android.permission.QUERY_ALL_PACKAGES",
        "android.permission.PACKAGE_USAGE_STATS",
        "android.permission.WRITE_SETTINGS",
        "android.permission.BIND_DEVICE_ADMIN",
        "android.permission.REQUEST_DELETE_PACKAGES",
        "android.permission.SCHEDULE_EXACT_ALARM",
        "android.permission.USE_FULL_SCREEN_INTENT",
    )

    private val dexFileRegex = Regex("""classes\d*\.dex""")
    private const val MAX_DEX_BYTES = 96L * 1024L * 1024L

    fun knownLib(name: String): String? =
        libraryLabels.entries.firstOrNull { name.startsWith(it.key) }?.value

    fun trackers(packages: Set<String>): List<Pair<String, String>> =
        trackerRules
            .filter { rule -> packages.any { pkg -> pkg == rule.prefix || pkg.startsWith("${rule.prefix}/") } }
            .map { it.displayName to it.kind }
            .distinct()

    fun frameworks(entries: Collection<String>, packages: Set<String>): List<String> {
        val nativeFiles = entries.filter { it.startsWith("lib/") }.mapTo(HashSet()) { it.substringAfterLast('/') }
        fun hasLib(vararg names: String) = names.any { it in nativeFiles }
        fun hasPrefix(prefix: String) = entries.any { it.startsWith(prefix) }
        fun hasPkg(prefix: String) = packages.any { it == prefix || it.startsWith("$prefix/") }

        return buildList {
            if (hasLib("libflutter.so") || hasPrefix("assets/flutter_assets/")) add("Flutter")
            if (hasLib("libreactnativejni.so", "libreactnative.so") || hasPrefix("assets/index.android.bundle")) {
                add(if (hasLib("libhermes.so")) "React Native (Hermes)" else "React Native")
            }
            if (hasLib("libunity.so")) add(if (hasLib("libil2cpp.so")) "Unity (IL2CPP)" else "Unity")
            if (hasLib("libUE4.so", "libUnreal.so")) add("Unreal Engine")
            if (hasLib("libgodot_android.so")) add("Godot")
            if (hasLib("libcocos2dcpp.so", "libcocos2djs.so", "libcocos.so")) add("Cocos")
            if (hasLib("libgdx.so")) add("libGDX")
            if (hasLib("libmonodroid.so", "libmonosgen-2.0.so") || hasPrefix("assemblies/")) add(".NET MAUI / Xamarin")
            if (nativeFiles.any { it.startsWith("libQt5Core") || it.startsWith("libQt6Core") }) add("Qt")
            if (hasLib("libNativeScript.so")) add("NativeScript")
            if (hasPrefix("assets/capacitor.config.json")) add("Capacitor") else if (hasPrefix("assets/www/cordova.js")) add("Cordova")
            if (nativeFiles.any { it.startsWith("libpython3") }) add("Python")
            if (hasLib("libgojni.so")) add("Go")
            if (hasPkg("androidx/compose/runtime") || hasPrefix("META-INF/androidx.compose.runtime_runtime.version")) add("Jetpack Compose")
            if (hasPkg("kotlin") || hasPrefix("kotlin/kotlin.kotlin_builtins")) add("Kotlin")
        }
    }

    fun elfLoadAlign(headerBytes: ByteArray): Long? = runCatching {
        if (headerBytes.size < 52) return null
        if (headerBytes[0] != 0x7F.toByte() ||
            headerBytes[1] != 'E'.code.toByte() ||
            headerBytes[2] != 'L'.code.toByte() ||
            headerBytes[3] != 'F'.code.toByte()
        ) {
            return null
        }

        val is64Bit = headerBytes[4] == 2.toByte()
        val byteOrder = if (headerBytes[5] == 1.toByte()) ByteOrder.LITTLE_ENDIAN else ByteOrder.BIG_ENDIAN
        val buf = ByteBuffer.wrap(headerBytes).order(byteOrder)

        val phOffset = (if (is64Bit) buf.getLong(0x20) else buf.getInt(0x1C).toLong() and 0xFFFFFFFFL).toInt()
        val entrySize = (if (is64Bit) buf.getShort(0x36) else buf.getShort(0x2A)).toInt() and 0xFFFF
        val entryCount = (if (is64Bit) buf.getShort(0x38) else buf.getShort(0x2C)).toInt() and 0xFFFF

        var minAlign: Long? = null
        for (i in 0 until entryCount) {
            val offset = phOffset + (i * entrySize)
            if (offset < 0 || offset + entrySize > headerBytes.size) break
            val segmentType = buf.getInt(offset).toLong() and 0xFFFFFFFFL
            if (segmentType == 1L) { // PT_LOAD
                val align = if (is64Bit) {
                    buf.getLong(offset + 0x30)
                } else {
                    buf.getInt(offset + 0x1C).toLong() and 0xFFFFFFFFL
                }
                minAlign = if (minAlign == null) align else minOf(minAlign, align)
            }
        }
        minAlign
    }.getOrNull()

    fun dexPackages(dexBytes: ByteArray, destination: MutableSet<String>): Int = runCatching {
        if (dexBytes.size < 0x70 ||
            dexBytes[0] != 'd'.code.toByte() ||
            dexBytes[1] != 'e'.code.toByte() ||
            dexBytes[2] != 'x'.code.toByte()
        ) {
            return 0
        }
        val buf = ByteBuffer.wrap(dexBytes).order(ByteOrder.LITTLE_ENDIAN)
        val stringIdsOff = buf.getInt(0x3C)
        val typeIdsSize = buf.getInt(0x40)
        val typeIdsOff = buf.getInt(0x44)

        var typeCounter = 0
        for (i in 0 until typeIdsSize) {
            val typeSlot = typeIdsOff + (i * 4)
            if (typeSlot < 0 || typeSlot + 4 > dexBytes.size) break
            val strIdx = buf.getInt(typeSlot)
            val strOffsetSlot = stringIdsOff + (strIdx * 4)
            if (strOffsetSlot < 0 || strOffsetSlot + 4 > dexBytes.size) continue

            var dataPos = buf.getInt(strOffsetSlot)
            if (dataPos < 0 || dataPos >= dexBytes.size) continue
            // Skip ULEB128 string length prefix
            while (dataPos < dexBytes.size && (dexBytes[dataPos].toInt() and 0x80) != 0) {
                dataPos++
            }
            dataPos++
            if (dataPos >= dexBytes.size || dexBytes[dataPos] != 'L'.code.toByte()) continue

            var endPos = dataPos + 1
            while (endPos < dexBytes.size && dexBytes[endPos] != 0.toByte()) {
                endPos++
            }
            val descriptor = String(dexBytes, dataPos + 1, endPos - dataPos - 1, Charsets.UTF_8)
            val lastSlash = descriptor.lastIndexOf('/')
            if (lastSlash > 0) {
                destination.add(descriptor.substring(0, lastSlash))
            }
            typeCounter++
        }
        typeCounter
    }.getOrDefault(0)

    fun sizeGroup(entryName: String): String = when {
        entryName.endsWith(".dex") -> "Code"
        entryName.startsWith("lib/") -> "Native libraries"
        entryName.startsWith("res/") || entryName == "resources.arsc" -> "Resources"
        entryName.startsWith("assets/") -> "Assets"
        else -> "Other"
    }

    @Suppress("DEPRECATION")
    fun read(context: Context, apkFile: File): Report? = runCatching {
        val pm = context.packageManager
        val archiveFlags = PackageManager.GET_PERMISSIONS or
            PackageManager.GET_ACTIVITIES or
            PackageManager.GET_SERVICES or
            PackageManager.GET_RECEIVERS or
            PackageManager.GET_PROVIDERS or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                PackageManager.GET_SIGNATURES
            }
        val pkgInfo = pm.getPackageArchiveInfo(apkFile.absolutePath, archiveFlags) ?: return null
        val appInfo = pkgInfo.applicationInfo

        val nativeLibs = ArrayList<Lib>()
        val dexPkgSet = HashSet<String>()
        val groupSizes = LinkedHashMap<String, Long>()
        val allEntries = ArrayList<String>()
        var dexCount = 0
        var classCount = 0
        var totalDexBytes = 0L

        ZipFile(apkFile).use { zip ->
            val enumEntries = zip.entries()
            while (enumEntries.hasMoreElements()) {
                val entry = enumEntries.nextElement()
                if (entry.isDirectory) continue
                val name = entry.name
                allEntries.add(name)
                groupSizes[sizeGroup(name)] = (groupSizes[sizeGroup(name)] ?: 0L) + entry.compressedSize.coerceAtLeast(0L)

                if (name.startsWith("lib/") && name.endsWith(".so") && name.count { it == '/' } == 2) {
                    val headerChunk = zip.getInputStream(entry).use { inp ->
                        val arr = ByteArray(64 * 1024)
                        var total = 0
                        while (total < arr.size) {
                            val r = inp.read(arr, total, arr.size - total)
                            if (r < 0) break
                            total += r
                        }
                        arr.copyOf(total)
                    }
                    val abi = name.substringAfter("lib/").substringBefore('/')
                    val libName = name.substringAfterLast('/')
                    nativeLibs.add(
                        Lib(
                            name = libName,
                            abi = abi,
                            size = entry.size,
                            align = elfLoadAlign(headerChunk),
                            known = knownLib(libName),
                        ),
                    )
                } else if (name.matches(dexFileRegex)) {
                    dexCount++
                    if (totalDexBytes + entry.size <= MAX_DEX_BYTES) {
                        totalDexBytes += entry.size
                        classCount += dexPackages(zip.getInputStream(entry).use { it.readBytes() }, dexPkgSet)
                    }
                }
            }
        }

        val abis = nativeLibs.map { it.abi }.distinct().sortedBy { if (it in ABI64) 0 else 1 }
        val deviceAbis = Build.SUPPORTED_ABIS.toSet()
        val libs64 = nativeLibs.filter { it.abi in ABI64 }

        val existingPerms = runCatching {
            pm.getPackageInfo(pkgInfo.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions?.toSet()
        }.getOrNull()

        val permissions = pkgInfo.requestedPermissions.orEmpty().distinct().map { permName ->
            val baseLevel = runCatching {
                pm.getPermissionInfo(permName, 0).protectionLevel and PermissionInfo.PROTECTION_MASK_BASE
            }.getOrNull()
            val dangerous = baseLevel == PermissionInfo.PROTECTION_DANGEROUS || permName in flaggedPermissions
            val isNew = existingPerms != null && permName !in existingPerms
            Perm(name = permName, dangerous = dangerous, isNew = isNew)
        }.sortedWith(compareByDescending<Perm> { it.isNew }.thenByDescending { it.dangerous }.thenBy { it.name })

        fun <T> countComponents(kind: String, items: Array<T>?, isExported: (T) -> Boolean) =
            Component(kind = kind, total = items?.size ?: 0, exported = items?.count(isExported) ?: 0)

        val cert = extractSignerCert(pkgInfo)
        val signerHex = cert?.let {
            MessageDigest.getInstance("SHA-256")
                .digest(it.encoded)
                .joinToString(":") { b -> "%02X".format(b) }
        }

        Report(
            packageName = pkgInfo.packageName.orEmpty(),
            versionName = pkgInfo.versionName.orEmpty(),
            frameworks = frameworks(allEntries, dexPkgSet),
            abis = abis,
            runsHere = abis.isEmpty() || abis.any { it in deviceAbis },
            libs = nativeLibs.sortedWith(compareBy({ it.abi !in ABI64 }, { it.abi }, { it.name })),
            pageReady = if (libs64.isEmpty()) null else libs64.all { (it.align ?: PAGE_16K) >= PAGE_16K },
            trackers = trackers(dexPkgSet),
            dexCount = dexCount,
            classCount = classCount,
            sizes = groupSizes.entries.sortedByDescending { it.value }.map { it.key to it.value },
            minSdk = appInfo?.minSdkVersion ?: 0,
            targetSdk = appInfo?.targetSdkVersion ?: 0,
            compileSdk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) appInfo?.compileSdkVersion ?: 0 else 0,
            perms = permissions,
            components = listOf(
                countComponents("Activities", pkgInfo.activities) { it.exported },
                countComponents("Services", pkgInfo.services) { it.exported },
                countComponents("Receivers", pkgInfo.receivers) { it.exported },
                countComponents("Providers", pkgInfo.providers) { it.exported },
            ),
            signer = signerHex,
            debugSigned = cert?.subjectX500Principal?.name?.contains("CN=Android Debug") == true,
            debuggable = appInfo != null && (appInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0,
            testOnly = appInfo != null && (appInfo.flags and ApplicationInfo.FLAG_TEST_ONLY) != 0,
        )
    }.getOrNull()

    @Suppress("DEPRECATION")
    private fun extractSignerCert(pkgInfo: PackageInfo): X509Certificate? = runCatching {
        val signature = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.signingInfo?.let { info ->
                if (info.hasMultipleSigners()) info.apkContentsSigners else info.signingCertificateHistory
            }?.lastOrNull()
        } else {
            pkgInfo.signatures?.firstOrNull()
        }
        signature?.let {
            CertificateFactory.getInstance("X.509")
                .generateCertificate(ByteArrayInputStream(it.toByteArray())) as? X509Certificate
        }
    }.getOrNull()

    fun permLabel(permission: String): String =
        permission.substringAfterLast('.')
            .lowercase(Locale.ROOT)
            .replace('_', ' ')
            .replaceFirstChar { it.uppercase() }

    fun androidName(apiLevel: Int): String = when (apiLevel) {
        0 -> "?"
        in 1..20 -> "4.x"
        21, 22 -> "5"
        23 -> "6"
        24, 25 -> "7"
        26, 27 -> "8"
        28 -> "9"
        29, 30, 31 -> (apiLevel - 19).toString()
        32 -> "12L"
        else -> (apiLevel - 20).toString()
    }
}
