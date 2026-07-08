plugins {
    id("mihon.library")
    kotlin("multiplatform")
    kotlin("plugin.serialization")
}

android {
    namespace = "eu.kanade.tachiyomi.core.common"
}

kotlin {
    androidTarget()
    jvm()

    sourceSets {
        val commonMain by getting {
            dependencies {
                implementation(projects.i18n)

                api(libs.rxjava)

                api(libs.okhttp.core)
                api(libs.okhttp.logging)
                api(libs.okhttp.brotli)
                api(libs.okhttp.dnsoverhttps)
                api(libs.okio)

                implementation(libs.unifile)

                implementation(project.dependencies.platform(kotlinx.coroutines.bom))
                api(kotlinx.coroutines.core)
                api(kotlinx.serialization.json)
                api(kotlinx.serialization.json.okio)

                implementation(libs.jsoup)

                // Sort
                implementation(libs.natural.comparator)
            }
        }

        val androidMain by getting {
            dependencies {
                api(libs.logcat)

                implementation(libs.image.decoder)

                implementation(libs.libarchive)

                api(libs.preferencektx)

                // JavaScript engine
                implementation(libs.bundles.js.engine)

                // FFmpeg-kit
                implementation(aniyomilibs.ffmpeg.kit)
            }
        }

        val jvmMain by getting {
            dependencies {
                implementation(projects.desktopStubs)
            }
        }

        val commonTest by getting {
            dependencies {
                implementation(libs.bundles.test)
            }
        }
    }

    compilerOptions {
        freeCompilerArgs.addAll(
            "-opt-in=kotlinx.coroutines.ExperimentalCoroutinesApi",
            "-opt-in=kotlinx.serialization.ExperimentalSerializationApi",
        )
    }
}
