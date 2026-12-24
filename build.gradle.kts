plugins {
    // AGP dan plugin Kotlin harus dideklarasikan berdampingan di root agar
    // masuk classloader yang sama; kalau AGP hanya di app, KGP 2.2.10 gagal
    // membuat KotlinAndroidTarget (BaseVariant tidak ketemu) di AGP 9.5.
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
