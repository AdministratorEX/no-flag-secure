plugins {
    id("com.android.application")
}

android {
    namespace = "io.github.noflagsecure"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.noflagsecure"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // 用 debug 签名，保证产出的 APK 可以直接安装（模块不需要上架，签名只用于安装校验）
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    // 只编译期使用：运行时的 Xposed API 由 LSPosed 注入
    compileOnly("de.robv.android.xposed:api:82")
}
