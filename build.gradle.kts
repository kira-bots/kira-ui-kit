import org.gradle.api.publish.PublishingExtension

plugins {
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.android.kmp.library) apply false
}

val kitVersion = providers.gradleProperty("version")
    .orElse(providers.environmentVariable("KIT_VERSION"))
    .orElse("0.2.0-rc.1")
    .get()
    .removePrefix("v")

subprojects {
    group = "dev.kira.ui"
    version = kitVersion

    plugins.withId("maven-publish") {
        extensions.configure<PublishingExtension> {
            repositories {
                maven {
                    name = "GitHubPackages"
                    url = uri("https://maven.pkg.github.com/kira-bots/kira-ui-kit")
                    credentials {
                        username = System.getenv("GITHUB_ACTOR") ?: findProperty("gpr.user")?.toString().orEmpty()
                        password = System.getenv("GITHUB_TOKEN") ?: findProperty("gpr.key")?.toString().orEmpty()
                    }
                }
            }
        }
    }
}
