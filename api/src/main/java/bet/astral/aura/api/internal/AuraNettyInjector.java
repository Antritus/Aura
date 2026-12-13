package bet.astral.aura.api.internal;

import bet.astral.aura.api.user.AuraUserProvider;
import org.bukkit.entity.Player;

public interface AuraNettyInjector {
	String CHANNEL_NAME = "aura_glow";

	void inject(Player player, AuraUserProvider provider);
	void uninject(Player player);
	default String getChannelName() {
		return CHANNEL_NAME;
	}
	AuraNettyHandler createInjector(Player player, AuraUserProvider provider);
}
