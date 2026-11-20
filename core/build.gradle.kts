import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Pure Kotlin/JVM domain module: no Android or PICO imports (TECH-01).
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_11)
    }
}

dependencies {
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
}

// Content, prop, clip, voice, music and sound tests read the real app assets (FR-21, ClipCompletenessTest, VoiceFilesTest,
// MusicFilesTest, SfxFilesTest).
tasks.test {
    val assets = rootProject.file("app/src/main/assets")
    mapOf("contentDir" to "content", "propsDir" to "props", "videoDir" to "video", "voiceDir" to "voice", "musicDir" to "music", "sfxDir" to "sfx").forEach { (property, folder) ->
        val dir = assets.resolve(folder)
        systemProperty(property, dir.absolutePath)
        inputs.dir(dir).withPropertyName(property).withPathSensitivity(PathSensitivity.RELATIVE)
    }
    // The clip ids still waiting for video; the content editor (tools/content_editor) keeps it up to date.
    val pending = rootProject.file("docs/video/pending-clips.txt")
    systemProperty("pendingClips", pending.absolutePath)
    inputs.file(pending).withPropertyName("pendingClips").withPathSensitivity(PathSensitivity.NONE)
}
