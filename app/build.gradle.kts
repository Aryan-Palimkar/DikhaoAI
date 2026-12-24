plugins { id("com.android.application") version "9.5.3" }

android {
    namespace = "in.dikhao.app"
    compileSdk = 36
    buildToolsVersion = "36.0.0"
    defaultConfig {
        applicationId = "in.dikhao.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1"
    }
}

dependencies { testImplementation("junit:junit:4.13.2") }
