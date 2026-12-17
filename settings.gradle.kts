pluginManagement {
    repositories {
        google()
        // Google's Maven Central mirror: avoids the HTTP 429 rate limits CI runners hit on repo.maven.apache.org
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
    }
}
rootProject.name = "LabsAI"
include(":app")
