import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose)
    alias(libs.plugins.ksp)
}

val appVersion = "1.0.0"

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":youtube"))
    implementation(project(":audio"))

    implementation(compose.desktop.currentOs)
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui)
    implementation(libs.compose.animation)
    implementation(libs.navigation.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.room.runtime)
    implementation(libs.sqlite.bundled)
    ksp(libs.room.compiler)
    implementation(libs.haze)
    implementation(libs.haze.blur)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.okhttp)
    implementation(libs.reorderable)
    implementation(libs.jna)
    implementation(libs.jna.platform)

    testImplementation(libs.junit)
}

compose.desktop {
    application {
        mainClass = "app.ammusic.MainKt"
        jvmArgs += listOf("-Xss2m", "-XX:+UseG1GC", "-Dsun.java2d.d3d=false")

        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe)
            packageName = "AM Music"
            packageVersion = appVersion
            description = "YouTube Music player"
            vendor = "mochiiwuff"
            copyright = "GPL-3.0"
            licenseFile.set(rootProject.file("LICENSE"))
            modules("java.instrument", "java.management", "java.naming", "java.net.http", "java.sql", "jdk.crypto.ec", "jdk.unsupported")

            windows {
                iconFile.set(project.file("icons/am-music.ico"))
                menuGroup = "AM Music"
                shortcut = true
                dirChooser = true
                perUserInstall = true
                upgradeUuid = "6d5c8f0e-2f4a-4c8e-9a51-3b7c1e0d9f42"
            }
        }

        buildTypes.release.proguard {
            isEnabled.set(false)
        }
    }
}
