// The React SPA (ADR 0009). npm builds, lints and tests it; the jar carries the build under
// static/app/, where the application serves it at /app/.
import com.github.gradle.node.npm.task.NpmTask

plugins {
  id("java-conventions")
  alias(libs.plugins.node)
}

node {
  download = true
  version = "24.23.0"
  npmInstallCommand = "ci"
}

val sources = listOf("src", "index.html", "package.json", "package-lock.json", "vite.config.ts")
val tsconfigs = fileTree(projectDir) { include("tsconfig*.json", ".oxlintrc.json") }

val buildSpa =
    tasks.register<NpmTask>("buildSpa") {
      group = "build"
      description = "Type-checks and bundles the SPA into build/spa."
      dependsOn(tasks.npmInstall)
      args = listOf("run", "build")
      inputs.files(sources, tsconfigs)
      outputs.dir(layout.buildDirectory.dir("spa"))
    }

val lintSpa =
    tasks.register<NpmTask>("lintSpa") {
      group = "verification"
      dependsOn(tasks.npmInstall)
      args = listOf("run", "lint")
      inputs.files(sources, tsconfigs)
      outputs.upToDateWhen { true }
    }

val testSpa =
    tasks.register<NpmTask>("testSpa") {
      group = "verification"
      dependsOn(tasks.npmInstall)
      args = listOf("run", "test")
      inputs.files(sources, tsconfigs)
      outputs.upToDateWhen { true }
    }

tasks.check { dependsOn(lintSpa, testSpa) }

tasks.processResources { from(buildSpa) { into("static/app") } }
