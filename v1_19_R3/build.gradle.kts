plugins {
	`my-conventions`
	id("io.papermc.paperweight.userdev")
}

dependencies {
	implementation(project(":api"))
	compileOnly(project(":folia"))

	paperweight.paperDevBundle("1.19.4-R0.1-SNAPSHOT")
}

paperweight {
	javaLauncher = javaToolchains.launcherFor {
		languageVersion = JavaLanguageVersion.of(17)
	}
}
