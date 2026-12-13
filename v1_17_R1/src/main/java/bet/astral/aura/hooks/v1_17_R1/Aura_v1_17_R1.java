package bet.astral.aura.hooks.v1_17_R1;

import bet.astral.aura.api.AuraInternal;
import bet.astral.aura.api.color.GlowColor;
import bet.astral.aura.api.color.VanillaGlowColor;
import bet.astral.aura.api.internal.AuraNettyInjector;
import bet.astral.aura.api.user.AuraUser;
import bet.astral.aura.api.user.AuraUserProvider;
import org.bukkit.craftbukkit.v1_17_R1.entity.CraftEntity;
import org.bukkit.craftbukkit.v1_17_R1.entity.CraftPlayer;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.ChatFormatting;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class Aura_v1_17_R1 implements AuraInternal {
	private static final Logger log = LoggerFactory.getLogger(Aura_v1_17_R1.class);
	private AuraUserProvider users = null;
	private final Map<GlowColor, PlayerTeam> globalTeams = new HashMap<>();

	public Aura_v1_17_R1() {
		for (VanillaGlowColor color : VanillaGlowColor.values()) {
			Scoreboard scoreboard = new Scoreboard();
			PlayerTeam team = new PlayerTeam(scoreboard, "g_" + color.getTeamName());
			team.setColor(ChatFormatting.getByCode(color.asVanillaColor().getCode()));
			globalTeams.put(color, team);
		}
	}

	public void sendPacket(Player player, Packet<?> packet) {
		sendDirect(player, packet);
	}

	public void sendDirect(Player player, Packet<?> packet) {
		ServerPlayer handle = (player != null ? ((CraftPlayer) player).getHandle() : null);
		if (handle == null || handle.connection == null) {
			return;
		}
		Channel channel = handle.connection.connection != null ? handle.connection.connection.channel : null;
		if (channel != null && channel.isActive()) {
			ChannelHandlerContext ctx = channel.pipeline().context(AuraNettyInjector.CHANNEL_NAME);
			if (ctx != null) {
				ctx.writeAndFlush(packet);
				return;
			}
		}
		handle.connection.send(packet);
	}

	private NettyHandler_v1_17_R1 getHandler(Player player) {
		ServerPlayer handle = (player != null ? ((CraftPlayer) player).getHandle() : null);
		if (handle == null || handle.connection == null || handle.connection.connection == null) {
			return null;
		}
		Channel channel = handle.connection.connection.channel;
		if (channel == null) {
			return null;
		}
		ChannelHandler handler = channel.pipeline().get(AuraNettyInjector.CHANNEL_NAME);
		return handler instanceof NettyHandler_v1_17_R1 nettyHandler ? nettyHandler : null;
	}

	@Override
	public void createTeamGlobalPacket(Player player, GlowColor color) {
		PlayerTeam team = globalTeams.get(color);
		if (team == null) {
			return;
		}
		ClientboundSetPlayerTeamPacket packet =
			ClientboundSetPlayerTeamPacket.createAddOrModifyPacket(
				team,
				true
			);
		sendDirect(player, packet);
	}

	@Override
	public void createTeamPacket(Player player, @NotNull Entity entity, @NotNull GlowColor color) {
		createTeamGlobalPacket(player, color);
	}

	@Override
	public void setGlobalTeamPacket(Player player, @NotNull Entity entity, GlowColor color) {
		if (color == null) {
			throw new NullPointerException("Couldn't find team for color NULL");
		}
		PlayerTeam team = globalTeams.get(color);
		if (team == null) {
			log.error("Couldn't find team for color " + color);
			throw new NullPointerException("Couldn't find team for color " + color);
		}
		var nmsEntity = (entity != null ? ((CraftEntity) entity).getHandle() : null);
		if (nmsEntity == null) {
			return;
		}
		String entryName = nmsEntity.getScoreboardName();

		NettyHandler_v1_17_R1 handler = getHandler(player);
		if (handler != null) {
			String cachedTeam = handler.getCachedTeam(entryName);
			ClientboundSetPlayerTeamPacket.Parameters cachedParams = handler.getCachedParams(cachedTeam);
			if (cachedTeam != null && cachedParams != null && handler.isSingleMemberTeam(cachedTeam, entryName)) {
				if (handler.clearFallbackTeam(entryName) != null) {
					sendDirect(player, NettyHandler_v1_17_R1.buildRejoinCachedTeamPacket(cachedTeam, entryName));
				}
				handler.markTeamOverridden(cachedTeam);
				ClientboundSetPlayerTeamPacket changePacket =
					NettyHandler_v1_17_R1.buildTeamPacket(cachedTeam, cachedParams, color, false, null);
				sendDirect(player, changePacket);
				return;
			}
			handler.setFallbackTeam(entryName, color);
		}

		ClientboundSetPlayerTeamPacket addEntity =
			ClientboundSetPlayerTeamPacket.createPlayerPacket(
				team,
				entryName,
				ClientboundSetPlayerTeamPacket.Action.ADD
			);
		sendDirect(player, addEntity);
	}

	@Override
	public void setTeamPacket(Player player, @NotNull Entity entity, @NotNull GlowColor color) {
		setGlobalTeamPacket(player, entity, color);
	}

	@Override
	public void unsetTeamPacket(Player player, Entity entity) {
		var nmsEntity = (entity != null ? ((CraftEntity) entity).getHandle() : null);
		if (nmsEntity == null) {
			return;
		}
		String entryName = nmsEntity.getScoreboardName();

		NettyHandler_v1_17_R1 handler = getHandler(player);
		if (handler == null) {
			return;
		}

		String cachedTeam = handler.getCachedTeam(entryName);
		ClientboundSetPlayerTeamPacket.Parameters cachedParams = handler.getCachedParams(cachedTeam);

		GlowColor fallbackColor = handler.clearFallbackTeam(entryName);
		if (fallbackColor != null) {
			if (cachedTeam != null && cachedParams != null) {
				sendDirect(player, NettyHandler_v1_17_R1.buildRejoinCachedTeamPacket(cachedTeam, entryName));
			} else {
				PlayerTeam team = globalTeams.get(fallbackColor);
				if (team != null) {
					ClientboundSetPlayerTeamPacket leavePacket =
						ClientboundSetPlayerTeamPacket.createPlayerPacket(
							team,
							entryName,
							ClientboundSetPlayerTeamPacket.Action.REMOVE
						);
					sendDirect(player, leavePacket);
				}
			}
			return;
		}

		if (cachedTeam != null && cachedParams != null && handler.unmarkTeamOverridden(cachedTeam)) {
			ClientboundSetPlayerTeamPacket restorePacket =
				NettyHandler_v1_17_R1.buildRestorePacket(cachedTeam, cachedParams);
			sendDirect(player, restorePacket);
		}
	}

	@Override
	public void setGlowPacket(Player player, Entity entity) {
		var nmsEntity = (entity != null ? ((CraftEntity) entity).getHandle() : null);
		if (nmsEntity == null) {
			return;
		}
		SynchedEntityData entityData = nmsEntity.getEntityData();

		byte oldFlags = entityData.get(NettyHandler_v1_17_R1.FLAGS);
		byte newFlags = (byte) (oldFlags | 0x40);

		SynchedEntityData data = createSyncedData(entityData);
		data.define(NettyHandler_v1_17_R1.FLAGS, newFlags);

		ClientboundSetEntityDataPacket packet =
			new ClientboundSetEntityDataPacket(
				nmsEntity.getId(),
				data,
				true
			);

		sendDirect(player, packet);
	}

	@Override
	public void unsetGlowPacket(Player player, Entity entity) {
		var nmsEntity = (entity != null ? ((CraftEntity) entity).getHandle() : null);
		if (nmsEntity == null) {
			return;
		}
		SynchedEntityData entityData = nmsEntity.getEntityData();

		byte oldFlags = entityData.get(NettyHandler_v1_17_R1.FLAGS);
		byte newFlags = (byte) (oldFlags & ~0x40);

		SynchedEntityData data = createSyncedData(entityData);
		data.define(NettyHandler_v1_17_R1.FLAGS, newFlags);

		ClientboundSetEntityDataPacket packet = new ClientboundSetEntityDataPacket(
			nmsEntity.getId(),
			data,
			true
		);

		sendDirect(player, packet);
	}

	@Override
	public void join(Player player, AuraUser user) {
		for (VanillaGlowColor color : VanillaGlowColor.values()) {
			createTeamGlobalPacket(player, color);
		}
	}

	@Override
	public void registerUserProvider(AuraUserProvider provider) {
		this.users = provider;
	}

	public static @NotNull SynchedEntityData createSyncedData(@NotNull SynchedEntityData data) {
		return new SynchedEntityData(null);
	}

	public static @NotNull SynchedEntityData createSyncedData(@NotNull ClientboundSetEntityDataPacket packet) {
		SynchedEntityData cloneData = new SynchedEntityData(null);
		List<SynchedEntityData.DataItem<?>> unpacked = packet.getUnpackedData();
		if (unpacked != null) {
			for (SynchedEntityData.DataItem<?> item : unpacked) {
				copyItem(cloneData, item);
			}
		}
		return cloneData;
	}

	@SuppressWarnings("unchecked")
	public static <T> void copyItem(
		@NotNull SynchedEntityData data,
		SynchedEntityData.@NotNull DataItem<?> item
	) {
		EntityDataAccessor<T> accessor = (EntityDataAccessor<T>) item.getAccessor();
		T value = (T) item.getValue();
		data.define(accessor, value);
	}
}
