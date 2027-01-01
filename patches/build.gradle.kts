group = "app.frgram"
version = "0.2.0"

patches {
    about {
        name = "FRgram Patches"
        description = "Unified FRgram + HushGram patches for Instagram, built for Morphe. Includes all FRgram patches and all 222 HushGram patches in one independent bundle."
        source = "https://github.com/farizmohd70/FRgram"
        author = "farizmohd70"
        contact = "https://github.com/farizmohd70/FRgram/issues"
        website = "https://github.com/farizmohd70/FRgram"
        license = "GNU General Public License v3.0, with additional GPL section 7 requirements"
    }
}

val safeBouncyCastleVersion = libs.versions.bouncycastle.get()
val safeGuavaVersion = libs.versions.guava.get()

configurations.configureEach {
    resolutionStrategy.eachDependency {
        if (requested.group == "org.bouncycastle") {
            useVersion(safeBouncyCastleVersion)
            because("The build classpath must use the reviewed Bouncy Castle release.")
        }
        if (requested.group == "com.google.guava" && requested.name == "guava") {
            useVersion(safeGuavaVersion)
            because("The build classpath must use the reviewed Guava release.")
        }
    }
}

dependencies {
    compileOnly(libs.morphe.patcher)

    // Used by JsonGenerator.
    implementation(libs.gson)

    // Required due to smali, or build fails.
    implementation(libs.guava)

    // Android API stubs defined here.
    compileOnly(project(":patches:stub"))

    testImplementation("junit:junit:4.13.2")
    testImplementation(libs.morphe.patcher)
    testImplementation("com.android.tools.build:apksig:9.1.1")
}

tasks {
    register<JavaExec>("generatePatchesList") {
        description = "Build patch with patch list"
        dependsOn(jar)
        classpath = sourceSets["main"].runtimeClasspath
        mainClass.set("app.morphe.util.PatchListGeneratorKt")
        args(project.version.toString())
    }

    publish {
        dependsOn("generatePatchesList")
    }
}
