import groovy.json.JsonSlurper
import java.util.zip.ZipFile

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "dev.chroma.smoke"
    compileSdk = 37
    defaultConfig {
        applicationId = "dev.chroma.photos"
        minSdk = 26
        targetSdk = 37
        versionCode = 16
        versionName = "0.16"
    }
    buildTypes {
        // Se instala junto a la versión publicada.
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-prueba"
            resValue("string", "app_name", "CHROMA prueba")
        }
        // Sin firma: la añade tools/sign.sh con una clave que Gradle nunca ve.
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
            resValue("string", "app_name", "CHROMA")
        }
    }
    buildFeatures {
        compose = true
        resValues = true
    }
    // Ofrece los idiomas disponibles en los ajustes de la app desde Android 13.
    androidResources {
        generateLocaleConfig = true
        // Sin los idiomas de las bibliotecas, que harían elegir el inglés aunque el español sea el segundo idioma del teléfono.
        localeFilters += listOf("en", "es")
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        // ReleaseNotesTest reads them, so a change there must run the tests again.
        unitTests.all { it.inputs.dir(rootProject.file("fastlane/metadata/android")) }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// Reúne los avisos de licencia que cada biblioteca incluye en su AAR en un único recurso.
abstract class LicenseNotices : DefaultTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val libraries: ConfigurableFileCollection
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE)
    abstract val notice: RegularFileProperty
    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @TaskAction
    fun collect() {
        val texts = sortedMapOf<String, String>()
        for (file in libraries.files.sortedBy { it.name }) ZipFile(file).use { zip ->
            val index = zip.getEntry("third_party_licenses.json") ?: return@use
            val bytes = zip.getInputStream(zip.getEntry("third_party_licenses.txt")).readBytes()
            @Suppress("UNCHECKED_CAST")
            val entries = JsonSlurper().parse(zip.getInputStream(index)) as Map<String, Map<String, Int>>
            for ((name, range) in entries) {
                texts.putIfAbsent(name, String(bytes, range.getValue("start"), range.getValue("length")).trim())
            }
        }
        check(texts.isNotEmpty()) { "No se encontraron avisos de licencia" }
        output.file("licencias.txt").get().asFile.writeText(buildString {
            append(notice.get().asFile.readText().trim())
            // Muchos componentes comparten el mismo texto.
            for ((text, names) in texts.entries.groupBy({ it.value }, { it.key })) {
                append("\n\n\n== ").append(names.joinToString(", ")).append(" ==\n\n").append(text)
            }
            append("\n")
        })
    }
}

androidComponents.onVariants { variant ->
    val task = tasks.register<LicenseNotices>("${variant.name}LicenseNotices") {
        libraries.from(variant.runtimeConfiguration.incoming.artifactView {
            attributes.attribute(Attribute.of("artifactType", String::class.java), "aar")
        }.files)
        notice = layout.projectDirectory.file("licencias.txt")
    }
    variant.sources.assets?.addGeneratedSourceDirectory(task, LicenseNotices::output)
}

dependencies {
    implementation("com.caverock:androidsvg-aar:1.4")
    implementation("com.google.mlkit:face-detection:16.1.7")
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.compose.material3:material3")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
}

dependencies {
    val media3Version = "1.11.2"
    for (module in listOf("exoplayer", "effect", "transformer", "ui")) {
        implementation("androidx.media3:media3-$module:$media3Version")
    }
}
