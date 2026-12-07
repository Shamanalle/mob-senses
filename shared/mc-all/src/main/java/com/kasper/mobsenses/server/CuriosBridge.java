package com.kasper.mobsenses.server;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Universal zero-dependency reflection bridge for Curios ({@code top.theillusivec4.curios.api.CuriosApi})
 * across Minecraft 1.16.5 through 26.x (Forge and NeoForge).
 *
 * <p>Resolves {@code CuriosApi} once at class load and caches per-class method handles in
 * {@link ConcurrentHashMap}s so repeated queries incur zero per-tick reflection lookup and zero
 * overhead when Curios is not installed.
 */
public final class CuriosBridge {

    private static final String CURIOS_API_CLASS = "top.theillusivec4.curios.api.CuriosApi";

    private static final boolean AVAILABLE;
    private static final Method GET_CURIOS_INVENTORY;
    private static final Method GET_CURIOS_HELPER;

    private static volatile Object cachedHelper;
    private static volatile Method cachedHelperGetHandler;

    private static final ConcurrentHashMap<Class<?>, Optional<Method>> RESOLVE_METHODS =
            new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Class<?>, Optional<Method>> GET_CURIOS_METHODS =
            new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Class<?>, StacksHandlerHandles> STACKS_HANDLER_CACHE =
            new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Class<?>, DynamicStacksHandles> DYNAMIC_STACKS_CACHE =
            new ConcurrentHashMap<>();

    static {
        Method getInventory = null;
        Method getHelper = null;
        Method helperGetHandler = null;
        boolean available = false;
        try {
            Class<?> api = Class.forName(CURIOS_API_CLASS);
            getInventory = findMethod(api, "getCuriosInventory", LivingEntity.class);
            if (getInventory != null) {
                available = true;
            } else {
                getHelper = findMethod(api, "getCuriosHelper");
                if (getHelper != null) {
                    helperGetHandler = findMethod(getHelper.getReturnType(), "getCuriosHandler", LivingEntity.class);
                    available = true;
                }
            }
        } catch (Throwable ignored) {
            available = false;
        }
        AVAILABLE = available;
        GET_CURIOS_INVENTORY = getInventory;
        GET_CURIOS_HELPER = getHelper;
        cachedHelperGetHandler = helperGetHandler;
    }

    private CuriosBridge() {
    }

    /** Whether Curios API was discovered on the classpath. */
    public static boolean isAvailable() {
        return AVAILABLE;
    }

    /**
     * Returns all non-empty, active (non-cosmetic, enabled) Curios {@link ItemStack}s equipped on
     * {@code entity}, or {@link Collections#emptyList()} if Curios is absent or on any error.
     */
    public static List<ItemStack> equippedCurios(LivingEntity entity) {
        if (!AVAILABLE || entity == null) {
            return Collections.emptyList();
        }
        try {
            Object raw = queryRawInventory(entity);
            if (raw == null) {
                return Collections.emptyList();
            }
            Object handler = unwrapOptional(raw);
            if (handler == null) {
                return Collections.emptyList();
            }
            Method getCurios = GET_CURIOS_METHODS.computeIfAbsent(
                    handler.getClass(),
                    cls -> Optional.ofNullable(findMethod(cls, "getCurios"))
            ).orElse(null);
            if (getCurios == null) {
                return Collections.emptyList();
            }
            Object curiosObj = getCurios.invoke(handler);
            if (!(curiosObj instanceof Map<?, ?>)) {
                return Collections.emptyList();
            }
            Map<?, ?> curiosMap = (Map<?, ?>) curiosObj;
            if (curiosMap.isEmpty()) {
                return Collections.emptyList();
            }

            List<ItemStack> result = null;
            for (Object stacksHandler : curiosMap.values()) {
                if (stacksHandler == null) {
                    continue;
                }
                StacksHandlerHandles shHandles = STACKS_HANDLER_CACHE.computeIfAbsent(
                        stacksHandler.getClass(), StacksHandlerHandles::inspect);
                if (shHandles.getStacks == null) {
                    continue;
                }
                Object dynStacks = shHandles.getStacks.invoke(stacksHandler);
                if (dynStacks == null) {
                    continue;
                }
                List<?> activeStates = null;
                if (shHandles.getActiveStates != null) {
                    Object activeObj = shHandles.getActiveStates.invoke(stacksHandler);
                    if (activeObj instanceof List<?>) {
                        activeStates = (List<?>) activeObj;
                    }
                }
                DynamicStacksHandles dsHandles = DYNAMIC_STACKS_CACHE.computeIfAbsent(
                        dynStacks.getClass(), DynamicStacksHandles::inspect);
                if (dsHandles.getSlots == null || dsHandles.getStackInSlot == null) {
                    continue;
                }
                Object slotsObj = dsHandles.getSlots.invoke(dynStacks);
                if (!(slotsObj instanceof Number)) {
                    continue;
                }
                int slots = ((Number) slotsObj).intValue();
                for (int i = 0; i < slots; i++) {
                    if (activeStates != null && i < activeStates.size()
                            && Boolean.FALSE.equals(activeStates.get(i))) {
                        continue;
                    }
                    Object stackObj = dsHandles.getStackInSlot.invoke(dynStacks, i);
                    if (stackObj instanceof ItemStack) {
                        ItemStack stack = (ItemStack) stackObj;
                        if (!stack.isEmpty()) {
                            if (result == null) {
                                result = new ArrayList<>();
                            }
                            result.add(stack);
                        }
                    }
                }
            }
            return result != null ? result : Collections.emptyList();
        } catch (Throwable ignored) {
            return Collections.emptyList();
        }
    }

    private static Object queryRawInventory(LivingEntity entity) throws Exception {
        if (GET_CURIOS_INVENTORY != null) {
            return GET_CURIOS_INVENTORY.invoke(null, entity);
        }
        if (GET_CURIOS_HELPER == null) {
            return null;
        }
        Object helper = cachedHelper;
        if (helper == null) {
            helper = GET_CURIOS_HELPER.invoke(null);
            if (helper == null) {
                return null;
            }
            cachedHelper = helper;
        }
        Method getHandler = cachedHelperGetHandler;
        if (getHandler == null) {
            getHandler = findMethod(helper.getClass(), "getCuriosHandler", LivingEntity.class);
            if (getHandler == null) {
                return null;
            }
            cachedHelperGetHandler = getHandler;
        }
        return getHandler.invoke(helper, entity);
    }

    private static Object unwrapOptional(Object raw) throws Exception {
        if (raw instanceof Optional<?>) {
            return ((Optional<?>) raw).orElse(null);
        }
        Method resolve = RESOLVE_METHODS.computeIfAbsent(
                raw.getClass(),
                cls -> Optional.ofNullable(findMethod(cls, "resolve"))
        ).orElse(null);
        if (resolve != null) {
            Object resolved = resolve.invoke(raw);
            if (resolved instanceof Optional<?>) {
                return ((Optional<?>) resolved).orElse(null);
            }
            return resolved;
        }
        return raw;
    }

    private static final class StacksHandlerHandles {
        final Method getStacks;
        final Method getActiveStates;

        private StacksHandlerHandles(Method getStacks, Method getActiveStates) {
            this.getStacks = getStacks;
            this.getActiveStates = getActiveStates;
        }

        static StacksHandlerHandles inspect(Class<?> cls) {
            return new StacksHandlerHandles(
                    findMethod(cls, "getStacks"),
                    findMethod(cls, "getActiveStates"));
        }
    }

    private static final class DynamicStacksHandles {
        final Method getSlots;
        final Method getStackInSlot;

        private DynamicStacksHandles(Method getSlots, Method getStackInSlot) {
            this.getSlots = getSlots;
            this.getStackInSlot = getStackInSlot;
        }

        static DynamicStacksHandles inspect(Class<?> cls) {
            return new DynamicStacksHandles(
                    findMethod(cls, "getSlots"),
                    findMethod(cls, "getStackInSlot", int.class));
        }
    }

    private static Method findMethod(Class<?> cls, String name, Class<?>... paramTypes) {
        if (cls == null) {
            return null;
        }
        Method ifaceMethod = findInterfaceMethod(cls, name, paramTypes);
        if (ifaceMethod != null) {
            return ifaceMethod;
        }
        try {
            Method m = cls.getMethod(name, paramTypes);
            ensureAccessible(m);
            return m;
        } catch (Throwable ignored) {
        }
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                Method m = c.getDeclaredMethod(name, paramTypes);
                ensureAccessible(m);
                return m;
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static Method findInterfaceMethod(Class<?> cls, String name, Class<?>... paramTypes) {
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Class<?> iface : c.getInterfaces()) {
                Method m = findOnInterfaceHierarchy(iface, name, paramTypes);
                if (m != null) {
                    return m;
                }
            }
        }
        return null;
    }

    private static Method findOnInterfaceHierarchy(Class<?> iface, String name, Class<?>... paramTypes) {
        if (Modifier.isPublic(iface.getModifiers())) {
            try {
                return iface.getMethod(name, paramTypes);
            } catch (Throwable ignored) {
            }
        }
        for (Class<?> parent : iface.getInterfaces()) {
            Method m = findOnInterfaceHierarchy(parent, name, paramTypes);
            if (m != null) {
                return m;
            }
        }
        return null;
    }

    private static void ensureAccessible(Method m) {
        if (m == null) {
            return;
        }
        if (!Modifier.isPublic(m.getModifiers()) || !Modifier.isPublic(m.getDeclaringClass().getModifiers())) {
            try {
                m.setAccessible(true);
            } catch (Throwable ignored) {
            }
        }
    }
}
