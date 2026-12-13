package bet.astral.aura.hooks.v1_16_R3;

import bet.astral.aura.api.color.GlowColor;
import bet.astral.aura.api.internal.AuraNettyHandler;
import bet.astral.aura.api.user.AuraUser;
import bet.astral.aura.api.user.AuraUserProvider;
import bet.astral.aura.api.user.GlowInfo;
import bet.astral.aura.legacy.packet.MetadataPacket;
import bet.astral.aura.legacy.packet.TeamPacketHelper;
import bet.astral.aura.legacy.scoreboard.ScoreboardAction;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import net.minecraft.server.v1_16_R3.DataWatcher;
import net.minecraft.server.v1_16_R3.DataWatcherObject;
import net.minecraft.server.v1_16_R3.DataWatcherRegistry;
import net.minecraft.server.v1_16_R3.EnumChatFormat;
import net.minecraft.server.v1_16_R3.PacketPlayOutEntityMetadata;
import net.minecraft.server.v1_16_R3.PacketPlayOutScoreboardTeam;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class NettyHandler_v1_16_R3 extends ChannelDuplexHandler implements AuraNettyHandler {
	public static final DataWatcherObject<Byte> FLAGS =
		new DataWatcherObject<>(0, DataWatcherRegistry.a);
	private static final byte FLAG_GLOWING = 0x40;

	private final Player viewer;
	private final AuraUserProvider users;

	private final Map<String, TeamPacketHelper.TeamSnapshot> teamParams = new ConcurrentHashMap<>();
	private final Map<String, String> entryToTeam = new ConcurrentHashMap<>();
	private final Map<String, Set<String>> teamEntries = new ConcurrentHashMap<>();
	private final Set<String> overriddenTeams = ConcurrentHashMap.newKeySet();
	private final Map<String, GlowColor> fallbackTeamColors = new ConcurrentHashMap<>();

	public NettyHandler_v1_16_R3(Player viewer, AuraUserProvider users) {
		this.viewer = viewer;
		this.users = users;
	}

	@Override
	public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise)
		throws Exception {

		if (msg instanceof PacketPlayOutEntityMetadata packet) {
			handleMetadata(ctx, packet, promise);
			return;
		}
		if (msg instanceof PacketPlayOutScoreboardTeam packet) {
			handleTeamPacket(ctx, packet, promise);
			return;
		}

		super.write(ctx, msg, promise);
	}

	@SuppressWarnings("unchecked")
	private void handleMetadata(
		ChannelHandlerContext ctx,
		@NotNull PacketPlayOutEntityMetadata packet,
		ChannelPromise promise
	) {
		int entityId;
		try {
			entityId = (int) MetadataPacket.entityId.get(packet);
		} catch (IllegalAccessException e) {
			throw new RuntimeException(e);
		}

		UUID uuid = users.getEntityIdMap().get(entityId);
		if (uuid == null) {
			ctx.write(packet, promise);
			return;
		}

		if (!shouldGlow(uuid)) {
			ctx.write(packet, promise);
			return;
		}

		List<DataWatcher.Item<?>> original;
		try {
			original = (List<DataWatcher.Item<?>>) MetadataPacket.watcherItems.get(packet);
		} catch (IllegalAccessException e) {
			throw new RuntimeException(e);
		}

		DataWatcher data = new DataWatcher(null);
		boolean found = false;
		if (original != null) {
			for (DataWatcher.Item<?> item : original) {
				if (item.a().a() == 0 && item.b() instanceof Byte oldFlags) {
					byte flags = (byte) (oldFlags | FLAG_GLOWING);
					data.register(FLAGS, flags);
					found = true;
				} else {
					Aura_v1_16_R3.copyItem(data, item);
				}
			}
		}

		if (!found) {
			data.register(FLAGS, FLAG_GLOWING);
		}

		PacketPlayOutEntityMetadata newPacket =
			new PacketPlayOutEntityMetadata(entityId, data, true);

		ctx.write(newPacket, promise);
	}

	private void handleTeamPacket(
		ChannelHandlerContext ctx,
		PacketPlayOutScoreboardTeam packet,
		ChannelPromise promise
	) {
		String teamName = TeamPacketHelper.getName(packet);
		if (teamName == null || isAuraTeam(teamName)) {
			ctx.write(packet, promise);
			return;
		}

		int action = TeamPacketHelper.getAction(packet);

		if (action == ScoreboardAction.CREATE) {
			TeamPacketHelper.TeamSnapshot snapshot = TeamPacketHelper.snapshot(packet);
			teamParams.put(teamName, snapshot);
			Set<String> members = ConcurrentHashMap.newKeySet();
			for (String entry : TeamPacketHelper.getPlayers(packet)) {
				assignEntryToTeam(entry, teamName, members);
			}
			teamEntries.put(teamName, members);

			if (members.size() == 1) {
				String singleEntry = members.iterator().next();
				GlowColor glowColor = getActiveGlowColor(singleEntry);
				if (glowColor != null) {
					fallbackTeamColors.remove(singleEntry);
					overriddenTeams.add(teamName);
					PacketPlayOutScoreboardTeam modified = buildTeamPacket(snapshot, glowColor, ScoreboardAction.CREATE, members);
					ctx.write(modified, promise);
					return;
				}
			}

			ctx.write(packet, promise);
			if (members.size() > 1) {
				for (String member : members) {
					GlowColor glowColor = getActiveGlowColor(member);
					if (glowColor != null) {
						fallbackTeamColors.put(member, glowColor);
						ctx.write(buildFallbackAddPacket(glowColor, member), ctx.voidPromise());
					}
				}
			}
			return;
		}

		if (action == ScoreboardAction.REMOVE) {
			teamParams.remove(teamName);
			overriddenTeams.remove(teamName);
			Set<String> members = teamEntries.remove(teamName);
			if (members != null) {
				for (String entry : members) {
					entryToTeam.remove(entry, teamName);
				}
			}
			ctx.write(packet, promise);
			return;
		}

		if (action == ScoreboardAction.UPDATE) {
			TeamPacketHelper.TeamSnapshot snapshot = TeamPacketHelper.snapshot(packet);
			teamParams.put(teamName, snapshot);
			Set<String> members = teamEntries.get(teamName);
			if (members != null && members.size() == 1) {
				String singleEntry = members.iterator().next();
				GlowColor glowColor = getActiveGlowColor(singleEntry);
				if (glowColor != null) {
					overriddenTeams.add(teamName);
					PacketPlayOutScoreboardTeam modified = buildTeamPacket(snapshot, glowColor, ScoreboardAction.UPDATE, null);
					ctx.write(modified, promise);
					return;
				}
			}
			ctx.write(packet, promise);
			return;
		}

		if (action == ScoreboardAction.ADD_ENTITY) {
			Set<String> members = teamEntries.computeIfAbsent(teamName, k -> ConcurrentHashMap.newKeySet());
			for (String entry : TeamPacketHelper.getPlayers(packet)) {
				assignEntryToTeam(entry, teamName, members);
			}
			ctx.write(packet, promise);

			TeamPacketHelper.TeamSnapshot snapshot = teamParams.get(teamName);
			if (members.size() == 1) {
				String singleEntry = members.iterator().next();
				GlowColor glowColor = getActiveGlowColor(singleEntry);
				if (glowColor != null && snapshot != null) {
					fallbackTeamColors.remove(singleEntry);
					overriddenTeams.add(teamName);
					ctx.write(buildTeamPacket(snapshot, glowColor, ScoreboardAction.UPDATE, null), ctx.voidPromise());
				}
			} else if (members.size() > 1) {
				if (overriddenTeams.remove(teamName) && snapshot != null) {
					ctx.write(buildRestorePacket(snapshot), ctx.voidPromise());
				}
				for (String member : members) {
					GlowColor glowColor = getActiveGlowColor(member);
					if (glowColor != null) {
						fallbackTeamColors.put(member, glowColor);
						ctx.write(buildFallbackAddPacket(glowColor, member), ctx.voidPromise());
					}
				}
			}
			return;
		}

		if (action == ScoreboardAction.REMOVE_ENTITY) {
			Set<String> members = teamEntries.get(teamName);
			for (String entry : TeamPacketHelper.getPlayers(packet)) {
				entryToTeam.remove(entry, teamName);
				if (members != null) {
					members.remove(entry);
				}
			}
			if (members == null || members.isEmpty()) {
				overriddenTeams.remove(teamName);
			}
		}
		ctx.write(packet, promise);
	}

	private void assignEntryToTeam(String entry, String newTeam, Set<String> newMembers) {
		String oldTeam = entryToTeam.put(entry, newTeam);
		if (oldTeam != null && !oldTeam.equals(newTeam)) {
			Set<String> oldMembers = teamEntries.get(oldTeam);
			if (oldMembers != null) {
				oldMembers.remove(entry);
				if (oldMembers.isEmpty()) {
					overriddenTeams.remove(oldTeam);
				}
			}
		}
		newMembers.add(entry);
	}

	private boolean shouldGlow(UUID uuid) {
		AuraUser viewerUser = users.getUser(viewer.getUniqueId());
		if (viewerUser != null && viewerUser.hasPrivateGlow(uuid)) {
			return true;
		}
		if (viewerUser != null && viewerUser.hasDisabledGlobalGlow(uuid)) {
			return false;
		}
		AuraUser targetUser = users.getUser(uuid);
		return targetUser != null && targetUser.hasGlobalGlow() && targetUser.hasGlobalGlow(viewer.getUniqueId());
	}

	private GlowColor getActiveGlowColor(String entryName) {
		UUID targetUuid = users.getUniqueId(entryName);
		if (targetUuid == null) {
			return null;
		}
		AuraUser viewerUser = users.getUser(viewer.getUniqueId());
		if (viewerUser != null) {
			GlowInfo info = viewerUser.getGlowInfo(targetUuid);
			if (info != null && info.isGlowing()) {
				return info.getColor();
			}
		}
		if (viewerUser == null || !viewerUser.hasDisabledGlobalGlow(targetUuid)) {
			AuraUser targetUser = users.getUser(targetUuid);
			if (targetUser != null && targetUser.hasGlobalGlow() && targetUser.hasGlobalGlow(viewer.getUniqueId())) {
				return targetUser.getGlobalColor();
			}
		}
		return null;
	}

	private static boolean isAuraTeam(String teamName) {
		return teamName.startsWith("g_glow_");
	}

	public String getCachedTeam(String entryName) {
		return entryToTeam.get(entryName);
	}

	public TeamPacketHelper.TeamSnapshot getCachedParams(String teamName) {
		return teamName != null ? teamParams.get(teamName) : null;
	}

	public boolean isSingleMemberTeam(String teamName, String entryName) {
		if (teamName == null || entryName == null) {
			return false;
		}
		Set<String> members = teamEntries.get(teamName);
		return members != null && members.size() == 1 && members.contains(entryName);
	}

	public void markTeamOverridden(String teamName) {
		if (teamName != null) {
			overriddenTeams.add(teamName);
		}
	}

	public boolean unmarkTeamOverridden(String teamName) {
		return teamName != null && overriddenTeams.remove(teamName);
	}

	public void setFallbackTeam(String entryName, GlowColor color) {
		if (entryName != null && color != null) {
			fallbackTeamColors.put(entryName, color);
		}
	}

	public GlowColor clearFallbackTeam(String entryName) {
		return entryName != null ? fallbackTeamColors.remove(entryName) : null;
	}

	public static PacketPlayOutScoreboardTeam buildTeamPacket(
		TeamPacketHelper.TeamSnapshot snapshot,
		GlowColor colorOverride,
		int action,
		Collection<String> players
	) {
		EnumChatFormat color = EnumChatFormat.a(colorOverride.asVanillaColor().ordinal());
		return TeamPacketHelper.buildCreateOrUpdate(
			PacketPlayOutScoreboardTeam.class,
			snapshot,
			color,
			action,
			players
		);
	}

	public static PacketPlayOutScoreboardTeam buildRestorePacket(TeamPacketHelper.TeamSnapshot snapshot) {
		return TeamPacketHelper.buildCreateOrUpdate(
			PacketPlayOutScoreboardTeam.class,
			snapshot,
			null,
			ScoreboardAction.UPDATE,
			null
		);
	}

	public static PacketPlayOutScoreboardTeam buildRejoinCachedTeamPacket(String teamName, String entryName) {
		return TeamPacketHelper.buildMembershipPacket(
			PacketPlayOutScoreboardTeam.class,
			teamName,
			Collections.singletonList(entryName),
			ScoreboardAction.ADD_ENTITY
		);
	}

	private static PacketPlayOutScoreboardTeam buildFallbackAddPacket(GlowColor color, String entryName) {
		return TeamPacketHelper.buildMembershipPacket(
			PacketPlayOutScoreboardTeam.class,
			"g_" + color.getTeamName(),
			Collections.singletonList(entryName),
			ScoreboardAction.ADD_ENTITY
		);
	}
}
