package bet.astral.aura.legacy.packet;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.Collection;
import java.util.Collections;

public final class TeamPacketHelper {
	private TeamPacketHelper() {
	}

	public record TeamSnapshot(
		String name,
		Object displayName,
		Object prefix,
		Object suffix,
		String visibility,
		String collision,
		Object color,
		int options
	) {
	}

	private static final class Access {
		final Constructor<?> ctor;
		final Field name;       // a
		final Field display;    // b
		final Field prefix;     // c
		final Field suffix;     // d
		final Field visibility; // e
		final Field collision;  // f
		final Field color;      // g
		final Field players;    // h
		final Field action;     // i
		final Field options;    // j

		Access(Class<?> clazz) {
			try {
				this.ctor = clazz.getDeclaredConstructor();
				this.ctor.setAccessible(true);
				this.name = field(clazz, "a");
				this.display = field(clazz, "b");
				this.prefix = field(clazz, "c");
				this.suffix = field(clazz, "d");
				this.visibility = field(clazz, "e");
				this.collision = field(clazz, "f");
				this.color = field(clazz, "g");
				this.players = field(clazz, "h");
				this.action = field(clazz, "i");
				this.options = field(clazz, "j");
			} catch (ReflectiveOperationException e) {
				throw new IllegalStateException("Failed to initialize team packet access for " + clazz.getName(), e);
			}
		}

		private static Field field(Class<?> clazz, String name) throws NoSuchFieldException {
			Field f = clazz.getDeclaredField(name);
			f.setAccessible(true);
			return f;
		}
	}

	private static final ClassValue<Access> ACCESS_CACHE = new ClassValue<>() {
		@Override
		protected Access computeValue(Class<?> type) {
			return new Access(type);
		}
	};

	public static String getName(Object packet) {
		try {
			return (String) ACCESS_CACHE.get(packet.getClass()).name.get(packet);
		} catch (IllegalAccessException e) {
			throw new RuntimeException(e);
		}
	}

	public static int getAction(Object packet) {
		try {
			return ACCESS_CACHE.get(packet.getClass()).action.getInt(packet);
		} catch (IllegalAccessException e) {
			throw new RuntimeException(e);
		}
	}

	@SuppressWarnings("unchecked")
	public static Collection<String> getPlayers(Object packet) {
		try {
			Collection<String> players = (Collection<String>) ACCESS_CACHE.get(packet.getClass()).players.get(packet);
			return players != null ? players : Collections.emptyList();
		} catch (IllegalAccessException e) {
			throw new RuntimeException(e);
		}
	}

	public static TeamSnapshot snapshot(Object packet) {
		Access access = ACCESS_CACHE.get(packet.getClass());
		try {
			return new TeamSnapshot(
				(String) access.name.get(packet),
				access.display.get(packet),
				access.prefix.get(packet),
				access.suffix.get(packet),
				(String) access.visibility.get(packet),
				(String) access.collision.get(packet),
				access.color.get(packet),
				access.options.getInt(packet)
			);
		} catch (IllegalAccessException e) {
			throw new RuntimeException(e);
		}
	}

	@SuppressWarnings("unchecked")
	public static <T> T buildCreateOrUpdate(
		Class<T> packetClass,
		TeamSnapshot snapshot,
		Object colorOverride,
		int action,
		Collection<String> players
	) {
		Access access = ACCESS_CACHE.get(packetClass);
		try {
			T packet = (T) access.ctor.newInstance();
			access.name.set(packet, snapshot.name());
			access.display.set(packet, snapshot.displayName());
			access.prefix.set(packet, snapshot.prefix());
			access.suffix.set(packet, snapshot.suffix());
			access.visibility.set(packet, snapshot.visibility());
			access.collision.set(packet, snapshot.collision());
			access.color.set(packet, colorOverride != null ? colorOverride : snapshot.color());
			access.action.setInt(packet, action);
			access.options.setInt(packet, snapshot.options());
			if (players != null && !players.isEmpty()) {
				Collection<String> targetPlayers = (Collection<String>) access.players.get(packet);
				if (targetPlayers != null) {
					targetPlayers.addAll(players);
				}
			}
			return packet;
		} catch (ReflectiveOperationException e) {
			throw new RuntimeException(e);
		}
	}

	@SuppressWarnings("unchecked")
	public static <T> T buildMembershipPacket(
		Class<T> packetClass,
		String teamName,
		Collection<String> entries,
		int action
	) {
		Access access = ACCESS_CACHE.get(packetClass);
		try {
			T packet = (T) access.ctor.newInstance();
			access.name.set(packet, teamName);
			access.action.setInt(packet, action);
			if (entries != null && !entries.isEmpty()) {
				Collection<String> targetPlayers = (Collection<String>) access.players.get(packet);
				if (targetPlayers != null) {
					targetPlayers.addAll(entries);
				}
			}
			return packet;
		} catch (ReflectiveOperationException e) {
			throw new RuntimeException(e);
		}
	}
}
