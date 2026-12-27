plugins {
    // AGP 9 trae Kotlin integrado: ya no se aplica org.jetbrains.kotlin.android.
    id("com.android.application") version "9.4.1" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.4.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
    id("com.diffplug.spotless") version "8.12.0"
}

// Formato: ./gradlew spotlessApply lo aplica y spotlessCheck falla si falta.
// Las reglas van aquí y no en .editorconfig: Gradle no detecta los cambios de
// ese fichero y seguiría dando por bueno el resultado anterior.
val ktlintVersion = "1.8.0"
val ktlintRules =
    mapOf(
        "ktlint_code_style" to "android_studio",
        "max_line_length" to "120",
        // Compose nombra las funciones @Composable con mayúscula inicial.
        "ktlint_function_naming_ignore_when_annotated_with" to "Composable",
        // Los imports con * son habituales en Compose (material3, foundation.layout...).
        "ktlint_standard_no-wildcard-imports" to "disabled"
    )

spotless {
    kotlin {
        target("app/src/**/*.kt")
        ktlint(ktlintVersion).editorConfigOverride(ktlintRules)
    }
    kotlinGradle {
        target("*.gradle.kts", "app/*.gradle.kts")
        ktlint(ktlintVersion).editorConfigOverride(ktlintRules)
    }
}
