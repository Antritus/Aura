package bet.astral.aura.folia;

import bet.astral.aura.Task;
import bet.astral.aura.api.internal.AuraNettyInjector;
import bet.astral.aura.api.user.AuraUserProvider;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.event.player.*;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

public class NettyManager extends bet.astral.aura.NettyManager implements Listener {
	public NettyManager(JavaPlugin plugin, AuraUserProvider provider, AuraNettyInjector injector) {
		super(plugin, provider, injector);
	}

	@Override
	public void runTask(Plugin plugin, Player player, Task task) {
		player.getScheduler().run(plugin, t->task.run(), null);
	}
	@Override
	public void runTaskDelay(Plugin plugin, Player player, Task task, int delay) {
		player.getScheduler().runDelayed(plugin, t->task.run(), null, delay);
	}

}
