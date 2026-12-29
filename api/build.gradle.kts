// JSON adapter and host of the React SPA (ADR 0009).
plugins { id("spring-conventions") }

dependencies {
  implementation("org.springframework.boot:spring-boot-starter-webmvc")
  runtimeOnly(project(":frontend"))
}
