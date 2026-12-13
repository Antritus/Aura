plugins {
  `my-conventions`
  id("io.papermc.paperweight.userdev")
}

dependencies {
  implementation(project(":api"))
  compileOnly(project(":folia"))

	paperweight.paperDevBundle("26.1.2.build.+")
  // paperweight.foliaDevBundle("1.21.10-R0.1-SNAPSHOT")
  // paperweight.devBundle("com.example.paperfork", "1.21.10-R0.1-SNAPSHOT")
}

tasks.withType<JavaCompile>().configureEach {
  // Override release for newer MC
  options.release = 25
}
