plugins {
    id("petu.android.feature")
    id("petu.room")
    alias(libs.plugins.kotlinx.serialization)
}

android {
    namespace = "com.example.petu.feature.todo"
}

dependencies {
    // :core:common/:core:designsystem/:core:miniapp aren't used yet - this slice is
    // data-layer only (Room db + repository). They'll come back in P6.3/P6.4 when
    // there's a MiniApp implementation and screens to add them for.
    implementation(project(":core:database"))

    implementation(libs.kotlinx.serialization.json)
}
