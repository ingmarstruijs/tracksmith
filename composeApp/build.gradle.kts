import java.io.File
import org.gradle.api.tasks.Exec
import org.gradle.api.tasks.JavaExec
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.serialization)
}

kotlin {
    jvmToolchain(17)

    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    jvm("desktop") {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.filekit.dialogs.compose)
        }
        val androidMain by getting {
            kotlin.srcDir("src/deviceMain/kotlin")
            dependencies {
                implementation(libs.androidx.activity.compose)
            }
        }
        val desktopMain by getting {
            kotlin.srcDir("src/deviceMain/kotlin")
            dependencies {
                implementation(compose.desktop.currentOs)
            }
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.core)
        }
    }
}

android {
    namespace = "app.tracksmith"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }
    defaultConfig {
        applicationId = "app.tracksmith"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
        externalNativeBuild {
            cmake {
                arguments += listOf("-DANDROID_STL=c++_static")
            }
        }
    }
    externalNativeBuild {
        cmake {
            path = file("src/androidMain/cpp/CMakeLists.txt")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

compose.desktop {
    application {
        mainClass = "app.tracksmith.MainKt"
    }
}

val compileDesktopAudio = tasks.register<Exec>("compileDesktopAudio") {
    val outFile = layout.buildDirectory.file("native/tracksmith_audio.dll").get().asFile
    val source = file("src/native/tracksmith_audio.c")
    onlyIf { findZig() != null }
    inputs.file(source)
    inputs.file("src/native/miniaudio.h")
    outputs.file(outFile)
    doFirst {
        val zig = findZig() ?: return@doFirst
        outFile.parentFile.mkdirs()
        val javaHome = File(System.getProperty("java.home"))
        val include = listOf(javaHome.resolve("include"), javaHome.parentFile.resolve("include"))
            .first { it.resolve("jni.h").isFile }
        commandLine(
            zig.absolutePath,
            "cc",
            "-shared",
            "-O2",
            "-I",
            include.absolutePath,
            "-I",
            include.resolve("win32").absolutePath,
            "-o",
            outFile.absolutePath,
            source.absolutePath,
        )
    }
}

fun findZig(): File? {
    val tools = rootProject.file("tools")
    val nested = tools.listFiles().orEmpty()
    return nested.firstNotNullOfOrNull { dir ->
        dir.resolve("zig.exe").takeIf { it.isFile }
    }
}

tasks.withType<JavaExec>().configureEach {
    dependsOn(compileDesktopAudio)
    val dll = layout.buildDirectory.file("native/tracksmith_audio.dll").get().asFile
    systemProperty("tracksmith.native", dll.absolutePath)
}
