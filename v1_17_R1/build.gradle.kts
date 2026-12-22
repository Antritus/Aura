plugins {
	`my-conventions`
	id("io.papermc.paperweight.userdev")
}

dependencies {
	implementation(project(":api"))

	paperweight.paperDevBundle("1.17.1-R0.1-SNAPSHOT")
}

paperweight {
	javaLauncher.set(
		javaToolchains.launcherFor {
			languageVersion.set(JavaLanguageVersion.of(21))
		}
	)
}
