// command-line compiler that packages a built provider APK and pack.json spec into a verified .mochypck binary container

package com.mochyy.mochymusic.pack

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.zip.ZipFile

@Serializable
data class PackBuildSpec(
    val packId: String,
    val name: String,
    val version: String,
    val versionCode: Int = 1,
    val description: String = "",
    val author: String = "",
    val sourceUrl: String? = null,
    val minAppVersion: String? = null,
    val moduleApiVersion: Int = 4,
    /** payload path of the pack's square icon (e.g. "assets/icon.png") */
    val iconPath: String? = null,
    /** payload path of the pack's wide banner */
    val bannerPath: String? = null,
    /** a folder next to pack.json whose files are bundled under assets/ in the payload */
    val assetsDir: String? = null,
    val providers: List<PackProviderSpec> = emptyList(),
)

@Serializable
data class PackProviderSpec(
    val id: String,
    val name: String,
    val displayName: String? = null,
    val description: String = "",
    val entryClass: String,
    val capabilities: List<String> = emptyList(),
    val defaultPriority: Int = 100,
    val requiresAccount: Boolean = false,
    val isLastResort: Boolean = false,
    val enabledByDefault: Boolean = true,
)

object PackCli {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private const val MODULE_SIDE_DESC = "Lcom/mochyy/mochymusic/module/bridge/ModuleSide;"

    @JvmStatic
    fun main(args: Array<String>) {
        var specPath: String? = null
        var apkPath: String? = null
        var outPath: String? = null
        var signed = false
        var i = 0
        while (i < args.size) {
            when (args[i]) {
                "--spec" -> specPath = args.getOrNull(++i)
                "--apk" -> apkPath = args.getOrNull(++i)
                "--out" -> outPath = args.getOrNull(++i)
                "--signed" -> signed = true
            }
            i++
        }
        val specFile = File(requireNotNull(specPath) { "Missing --spec <pack.json>" })
        val apkFile = File(requireNotNull(apkPath) { "Missing --apk <providers.apk>" })
        val outFile = File(requireNotNull(outPath) { "Missing --out <output.mochypck>" })
        require(specFile.isFile) { "Spec file not found: ${specFile.path}" }
        require(apkFile.isFile) { "APK file not found: ${apkFile.path}" }

        val spec = json.decodeFromString<PackBuildSpec>(specFile.readText(Charsets.UTF_8))
        val apkBytes = apkFile.readBytes()

        // compile-time DEX validation: guarantee ModuleSide and every declared entryClass exist inside classes*.dex
        validateDexEntries(apkFile, spec.providers.map { it.entryClass })

        val providerEntries = spec.providers.map { p ->
            val capMask = PackCapability.maskOf(p.capabilities.mapNotNull(PackCapability::fromWireName))
            PackProviderEntry(
                id = p.id,
                name = p.name,
                displayName = p.displayName ?: p.name,
                description = p.description,
                capabilities = capMask,
                entryClass = p.entryClass,
                defaultPriority = p.defaultPriority,
                requiresAccount = p.requiresAccount,
                isLastResort = p.isLastResort,
                enabledByDefault = p.enabledByDefault,
            )
        }
        val payloadFiles = linkedMapOf("code/providers.apk" to apkBytes)
        fun addAsset(source: File, payloadPath: String) {
            if (!source.isFile) return
            val relative = sanitizePayloadPath(payloadPath) ?: return
            payloadFiles[relative] = source.readBytes()
        }
        spec.assetsDir?.takeIf { it.isNotBlank() }?.let { dirName ->
            val root = File(specFile.parentFile, dirName)
            if (root.isDirectory) {
                root.walkTopDown().filter { it.isFile }.forEach { file ->
                    val relative = file.relativeTo(root).invariantSeparatorsPath
                    addAsset(file, "assets/$relative")
                }
            }
        }
        spec.iconPath?.takeIf { it.isNotBlank() }?.let { iconPath ->
            val payloadPath = sanitizePayloadPath(iconPath) ?: throw IllegalArgumentException("Unsafe iconPath: $iconPath")
            if (payloadPath !in payloadFiles) {
                val direct = File(specFile.parentFile, iconPath)
                val underAssets = spec.assetsDir?.takeIf { it.isNotBlank() }?.let { dir ->
                    File(File(specFile.parentFile, dir), payloadPath.removePrefix("assets/"))
                }
                addAsset(direct.takeIf { it.isFile } ?: underAssets ?: direct, payloadPath)
            }
            require(payloadPath in payloadFiles) { "Icon asset not found for iconPath: $iconPath" }
        }
        spec.bannerPath?.takeIf { it.isNotBlank() }?.let { bannerPath ->
            val payloadPath = sanitizePayloadPath(bannerPath) ?: throw IllegalArgumentException("Unsafe bannerPath: $bannerPath")
            if (payloadPath !in payloadFiles) {
                val direct = File(specFile.parentFile, bannerPath)
                val underAssets = spec.assetsDir?.takeIf { it.isNotBlank() }?.let { dir ->
                    File(File(specFile.parentFile, dir), payloadPath.removePrefix("assets/"))
                }
                addAsset(direct.takeIf { it.isFile } ?: underAssets ?: direct, payloadPath)
            }
            require(payloadPath in payloadFiles) { "Banner asset not found for bannerPath: $bannerPath" }
        }
        val resolvedIcon = spec.iconPath?.takeIf { it.isNotBlank() }?.let(::sanitizePayloadPath)
        val resolvedBanner = spec.bannerPath?.takeIf { it.isNotBlank() }?.let(::sanitizePayloadPath)

        val draft = MochyPackIndex(
            packId = spec.packId,
            name = spec.name,
            version = spec.version,
            versionCode = spec.versionCode,
            description = spec.description,
            author = spec.author,
            sourceUrl = spec.sourceUrl,
            minAppVersion = spec.minAppVersion,
            builtAtEpochMs = System.currentTimeMillis(),
            codePath = "code/providers.apk",
            iconPath = resolvedIcon,
            bannerPath = resolvedBanner,
            providers = providerEntries,
        )

        outFile.parentFile?.mkdirs()
        val output = MochyPackWriter.write(
            outputFile = outFile,
            moduleApiVersion = spec.moduleApiVersion,
            draftIndex = draft,
            payloadFiles = payloadFiles,
            signed = signed,
        )

        val verified = MochyPackReader.verify(outFile)
        require(verified is PackVerifyResult.Verified) {
            "Pack self-verification failed: ${(verified as? PackVerifyResult.Invalid)?.reason}"
        }
        println("Compiled ${outFile.path} (${output.totalBytes} bytes, sha256=${output.packSha256})")
    }

    private fun sanitizePayloadPath(path: String): String? =
        MochyPackReader.sanitizeRelativePath(path.trim().replace('\\', '/'))

    private fun validateDexEntries(apkFile: File, entryClasses: List<String>) {
        val dexBlobs = mutableListOf<String>()
        ZipFile(apkFile).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val e = entries.nextElement()
                if (!e.isDirectory && e.name.endsWith(".dex")) {
                    dexBlobs += zip.getInputStream(e).readBytes().toString(Charsets.ISO_8859_1)
                }
            }
        }
        require(dexBlobs.isNotEmpty()) { "Provider APK contains no .dex files: ${apkFile.path}" }
        require(dexBlobs.any { MODULE_SIDE_DESC in it }) {
            "Provider APK is missing bridge entry $MODULE_SIDE_DESC"
        }
        for (entryClass in entryClasses) {
            val desc = "L${entryClass.replace('.', '/')};"
            require(dexBlobs.any { desc in it }) {
                "Provider APK is missing declared entryClass $entryClass ($desc)"
            }
        }
    }
}
