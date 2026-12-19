// only mochy code loads in this process, community zips share the isolated pack bridge

package com.mochyy.mochymusic.modules.code

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import android.os.Process
import androidx.annotation.RequiresApi
import com.mochyy.mochymusic.module.bridge.BridgeOnlyParent
import com.mochyy.mochymusic.module.bridge.BridgedModule
import com.mochyy.mochymusic.module.bridge.shared.ModuleBridge
import com.mochyy.mochymusic.modules.ModuleRegistry
import com.mochyy.mochymusic.modules.security.ModuleSanitizer
import com.mochyy.mochymusic.modules.pack.MochyPackManager
import com.mochyy.mochymusic.modules.pack.sandbox.PackSandbox
import com.mochyy.mochymusic.modules.security.UnverifiedCode
import dalvik.system.DexClassLoader
import timber.log.Timber
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

internal object CodeModules {

    /** a module running from its zip's code, the folder that code sits in, and whether it's signed like mochy */
    class Loaded(val module: BridgedModule, val folder: String, val verified: Boolean)

    /** copies the apk at [path] in the zip out to the cache to be checked; null when it isn't there or is too big */
    fun extract(context: Context, uri: Uri, path: String): File? {
        val dir = File(context.cacheDir, "code_check").apply { mkdirs() }
        context.contentResolver.openInputStream(uri)?.use { raw ->
            ZipInputStream(raw.buffered()).use { zip ->
                generateSequence { zip.nextEntry }.take(MaxZipEntries).firstOrNull { !it.isDirectory && it.name.trimStart('/') == path } ?: return null
                val target = File.createTempFile("module-", ".apk", dir)
                try {
                    return target.takeIf { copyCapped(zip, it) }
                } catch (e: Exception) {
                    target.delete()
                    throw e
                }
            }
        }
        return null
    }

    /** true when the apk is signed with exactly the keys this copy of mochy is signed with, or with mochy's release key */
    fun signedLikeMochy(context: Context, apk: File): Boolean =
        signedLikeMochy(context, context.packageManager.getPackageArchiveInfo(apk.path, SignatureFlags))

    /** sha-256 certificate fingerprints of an apk on disk, empty when unsigned or unreadable */
    fun signerFingerprints(context: Context, apk: File): Set<String> =
        signers(context.packageManager.getPackageArchiveInfo(apk.path, SignatureFlags))

    /** unpacks matching abi native libraries from a pack apk next to it, marking them read-only */
    fun unpackNativeLibs(apk: File, dir: File): File? = nativeLibs(apk, dir)

    fun digest(apk: File): String {
        val sha = MessageDigest.getInstance("SHA-256")
        apk.inputStream().buffered().use { input ->
            val buffer = ByteArray(32768)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                sha.update(buffer, 0, count)
            }
        }
        return sha.digest().joinToString("") { "%02x".format(it) }
    }

    fun canIsolate(apk: File): Boolean = PackSandbox.isSupported && compatibleDex(apk, Build.VERSION.SDK_INT)

    internal fun compatibleDex(apk: File, sdk: Int): Boolean = runCatching {
        ZipFile(apk).use { zip ->
            val entries = zip.entries().asSequence().filterNot { it.isDirectory }.toList()
            val dexName = Regex("classes[0-9]*[.]dex")
            val dex = entries.filter { it.name.matches(dexName) }
            entries.none { it.name.endsWith(".so", true) } && dex.any { it.name == "classes.dex" } &&
                sdk >= 26 && (sdk >= 27 || dex.size == 1) && dex.size <= 64 && dex.distinctBy { it.name }.size == dex.size &&
                dex.all { it.size in 1..MaxApkBytes } &&
                dex.sumOf { it.size } <= MaxApkBytes
        }
    }.getOrDefault(false)

    fun install(
        context: Context,
        key: String,
        apk: File,
        expectedId: String? = null,
        approvedHash: String? = null,
        allowId: (String) -> Boolean = { true },
    ): Loaded? {
        val stamp = java.util.UUID.randomUUID().toString()
        val segment = safe(key)
        val folder = "$segment/$stamp"
        val dir = ModuleSanitizer.safeChild(root(context), segment, stamp) ?: return null
        val target = File(dir, ApkName)
        target.parentFile?.mkdirs()
        if (!apk.renameTo(target)) {
            apk.copyTo(target, overwrite = true)
            apk.delete()
        }
        val loaded = load(context, folder, approvedHash)
        if (loaded == null || (expectedId != null && loaded.module.info.id != expectedId) || !allowId(loaded.module.info.id)) {
            loaded?.module?.close()
            dir.deleteRecursively()
            return null
        }
        return loaded
    }

    // community code belongs in an isolated pack, never in this class loader
    fun load(context: Context, folder: String, approvedHash: String? = null): Loaded? = runCatching {
        val parts = folder.split('/')
        if (parts.size != 2) return null
        val dir = ModuleSanitizer.safeChild(root(context), parts[0], parts[1]) ?: return null
        val apk = File(dir, ApkName)
        if (!apk.isFile) return null
        apk.setReadOnly()
        val info = context.packageManager.getPackageArchiveInfo(apk.path, PackageManager.GET_META_DATA)
        val entry = info?.applicationInfo?.metaData?.getString(ModuleRegistry.EntryMetaKey) ?: return null
        val verified = signedLikeMochy(context, apk)
        if (verified && approvedHash != null) return null
        val bridge = if (verified) {
            val optimized = File(context.codeCacheDir, "code_modules").apply { mkdirs() }
            val loader = DexClassLoader(apk.path, optimized.path, nativeLibs(apk, dir)?.path, BridgeOnlyParent(CodeModules::class.java.classLoader!!))
            loader.loadClass(BridgedModule.ModuleSideClass).getDeclaredConstructor().newInstance() as ModuleBridge
        } else {
            if (approvedHash.isNullOrEmpty() || !UnverifiedCode.isAllowed(context) ||
                digest(apk) != approvedHash || !canIsolate(apk)) return null
            MochyPackManager.isolatedZip(context, apk, approvedHash)
        }
        val opened = try {
            BridgedModule.open(bridge, entry)
        } catch (e: Exception) {
            bridge.close()
            throw e
        }
        if (!ModuleSanitizer.isValidModuleId(opened.info.id)) {
            opened.close()
            return null
        }
        Loaded(opened, folder, verified)
    }.onFailure { Timber.tag(Tag).w(it, "Couldn't start the module in $folder") }.getOrNull()

    /** the folder this phone's copy of the module's native libraries sits in, null when it brought none */
    fun nativeDir(context: Context, folder: String): File? {
        val parts = folder.split('/')
        if (parts.size != 2) return null
        val dir = ModuleSanitizer.safeChild(root(context), parts[0], parts[1]) ?: return null
        val abis = if (Process.is64Bit()) Build.SUPPORTED_64_BIT_ABIS else Build.SUPPORTED_32_BIT_ABIS
        return abis.map { File(dir, "lib/$it") }.firstOrNull { it.isDirectory }
    }

    fun tidy(context: Context, keep: Set<String>) {
        root(context).listFiles()?.forEach { key ->
            key.listFiles()?.forEach { copy -> if ("${key.name}/${copy.name}" !in keep) copy.deleteRecursively() }
            if (key.list().isNullOrEmpty()) key.delete()
        }
    }

    fun delete(context: Context, folder: String) {
        val key = folder.substringBefore('/')
        ModuleSanitizer.safeChild(root(context), key)?.deleteRecursively()
    }

    private fun root(context: Context) = File(context.filesDir, "code_modules")

    private fun safe(key: String) = ModuleSanitizer.safeSegment(key)

    private fun signedLikeMochy(context: Context, theirs: PackageInfo?): Boolean {
        val own = signers(context.packageManager.getPackageInfo(context.packageName, SignatureFlags))
        val pack = signers(theirs)
        // official packs are signed with the release key, so a debug build on the mac's own key still runs them as mochy's own
        return own.isNotEmpty() && (own == pack || pack == setOf(ReleaseCertSha256))
    }

    // the certificates it's signed with right now, as fingerprints
    @Suppress("DEPRECATION")
    private fun signers(info: PackageInfo?): Set<String> {
        info ?: return emptySet()
        val signatures = (if (Build.VERSION.SDK_INT >= 28) currentSigners(info) else null) ?: info.signatures?.toList().orEmpty()
        return signatures.map { signature -> MessageDigest.getInstance("SHA-256").digest(signature.toByteArray()).joinToString("") { "%02x".format(it) } }.toSet()
    }

    // a key that was rotated keeps its history, only the newest one counts
    @RequiresApi(28)
    private fun currentSigners(info: PackageInfo): List<Signature>? {
        val signing = info.signingInfo ?: return null
        return if (signing.hasMultipleSigners()) signing.apkContentsSigners?.toList() else signing.signingCertificateHistory?.takeLast(1)
    }

    // the apk's native libraries for this phone's abi, unpacked once next to it; null when it brings none
    private fun nativeLibs(apk: File, dir: File): File? = ZipFile(apk).use { zip ->
        val abis = if (Process.is64Bit()) Build.SUPPORTED_64_BIT_ABIS else Build.SUPPORTED_32_BIT_ABIS
        val names = zip.entries().asSequence().filter { !it.isDirectory && it.name.endsWith(".so") }.map { it.name }.toList()
        val abi = abis.firstOrNull { abi -> names.any { it.startsWith("lib/$abi/") } } ?: return null
        val target = File(dir, "lib/$abi")
        // android 17 won't load a native library the app could still write to, the same rule 14 set for code
        if (target.isDirectory) return target.also { libs -> libs.listFiles()?.forEach { it.setReadOnly() } }
        // unpacked beside and moved in whole, so a crash halfway never leaves half a folder that looks done
        val staging = File(dir, "lib/.$abi").apply {
            deleteRecursively()
            mkdirs()
        }
        names.filter { it.startsWith("lib/$abi/") }.forEach { name ->
            val libName = name.substringAfterLast('/')
            val library = ModuleSanitizer.safeChild(staging, libName) ?: return@forEach
            val ok = zip.getInputStream(zip.getEntry(name)).use { input -> copyCapped(input, library) }
            if (!ok) return null
            library.setReadOnly()
        }
        target.takeIf { staging.renameTo(it) }
    }

    private fun copyCapped(input: InputStream, target: File): Boolean {
        var total = 0L
        val buffer = ByteArray(64 * 1024)
        target.outputStream().use { out ->
            while (true) {
                val read = input.read(buffer)
                if (read < 0) return true
                total += read
                if (total > MaxApkBytes) break
                out.write(buffer, 0, read)
            }
        }
        target.delete()
        return false
    }

    @Suppress("DEPRECATION")
    private val SignatureFlags = PackageManager.GET_SIGNATURES or (if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else 0)

    private const val Tag = "CodeModules"

    // sha-256 of mochy's release certificate, the same pin the release workflow checks the apk against
    private const val ReleaseCertSha256 = "76660fe9afde54a5850c1ea32753d3d49e9f5667dc7af09feaa1fd823de7da6a"
    private const val ApkName = "module.apk"
    private const val MaxZipEntries = 200
    // a module's code with its native libraries is a few megabytes, far past this is something else
    private const val MaxApkBytes = 64L * 1024 * 1024
}
