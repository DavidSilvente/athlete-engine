plugins { id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0" }

rootProject.name = "athlete-engine"

include("engine", "web", "api", "frontend", "persistence", "app")
