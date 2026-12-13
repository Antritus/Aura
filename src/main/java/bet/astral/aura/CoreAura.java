package bet.astral.aura;

import bet.astral.aura.api.Aura;
import bet.astral.aura.api.AuraInternal;
import bet.astral.aura.api.color.GlowColor;
import bet.astral.aura.api.color.VanillaGlowColor;
import bet.astral.aura.api.user.AuraUser;
import bet.astral.aura.api.user.AuraUserProvider;
import bet.astral.aura.api.user.GlowInfo;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.Collection;
import java.util.List;

public class CoreAura extends Aura {
	public CoreAura() {
		aura = this;
	}
	private AuraUserProvider users = null;
	private AuraInternal auraInternal = null;

	@Override
	public void setGlowing(Player player, @NotNull Collection<? extends Entity> entities, GlowColor color, int ticks) {
		AuraUser viewerUser = users.getUser(player);
		for (Entity entity : entities) {
			if (viewerUser != null) {
				viewerUser.enableGlow(entity, color, ticks);
			}
			auraInternal.setGlowPacket(player, entity);
			if (color != null) {
				auraInternal.setTeamPacket(player, entity, color);
			}
		}
	}

	@Override
	public void setGlowing(Player player, Entity target, GlowColor color, int ticks) {
		setGlowing(player, List.of(target), color, ticks);
	}

	@Override
	public void setGlowing(Player player, Collection<? extends Entity> entities, GlowColor color) {
		setGlowing(player, entities, color, -1);
	}

	@Override
	public void setGlowing(Player player, Entity target, GlowColor color) {
		setGlowing(player, List.of(target), color);
	}

	@Override
	public void unsetGlowing(Player player, Entity target) {
		unsetGlowing(player, List.of(target));
	}

	@Override
	public void unsetGlowing(Player player, @NotNull Collection<? extends Entity> entities) {
		AuraUser viewerUser = users.getUser(player.getUniqueId());
		for (Entity entity : entities) {
			if (viewerUser != null) {
				viewerUser.disableGlow(entity);
			}
			AuraUser entityUser = users.getUser(entity.getUniqueId());
			boolean hasActiveGlobalGlow = entityUser != null
				&& entityUser.hasGlobalGlow()
				&& entityUser.hasGlobalGlow(player.getUniqueId())
				&& (viewerUser == null || !viewerUser.hasDisabledGlobalGlow(entity.getUniqueId()));
			if (hasActiveGlobalGlow) {
				if (entityUser.getGlobalColor() != null) {
					auraInternal.setGlobalTeamPacket(player, entity, entityUser.getGlobalColor());
				}
			} else {
				auraInternal.unsetGlowPacket(player, entity);
				auraInternal.unsetTeamPacket(player, entity);
			}
		}
	}

	@Override
	public void hideGlobalGlow(Player player, Collection<? extends Entity> entities, int ticks) {
		AuraUser viewerUser = users.getUser(player.getUniqueId());
		for (Entity entity : entities) {
			if (viewerUser != null) {
				viewerUser.hideGlobalGlow(entity, ticks);
			}
			if (viewerUser == null || !viewerUser.hasPrivateGlow(entity.getUniqueId())) {
				auraInternal.unsetGlowPacket(player, entity);
				auraInternal.unsetTeamPacket(player, entity);
			}
		}
	}

	@Override
	public void hideGlobalGlow(Player player, Collection<? extends Entity> entities) {
		hideGlobalGlow(player, entities, -1);
	}

	@Override
	public void hideGlobalGlow(Player player, Entity entity, int ticks) {
		hideGlobalGlow(player, List.of(entity), ticks);
	}

	@Override
	public void hideGlobalGlow(Player player, Entity entity) {
		hideGlobalGlow(player, List.of(entity));
	}

	@Override
	public void revealGlobalGlow(Player player, @NotNull Collection<? extends Entity> entities) {
		AuraUser playerUser = users.getUser(player.getUniqueId());
		if (playerUser == null) {
			return;
		}
		for (Entity entity : entities) {
			playerUser.revealGlobalGlow(entity);
			AuraUser entityUser = users.getUser(entity.getUniqueId());
			if (!playerUser.hasPrivateGlow(entity.getUniqueId())
				&& entityUser != null
				&& entityUser.hasGlobalGlow()
				&& entityUser.hasGlobalGlow(player.getUniqueId())) {
				auraInternal.setGlowPacket(player, entity);
				if (entityUser.getGlobalColor() != null) {
					auraInternal.setGlobalTeamPacket(player, entity, entityUser.getGlobalColor());
				}
			}
		}
	}

	@Override
	public void revealGlobalGlow(Player player, Entity entity) {
		revealGlobalGlow(player, List.of(entity));
	}

	@Override
	public void setGlobalGlow(Entity entity, GlowColor color) {
		AuraUser entityUser = users.getUser(entity);
		entityUser.setGlobalColor(color);
		entityUser.enableGlobalGlow();

		entity.getWorld().getPlayers()
			.stream()
			.filter(ent -> {
				AuraUser viewerUser = users.getUser(ent.getUniqueId());
				return viewerUser == null
					|| (!viewerUser.hasPrivateGlow(entity.getUniqueId())
						&& !viewerUser.hasDisabledGlobalGlow(entity.getUniqueId()));
			})
			.filter(ent -> entityUser.hasGlobalGlow(ent.getUniqueId()))
			.forEach(ent -> {
				auraInternal.setGlowPacket(ent, entity);
				if (color != null) {
					auraInternal.setGlobalTeamPacket(ent, entity, color);
				}
			});
	}

	@Override
	public void unsetGlobalGlow(Entity entity) {
		AuraUser entityUser = users.getUser(entity.getUniqueId());
		if (entityUser != null) {
			entityUser.disableGlobalGlow();
		}
		entity.getWorld().getPlayers()
			.forEach(ent -> {
				AuraUser user = users.getUser(ent.getUniqueId());
				GlowInfo info = user != null ? user.getGlowInfo(entity.getUniqueId()) : null;
				if (info == null || !info.isGlowing()) {
					auraInternal.unsetGlowPacket(ent, entity);
					auraInternal.unsetTeamPacket(ent, entity);
				}
			});
	}

	@Override
	public GlowColor getGlobalGlow(Entity entity) {
		AuraUser entityUser = users.getUser(entity.getUniqueId());
		return entityUser != null ? entityUser.getGlobalColor() : null;
	}

	@Override
	public boolean isPersistentGlobalGlow(Entity entity) {
		if (!(entity instanceof Player)) {
			return false;
		}
		return true;
	}

	@Override
	public void join(Player player, AuraUser user) {
		for (VanillaGlowColor color : VanillaGlowColor.values()) {
			auraInternal.createTeamGlobalPacket(player, color);
		}
	}

	@Override
	public void registerUserProvider(AuraUserProvider provider) {
		this.users = provider;
	}

	@Override
	public void registerAuraInternal(AuraInternal provider) {
		this.auraInternal = provider;
	}
}
