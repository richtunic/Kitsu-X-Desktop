plugins {
    id("mihon.library")
    kotlin("multiplatform")
    kotlin("plugin.serialization")
}

android {
    namespace = "tachiyomi.core.metadata"

    defaultConfig {
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")
    }
}

kotlin {
    androidTarget()
    jvm()

    sourceSets {
        val commonMain by getting {
            dependencies {
                implementation(projects.sourceApi)
                implementation(kotlinx.bundles.serialization)
            }
        }
        val androidMain by getting {
            dependencies {
            }
        }
        val jvmMain by getting {
            dependencies {
                implementation(projects.desktopStubs)
            }
        }
    }
}
