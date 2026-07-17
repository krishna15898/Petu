plugins {
    id("petu.android.feature")
    id("petu.room")
}

android {
    namespace = "com.example.petu.feature.period"
}

dependencies {
    // :core:common/:core:designsystem/:core:ui/:core:miniapp aren't used yet - this
    // slice is data-layer only (Room db + repository). They'll come back in P11.2
    // when there's a MiniApp implementation and screens to add them for (mirrors
    // P6.2/P7.1's exact reasoning).
    implementation(project(":core:database"))
}
