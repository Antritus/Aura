package bet.astral.aura.hooks.v1_20_R3;

import bet.astral.aura.api.internal.AuraNettyInjector;
import bet.astral.aura.api.user.AuraUserProvider;
import bet.astral.aura.folia.CraftEntityUtils;
import io.netty.channel.Channel;
import io.netty.channel.ChannelPipeline;
import net.minecraft.server.level.ServerPlayer;
import org.bukkit.entity.Player;

import java.util.NoSuchElementException;

public class NettyInjector_v1_20_R3 implements AuraNettyInjector {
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
	public NettyHandler_v1_20_R3 createInjector(Player player, AuraUserProvider provider) {
		return new NettyHandler_v1_20_R3(player, provider);
	}

	private static Channel getChannel(Player player) {
		ServerPlayer handle = CraftEntityUtils.getHandle(player, ServerPlayer.class);
		if (handle == null || handle.connection == null || handle.connection.connection == null) {
			return null;
		}
		return handle.connection.connection.channel;
	}
}
