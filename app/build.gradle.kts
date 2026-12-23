plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.joseph.angelus"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.joseph.angelus"
        minSdk = 26
        targetSdk = 34
        versionCode = 9
        versionName = "1.8.0"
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
}

dependencies {
    // 순수 Android 프레임워크만 사용 (외부 라이브러리 없음)
}
