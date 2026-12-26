plugins {
    `kotlin-dsl`
}

group = "com.petu.buildlogic"

dependencies {
    // `implementation`, not `compileOnly`: pluginManager.apply("com.android.application")
    // etc. at runtime needs these plugin classes (and their META-INF/gradle-plugins
    // descriptors) on build-logic's own runtime classpath, not just available for
    // this module's own compilation.
    implementation(libs.android.gradlePlugin)
    implementation(libs.compose.compiler.gradlePlugin)
    implementation(libs.ksp.gradlePlugin)
    implementation(libs.hilt.gradlePlugin)

    // Raise the minimum versions of affected transitive libraries on the convention plugin host classpath.
    constraints {
        implementation("com.google.guava:guava:${libs.versions.guavaJre.get()}") {
            because("GHSA-xxph-c9ww-hj94")
        }
        implementation("org.apache.commons:commons-lang3:3.18.0") {
            because("GHSA-j288-q9x7-2f5v")
        }
        implementation("org.bitbucket.b_c:jose4j:0.9.6") {
            because("GHSA-3677-xxcr-wjqv")
        }
        implementation("org.bouncycastle:bcpkix-jdk18on:1.85") {
            because("GHSA-wg6q-6289-32hp and alignment with bcprov")
        }
        implementation("org.bouncycastle:bcprov-jdk18on:1.85") {
            because("GHSA-9pwp-9qqc-pr26, GHSA-cggx-vw4r-j93f and GHSA-qp49-qgx5-5m26")
        }
        implementation("org.jdom:jdom2:2.0.6.1") {
            because("GHSA-2363-cqg2-863c")
        }
    }

    testImplementation(gradleTestKit())
    testImplementation(libs.junit)
}

gradlePlugin {
    plugins {
        register("verification") {
            id = "petu.verification"
            implementationClass = "petu.buildlogic.PetuVerificationConventionPlugin"
        }
        register("androidApplication") {
            id = "petu.android.application"
            implementationClass = "petu.buildlogic.PetuAndroidApplicationConventionPlugin"
        }
        register("androidLibrary") {
            id = "petu.android.library"
            implementationClass = "petu.buildlogic.PetuAndroidLibraryConventionPlugin"
        }
        register("androidFeature") {
            id = "petu.android.feature"
            implementationClass = "petu.buildlogic.PetuAndroidFeatureConventionPlugin"
        }
        register("compose") {
            id = "petu.compose"
            implementationClass = "petu.buildlogic.PetuComposeConventionPlugin"
        }
        register("hilt") {
            id = "petu.hilt"
            implementationClass = "petu.buildlogic.PetuHiltConventionPlugin"
        }
        register("room") {
            id = "petu.room"
            implementationClass = "petu.buildlogic.PetuRoomConventionPlugin"
        }
    }
}
