package bet.astral.aura.folia;

import bet.astral.aura.Task;
import bet.astral.aura.api.Aura;
import bet.astral.aura.api.AuraInternal;
import bet.astral.aura.api.user.AuraUserProvider;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

public class EntityManager extends bet.astral.aura.EntityManager {
	public EntityManager(JavaPlugin plugin, AuraInternal auraInternal, Aura aura, AuraUserProvider userProvider) {
		super(plugin, auraInternal, aura, userProvider);
	}

	@Override
	public void runTask(Plugin plugin, Entity player, Task task) {
		player.getScheduler().run(plugin, t->task.run(), null);
	}
	@Override
	public void runTaskDelay(Plugin plugin, Entity player, Task task, int delay) {
		player.getScheduler().runDelayed(plugin, t -> task.run(), null, Math.max(1, delay));
	}
	@Override
	public void runTaskDelay(Plugin plugin, World world, int chunkX, int chunkZ, Task task, int delay) {
		plugin.getServer().getRegionScheduler().runDelayed(
			plugin,
			world,
			chunkX,
			chunkZ,
			t -> task.run(),
			Math.max(1, delay)
		);
	}
}
