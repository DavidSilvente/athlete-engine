// Web adapter: server-rendered PWA with Thymeleaf + htmx (ADR 0002, 0003).
plugins { id("spring-conventions") }

dependencies {
  implementation(project(":engine"))
  implementation("org.springframework:spring-tx")
  implementation("org.springframework.boot:spring-boot-starter-webmvc")
  implementation("org.springframework.boot:spring-boot-starter-thymeleaf")
  implementation("org.springframework.boot:spring-boot-starter-security")
  runtimeOnly(libs.htmx)
  runtimeOnly("org.webjars:webjars-locator-lite")
}
