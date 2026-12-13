package bet.astral.aura;

import bet.astral.aura.api.Aura;
import bet.astral.aura.api.AuraInternal;
import bet.astral.aura.api.user.AuraUser;
import bet.astral.aura.api.user.AuraUserProvider;
import bet.astral.aura.api.user.GlowInfo;
import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent;
import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import io.papermc.paper.event.packet.PlayerChunkLoadEvent;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityEvent;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

public class EntityManager implements Listener {
	private final JavaPlugin plugin;
	private final Aura aura;
	private final AuraInternal auraInternal;
	private final AuraUserProvider userProvider;

	public EntityManager(JavaPlugin plugin, AuraInternal auraInternal, Aura aura, AuraUserProvider userProvider) {
		this.plugin = plugin;
		this.aura = aura;
		this.auraInternal = auraInternal;
		this.userProvider = userProvider;
	}

	private void cache(@NotNull EntityEvent event) {
		userProvider.getEntityIdMap().put(event.getEntity().getEntityId(), event.getEntity().getUniqueId());
	}

	private void cache(@NotNull PlayerEvent event) {
		userProvider.getEntityIdMap().put(event.getPlayer().getEntityId(), event.getPlayer().getUniqueId());
	}

	private void decache(@NotNull EntityEvent event) {
		userProvider.getEntityIdMap().remove(event.getEntity().getEntityId());
	}

	private void decache(@NotNull PlayerEvent event) {
		userProvider.getEntityIdMap().remove(event.getPlayer().getEntityId());
	}

	@EventHandler
	public void onSpawn(EntityAddToWorldEvent event) {
		cache(event);
	}

	@EventHandler
	public void onJoin(PlayerJoinEvent event) {
		cache(event);
	}

	@EventHandler
	public void onRemove(EntityRemoveFromWorldEvent event) {
		decache(event);
	}

	@EventHandler
	public void onQuit(PlayerQuitEvent event) {
		decache(event);
	}

	@EventHandler(ignoreCancelled = true, priority = EventPriority.LOWEST)
	public void onPlayerJoin(@NotNull PlayerJoinEvent event) {
		userProvider.loadUser(event.getPlayer());
		AuraUser user = userProvider.getUser(event.getPlayer().getUniqueId());

		if (user != null) {
			auraInternal.join(event.getPlayer(), user);
		}
	}

	@EventHandler(ignoreCancelled = true)
	public void onPlayerQuit(@NotNull PlayerQuitEvent event) {
		AuraUser user = userProvider.getUser(event.getPlayer().getUniqueId());
		if (user != null) {
			userProvider.unloadUser(user);
		}
	}

	@EventHandler(ignoreCancelled = true)
	public void onEntityAddToWorld(@NotNull PlayerChunkLoadEvent event) {
		Player player = event.getPlayer();
		World world = event.getWorld();
		int chunkX = event.getChunk().getX();
		int chunkZ = event.getChunk().getZ();

		runTaskDelay(plugin, world, chunkX, chunkZ, () -> {
			if (!player.isOnline() || !world.isChunkLoaded(chunkX, chunkZ)) {
				return;
			}
			for (Entity entity : world.getChunkAt(chunkX, chunkZ).getEntities()) {
				if (entity.isValid()) {
					fixEntity(player, entity);
				}
			}
		}, 10);
	}

	@EventHandler(ignoreCancelled = true)
	public void onEntityAddToWorld(@NotNull EntityAddToWorldEvent event) {
		Entity entity = event.getEntity();
		runTaskDelay(plugin, entity, () -> {
			if (!entity.isValid()) {
				return;
			}
			for (Player player : entity.getWorld().getPlayers()) {
				fixEntity(player, entity);
			}
		}, 10);
	}

	public void fixEntity(Player player, Entity entity) {
		if (player == null || entity == null || !player.isOnline() || !entity.isValid()) {
			return;
		}

		AuraUser user = userProvider.getUser(player.getUniqueId());
		if (user == null) {
			// Reschedule on entity's scheduler so entity access stays on entity's owning region
			runTaskDelay(plugin, entity, () -> fixEntity(player, entity), 5);
			return;
		}

		GlowInfo glowInfo = user.getGlowInfo(entity.getUniqueId());
		if (glowInfo != null && glowInfo.isGlowing()) {
			auraInternal.setGlowPacket(player, entity);
			if (glowInfo.getColor() != null) {
				auraInternal.setGlobalTeamPacket(player, entity, glowInfo.getColor());
			}
			return;
		}

		// Lookup by UUID only — never allocate a User or call entity.getName()
		AuraUser entityUser = userProvider.getUser(entity.getUniqueId());
		if (entityUser != null
			&& entityUser.hasGlobalGlow()
			&& entityUser.hasGlobalGlow(player.getUniqueId())
			&& !user.hasDisabledGlobalGlow(entity.getUniqueId())) {
			auraInternal.setGlowPacket(player, entity);
			if (entityUser.getGlobalColor() != null) {
				auraInternal.setGlobalTeamPacket(player, entity, entityUser.getGlobalColor());
			}
		}
	}

	public void runTask(Plugin plugin, Entity entity, Task task) {
		Bukkit.getScheduler().runTask(plugin, task::run);
	}

	public void runTaskDelay(Plugin plugin, Entity entity, Task task, int delay) {
		Bukkit.getScheduler().runTaskLater(plugin, task::run, delay);
	}

	public void runTaskDelay(Plugin plugin, World world, int chunkX, int chunkZ, Task task, int delay) {
		Bukkit.getScheduler().runTaskLater(plugin, task::run, delay);
	}
}
