plugins {
  `my-conventions`
  id("io.papermc.paperweight.userdev")
}

dependencies {
  implementation(project(":api"))
  compileOnly(project(":folia"))

	paperweight.paperDevBundle("1.20.6-R0.1-SNAPSHOT")
}

tasks.withType<JavaCompile>().configureEach {
	// Override release for newer MC
	options.release = 21
}
