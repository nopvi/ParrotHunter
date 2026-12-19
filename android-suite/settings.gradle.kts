pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "ParrotHunter"
include(":app", ":core", ":terminal", ":store", ":dex-manager", ":terminal-emulator", ":terminal-view")
project(":terminal-emulator").projectDir = file("terminal/vendor/terminal-emulator")
project(":terminal-view").projectDir = file("terminal/vendor/terminal-view")
