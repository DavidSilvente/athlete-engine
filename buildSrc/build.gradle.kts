plugins { `kotlin-dsl` }

repositories { gradlePluginPortal() }

dependencies {
  implementation("net.ltgt.gradle:gradle-errorprone-plugin:5.2.0")
  implementation("com.diffplug.spotless:spotless-plugin-gradle:8.12.0")
}
