import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

/** 版本号唯一来源：每次交付 versionCode +1，versionName 按 SemVer 递增。 */
val appVersionName = "1.18.0"

// 专用 release 签名密钥：路径与口令只放本机 local.properties（gitignore），不进仓库。
val localSigningProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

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
        versionCode = 36
        versionName = appVersionName
    }

    signingConfigs {
        // 专用 release 签名（1.15.1 起）：密钥在仓库外 HealthNote-keys/，缺失直接报错，不回退 debug 签名。
        // debug 与 release 共用同一签名，保持可互相覆盖安装且保留数据。
        create("release") {
            val storePath = localSigningProps.getProperty("healthnote.release.storeFile")
                ?: error("缺少签名配置：请在 local.properties 配置 healthnote.release.storeFile")
            val storePass = localSigningProps.getProperty("healthnote.release.storePassword")
                ?: error("缺少签名配置：请在 local.properties 配置 healthnote.release.storePassword")
            val ks = file(storePath)
            if (!ks.exists()) error("找不到 release 签名密钥：$storePath")
            storeFile = ks
            storePassword = storePass
            keyAlias = localSigningProps.getProperty("healthnote.release.keyAlias") ?: "healthnote"
            keyPassword = localSigningProps.getProperty("healthnote.release.keyPassword") ?: storePass
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
        release {
            // R8 混淆 + 资源压缩：体积从 ~22MB 降到 ~2MB
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        // 验收用共存测试版：独立包名 com.yue.health.test、应用名「健康手记（测试）」（见 src/staging/res），
        // 可与正式版同时安装且数据互不影响；混淆/压缩/签名与 release 完全一致。
        create("staging") {
            applicationIdSuffix = ".test"
            versionNameSuffix = "-test"
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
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
        resources.excludes += setOf(
            "/META-INF/{AL2.0,LGPL2.1}",
            // 非运行期必需的元数据：依赖 .version 标记、Kotlin 模块/工具元数据、协程调试探针
            "/META-INF/*.version",
            "/META-INF/*.kotlin_module",
            "/META-INF/com/android/build/gradle/app-metadata.properties",
            "/META-INF/version-control-info.textproto",
            "/DebugProbesKt.bin",
            "/kotlin-tooling-metadata.json"
        )
    }

    androidResources {
        // 仅中文使用：只保留 zh-rCN 语言资源（默认 values 始终保留）
        localeFilters += "zh-rCN"
    }
}

// APK 统一命名为 HealthNote-<versionName>-android[-debug].apk，版本号自动取 appVersionName。
androidComponents {
    onVariants { variant ->
        val suffix = when (variant.buildType) {
            "release" -> ""
            "staging" -> "-test"
            else -> "-debug"
        }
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

    // WebDAV 客户端（v1.17.2）：Android 自带 HttpURLConnection 拒绝 PROPFIND / MKCOL / MOVE，改用 OkHttp 以支持原子上传
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // 药品有效期提醒：每日一次本地检查（无常驻服务）
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    // 应用锁生物识别：biometric 1.1.0 会传递引入旧版 fragment 1.2.5，
    // 与 activity 1.13 的 ActivityResult 请求码不兼容（SAF 启动崩溃），需显式抬升 fragment。
    implementation("androidx.biometric:biometric:1.4.0")
    implementation("androidx.fragment:fragment:1.9.2")

    // 体检报告 PDF：内置查看走系统 PdfRenderer（体积 0）。解析入口已关闭（1.7.1 起），
    // PDFBox 仅编译与单测需要，不当做运行时依赖（否则会带入 ~5.8MB 的 BouncyCastle 与字体资源）。
    // 恢复解析功能时改回 implementation 并同步恢复 PdfTextExtractor.init 调用。
    compileOnly("com.tom-roush:pdfbox-android:2.0.27.0")
    testImplementation("com.tom-roush:pdfbox-android:2.0.27.0")

    testImplementation("junit:junit:4.13.2")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
