import xyz.jpenilla.resourcefactory.bukkit.BukkitPluginYaml

plugins {
	`my-conventions`
	id("io.papermc.paperweight.userdev") version "2.0.0-beta.22" apply false
	id("xyz.jpenilla.run-paper") version "3.0.2"
	id("xyz.jpenilla.resource-factory-bukkit-convention") version "1.5.0" // Generates plugin.yml based on the Gradle config
	id("xyz.jpenilla.resource-factory-paper-convention") version "1.5.0" // Generates plugin.yml based on the Gradle config
	id("com.gradleup.shadow") version "9.2.2"
	id("maven-publish")
}

// Force all child modules to publish under the main project's repository group identifier
subprojects {
	group = "com.github.Antritus.Aura"

	// Apply publishing capability directly to the subprojects
	plugins.apply("maven-publish")
	plugins.apply("java") // Ensures the 'java' component is available

	publishing {
		publications {
			create<MavenPublication>("maven") {
				groupId = project.group.toString()
				artifactId = project.name
				version = project.version.toString()

				// Expose the compiled JAR of the submodule
				from(components["java"])
			}
		}
	}
}

java.disableAutoTargetJvm() // Allow consuming JVM 21 projects (i.e. paper_1_21_8) even though our release is 17

repositories {
	mavenCentral()
	maven("https://jitpack.io")
}

dependencies {
	compileOnly("io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT")

	compileOnly("com.github.AstralLiteratureClub:MoreForJava:1.0.2")
	compileOnly("com.github.AstralLiteratureClub:MessageManager:2.4.1")
	compileOnly("com.github.AstralLiteratureClub:GUIMan:1.3.1-6")
	compileOnly("com.github.AstralLiteratureClub:CloudPlusPlus:1.3.3")

	implementation(project(":api"))
	implementation(project(":folia"))

	// Shade the reobf variant

	runtimeOnly(project(":v1_9_R1"))
	runtimeOnly(project(":v1_9_R2"))
	runtimeOnly(project(":v1_10_R1"))
	runtimeOnly(project(":v1_11_R1"))
	runtimeOnly(project(":v1_12_R1"))
	runtimeOnly(project(":v1_13_R1"))
	runtimeOnly(project(":v1_13_R2"))
	runtimeOnly(project(":v1_14_R1"))
	runtimeOnly(project(":v1_15_R1"))
	runtimeOnly(project(":v1_16_R1"))
	runtimeOnly(project(":v1_16_R2"))
	runtimeOnly(project(":v1_16_R3"))
	runtimeOnly(project(":v1_17_R1", configuration = "reobf"))
	runtimeOnly(project(":v1_18_R1", configuration = "reobf"))
	runtimeOnly(project(":v1_18_R2", configuration = "reobf"))
	runtimeOnly(project(":v1_19_R1", configuration = "reobf"))
	runtimeOnly(project(":v1_19_R2", configuration = "reobf"))
	runtimeOnly(project(":v1_19_R3", configuration = "reobf"))
	runtimeOnly(project(":v1_20_R1", configuration = "reobf"))
	runtimeOnly(project(":v1_20_R2", configuration = "reobf"))
	runtimeOnly(project(":v1_20_R3", configuration = "reobf"))

//	runtimeOnly(project(":v1_20", configuration = "reobf"))
	// For Paper 1.20.5+, we don't need to use the reobf variant.
	// If you still support spigot, you will need to use the reobf variant,
	// and remove the Mojang-mapped metadata from the manifest below.
	runtimeOnly(project(":v1_20_R4"))

	// 2026
	runtimeOnly(project(":v26_R1"))
	runtimeOnly(project(":v26_R2"))

	/*
	runtimeOnly(project(":v26_2"))
	runtimeOnly(project(":v26_3"))

	 */
}

tasks.assemble {
	dependsOn(tasks.shadowJar)
}

tasks.jar {
	manifest.attributes(
		"paperweight-mappings-namespace" to "mojang",
	)
}

tasks.shadowJar {
	mergeServiceFiles()
	// Needed for mergeServiceFiles to work properly in Shadow 9+
	filesMatching("META-INF/services/**") {
		duplicatesStrategy = DuplicatesStrategy.INCLUDE
	}
}

publishing {
	publications {
		create<MavenPublication>("maven") {
			groupId = project.group.toString()
			artifactId = project.name
			version = project.version.toString()
			from(components["java"])
		}
	}
}
java {
	toolchain {
//		languageVersion.set(JavaLanguageVersion.of(21))
	}
	sourceCompatibility = JavaVersion.VERSION_17
	targetCompatibility = JavaVersion.VERSION_17
}

// Configure plugin.yml generation
// - name, version, and description are inherited from the Gradle project.
bukkitPluginYaml {
	main = "bet.astral.aura.AuraPlugin"
	load = BukkitPluginYaml.PluginLoadOrder.STARTUP
	authors.add("Laakkonen A.")
	apiVersion = "1.17"
	foliaSupported = true
}

// Use the extension block provided by xyz.jpenilla.resource-factory-paper-convention
paperPluginYaml {
	main = "bet.astral.aura.AuraPlugin"
	loader = "bet.astral.aura.AuraLoader"
	bootstrapper = "bet.astral.aura.AuraBootstrap"
	authors.add("Laakkonen A.")
	apiVersion = "1.17"
	foliaSupported = true
}

tasks {
	runServer {
		minecraftVersion("26.3")
		jvmArgs("-Xms4G", "-Xmx4G")
	}
}
runPaper.folia.registerTask {
	minecraftVersion("26.3")
	runDirectory(file("run-folia"))
	jvmArgs("-Xms4G", "-Xmx4G")
}
