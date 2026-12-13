package bet.astral.aura.folia;

import org.bukkit.entity.Entity;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;

public final class CraftEntityUtils {
	private static final MethodHandles.Lookup LOOKUP = MethodHandles.publicLookup();

	private static final ClassValue<MethodHandle> HANDLE_GETTER = new ClassValue<>() {
		@Override
		protected MethodHandle computeValue(Class<?> clazz) {
			Method method;
			try {
				method = clazz.getMethod("getHandleRaw");
			} catch (NoSuchMethodException e) {
				try {
					method = clazz.getMethod("getHandle");
				} catch (NoSuchMethodException ex) {
					throw new IllegalStateException("Neither getHandleRaw() nor getHandle() found on " + clazz.getName(), ex);
				}
			}
			try {
				return LOOKUP.unreflect(method);
			} catch (IllegalAccessException e) {
				throw new IllegalStateException("Cannot access " + method, e);
			}
		}
	};

	private CraftEntityUtils() {
	}

	public static Object getHandle(Entity entity) {
		if (entity == null) {
			return null;
		}
		try {
			return HANDLE_GETTER.get(entity.getClass()).invoke(entity);
		} catch (Throwable t) {
			if (t instanceof RuntimeException re) {
				throw re;
			}
			throw new RuntimeException("Failed to get NMS handle for " + entity.getClass().getName(), t);
		}
	}

	@SuppressWarnings("unchecked")
	public static <T> T getHandle(Entity entity, Class<T> expectedType) {
		return (T) getHandle(entity);
	}
}
