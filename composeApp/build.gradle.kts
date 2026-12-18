import java.io.File
import org.gradle.api.tasks.Exec
import org.gradle.api.tasks.JavaExec
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.serialization)
}

kotlin {
    jvmToolchain(17)

    android {
        namespace = "app.tracksmith.shared"
        minSdk = 26
        compileSdk {
            version = release(37) {
                minorApiLevel = 1
            }
        }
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
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
            implementation(libs.compose.animation)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.filekit.dialogs.compose)
        }
        val androidMain by getting {
            kotlin.srcDir("src/deviceMain/kotlin")
            dependencies {
                implementation(libs.androidx.core.ktx)
            }
        }
        val desktopMain by getting {
            kotlin.srcDir("src/deviceMain/kotlin")
            dependencies {
                implementation(libs.compose.desktop)
            }
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.core)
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
