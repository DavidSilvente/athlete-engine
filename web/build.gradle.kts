// Web adapter: sign-in, the PWA manifest and what the screens show, which the API sends (ADR 0009).
plugins { id("spring-conventions") }

dependencies {
  implementation(project(":engine"))
  implementation("org.springframework:spring-tx")
  implementation("org.springframework.boot:spring-boot-starter-webmvc")
  implementation("org.springframework.boot:spring-boot-starter-security")
}
