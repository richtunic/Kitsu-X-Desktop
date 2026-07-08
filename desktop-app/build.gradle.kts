plugins {
    kotlin("multiplatform")
    alias(libs.plugins.compose.multiplatform)
    id("org.jetbrains.kotlin.plugin.compose")
    alias(kotlinx.plugins.serialization)
}

kotlin {
    jvm {
        mainRun {
            mainClass.set("MainKt")
        }
    }

    sourceSets {
        val jvmMain by getting {
            dependencies {
                implementation(projects.core.common)
                implementation(projects.core.archive)
                implementation(projects.coreMetadata)
                implementation(projects.domain)
                implementation(projects.data)
                implementation(projects.sourceApi)
                implementation(projects.sourceLocal)
                implementation(projects.i18n)
                implementation(projects.i18nAniyomi)
                implementation(projects.desktopStubs)

                implementation(compose.desktop.currentOs)
                implementation(compose.runtime)
                implementation(compose.foundation)
                implementation(compose.material3)
                implementation(compose.materialIconsExtended)

                implementation(libs.injekt)
                implementation(libs.rxjava)
                implementation(project.dependencies.platform(libs.coil.bom))
                implementation(libs.bundles.coil)
                implementation(libs.bundles.voyager)

                implementation(project.dependencies.platform(kotlinx.coroutines.bom))
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing")

                implementation(libs.sqldelight.jvm.driver)

                // Real source fetching and APK compatibility
                implementation("org.jsoup:jsoup:1.17.2")
                implementation("com.squareup.okhttp3:okhttp:4.12.0")
                implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.3")
                implementation("de.femtopedia.dex2jar:dex2jar:2.4.36")
                implementation("uk.co.caprica:vlcj:4.8.2")
            }
        }
    }
}

configurations.all {
    exclude(group = "org.jetbrains.kotlinx", module = "kotlinx-coroutines-android")
}

// Allow reflection into AWT internals for MPV --wid NSView embedding on macOS
afterEvaluate {
    tasks.withType<JavaExec>().configureEach {
        if (name == "jvmRun") {
            jvmArgs(
                "--add-opens=java.desktop/java.awt=ALL-UNNAMED",
                "--add-opens=java.desktop/sun.lwawt=ALL-UNNAMED",
                "--add-opens=java.desktop/sun.lwawt.macosx=ALL-UNNAMED"
            )
        }
    }
}
