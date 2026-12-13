pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // 네이버 지도 SDK 는 네이버 저장소에서만 받는다.
        maven {
            url = uri("https://repository.map.naver.com/archive/maven")
            content { includeGroup("com.naver.maps") }
        }
    }
}

rootProject.name = "Health"
include(":app")
