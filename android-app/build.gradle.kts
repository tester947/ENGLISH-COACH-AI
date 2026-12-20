buildscript {
    repositories { google() }
    // Newer R8 than AGP 8.13 bundles, so it can read Kotlin 2.4 metadata (needed by LiteRT-LM).
    dependencies { classpath("com.android.tools:r8:9.6.3") }
}

plugins {
    id("com.android.application") version "8.13.2" apply false
    id("org.jetbrains.kotlin.android") version "2.4.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.4.21" apply false
    id("com.google.devtools.ksp") version "2.3.16" apply false
}
