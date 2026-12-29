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
}

tasks.bootJar { archiveFileName = "athlete-engine.jar" }
