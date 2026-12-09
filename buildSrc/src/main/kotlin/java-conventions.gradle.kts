// Shared by every module: Java 25 toolchain, JUnit, Error Prone and Spotless.
import net.ltgt.gradle.errorprone.errorprone

plugins {
  `java-library`
  id("net.ltgt.errorprone")
  id("com.diffplug.spotless")
}

val libs = versionCatalogs.named("libs")

group = "com.athleteengine"

java { toolchain { languageVersion = JavaLanguageVersion.of(25) } }

repositories { mavenCentral() }

dependencies {
  errorprone(libs.findLibrary("errorprone-core").get())
  testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<JavaCompile>().configureEach {
  options.compilerArgs.addAll(listOf("-Xlint:all,-processing,-serial", "-Werror"))
  options.errorprone.disableWarningsInGeneratedCode = true
}

tasks.withType<Test>().configureEach { useJUnitPlatform() }

spotless { java { googleJavaFormat("2.0.0") } }
