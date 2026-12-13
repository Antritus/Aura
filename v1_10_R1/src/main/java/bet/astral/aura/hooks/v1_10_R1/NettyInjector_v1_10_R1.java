package bet.astral.aura.hooks.v1_10_R1;

import bet.astral.aura.api.internal.AuraNettyInjector;
import bet.astral.aura.api.user.AuraUserProvider;
import io.netty.channel.Channel;
import io.netty.channel.ChannelPipeline;
import org.bukkit.craftbukkit.v1_10_R1.entity.CraftPlayer;
import org.bukkit.entity.Player;

import java.util.NoSuchElementException;

public class NettyInjector_v1_10_R1 implements AuraNettyInjector {
	@Override
	public void inject(Player player, AuraUserProvider provider) {
		Channel channel = getChannel(player);
		if (channel == null) {
			return;
		}
		ChannelPipeline pipeline = channel.pipeline();
		if (pipeline.get(getChannelName()) != null) {
			return;
		}
		try {
			if (pipeline.get("encoder") != null) {
				pipeline.addAfter(
					"encoder",
					getChannelName(),
					createInjector(player, provider)
				);
			} else if (pipeline.get("packet_handler") != null) {
				pipeline.addBefore(
					"packet_handler",
					getChannelName(),
					createInjector(player, provider)
				);
			}
		} catch (NoSuchElementException | IllegalArgumentException ignored) {
		}
	}

	@Override
	public void uninject(Player player) {
		Channel channel = getChannel(player);
		if (channel == null) {
			return;
		}
		ChannelPipeline pipeline = channel.pipeline();
		if (pipeline.get(getChannelName()) != null) {
			try {
				pipeline.remove(getChannelName());
			} catch (NoSuchElementException ignored) {
			}
		}
	}

	@Override
	public NettyHandler_v1_10_R1 createInjector(Player player, AuraUserProvider provider) {
		return new NettyHandler_v1_10_R1(player, provider);
	}

	private static Channel getChannel(Player player) {
		var handle = player != null ? ((CraftPlayer) player).getHandle() : null;
		if (handle == null || handle.playerConnection == null || handle.playerConnection.networkManager == null) {
			return null;
		}
		return handle.playerConnection.networkManager.channel;
	}
}
