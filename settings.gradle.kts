pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // Opt-in private updater repository. No credentials are embedded in the app.
        run {
            require(!providers.environmentVariable("N2K02_PACKAGES_TOKEN").orNull.isNullOrBlank()) {
                "Shared libraries require N2K02_PACKAGES_TOKEN"
            }
            maven {
                name = "N2K02PrivateUpdater"
                url = uri("https://maven.pkg.github.com/N2K02/n2k02updater")
                credentials {
                    username = "N2K02"
                    password = providers.environmentVariable("N2K02_PACKAGES_TOKEN").orNull
                }
                content { includeModule("dev.n2k02", "updater") }
            }
            run {
                maven {
                    name = "N2K02PrivateNetworkCore"
                    url = uri("https://maven.pkg.github.com/N2K02/n2k02NetworkCore")
                    credentials {
                        username = "N2K02"
                        password = providers.environmentVariable("N2K02_PACKAGES_TOKEN").orNull
                    }
                    content { includeModule("dev.n2k02", "networkcore") }
                }
            }
            run {
                maven {
                    name = "N2K02PrivateTheme"
                    url = uri("https://maven.pkg.github.com/N2K02/n2k02theme")
                    credentials {
                        username = "N2K02"
                        password = providers.environmentVariable("N2K02_PACKAGES_TOKEN").orNull
                    }
                    content { includeModule("dev.n2k02", "theme") }
                }
            }
        }
    }
}

rootProject.name = "MRadio"
include(":app")
