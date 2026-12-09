// Persistence adapter: PostgreSQL schema (Flyway) and, later, repositories for the engine's ports.
plugins { id("spring-conventions") }

dependencies {
  implementation(project(":engine"))
  implementation("org.springframework.boot:spring-boot-starter-jdbc")
  implementation("org.springframework.boot:spring-boot-starter-flyway")
  runtimeOnly("org.flywaydb:flyway-database-postgresql")
  runtimeOnly("org.postgresql:postgresql")
}
