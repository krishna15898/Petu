plugins {
    id("petu.android.library")
    id("petu.hilt")
}

android {
    namespace = "com.mrperfectlyfine.petu.core.datastore"
}

dependencies {
    api(libs.androidx.datastore.preferences)
}
