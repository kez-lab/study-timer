pluginManagement {
    val afsmVersion = providers.gradleProperty("afsmVersion").get()
    plugins { id("io.github.kez-lab.afsm.graph") version afsmVersion }
    repositories {
        maven(rootDir.resolve(".local/m2")) {
            content {
                includeGroup("io.github.kez-lab.afsm.graph")
                includeModuleByRegex("io.github.kez-lab", "afsm-.*")
            }
        }
        mavenLocal {
            content {
                includeGroup("io.github.kez-lab.afsm.graph")
                includeModuleByRegex("io.github.kez-lab", "afsm-.*")
            }
        }
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven(rootDir.resolve(".local/m2")) {
            content { includeModuleByRegex("io.github.kez-lab", "afsm-.*") }
        }
        mavenLocal { content { includeModuleByRegex("io.github.kez-lab", "afsm-.*") } }
        google()
        mavenCentral()
    }
}

rootProject.name = "StudyTimer"
include(":app")
