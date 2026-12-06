plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

/** 版本号单一来源：改这里即可，APK 文件名与安装包版本同步更新 */
val appVersionName = "0.6.2"
val appVersionCode = 26

android {
    namespace = "com.smbmusic.tv"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.smbmusic.tv"
        minSdk = 23
        targetSdk = 35
        versionCode = appVersionCode
        versionName = appVersionName
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "META-INF/DEPENDENCIES")
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.documentfile:documentfile:1.0.1")

    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.tv:tv-material:1.0.0")

    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-ui:1.4.1")

    implementation("eu.agno3.jcifs:jcifs-ng:2.1.10")
    implementation("org.slf4j:slf4j-api:1.7.36")
    implementation("org.slf4j:slf4j-simple:1.7.36")

    // 歌名拼音匹配（拼音全拼 / 首字母搜索）
    implementation("com.belerweb:pinyin4j:2.5.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.mockito:mockito-core:5.14.2")
}

/** 输出的 APK 文件名带版本号：SMBTvMusic-v0.1.1-debug.apk */
androidComponents {
    onVariants { variant ->
        val variantName = variant.name
        val assembleTask = "assemble" + variantName.replaceFirstChar { it.uppercase() }
        val outDir = layout.buildDirectory.dir("outputs/apk/$variantName").get().asFile
        val apkName = "SMBTvMusic-v$appVersionName-$variantName.apk"

        tasks.matching { it.name == assembleTask }.configureEach {
            doLast {
                outDir.listFiles { f -> f.isFile && f.extension == "apk" && f.name != apkName }
                    ?.forEach { f ->
                        f.copyTo(outDir.resolve(apkName), overwrite = true)
                        f.delete()
                    }
            }
        }
    }
}
