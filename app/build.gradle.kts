import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

/** 版本号唯一来源：每次交付 versionCode +1，versionName 按 SemVer 递增。 */
val appVersionName = "1.12.1"

android {
    namespace = "com.yue.health"

    compileSdk = 37
    compileSdkMinor = 1

    testOptions {
        // PDFBox-Android 静态块会调用 android.util.Log；JVM 单测放行 stub 默认值
        unitTests.isReturnDefaultValues = true
    }

    defaultConfig {
        applicationId = "com.yue.health"
        minSdk = 26
        targetSdk = 37
        versionCode = 26
        versionName = appVersionName
    }

    signingConfigs {
        // 个人自用签名：复用本机 Android 调试证书，保证 release 包可直接覆盖安装调试包（数据不丢）。
        create("local") {
            val debugKeystore = File(System.getProperty("user.home"), ".android/debug.keystore")
            if (debugKeystore.exists()) {
                storeFile = debugKeystore
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            // R8 混淆 + 资源压缩：体积从 ~22MB 降到 ~2MB
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("local")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
    }
}

// APK 统一命名为 HealthNote-<versionName>-android[-debug].apk，版本号自动取 appVersionName。
androidComponents {
    onVariants { variant ->
        val suffix = if (variant.buildType == "release") "" else "-debug"
        variant.outputs.forEach { output ->
            @Suppress("UNCHECKED_CAST")
            (output as com.android.build.api.variant.impl.VariantOutputImpl).outputFileName.set(
                "HealthNote-$appVersionName-android$suffix.apk"
            )
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")

    implementation(platform("androidx.compose:compose-bom:2026.11.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")

    // 图标库已不再随 BOM 升级，固定最后一个发布版本
    implementation("androidx.compose.material:material-icons-extended:1.7.8")

    implementation("androidx.navigation:navigation-compose:2.10.2")

    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")

    implementation("androidx.datastore:datastore-preferences:1.3.0")

    // 药品有效期提醒：每日一次本地检查（无常驻服务）
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    // 应用锁生物识别：biometric 1.1.0 会传递引入旧版 fragment 1.2.5，
    // 与 activity 1.13 的 ActivityResult 请求码不兼容（SAF 启动崩溃），需显式抬升 fragment。
    implementation("androidx.biometric:biometric:1.4.0")
    implementation("androidx.fragment:fragment:1.9.2")

    // 体检报告 PDF：内置查看走系统 PdfRenderer（体积 0），文本提取用 PDFBox-Android（纯 Java）
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")

    testImplementation("junit:junit:4.13.2")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
