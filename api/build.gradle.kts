// JSON adapter and host of the React SPA (ADR 0009). It reuses the rules and wording of the pages.
plugins { id("spring-conventions") }

dependencies {
  implementation(project(":engine"))
  implementation(project(":web"))
  implementation("org.springframework:spring-tx")
  implementation("org.springframework.boot:spring-boot-starter-webmvc")
  runtimeOnly(project(":frontend"))
}
