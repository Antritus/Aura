package bet.astral.aura.hooks.v1_20_R4;

import bet.astral.aura.api.color.GlowColor;
import bet.astral.aura.api.internal.AuraNettyHandler;
import bet.astral.aura.api.user.AuraUser;
import bet.astral.aura.api.user.AuraUserProvider;
import bet.astral.aura.api.user.GlowInfo;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import net.minecraft.ChatFormatting;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.Team;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class NettyHandler_v1_20_R4 extends ChannelDuplexHandler implements AuraNettyHandler {
	private static final EntityDataAccessor<Byte> FLAGS =
		new EntityDataAccessor<>(0, EntityDataSerializers.BYTE);
	private static final byte FLAG_GLOWING = 0x40;
	private static final Scoreboard DUMMY_SCOREBOARD = new Scoreboard();

	private final Player viewer;
	private final AuraUserProvider users;

	private final Map<String, ClientboundSetPlayerTeamPacket.Parameters> teamParams = new ConcurrentHashMap<>();
	private final Map<String, String> entryToTeam = new ConcurrentHashMap<>();
	private final Map<String, Set<String>> teamEntries = new ConcurrentHashMap<>();
	private final Set<String> overriddenTeams = ConcurrentHashMap.newKeySet();
	private final Map<String, GlowColor> fallbackTeamColors = new ConcurrentHashMap<>();

	public NettyHandler_v1_20_R4(Player viewer, AuraUserProvider users) {
		this.viewer = viewer;
		this.users = users;
	}

	@Override
	public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise)
		throws Exception {

		if (msg instanceof ClientboundSetEntityDataPacket packet) {
			handleMetadata(ctx, packet, promise);
			return;
		}
		if (msg instanceof ClientboundSetPlayerTeamPacket packet) {
			handleTeamPacket(ctx, packet, promise);
			return;
		}

		super.write(ctx, msg, promise);
	}

	private void handleMetadata(
		ChannelHandlerContext ctx,
		ClientboundSetEntityDataPacket packet,
		ChannelPromise promise
	) {
		int entityId = packet.id();

		UUID uuid = users.getEntityIdMap().get(entityId);
		if (uuid == null) {
			ctx.write(packet, promise);
			return;
		}

		if (!shouldGlow(uuid)) {
			ctx.write(packet, promise);
			return;
		}

		List<SynchedEntityData.DataValue<?>> original = packet.packedItems();
		List<SynchedEntityData.DataValue<?>> modified = new ArrayList<>(original);

		boolean found = false;

		for (int i = 0; i < modified.size(); i++) {
			var value = modified.get(i);

			if (value.id() == 0 && value.value() instanceof Byte oldFlags) {
				byte flags = (byte) (oldFlags | FLAG_GLOWING);

				modified.set(i,
					SynchedEntityData.DataValue.create(
						FLAGS,
						flags
					)
				);

				found = true;
				break;
			}
		}

		if (!found) {
			modified.add(
				SynchedEntityData.DataValue.create(
					FLAGS,
					FLAG_GLOWING
				)
			);
		}

		ClientboundSetEntityDataPacket newPacket =
			new ClientboundSetEntityDataPacket(entityId, modified);

		ctx.write(newPacket, promise);
	}

	private void handleTeamPacket(
		ChannelHandlerContext ctx,
		ClientboundSetPlayerTeamPacket packet,
		ChannelPromise promise
	) {
		String teamName = packet.getName();
		if (teamName == null || isAuraTeam(teamName)) {
			ctx.write(packet, promise);
			return;
		}

		ClientboundSetPlayerTeamPacket.Action teamAction = packet.getTeamAction();
		ClientboundSetPlayerTeamPacket.Action playerAction = packet.getPlayerAction();

		if (teamAction == ClientboundSetPlayerTeamPacket.Action.ADD) {
			ClientboundSetPlayerTeamPacket.Parameters params = packet.getParameters().orElse(null);
			if (params != null) {
				teamParams.put(teamName, params);
			}
			Set<String> members = ConcurrentHashMap.newKeySet();
			for (String entry : packet.getPlayers()) {
				assignEntryToTeam(entry, teamName, members);
			}
			teamEntries.put(teamName, members);

			if (params != null && members.size() == 1) {
				String singleEntry = members.iterator().next();
				GlowColor glowColor = getActiveGlowColor(singleEntry);
				if (glowColor != null) {
					fallbackTeamColors.remove(singleEntry);
					overriddenTeams.add(teamName);
					ClientboundSetPlayerTeamPacket modified = buildTeamPacket(teamName, params, glowColor, true, members);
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

		if (teamAction == ClientboundSetPlayerTeamPacket.Action.REMOVE) {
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

		if (playerAction == null) {
			ClientboundSetPlayerTeamPacket.Parameters params = packet.getParameters().orElse(null);
			if (params != null) {
				teamParams.put(teamName, params);
				Set<String> members = teamEntries.get(teamName);
				if (members != null && members.size() == 1) {
					String singleEntry = members.iterator().next();
					GlowColor glowColor = getActiveGlowColor(singleEntry);
					if (glowColor != null) {
						overriddenTeams.add(teamName);
						ClientboundSetPlayerTeamPacket modified = buildTeamPacket(teamName, params, glowColor, false, null);
						ctx.write(modified, promise);
						return;
					}
				}
			}
			ctx.write(packet, promise);
			return;
		}

		if (playerAction == ClientboundSetPlayerTeamPacket.Action.ADD) {
			Set<String> members = teamEntries.computeIfAbsent(teamName, k -> ConcurrentHashMap.newKeySet());
			for (String entry : packet.getPlayers()) {
				assignEntryToTeam(entry, teamName, members);
			}
			ctx.write(packet, promise);

			ClientboundSetPlayerTeamPacket.Parameters params = teamParams.get(teamName);
			if (members.size() == 1) {
				String singleEntry = members.iterator().next();
				GlowColor glowColor = getActiveGlowColor(singleEntry);
				if (glowColor != null && params != null) {
					fallbackTeamColors.remove(singleEntry);
					overriddenTeams.add(teamName);
					ctx.write(buildTeamPacket(teamName, params, glowColor, false, null), ctx.voidPromise());
				}
			} else if (members.size() > 1) {
				if (overriddenTeams.remove(teamName) && params != null) {
					ctx.write(buildRestorePacket(teamName, params), ctx.voidPromise());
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

		Set<String> members = teamEntries.get(teamName);
		for (String entry : packet.getPlayers()) {
			entryToTeam.remove(entry, teamName);
			if (members != null) {
				members.remove(entry);
			}
		}
		if (members == null || members.isEmpty()) {
			overriddenTeams.remove(teamName);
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

	public ClientboundSetPlayerTeamPacket.Parameters getCachedParams(String teamName) {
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

	public static ClientboundSetPlayerTeamPacket buildTeamPacket(
		String teamName,
		ClientboundSetPlayerTeamPacket.Parameters params,
		GlowColor colorOverride,
		boolean isCreate,
		Collection<String> players
	) {
		PlayerTeam tempTeam = createTempTeam(teamName, params);
		ChatFormatting chatColor = ChatFormatting.getByCode(colorOverride.asVanillaColor().getCode());
		tempTeam.setColor(chatColor != null ? chatColor : ChatFormatting.RESET);
		if (isCreate && players != null && !players.isEmpty()) {
			tempTeam.getPlayers().addAll(players);
		}
		return ClientboundSetPlayerTeamPacket.createAddOrModifyPacket(tempTeam, isCreate);
	}

	public static ClientboundSetPlayerTeamPacket buildRestorePacket(
		String teamName,
		ClientboundSetPlayerTeamPacket.Parameters params
	) {
		PlayerTeam tempTeam = createTempTeam(teamName, params);
		tempTeam.setColor(params.getColor() != null ? params.getColor() : ChatFormatting.RESET);
		return ClientboundSetPlayerTeamPacket.createAddOrModifyPacket(tempTeam, false);
	}

	public static ClientboundSetPlayerTeamPacket buildRejoinCachedTeamPacket(
		String teamName,
		String entryName
	) {
		PlayerTeam tempTeam = new PlayerTeam(DUMMY_SCOREBOARD, teamName);
		return ClientboundSetPlayerTeamPacket.createPlayerPacket(
			tempTeam,
			entryName,
			ClientboundSetPlayerTeamPacket.Action.ADD
		);
	}

	private static ClientboundSetPlayerTeamPacket buildFallbackAddPacket(GlowColor color, String entryName) {
		PlayerTeam tempTeam = new PlayerTeam(DUMMY_SCOREBOARD, "g_" + color.getTeamName());
		return ClientboundSetPlayerTeamPacket.createPlayerPacket(
			tempTeam,
			entryName,
			ClientboundSetPlayerTeamPacket.Action.ADD
		);
	}

	private static PlayerTeam createTempTeam(
		String teamName,
		ClientboundSetPlayerTeamPacket.Parameters params
	) {
		PlayerTeam tempTeam = new PlayerTeam(DUMMY_SCOREBOARD, teamName);
		if (params.getDisplayName() != null) {
			tempTeam.setDisplayName(params.getDisplayName());
		}
		if (params.getPlayerPrefix() != null) {
			tempTeam.setPlayerPrefix(params.getPlayerPrefix());
		}
		if (params.getPlayerSuffix() != null) {
			tempTeam.setPlayerSuffix(params.getPlayerSuffix());
		}
		Team.Visibility visibility = Team.Visibility.byName(params.getNametagVisibility());
		if (visibility != null) {
			tempTeam.setNameTagVisibility(visibility);
		}
		Team.CollisionRule collision = Team.CollisionRule.byName(params.getCollisionRule());
		if (collision != null) {
			tempTeam.setCollisionRule(collision);
		}
		tempTeam.unpackOptions(params.getOptions());
		return tempTeam;
	}
}
