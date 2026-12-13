package bet.astral.aura.hooks.v1_13_R1;

import bet.astral.aura.api.AuraInternal;
import bet.astral.aura.api.color.GlowColor;
import bet.astral.aura.api.color.VanillaGlowColor;
import bet.astral.aura.api.internal.AuraNettyInjector;
import bet.astral.aura.api.user.AuraUser;
import bet.astral.aura.api.user.AuraUserProvider;
import org.bukkit.craftbukkit.v1_13_R1.entity.CraftEntity;
import org.bukkit.craftbukkit.v1_13_R1.entity.CraftPlayer;
import bet.astral.aura.legacy.packet.MetadataPacket;
import bet.astral.aura.legacy.packet.TeamPacketHelper;
import bet.astral.aura.legacy.scoreboard.ScoreboardAction;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.server.v1_13_R1.DataWatcher;
import net.minecraft.server.v1_13_R1.DataWatcherObject;
import net.minecraft.server.v1_13_R1.EntityPlayer;
import net.minecraft.server.v1_13_R1.EnumChatFormat;
import net.minecraft.server.v1_13_R1.Packet;
import net.minecraft.server.v1_13_R1.PacketPlayOutEntityMetadata;
import net.minecraft.server.v1_13_R1.PacketPlayOutScoreboardTeam;
import net.minecraft.server.v1_13_R1.Scoreboard;
import net.minecraft.server.v1_13_R1.ScoreboardTeam;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

public class Aura_v1_13_R1 implements AuraInternal {
	private static final Logger log = Logger.getLogger(Aura_v1_13_R1.class.getName());
	private AuraUserProvider users = null;
	private final Map<GlowColor, ScoreboardTeam> globalTeams = new HashMap<>();

	static {
		try {
			MetadataPacket.entityId = PacketPlayOutEntityMetadata.class.getDeclaredField("a");
			MetadataPacket.entityId.setAccessible(true);
			MetadataPacket.watcherItems = PacketPlayOutEntityMetadata.class.getDeclaredField("b");
			MetadataPacket.watcherItems.setAccessible(true);
		} catch (NoSuchFieldException e) {
			throw new RuntimeException(e);
		}
	}

	public Aura_v1_13_R1() {
		for (VanillaGlowColor color : VanillaGlowColor.values()) {
			Scoreboard scoreboard = new Scoreboard();
			ScoreboardTeam team = new ScoreboardTeam(scoreboard, "g_" + color.getTeamName());
			team.setColor(EnumChatFormat.a(color.asVanillaColor().ordinal()));
			globalTeams.put(color, team);
		}
	}

	public void sendPacket(Player player, Packet<?> packet) {
		sendDirect(player, packet);
	}

	public void sendDirect(Player player, Packet<?> packet) {
		EntityPlayer handle = (player != null ? ((CraftPlayer) player).getHandle() : null);
		if (handle == null || handle.playerConnection == null) {
			return;
		}
		Channel channel = handle.playerConnection.networkManager != null
			? handle.playerConnection.networkManager.channel : null;
		if (channel != null && channel.isActive()) {
			ChannelHandlerContext ctx = channel.pipeline().context(AuraNettyInjector.CHANNEL_NAME);
			if (ctx != null) {
				ctx.writeAndFlush(packet);
				return;
			}
		}
		handle.playerConnection.sendPacket(packet);
	}

	private NettyHandler_v1_13_R1 getHandler(Player player) {
		EntityPlayer handle = (player != null ? ((CraftPlayer) player).getHandle() : null);
		if (handle == null || handle.playerConnection == null || handle.playerConnection.networkManager == null) {
			return null;
		}
		Channel channel = handle.playerConnection.networkManager.channel;
		if (channel == null) {
			return null;
		}
		ChannelHandler handler = channel.pipeline().get(AuraNettyInjector.CHANNEL_NAME);
		return handler instanceof NettyHandler_v1_13_R1 nettyHandler ? nettyHandler : null;
	}

	private static String getEntryName(Entity entity, net.minecraft.server.v1_13_R1.Entity nmsEntity) {
		return nmsEntity instanceof EntityPlayer player ? player.getName() : entity.getUniqueId().toString();
	}

	@Override
	public void createTeamGlobalPacket(Player player, GlowColor color) {
		ScoreboardTeam team = globalTeams.get(color);
		if (team == null) {
			return;
		}
		PacketPlayOutScoreboardTeam packet =
			new PacketPlayOutScoreboardTeam(team, ScoreboardAction.CREATE);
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
		ScoreboardTeam team = globalTeams.get(color);
		if (team == null) {
			log.severe("Couldn't find team for color " + color);
			throw new NullPointerException("Couldn't find team for color " + color);
		}
		var nmsEntity = (entity != null ? ((CraftEntity) entity).getHandle() : null);
		if (nmsEntity == null) {
			return;
		}
		String entryName = getEntryName(entity, nmsEntity);

		NettyHandler_v1_13_R1 handler = getHandler(player);
		if (handler != null) {
			String cachedTeam = handler.getCachedTeam(entryName);
			TeamPacketHelper.TeamSnapshot cachedParams = handler.getCachedParams(cachedTeam);
			if (cachedTeam != null && cachedParams != null && handler.isSingleMemberTeam(cachedTeam, entryName)) {
				if (handler.clearFallbackTeam(entryName) != null) {
					sendDirect(player, NettyHandler_v1_13_R1.buildRejoinCachedTeamPacket(cachedTeam, entryName));
				}
				handler.markTeamOverridden(cachedTeam);
				PacketPlayOutScoreboardTeam changePacket =
					NettyHandler_v1_13_R1.buildTeamPacket(cachedParams, color, ScoreboardAction.UPDATE, null);
				sendDirect(player, changePacket);
				return;
			}
			handler.setFallbackTeam(entryName, color);
		}

		PacketPlayOutScoreboardTeam addEntity =
			new PacketPlayOutScoreboardTeam(
				team,
				List.of(entryName),
				ScoreboardAction.ADD_ENTITY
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
		String entryName = getEntryName(entity, nmsEntity);

		NettyHandler_v1_13_R1 handler = getHandler(player);
		if (handler == null) {
			return;
		}

		String cachedTeam = handler.getCachedTeam(entryName);
		TeamPacketHelper.TeamSnapshot cachedParams = handler.getCachedParams(cachedTeam);

		GlowColor fallbackColor = handler.clearFallbackTeam(entryName);
		if (fallbackColor != null) {
			if (cachedTeam != null && cachedParams != null) {
				sendDirect(player, NettyHandler_v1_13_R1.buildRejoinCachedTeamPacket(cachedTeam, entryName));
			} else {
				ScoreboardTeam team = globalTeams.get(fallbackColor);
				if (team != null) {
					PacketPlayOutScoreboardTeam leavePacket =
						new PacketPlayOutScoreboardTeam(team, List.of(entryName), ScoreboardAction.REMOVE_ENTITY);
					sendDirect(player, leavePacket);
				}
			}
			return;
		}

		if (cachedTeam != null && cachedParams != null && handler.unmarkTeamOverridden(cachedTeam)) {
			PacketPlayOutScoreboardTeam restorePacket =
				NettyHandler_v1_13_R1.buildRestorePacket(cachedParams);
			sendDirect(player, restorePacket);
		}
	}

	@Override
	public void setGlowPacket(Player player, Entity entity) {
		var nmsEntity = (entity != null ? ((CraftEntity) entity).getHandle() : null);
		if (nmsEntity == null) {
			return;
		}
		DataWatcher dataWatcher = nmsEntity.getDataWatcher();
		byte oldFlags = dataWatcher.get(NettyHandler_v1_13_R1.FLAGS);
		byte newFlags = (byte) (oldFlags | 0x40);

		DataWatcher watcher = createWatcher(dataWatcher);
		watcher.register(NettyHandler_v1_13_R1.FLAGS, newFlags);

		PacketPlayOutEntityMetadata packet = new PacketPlayOutEntityMetadata(
			nmsEntity.getId(), watcher, true
		);
		sendDirect(player, packet);
	}

	@Override
	public void unsetGlowPacket(Player player, Entity entity) {
		var nmsEntity = (entity != null ? ((CraftEntity) entity).getHandle() : null);
		if (nmsEntity == null) {
			return;
		}
		DataWatcher dataWatcher = nmsEntity.getDataWatcher();

		byte oldFlags = dataWatcher.get(NettyHandler_v1_13_R1.FLAGS);
		byte newFlags = (byte) (oldFlags & ~0x40);

		DataWatcher watcher = createWatcher(dataWatcher);
		watcher.register(NettyHandler_v1_13_R1.FLAGS, newFlags);

		PacketPlayOutEntityMetadata packet = new PacketPlayOutEntityMetadata(
			nmsEntity.getId(),
			watcher,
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

	public static @NotNull DataWatcher createWatcher(@NotNull DataWatcher data) {
		return new DataWatcher(null);
	}

	@SuppressWarnings("unchecked")
	public static @NotNull DataWatcher createWatcher(@NotNull PacketPlayOutEntityMetadata packet) {
		DataWatcher watcher = new DataWatcher(null);

		try {
			List<DataWatcher.Item<?>> items = (List<DataWatcher.Item<?>>) MetadataPacket.watcherItems.get(packet);
			if (items != null) {
				for (DataWatcher.Item<?> item : items) {
					copyItem(watcher, item);
				}
			}
			return watcher;
		} catch (IllegalAccessException e) {
			throw new RuntimeException(e);
		}
	}

	@SuppressWarnings("unchecked")
	public static <T> void copyItem(
		@NotNull DataWatcher data,
		DataWatcher.@NotNull Item<?> item
	) {
		DataWatcherObject<T> accessor = (DataWatcherObject<T>) item.a();
		T value = (T) item.b();
		data.register(accessor, value);
	}
}
