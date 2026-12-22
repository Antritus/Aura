plugins {
	`my-conventions`
	id("io.papermc.paperweight.userdev")
}

dependencies {
	implementation(project(":api"))

	paperweight.paperDevBundle("1.18-R0.1-SNAPSHOT")
}

paperweight {
	javaLauncher = javaToolchains.launcherFor {
		// Example scenario:
		// Paper 1.17.1 was originally built with JDK 16 and the bundle
		// has not been updated to work with 21+ (but we want to compile with a 25 toolchain)
		languageVersion = JavaLanguageVersion.of(21)
	}
}
