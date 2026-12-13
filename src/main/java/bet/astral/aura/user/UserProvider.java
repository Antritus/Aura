package bet.astral.aura.user;

import bet.astral.aura.api.user.AuraUser;
import bet.astral.aura.api.user.AuraUserProvider;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMaps;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class UserProvider implements AuraUserProvider {
	private final Int2ObjectMap<UUID> entityIdToUuid = Int2ObjectMaps.synchronize(new Int2ObjectOpenHashMap<>());
	private final Map<UUID, AuraUser> users = new ConcurrentHashMap<>();
	private final Map<String, UUID> nameToUuid = new ConcurrentHashMap<>();


	@Override
	public Int2ObjectMap<UUID> getEntityIdMap() {
		return entityIdToUuid;
	}

	@Override
	public AuraUser getUser(Entity entity) {
		if (!(entity instanceof Player)) {
			return users.computeIfAbsent(entity.getUniqueId(), id -> new User(entity));
		}
		return users.get(entity.getUniqueId());
	}

	@Override
	public AuraUser getUser(UUID id) {
		return users.get(id);
	}

	@Override
	public void loadUser(@NotNull Player player) {
		User user = new User(player);
		users.put(player.getUniqueId(), user);
		nameToUuid.put(player.getName(), player.getUniqueId());
		// TODO -> Load global glow data..?
	}

	@Override
	public void unloadUser(AuraUser player) {
		if (player == null) {
			return;
		}
		users.remove(player.getUniqueId());
		if (player.getName() != null) {
			nameToUuid.remove(player.getName(), player.getUniqueId());
		}
	}

	@Override
	public void saveUser(AuraUser user) {
		// TODO -> Save global glow data
	}

	@Override
	public List<AuraUser> getUsers() {
		return new ArrayList<>(users.values());
	}

	@Override
	public boolean hasAccount(Entity entity) {
		return users.containsKey(entity.getUniqueId());
	}

	@Override
	public UUID getUniqueId(String scoreboardName) {
		if (scoreboardName == null) {
			return null;
		}
		UUID uuid = nameToUuid.get(scoreboardName);
		if (uuid != null) {
			return uuid;
		}
		if (scoreboardName.length() == 36) {
			try {
				return UUID.fromString(scoreboardName);
			} catch (IllegalArgumentException ignored) {
			}
		}
		return null;
	}
}
