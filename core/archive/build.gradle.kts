plugins {
    id("mihon.library")
    kotlin("multiplatform")
    kotlin("plugin.serialization")
}

android {
    namespace = "mihon.core.archive"
}

kotlin {
    androidTarget()
    jvm()

    sourceSets {
        val commonMain by getting {
            dependencies {
                implementation(libs.jsoup)
                implementation(libs.unifile)
            }
        }
        val androidMain by getting {
            dependencies {
                implementation(libs.libarchive)
            }
        }
        val jvmMain by getting {
            dependencies {
                implementation(projects.desktopStubs)
            }
        }
    }
}
