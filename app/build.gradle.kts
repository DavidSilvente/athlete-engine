// Wires engine and adapters into the deployable Spring Boot application.
plugins {
  id("spring-conventions")
  alias(libs.plugins.spring.boot)
}

dependencies {
  implementation(project(":engine"))
  implementation(project(":web"))
  implementation(project(":api"))
  implementation(project(":persistence"))
  implementation("org.springframework.boot:spring-boot-starter-actuator")

  testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
  testImplementation("org.springframework.boot:spring-boot-starter-flyway")
  testImplementation("org.springframework.boot:spring-boot-testcontainers")
  testImplementation("org.springframework.security:spring-security-test")
  testImplementation("org.testcontainers:testcontainers-junit-jupiter")
  testImplementation("org.testcontainers:testcontainers-postgresql")
  testImplementation(libs.playwright)
}

// Left to itself, Playwright downloads every browser on first use; the end-to-end test needs one.
val installChromium =
    tasks.register<JavaExec>("installChromium") {
      classpath = sourceSets.test.get().runtimeClasspath
      mainClass = "com.microsoft.playwright.CLI"
      args("install", "--only-shell", "chromium")
    }

tasks.test { dependsOn(installChromium) }

tasks.bootJar { archiveFileName = "athlete-engine.jar" }
