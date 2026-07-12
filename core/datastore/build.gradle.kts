plugins {
    id("petu.android.library")
    id("petu.hilt")
}

android {
    namespace = "com.example.petu.core.datastore"
}

dependencies {
    api(libs.androidx.datastore.preferences)
}
