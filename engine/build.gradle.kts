import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.component.ProjectComponentIdentifier

// The domain: plain Java, no framework (ADR 0003).
plugins { id("java-conventions") }

dependencies {
  testImplementation(platform(libs.junit.bom))
  testImplementation("org.junit.jupiter:junit-jupiter")
  testImplementation(libs.assertj.core)
}

val verifyFrameworkFree =
    tasks.register("verifyFrameworkFree") {
      group = "verification"
      description = "Fails if engine depends on Spring or on any other module of this build."
      val selfPath = project.path
      val resolvedComponentIds =
          listOf("compileClasspath", "runtimeClasspath", "testCompileClasspath", "testRuntimeClasspath").map { name ->
            configurations.named(name).flatMap { conf ->
              conf.incoming.artifacts.resolvedArtifacts.map { artifacts ->
                artifacts.map { it.id.componentIdentifier }
              }
            }
          }
      doLast {
        val offenders =
            resolvedComponentIds
                .flatMap { it.get() }
                .filter { id ->
                  (id is ModuleComponentIdentifier && id.group.startsWith("org.springframework")) ||
                      (id is ProjectComponentIdentifier && id.projectPath != selfPath)
                }
                .map { it.displayName }
                .distinct()
        if (offenders.isNotEmpty()) {
          throw GradleException(
              "engine must stay framework-free (ADR 0003) but depends on: " +
                  offenders.joinToString())
        }
      }
    }

tasks.check { dependsOn(verifyFrameworkFree) }
