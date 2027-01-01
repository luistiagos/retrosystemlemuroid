import com.swordfish.lemuroid.builder.FlycastCoreVerifier
import com.swordfish.lemuroid.builder.PrebuiltDbGenerator
import java.util.Properties

plugins {
    id("com.android.application")
    id("kotlin-android")
    id("kotlin-kapt")
    id("androidx.navigation.safeargs.kotlin")
    id("kotlinx-serialization")
    id("androidx.baselineprofile")
    id("org.jetbrains.kotlin.plugin.compose")
}

fun readLocalProperty(key: String): String {
    val localPropertiesFile = rootProject.file("local.properties")
    if (!localPropertiesFile.exists()) return ""

    val properties = Properties()
    localPropertiesFile.inputStream().use { properties.load(it) }
    return properties.getProperty(key, "")
}

fun escapeBuildConfigValue(value: String): String =
    value.replace("\\", "\\\\").replace("\"", "\\\"")

fun readGradleProperty(key: String): String? =
    providers.gradleProperty(key).orNull?.trim()?.takeIf { it.isNotEmpty() }

fun sanitizeFileToken(value: String): String =
    value.replace(Regex("[^A-Za-z0-9_.-]"), "_")

// O anuncio de versao e um arquivo estatico publicado ao lado do APK pelo
// build-and-upload.ps1 (mesmo esquema do ARMSX2). Canal != default le um
// arquivo separado, entao um build de teste nunca dispara atualizacao nos
// clientes do canal estavel.
fun appUpdateEndpointForChannel(baseUrl: String, channel: String): String {
    val base = baseUrl.trimEnd('/')
    return if (channel == "default") "$base/version.json" else "$base/version-$channel.json"
}

fun normalizeApplicationIdSuffix(value: String?): String {
    val suffix = value?.trim()?.takeIf { it.isNotEmpty() } ?: return ""
    return if (suffix.startsWith(".")) suffix else ".$suffix"
}

val catalogChannel = readGradleProperty("catalogChannel") ?: "default"
val appUpdateChannel = readGradleProperty("appUpdateChannel") ?: catalogChannel
// Ate 2026-08-13 isto apontava para https://emuladores.pythonanywhere.com/app_version,
// que responde 404: a checagem de versao falhava sempre e nenhum usuario jamais
// foi avisado de uma versao nova. O anuncio agora vive no mesmo R2 que ja serve
// os APKs, publicado pelo build-and-upload.ps1 - nao existe mais passo manual
// entre publicar o APK e os usuarios saberem dele.
val appUpdateBaseUrl = readGradleProperty("appUpdateBaseUrl")
    ?: "https://versions.digitalstoregames.com/RetroGameSystem"
val appUpdateEndpoint = readGradleProperty("appUpdateEndpoint")
    ?: appUpdateEndpointForChannel(appUpdateBaseUrl, appUpdateChannel)
val catalogManifestOverride = readGradleProperty("catalogManifest")
val catalogManifestFile = catalogManifestOverride
    ?.let { rootProject.file(it) }
    ?: project.file("src/main/assets/catalog_manifest.txt")
val catalogManifestAssetName = if (catalogManifestOverride == null) {
    "catalog_manifest.txt"
} else {
    "catalog_manifest_${sanitizeFileToken(catalogChannel)}.txt"
}
val catalogApplicationIdSuffix = normalizeApplicationIdSuffix(readGradleProperty("catalogApplicationIdSuffix"))

// Login com a conta da Area de Membros (docs/features/aberto/2026-12-17-login-conta-area-de-membros).
// Desligado por padrao: so o canal publicado com -PcontaObrigatoria=true pede a conta (decisao D1).
// Valor diferente de true/false derruba o build, para um erro de digitacao nao publicar canal sem portao.
val contaObrigatoria =
    when (val valor = readGradleProperty("contaObrigatoria")?.lowercase()) {
        null, "false" -> false
        "true" -> true
        else -> throw GradleException("-PcontaObrigatoria deve ser true ou false, veio \"$valor\"")
    }
// -PcontaApiUrl=http://10.0.2.2:<porta> aponta o build de teste para uma loja falsa local.
val contaApiUrl = (readGradleProperty("contaApiUrl") ?: "https://digitalstoregames.pythonanywhere.com").trimEnd('/')

android {
    defaultConfig {
        versionCode = 286
        versionName = "1.17.55" // Always remember to update Cores Tag!
        applicationId = "app.retrogamesystem$catalogApplicationIdSuffix"

        buildConfigField("String", "CATALOG_CHANNEL", "\"${escapeBuildConfigValue(catalogChannel)}\"")
        buildConfigField("String", "CATALOG_MANIFEST_ASSET", "\"${escapeBuildConfigValue(catalogManifestAssetName)}\"")
        buildConfigField("String", "APP_UPDATE_CHANNEL", "\"${escapeBuildConfigValue(appUpdateChannel)}\"")
        buildConfigField("String", "APP_UPDATE_ENDPOINT", "\"${escapeBuildConfigValue(appUpdateEndpoint)}\"")

        buildConfigField("boolean", "CONTA_OBRIGATORIA", contaObrigatoria.toString())
        buildConfigField("String", "CONTA_API_URL", "\"${escapeBuildConfigValue(contaApiUrl)}\"")
        buildConfigField("String", "CONTA_APP_ID", "\"rgs-android\"")

        val archiveEmail = readLocalProperty("archive.email")
        val archivePassword = readLocalProperty("archive.password")
        buildConfigField("String", "ARCHIVE_EMAIL", "\"${escapeBuildConfigValue(archiveEmail)}\"")
        buildConfigField("String", "ARCHIVE_PASSWORD", "\"${escapeBuildConfigValue(archivePassword)}\"")
    }
    flavorDimensions += listOf("opensource", "cores")

    if (usePlayDynamicFeatures()) {
        println("Building Google Play version. Bundling dynamic features.")
        dynamicFeatures.addAll(
            setOf(
                ":lemuroid_core_a5200",
                ":lemuroid_core_desmume",
                ":lemuroid_core_dosbox_pure",
                ":lemuroid_core_fbneo",
                ":lemuroid_core_fceumm",
                ":lemuroid_core_gambatte",
                ":lemuroid_core_genesis_plus_gx",
                ":lemuroid_core_handy",
                ":lemuroid_core_mame2003_plus",
                ":lemuroid_core_mednafen_ngp",
                ":lemuroid_core_mednafen_pce_fast",
                ":lemuroid_core_mednafen_wswan",
                ":lemuroid_core_melonds",
                ":lemuroid_core_mgba",
                ":lemuroid_core_mupen64plus_next_gles3",
                ":lemuroid_core_pcsx_rearmed",
                ":lemuroid_core_ppsspp",
                ":lemuroid_core_prosystem",
                ":lemuroid_core_snes9x",
                ":lemuroid_core_stella",
                ":lemuroid_core_citra",
                ":lemuroid_core_citra_legacy",
                ":lemuroid_core_gearcoleco",
                ":lemuroid_core_flycast",
                ":lemuroid_core_opera",
                ":lemuroid_core_fake08",
                ":lemuroid_core_vircon32",
                ":lemuroid_core_picodrive",
                ":lemuroid_core_atari800",
                ":lemuroid_core_sameduck",
                ":lemuroid_core_freechaf",
                ":lemuroid_core_uzem",
                ":lemuroid_core_lowresnx",
                ":lemuroid_core_arduous",
                ":lemuroid_core_dolphin",
                ":lemuroid_core_yabasanshiro",
                ":lemuroid_core_virtualjaguar",
                ":lemuroid_core_o2em",
                ":lemuroid_core_neocd",
                ":lemuroid_core_puae",
                ":lemuroid_core_mednafen_pcfx",
                ":lemuroid_core_gw",
                ":lemuroid_core_hatari",
                ":lemuroid_core_mamearcade",
            ),
        )
    }

    // Since some dependencies are closed source we make a completely free as in free speech variant.

    productFlavors {

        create("free") {
            dimension = "opensource"
        }

        create("play") {
            dimension = "opensource"
        }

        // Include cores in the final apk
        create("bundle") {
            dimension = "cores"
        }

        // Download cores on demand (from GooglePlay or GitHub)
        create("dynamic") {
            dimension = "cores"
        }
    }

    androidResources {
        // Impede que copias de backup criadas por scripts (ex.: catalog_manifest.txt.bak_*,
        // ignoradas no .gitignore) voltem a vazar para dentro do APK. Preserva o padrao AAPT2.
        ignoreAssetsPattern =
            "!.svn:!.git:!.ds_store:!*.scc:.*:<dir>_*:!CVS:!thumbs.db:!picasa.ini:!*~:!*bak:!*bak_*"
    }

    packagingOptions {
        jniLibs {
            // Stripping created some issues with some libretro cores such as ppsspp
            keepDebugSymbols += setOf("*/*/*_libretro_android.so")
            useLegacyPackaging = true
            // MAME 0.289 (libmamearcade_libretro_android.so) tem 169 MiB em armeabi-v7a e 245 MiB
            // em arm64-v8a; empacota-lo dobra o espaco exigido na instalacao e causa
            // INSTALL_FAILED_INSUFFICIENT_STORAGE / OOM em TVs e TV Boxes de 8 GB (Fire Stick,
            // TCL, MXQ PRO). Fica sob demanda via CoreDownloader.
            // 3DS (Citra/Azahar) e arm64-v8a apenas; os stubs de symlink de ~100 B em armeabi-v7a
            // nao entram no split 32-bit. Outros cinco nucleos saem do 32-bit em coresSobDemanda32, no fim do arquivo.
            excludes +=
                setOf(
                    "**/libmamearcade_libretro_android.so",
                    "**/armeabi-v7a/libcitra_libretro_android.so",
                    "**/armeabi-v7a/libcitra_legacy_libretro_android.so",
                )
            // -PexcludeCores=mamearcade[,outro]: build de teste sem esses cores no APK (o app
            // tenta baixa-los sob demanda). Sem a propriedade nada muda.
            readGradleProperty("excludeCores")
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.forEach { core -> excludes += "**/lib${core}_libretro_android.so" }
        }
        resources {
            excludes += setOf("META-INF/DEPENDENCIES", "META-INF/library_release.kotlin_module")
        }
    }

    splits {
        abi {
            // Um APK por ABI: corta o APK universal de ~356 MB (4 ABIs) que estourava
            // o armazenamento de Smart TVs com pouca ROM na instalacao.
            isEnable = true
            reset()
            // -PdevAbi=x86_64 (ou "x86,x86_64") acrescenta a ABI do emulador. As .so de
            // x86/x86_64 ja existem em lemuroid-cores/*/jniLibs e no libretrodroid-patched.aar;
            // so este filtro as mantinha fora do APK. Sem a propriedade nada muda: o que vai
            // para distribuicao continua sendo apenas arm64-v8a + armeabi-v7a.
            val devAbis = (project.findProperty("devAbi") as String?)
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?: emptyList()
            include(*(listOf("arm64-v8a", "armeabi-v7a") + devAbis).toTypedArray())
            isUniversalApk = false
        }
    }

    signingConfigs {
        maybeCreate("debug").apply {
            storeFile = file("$rootDir/debug.keystore")
        }

        maybeCreate("release").apply {
            // Release is signed with the debug keystore on purpose: there is no separate
            // release.jks in this repo, and the release package id (app.retrogamesystem)
            // differs from debug (.debug suffix), so there is no update-signature conflict.
            // Swap back to a dedicated release.jks here if a distribution key is introduced.
            storeFile = file("$rootDir/debug.keystore")
            keyAlias = "androiddebugkey"
            storePassword = "android"
            keyPassword = "android"
            enableV3Signing = true
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs["release"]
            proguardFiles(getDefaultProguardFile("proguard-android.txt"), "proguard-rules.pro")
            resValue("string", "lemuroid_name", readGradleProperty("appLabel") ?: "Retro Game System")
        }
        getByName("debug") {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-DEBUG"
            resValue("string", "lemuroid_name", "Retro Game System Debug")
        }
    }

    lint {
        disable += setOf("MissingTranslation", "ExtraTranslation", "EnsureInitializerMetadata")

        // Passivo congelado: o que está no baseline hoje já foi olhado um a um (NewApi guardado no
        // chamador, RestrictedApi de dispatchKeyEvent). Sem ele a task falha sempre, ninguém a roda
        // e achado novo nasce invisível — foi assim que o NoSuchMethodError de setShowWhenLocked
        // passou três semanas em produção. Com baseline, `./gradlew :lemuroid-app:lintFreeBundleDebug`
        // passa e só quebra em achado NOVO, que é o que dá para agir.
        // Ao corrigir um item da lista, regenerar apagando o arquivo e rodando a task de novo.
        baseline = file("lint-baseline.xml")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = deps.versions.kotlinExtension
    }

    kotlinOptions {
        jvmTarget = "17"
    }
    namespace = "com.swordfish.lemuroid"
}

androidComponents {
    beforeVariants(selector().withFlavor("opensource" to "play")) { variantBuilder ->
        variantBuilder.enable = false
    }
}

dependencies {
    implementation(project(":retrograde-util"))
    implementation(project(":retrograde-app-shared"))
    implementation(project(":lemuroid-metadata-libretro-db"))
    implementation(project(":lemuroid-touchinput"))

    "baselineProfile"(project(":baselineprofile"))
    implementation(deps.libs.androidx.profileInstaller)

    "bundleImplementation"(project(":bundled-cores"))

    "freeImplementation"(project(":lemuroid-app-ext-free"))
    "playImplementation"(project(":lemuroid-app-ext-play"))

    implementation(deps.libs.androidx.navigation.navigationFragment)
    implementation(deps.libs.androidx.navigation.navigationUi)
    implementation(deps.libs.androidx.navigation.compose)
    implementation(deps.libs.material)
    implementation(deps.libs.coil.coil)
    implementation(deps.libs.coil.coilCompose)
    implementation(deps.libs.androidx.appcompat.constraintLayout)
    implementation(deps.libs.androidx.activity.activity)
    implementation(deps.libs.androidx.activity.activityKtx)
    implementation(deps.libs.androidx.activity.compose)
    implementation(deps.libs.androidx.appcompat.appcompat)
    implementation(deps.libs.androidx.preferences.preferencesKtx)
    implementation(deps.libs.arch.work.runtime)
    implementation(deps.libs.arch.work.runtimeKtx)
    implementation(deps.libs.androidx.lifecycle.commonJava8)
    implementation(deps.libs.androidx.lifecycle.reactiveStreams)

    kapt(deps.libs.androidx.lifecycle.processor)

    implementation(deps.libs.androidx.leanback.leanback)
    implementation(deps.libs.androidx.leanback.leanbackPreference)
    implementation(deps.libs.androidx.leanback.leanbackPaging)

    implementation(deps.libs.androidx.appcompat.recyclerView)
    implementation(deps.libs.androidx.paging.common)
    implementation(deps.libs.androidx.paging.runtime)
    implementation(deps.libs.androidx.room.common)
    implementation(deps.libs.androidx.room.runtime)
    implementation(deps.libs.androidx.room.ktx)
    implementation(deps.libs.dagger.android.core)
    implementation(deps.libs.dagger.android.support)
    implementation(deps.libs.dagger.core)
    implementation(deps.libs.kotlinxCoroutinesAndroid)
    implementation(deps.libs.okHttp3)
    implementation(deps.libs.conscrypt)
    implementation("org.apache.commons:commons-compress:1.26.1")
    implementation("org.tukaani:xz:1.9")
    implementation(deps.libs.qrcodegen)
    implementation(deps.libs.okio)
    implementation(deps.libs.retrofit)
    implementation(deps.libs.flowPreferences)
    implementation(deps.libs.guava)
    implementation(deps.libs.androidx.documentfile)
    implementation(deps.libs.androidx.leanback.tvProvider)
    implementation(deps.libs.harmony)
    implementation(deps.libs.startup)
    implementation(deps.libs.splashscreen)
    implementation(deps.libs.kotlin.serialization)
    implementation(deps.libs.kotlin.serializationJson)

    implementation(platform(deps.libs.androidx.compose.composeBom))
    implementation(deps.libs.androidx.compose.material3)
    implementation(deps.libs.androidx.compose.constraintLayout)
    debugImplementation(deps.libs.androidx.compose.tooling)
    implementation(deps.libs.androidx.compose.toolingPreview)
    implementation(deps.libs.androidx.compose.extendedIcons)
    implementation(deps.libs.androidx.compose.accompanist.systemUiController)
    implementation(deps.libs.androidx.compose.accompanist.navigationMaterial)
    implementation(deps.libs.androidx.compose.accompanist.drawablePainter)
    implementation(deps.libs.androidx.paging.compose)
    implementation(deps.libs.androidx.lifecycle.viewModelCompose)
    implementation(deps.libs.composeHtmlText)

    implementation(deps.libs.composeSettings.uiTiles)
    implementation(deps.libs.composeSettings.uiTilesExtended)
    implementation(deps.libs.composeSettings.diskStorage)
    implementation(deps.libs.composeSettings.memoryStorage)

    // Patched LibretroDroid AAR local (path em deps.libs.libretrodroid). Inclui fallback
    // EGLConfigChooser para Smart TVs cujo driver não satisfaz a config EGL padrão do GLSurfaceView.
    implementation(files(rootProject.file(deps.libs.libretrodroid)))
    // Transitive deps do POM original do JitPack que precisamos declarar manualmente.
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:${deps.versions.lifecycle}")

    testImplementation("junit:junit:4.13.2")
    // Só teste: o org.json do android.jar é stub no JVM, e a ContaApi é provada contra um MockWebServer.
    testImplementation("org.json:json:20231013")
    testImplementation("com.squareup.okhttp3:mockwebserver:${deps.versions.okHttp}")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.6.4")

    kapt(deps.libs.dagger.android.processor)
    kapt(deps.libs.dagger.compiler)
}

// Convenience task: installs the debug APK and then AOT-compiles it so that
// baseline-profile-like performance can be tested without a release build.
// Usage:  ./gradlew installFreeBundleDebugAndCompile
android.applicationVariants.all {
    if (buildType.isDebuggable) {
        val variantName = name.replaceFirstChar { it.uppercase() }
        val capturedAppId: String = applicationId
        val capturedAdbPath: String = android.adbExecutable.absolutePath
        tasks.register<Exec>("install${variantName}AndCompile") {
            dependsOn("install$variantName")
            commandLine(
                capturedAdbPath,
                "shell", "cmd", "package", "compile",
                "-m", "speed", "-f", capturedAppId,
            )
        }
    }
}

fun usePlayDynamicFeatures(): Boolean {
    val task = gradle.startParameter.taskRequests.toString()
    return task.contains("Play") && task.contains("Dynamic")
}

// ── Prebuilt DB generation ───────────────────────────────────────────────────
// Generates `assets/retrograde-prebuilt.db` from catalog_manifest.txt at build time,
// using the Room schema (schemas/24.json) as the source of truth for DDL + identityHash.
// The app uses Room.databaseBuilder(...).createFromAsset() on first launch to copy this
// into place instead of running 29k+ INSERTs through Room — eliminates the "preparando
// ambiente" wait on fresh installs.

val prebuiltDbOutputDir = layout.buildDirectory.dir("generated/prebuiltDb")
val prebuiltDbFile = prebuiltDbOutputDir.map { it.file("retrograde-prebuilt.db") }
val generatedCatalogRootDir = layout.buildDirectory.dir("generated/catalogManifest")
val generatedCatalogAssetsDir = generatedCatalogRootDir.map { it.dir("assets") }
val generatedCatalogPrebuiltDir = generatedCatalogRootDir.map { it.dir("prebuilt") }

val prepareCatalogManifestAsset = tasks.register<Copy>("prepareCatalogManifestAsset") {
    onlyIf { catalogManifestOverride != null }
    val manifestAliasFile = project.file("src/main/assets/manifest_alias.json")

    into(generatedCatalogRootDir)
    from(catalogManifestFile) {
        into("assets")
        rename { catalogManifestAssetName }
    }
    from(catalogManifestFile) {
        into("prebuilt")
        rename { catalogManifestAssetName }
    }
    from(manifestAliasFile) {
        into("prebuilt")
    }
}

val generatePrebuiltDb = tasks.register("generatePrebuiltDb") {
    if (catalogManifestOverride != null) {
        dependsOn(prepareCatalogManifestAsset)
    }

    val schemaJson = rootProject.file(
        "retrograde-app-shared/schemas/com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase/24.json",
    )
    val manifestFile = if (catalogManifestOverride == null) {
        catalogManifestFile
    } else {
        generatedCatalogPrebuiltDir.get().file(catalogManifestAssetName).asFile
    }
    val manifestAliasFile = if (catalogManifestOverride == null) {
        project.file("src/main/assets/manifest_alias.json")
    } else {
        generatedCatalogPrebuiltDir.get().file("manifest_alias.json").asFile
    }
    val libraryPackageDir = "retrograde-app-shared/src/main/java/com/swordfish/lemuroid/lib/library"
    val systemIdFile = rootProject.file("$libraryPackageDir/SystemID.kt")
    val outputFile = prebuiltDbFile.get().asFile

    inputs.file(schemaJson)
    inputs.file(manifestFile)
    inputs.file(manifestAliasFile)
    inputs.file(systemIdFile)
    inputs.files(rootProject.fileTree("buildSrc/src/main/kotlin"))
    outputs.file(outputFile)

    doLast {
        PrebuiltDbGenerator.generate(
            schemaJsonFile = schemaJson,
            manifestFile = manifestFile,
            systemIdFile = systemIdFile,
            outputDbFile = outputFile,
        )
    }
}

android {
    sourceSets {
        getByName("main") {
            assets.srcDirs("src/main/assets", prebuiltDbOutputDir)
            if (catalogManifestOverride != null) {
                assets.srcDir(generatedCatalogAssetsDir)
            }
        }
    }
}

// Any task that reads the assets directory (mergeAssets, packageRelease, lintAnalyze*, etc.)
// must run after generatePrebuiltDb. Naming patterns cover assets, lint, and bundle tasks
// across all flavor/build-type variants.
afterEvaluate {
    tasks.matching { task ->
        val n = task.name
        n.contains("Assets", ignoreCase = true) ||
            n.startsWith("lint", ignoreCase = true) ||
            n.startsWith("package", ignoreCase = true) ||
            n.startsWith("bundle", ignoreCase = true)
    }.configureEach {
        if (name != generatePrebuiltDb.name) {
            dependsOn(generatePrebuiltDb)
        }
        if (catalogManifestOverride != null && name != prepareCatalogManifestAsset.name) {
            dependsOn(prepareCatalogManifestAsset)
        }
    }
}

// The Flycast core has shipped broken twice from packaging alone: once as a buildbot `.so`
// without `libandroid.so` in DT_NEEDED (2026-07-07), once as a hand-compiled arm64 binary
// that replaced the buildbot one on that ABI only (2026-09-02). Both only showed up as a
// native crash on a user's device, so the check runs at build time instead of relying on
// "remember to run patch_flycast_libandroid.py". See FlycastCoreVerifier.
val flycastCoreBinaries = listOf("lemuroid_core_flycast", "bundled-cores").flatMap { module ->
    listOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64").map { abi ->
        rootProject.file(
            "lemuroid-cores/$module/src/main/jniLibs/$abi/libflycast_libretro_android.so",
        )
    }
}

val flycastVerifiedStamp = layout.buildDirectory.file("flycast-core-verified.txt")

val verifyFlycastCore = tasks.register("verifyFlycastCore") {
    description = "Fails the build if a packaged Flycast core would crash Dreamcast on device."
    inputs.files(flycastCoreBinaries).withPropertyName("flycastCoreBinaries")
    inputs.files(rootProject.fileTree("buildSrc/src/main/kotlin"))
    outputs.file(flycastVerifiedStamp)

    doLast {
        FlycastCoreVerifier.verify(flycastCoreBinaries)
        flycastVerifiedStamp.get().asFile.apply {
            parentFile.mkdirs()
            writeText("ok\n")
        }
    }
}

// The LibretroDroid AAR is rebuilt by hand from an external checkout. Every older AAR still
// `dlcloses` the core (SIGABRT in its static destructors, or its code unmapped under the
// running GLThread) and/or lacks CoreWorkGuard. A rollback or a rebuild from a clean
// upstream checkout would bring those crashes back silently. See LibretroDroidBridgeVerifier.
val libretroDroidAar = rootProject.file(deps.libs.libretrodroid)

val libretroDroidVerifiedStamp = layout.buildDirectory.file("libretrodroid-bridge-verified.txt")

// Fully qualified instead of imported: an import line would shift every frozen entry of
// this file in config/ktlint/baseline.xml and make ktlintCheck report them as new.
val verifyLibretroDroidBridge =
    tasks.register("verifyLibretroDroidBridge") {
        description = "Fails the build if the packaged LibretroDroid bridge can unload a core or lacks CoreWorkGuard."
        inputs.file(libretroDroidAar).withPropertyName("libretroDroidAar")
        inputs.files(rootProject.fileTree("buildSrc/src/main/kotlin"))
        outputs.file(libretroDroidVerifiedStamp)

        doLast {
            com.swordfish.lemuroid.builder.LibretroDroidBridgeVerifier.verify(libretroDroidAar)
            libretroDroidVerifiedStamp.get().asFile.apply {
                parentFile.mkdirs()
                writeText("ok\n")
            }
        }
    }

afterEvaluate {
    tasks.matching { task ->
        val n = task.name
        (n.startsWith("merge", ignoreCase = true) && n.contains("NativeLibs", ignoreCase = true)) ||
            n.startsWith("package", ignoreCase = true) ||
            n.startsWith("bundle", ignoreCase = true)
    }.configureEach {
        if (name != verifyFlycastCore.name) {
            dependsOn(verifyFlycastCore)
        }
        if (name != verifyLibretroDroidBridge.name) {
            dependsOn(verifyLibretroDroidBridge)
        }
    }
}

// 17 cores shipped without the `lib` prefix, which the installer does not extract on a release install, and the
// APK was built for weeks from `.so` files that no pushed commit held. Neither showed up in a debug build, so the
// build checks both. See BundledCoresVerifier.
val coresRepoDir = rootProject.file("lemuroid-cores")
val coreIdSource = rootProject.file("retrograde-app-shared/src/main/java/com/swordfish/lemuroid/lib/library/CoreID.kt")
val coreDownloaderSource =
    rootProject.file("retrograde-app-shared/src/main/java/com/swordfish/lemuroid/lib/core/CoreDownloader.kt")

val verifyBundledCores =
    tasks.register("verifyBundledCores") {
        description = "Fails the build if a packaged core is not named lib*.so or disagrees with CoreID."
        doLast {
            com.swordfish.lemuroid.builder.BundledCoresVerifier.verifyNames(
                coresRepoDir,
                coreIdSource,
                listOf(project.file("src/main/jniLibs")),
            )
        }
    }

val verifyCoresPublished =
    tasks.register("verifyCoresPublished") {
        description = "Fails a release build whose cores are not committed, pushed and tagged."
        doLast {
            com.swordfish.lemuroid.builder.BundledCoresVerifier.verifyVersioned(
                coresRepoDir,
                coreIdSource,
                coreDownloaderSource,
            )
        }
    }

afterEvaluate {
    tasks.matching { task ->
        val n = task.name
        (n.startsWith("merge", ignoreCase = true) && n.contains("NativeLibs", ignoreCase = true)) ||
            n.startsWith("package", ignoreCase = true) ||
            n.startsWith("bundle", ignoreCase = true)
    }.configureEach {
        dependsOn(verifyBundledCores)
        if (name.contains("Release")) {
            dependsOn(verifyCoresPublished)
        }
    }
}

// O padkit (analógico do pad touch) usa kotlinx-datetime, que no JVM delega a java.time — API 26.
// Sem core library desugaring, montar o analógico em Android 5–7 lança NoClassDefFoundError e derruba
// todo jogo de N64, PSP, DOS, 3DS, Dreamcast, GameCube, Amiga (e PSX com DualShock). O R8 não resolve
// sozinho, e o lint não lê o bytecode das dependências. Só este módulo precisa do flag: é ele que gera o
// dex do APK e desugariza tudo o que empacota, inclusive os outros módulos do projeto.
// Ver docs/bugs/done/2026-10-05-padkit-kotlinx-datetime-java-time-android-7.md.
android {
    compileOptions {
        isCoreLibraryDesugaringEnabled = true
    }
}

dependencies {
    coreLibraryDesugaring(deps.libs.desugarJdkLibs)
}

// O haptics do padkit (raiz do pad touch da UI mobile) obtém o Vibrator com Context.getSystemService(Class) —
// API 23, sem guarda. No Android 5.0–5.1 a primeira composição da tela de jogo lança NoSuchMethodError: nenhum
// jogo abre, com ou sem gamepad, mesmo com a vibração desligada. O desugaring acima não cobre API de framework,
// e a 1.0.0 do padkit tem o mesmo código. A instrumentação troca, só nas classes do padkit, cada chamada por
// ContextCompat.getSystemService(Context, Class): mesma pilha de entrada e de saída (os frames não mudam), e
// abaixo da API 23 ela resolve o serviço pelo nome. Fica aqui, e não no buildSrc, porque o classloader do
// buildSrc é pai do que carrega o AGP: não enxerga a API de instrumentação sem sombrear a do AGP.
// Ver docs/bugs/done/2026-10-05-padkit-haptics-getsystemservice-android-5.md.
abstract class PadkitGetSystemServiceCompat :
    com.android.build.api.instrumentation.AsmClassVisitorFactory<
        com.android.build.api.instrumentation.InstrumentationParameters.None,
        > {
    override fun isInstrumentable(classData: com.android.build.api.instrumentation.ClassData): Boolean =
        classData.className.startsWith("gg.padkit.")

    override fun createClassVisitor(
        classContext: com.android.build.api.instrumentation.ClassContext,
        nextClassVisitor: org.objectweb.asm.ClassVisitor,
    ): org.objectweb.asm.ClassVisitor {
        val api = instrumentationContext.apiVersion.get()
        return object : org.objectweb.asm.ClassVisitor(api, nextClassVisitor) {
            override fun visitMethod(
                access: Int,
                name: String?,
                descriptor: String?,
                signature: String?,
                exceptions: Array<out String>?,
            ): org.objectweb.asm.MethodVisitor {
                val next = super.visitMethod(access, name, descriptor, signature, exceptions)
                return object : org.objectweb.asm.MethodVisitor(api, next) {
                    override fun visitMethodInsn(
                        opcode: Int,
                        owner: String?,
                        name: String?,
                        descriptor: String?,
                        isInterface: Boolean,
                    ) {
                        val isGetSystemServiceByClass =
                            opcode == org.objectweb.asm.Opcodes.INVOKEVIRTUAL &&
                                owner == "android/content/Context" &&
                                name == "getSystemService" &&
                                descriptor == "(Ljava/lang/Class;)Ljava/lang/Object;"
                        if (isGetSystemServiceByClass) {
                            super.visitMethodInsn(
                                org.objectweb.asm.Opcodes.INVOKESTATIC,
                                "androidx/core/content/ContextCompat",
                                "getSystemService",
                                "(Landroid/content/Context;Ljava/lang/Class;)Ljava/lang/Object;",
                                false,
                            )
                        } else {
                            super.visitMethodInsn(opcode, owner, name, descriptor, isInterface)
                        }
                    }
                }
            }
        }
    }
}

androidComponents {
    onVariants { variant ->
        variant.instrumentation.transformClassesWith(
            PadkitGetSystemServiceCompat::class.java,
            com.android.build.api.instrumentation.InstrumentationScope.ALL,
        ) {}
    }
}

// Os cinco maiores nucleos somam 122 dos 182 MiB de .so do APK de 32 bits. Com eles, a instalacao pela tela do
// Android pede cerca de 1,2 GB livres numa TV de 8 GB e falha com "O app nao foi instalado."; sem eles, cerca de 0,8 GB.
// Ficam sob demanda, baixados pelo CoreDownloader no primeiro jogo. O arm64 continua com todos.
// Fica no fim do arquivo para nao deslocar as linhas do baseline do ktlint.
// Ver docs/bugs/<estado>/2026-11-17-apk-nao-instala-fire-stick-e-tv-tcl/.
val coresSobDemanda32 = listOf("fbneo", "mame2003_plus", "puae", "ppsspp", "flycast")

android {
    packaging {
        jniLibs {
            excludes += coresSobDemanda32.map { "**/armeabi-v7a/lib${it}_libretro_android.so" }
        }
    }
}

androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        val variantName = variant.name.replaceFirstChar { it.uppercase() }
        val apkDir = variant.artifacts.get(com.android.build.api.artifact.SingleArtifact.APK)
        val verifyApkFootprint =
            tasks.register("verify${variantName}ApkFootprint") {
                description = "Fails the build if the 32-bit APK needs more storage than an 8 GB TV has to spare."
                inputs.dir(apkDir)
                doLast {
                    com.swordfish.lemuroid.builder.ApkFootprintVerifier.verify(apkDir.get().asFile)
                }
            }
        tasks.matching { it.name == "assemble$variantName" }.configureEach { dependsOn(verifyApkFootprint) }
    }
}
