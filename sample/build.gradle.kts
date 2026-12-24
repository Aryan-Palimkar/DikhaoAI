// A pretend chat app with made-up people, for testing and demos. It sends nothing anywhere.
plugins { id("com.android.application") }

android {
    namespace = "in.dikhao.sample"
    compileSdk = 36
    buildToolsVersion = "36.0.0"
    defaultConfig {
        applicationId = "in.dikhao.sample"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1"
    }
}

dependencies {
    implementation("androidx.activity:activity-ktx:1.12.4")
}
