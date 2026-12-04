plugins {
    id("com.android.application")
}

android {
    namespace = "com.endlessworld.watchaudio"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.endlessworld.watchaudio"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources {
            // META-INF/xposed/* 是 libxposed 的模块描述文件，必须原样进 APK。
            merges += "META-INF/xposed/*"
        }
    }

    lint {
        // CI 上没有完整 SDK 环境，abortOnError 会让 release 构建莫名其妙失败。
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    compileOnly("io.github.libxposed:api:102.0.0")
}
