// Modules that use Spring (adapters and app) take their versions from the Spring Boot BOM.
// `engine` must never apply this plugin.
plugins { id("java-conventions") }

val libs = versionCatalogs.named("libs")

dependencies {
  val bom = platform(libs.findLibrary("spring-boot-dependencies").get())
  implementation(bom)
  testImplementation(bom)
  testRuntimeOnly(bom)
}
