plugins {
    id("mihon.library")
    kotlin("multiplatform")
    kotlin("plugin.serialization")
    alias(libs.plugins.sqldelight)
}

android {
    namespace = "tachiyomi.data"

    defaultConfig {
        consumerProguardFiles("consumer-rules.pro")
    }
}

sqldelight {
    databases {
        create("Database") {
            packageName.set("tachiyomi.data")
            dialect(libs.sqldelight.dialects.sql)
            schemaOutputDirectory.set(project.file("./src/commonMain/sqldelight"))
            srcDirs.from(project.file("./src/commonMain/sqldelight"))
        }
        create("AnimeDatabase") {
            packageName.set("tachiyomi.mi.data")
            dialect(libs.sqldelight.dialects.sql)
            schemaOutputDirectory.set(project.file("./src/commonMain/sqldelightanime"))
            srcDirs.from(project.file("./src/commonMain/sqldelightanime"))
        }
    }
}

kotlin {
    androidTarget()
    jvm()

    sourceSets {
        val commonMain by getting {
            dependencies {
                implementation(projects.sourceApi)
                implementation(projects.domain)
                implementation(projects.core.common)

                api(libs.sqldelight.coroutines)
                implementation(androidx.paging.common)
            }
        }
        val androidMain by getting {
            dependencies {
                api(libs.sqldelight.android.driver)
                api(libs.sqldelight.android.paging)
            }
        }
        val jvmMain by getting {
            dependencies {
                api(libs.sqldelight.jvm.driver)
                implementation(projects.desktopStubs)
            }
        }
    }
}
