plugins {
    id("mihon.library")
    kotlin("multiplatform")
    kotlin("plugin.serialization")
}

android {
    namespace = "tachiyomi.domain"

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
                implementation(projects.core.common)

                implementation(project.dependencies.platform(kotlinx.coroutines.bom))
                implementation(kotlinx.bundles.coroutines)
                implementation(kotlinx.bundles.serialization)

                implementation(libs.unifile)

                implementation(project.dependencies.platform(composeLibs.bom))
                implementation(composeLibs.runtime)
                implementation(androidx.paging.common)
            }
        }
        val androidMain by getting {
            dependencies {
                api(libs.sqldelight.android.paging)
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
                implementation(kotlinx.coroutines.test)
            }
        }
    }
}
