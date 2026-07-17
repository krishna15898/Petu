plugins {
    id("petu.android.feature")
    id("petu.room")
}

android {
    namespace = "com.example.petu.feature.notes"
}

dependencies {
    // :core:common/:core:designsystem/:core:ui/:core:miniapp aren't used yet - this
    // slice is data-layer only (Room db + FTS + repository). They'll come back in
    // P7.2 when there's a MiniApp implementation and screens to add them for.
    implementation(project(":core:database"))
}
