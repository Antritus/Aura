package bet.astral.aura;

import io.papermc.paper.plugin.loader.PluginClasspathBuilder;
import io.papermc.paper.plugin.loader.PluginLoader;
import io.papermc.paper.plugin.loader.library.impl.MavenLibraryResolver;
import org.eclipse.aether.artifact.DefaultArtifact;
import org.eclipse.aether.graph.Dependency;
import org.eclipse.aether.repository.RemoteRepository;
import org.jetbrains.annotations.NotNull;

public class AuraLoader implements PluginLoader {

	public static final RemoteRepository MAVEN_CENTRAL_REPOSITORY = new RemoteRepository.Builder(
		"central",
		"default",
		MavenLibraryResolver.MAVEN_CENTRAL_DEFAULT_MIRROR
	).build();
	public static final RemoteRepository PAPER_REPOSITORY = new RemoteRepository.Builder(
		"papermc",
		"default",
		"https://repo.papermc.io/repository/maven-public/"
	).build();
	public static final RemoteRepository JITPACK_REPOSITORY = new RemoteRepository.Builder(
		"jitpack",
		"default",
		"https://jitpack.io"
	).build();

	@Override
	public void classloader(@NotNull PluginClasspathBuilder pluginClasspathBuilder) {
		MavenLibraryResolver resolver = new MavenLibraryResolver();

		resolver.addRepository(MAVEN_CENTRAL_REPOSITORY);
		resolver.addRepository(PAPER_REPOSITORY);
		resolver.addRepository(JITPACK_REPOSITORY);

		resolver.addDependency(new Dependency(new DefaultArtifact("io.github.classgraph:classgraph:6.0.3"), null));
		resolver.addDependency(new Dependency(new DefaultArtifact("com.github.AstralLiteratureClub:MoreForJava:1.0.2"), null));
		resolver.addDependency(new Dependency(new DefaultArtifact("com.github.AstralLiteratureClub:MessageManager:2.4.1"), null));
		resolver.addDependency(new Dependency(new DefaultArtifact("com.github.AstralLiteratureClub:GUIMan:1.3.1-6"), null));
		resolver.addDependency(new Dependency(new DefaultArtifact("com.github.AstralLiteratureClub:CloudPlusPlus:1.3.3"), null));
		pluginClasspathBuilder.addLibrary(resolver);
	}
}
