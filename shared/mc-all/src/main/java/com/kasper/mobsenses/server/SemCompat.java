package com.kasper.mobsenses.server;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Locale;

/**
 * Zero-dependency cached reflection bridge for Simple Enemy Mod ({@code simpleenemymod}) and
 * SBW Combined Arms ({@code tacz_sewv}) across SEM {@code 0.1.6-beta-hotfix}, {@code 0.1.7-beta},
 * and NeoForge {@code 0.1.6-hotfix.1} / {@code 0.1.9}.
 *
 * <p>Resolves all reflective handles once at class load time so absent mods cost a single null check
 * per call, and guards every optional handle so version differences never throw.
 */
public final class SemCompat {

    private static final String ABSTRACT_UNIT_NAME =
            "net.nekoyuni.SimpleEnemyMod.entity.unit.AbstractUnit";
    private static final String PMC_UNIT_NAME =
            "net.nekoyuni.SimpleEnemyMod.entity.unit.PmcUnitEntity";
    private static final String RU_UNIT_NAME =
            "net.nekoyuni.SimpleEnemyMod.entity.unit.RUunitEntity";
    private static final String US_UNIT_NAME =
            "net.nekoyuni.SimpleEnemyMod.entity.unit.USunitEntity";
    private static final String UNIT_FACTION_TAGS_NAME =
            "net.nekoyuni.SimpleEnemyMod.entity.unit.util.UnitFactionTags";
    private static final String FACTIONS_CONFIG_NAME =
            "net.nekoyuni.SimpleEnemyMod.config.common.FactionsConfig";
    private static final String VEHICLE_TARGETING_NAME =
            "com.neoalive.tacz_sewv.entity.ai.core.VehicleTargeting";

    private static final Class<?> ABSTRACT_UNIT_CLASS;
    private static final Class<?> PMC_UNIT_CLASS;
    private static final Class<?> RU_UNIT_CLASS;
    private static final Class<?> US_UNIT_CLASS;

    private static final Field IS_IN_COMBAT_FIELD;
    private static volatile EntityDataAccessor<?> cachedInCombatAccessor;
    private static volatile boolean inCombatAccessorResolved;
    private static final Method SET_SOLDIER_STATE;
    private static final Object SOLDIER_STATE_IDLE;
    private static final Method RELEASE_MOVEMENT_LOCK;
    private static final Method SET_LAST_KNOWN_TARGET_POS;
    private static final Method CLEAR_HEARD_THREAT;
    private static final Method HEAR_COMBAT_NOISE_4;
    private static final Method HEAR_COMBAT_NOISE_1;

    private static final Method VT_IS_MEDIC;
    private static final Method VT_IS_NON_HOSTILE;
    private static final Method VT_IS_DIPLOMACY_ENEMY;
    private static final Method UFT_IS_FRIENDLY;

    private static final Field FC_RU_FRIENDLY;
    private static final Field FC_US_FRIENDLY;
    private static final Method CONFIG_VALUE_GET;

    static {
        Class<?> absUnit = loadClass(ABSTRACT_UNIT_NAME);
        Class<?> pmcUnit = loadClass(PMC_UNIT_NAME);
        Class<?> ruUnit = loadClass(RU_UNIT_NAME);
        Class<?> usUnit = loadClass(US_UNIT_NAME);

        ABSTRACT_UNIT_CLASS = absUnit;
        PMC_UNIT_CLASS = pmcUnit;
        RU_UNIT_CLASS = ruUnit;
        US_UNIT_CLASS = usUnit;

        Field inCombatField = null;
        Method setSoldierState = null;
        Object idleState = null;
        Method releaseLock = null;
        Method setLkp = null;
        Method clearHeard = null;
        Method hearNoise4 = null;
        Method hearNoise1 = null;

        if (absUnit != null) {
            inCombatField = findStaticField(absUnit, "IS_IN_COMBAT");
            setSoldierState = findSingleEnumParamMethod(absUnit, "setSoldierState");
            if (setSoldierState != null) {
                idleState = findEnumConstant(setSoldierState.getParameterTypes()[0], "IDLE");
            }
            releaseLock = findMethod(absUnit, "releaseMovementLock");
            setLkp = findSingleObjectParamMethod(absUnit, "setLastKnownTargetPos");
            clearHeard = findMethod(absUnit, "clearHeardThreat");
            hearNoise4 = findMethod(absUnit, "hearCombatNoise",
                    Vec3.class, Entity.class, boolean.class, double.class);
            hearNoise1 = findMethod(absUnit, "hearCombatNoise", Vec3.class);
        }

        IS_IN_COMBAT_FIELD = inCombatField;
        SET_SOLDIER_STATE = setSoldierState;
        SOLDIER_STATE_IDLE = idleState;
        RELEASE_MOVEMENT_LOCK = releaseLock;
        SET_LAST_KNOWN_TARGET_POS = setLkp;
        CLEAR_HEARD_THREAT = clearHeard;
        HEAR_COMBAT_NOISE_4 = hearNoise4;
        HEAR_COMBAT_NOISE_1 = hearNoise1;

        Method vtIsMedic = null;
        Method vtIsNonHostile = null;
        Method vtIsDiplomacyEnemy = null;
        Class<?> vtClass = loadClass(VEHICLE_TARGETING_NAME);
        if (vtClass != null) {
            vtIsMedic = findStaticMethod(vtClass, "isMedic", LivingEntity.class);
            if (absUnit != null) {
                vtIsNonHostile = findStaticMethod(vtClass, "isNonHostile", absUnit, LivingEntity.class);
                vtIsDiplomacyEnemy = findStaticMethod(vtClass, "isDiplomacyEnemy", absUnit, LivingEntity.class);
            }
            if (vtIsNonHostile == null) {
                vtIsNonHostile = findStaticMethod(vtClass, "isNonHostile", LivingEntity.class, LivingEntity.class);
            }
        }
        VT_IS_MEDIC = vtIsMedic;
        VT_IS_NON_HOSTILE = vtIsNonHostile;
        VT_IS_DIPLOMACY_ENEMY = vtIsDiplomacyEnemy;

        Method uftFriendly = null;
        Class<?> uftClass = loadClass(UNIT_FACTION_TAGS_NAME);
        if (uftClass != null) {
            uftFriendly = findStaticMethod(uftClass, "isFriendlyToNpcFaction",
                    LivingEntity.class, LivingEntity.class);
        }
        UFT_IS_FRIENDLY = uftFriendly;

        Field fcRu = null;
        Field fcUs = null;
        Method cfgGet = null;
        Class<?> fcClass = loadClass(FACTIONS_CONFIG_NAME);
        if (fcClass != null) {
            fcRu = findStaticField(fcClass, "RU_UNITS_FRIENDLY");
            fcUs = findStaticField(fcClass, "US_UNITS_FRIENDLY");
            Field sample = fcRu != null ? fcRu : fcUs;
            if (sample != null && !sample.getType().isPrimitive()) {
                cfgGet = findMethod(sample.getType(), "get");
            }
        }
        FC_RU_FRIENDLY = fcRu;
        FC_US_FRIENDLY = fcUs;
        CONFIG_VALUE_GET = cfgGet;
    }

    private SemCompat() {
    }

    /** Whether {@code entity} is an instance of SEM's {@code AbstractUnit}. */
    public static boolean isSemUnit(Entity entity) {
        return entity != null && ABSTRACT_UNIT_CLASS != null && ABSTRACT_UNIT_CLASS.isInstance(entity);
    }

    /**
     * Whether {@code entity} is an always-non-combatant neutral unit (such as Combined Arms's
     * {@code tacz_sewv:ru_medic} or {@code tacz_sewv:us_medic}) that must never act as a hostile
     * stealth listener.
     */
    public static boolean isAlwaysNonHostile(Entity entity) {
        if (entity == null) {
            return false;
        }
        if (entity instanceof LivingEntity && VT_IS_MEDIC != null) {
            if (Boolean.TRUE.equals(invokeQuietly(VT_IS_MEDIC, null, entity))) {
                return true;
            }
        }
        String id = Worlds.entityTypeId(entity.getType());
        if (id == null || id.isEmpty()) {
            return false;
        }
        String low = id.toLowerCase(Locale.ROOT);
        return "tacz_sewv:ru_medic".equals(low) || "tacz_sewv:us_medic".equals(low);
    }

    /**
     * Whether {@code mob} is non-hostile (allied or neutral) toward {@code player}. Always returns
     * {@code false} for non-SEM mobs so vanilla/other-mod listeners use standard Mob Senses rules.
     */
    public static boolean isNonHostileTo(Entity mob, Player player) {
        if (mob == null) {
            return false;
        }
        if (isAlwaysNonHostile(mob)) {
            return true;
        }
        if (!isSemUnit(mob)) {
            return false;
        }

        // PMC units & PMC commanders default friendly to players; only hostile under Combined Arms
        // OpenPAC diplomacy ENEMY or opposing invasion team.
        if (isPmcUnit(mob)) {
            if (player == null) {
                return true;
            }
            if (VT_IS_DIPLOMACY_ENEMY != null) {
                Object enemy = invokeQuietly(VT_IS_DIPLOMACY_ENEMY, null, mob, player);
                if (Boolean.TRUE.equals(enemy)) {
                    return false;
                }
                return true;
            }
            return true;
        }

        if (player != null) {
            // Combined Arms VehicleTargeting.isNonHostile honors SEM friendly toggles, invasion allies,
            // and creative/spectator shields for RU/US units.
            if (VT_IS_NON_HOSTILE != null) {
                Object res = invokeQuietly(VT_IS_NON_HOSTILE, null, mob, player);
                if (res instanceof Boolean) {
                    return ((Boolean) res).booleanValue();
                }
            }

            // SEM standalone UnitFactionTags.isFriendlyToNpcFaction(npc, other)
            if (UFT_IS_FRIENDLY != null && mob instanceof LivingEntity) {
                Object res = invokeQuietly(UFT_IS_FRIENDLY, null, mob, player);
                if (res instanceof Boolean) {
                    return ((Boolean) res).booleanValue();
                }
            }
        }

        // Global faction friendly config fallback (also covers distant/world sounds with player == null)
        if (isRuUnit(mob)) {
            return readBooleanConfig(FC_RU_FRIENDLY);
        }
        if (isUsUnit(mob)) {
            return readBooleanConfig(FC_US_FRIENDLY);
        }
        return false;
    }

    /**
     * Resets SEM-specific synced combat state ({@code IS_IN_COMBAT}, {@code soldierState},
     * movement lock, last-known target pos, and heard threat) so a suppressed or stealth-escaped
     * soldier immediately stops hard-snapping its body/head yaw toward the hidden player.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void clearCombatState(Mob mob) {
        if (!isSemUnit(mob)) {
            return;
        }
        EntityDataAccessor<?> inCombatAcc = resolveInCombatAccessor();
        if (inCombatAcc != null) {
            try {
                SynchedEntityData data = mob.getEntityData();
                if (data != null) {
                    data.set((EntityDataAccessor) inCombatAcc, Boolean.FALSE);
                }
            } catch (Throwable ignored) {
            }
        }
        if (SET_SOLDIER_STATE != null && SOLDIER_STATE_IDLE != null) {
            invokeQuietly(SET_SOLDIER_STATE, mob, SOLDIER_STATE_IDLE);
        }
        if (RELEASE_MOVEMENT_LOCK != null) {
            invokeQuietly(RELEASE_MOVEMENT_LOCK, mob);
        }
        if (SET_LAST_KNOWN_TARGET_POS != null) {
            invokeQuietly(SET_LAST_KNOWN_TARGET_POS, mob, new Object[]{null});
        }
        if (CLEAR_HEARD_THREAT != null) {
            invokeQuietly(CLEAR_HEARD_THREAT, mob);
        }
    }

    /**
     * Bridges urgent combat sounds (gunshots, explosions, vehicle cannons) into SEM's native
     * {@code AbstractUnit.hearCombatNoise} for on-foot hostile soldiers so squad formations still
     * orient toward gunfire and share squad memory.
     */
    public static void notifyCombatNoise(Mob mob, double x, double y, double z) {
        if (!isSemUnit(mob) || mob.isPassenger() || !mob.isAlive()) {
            return;
        }
        Vec3 pos = new Vec3(x, y, z);
        if (HEAR_COMBAT_NOISE_4 != null) {
            invokeQuietly(HEAR_COMBAT_NOISE_4, mob, pos, null, Boolean.TRUE, Double.valueOf(1.0));
        } else if (HEAR_COMBAT_NOISE_1 != null) {
            invokeQuietly(HEAR_COMBAT_NOISE_1, mob, pos);
        }
    }

    // ---- Internal helpers ----

    private static boolean isPmcUnit(Entity entity) {
        if (PMC_UNIT_CLASS != null && PMC_UNIT_CLASS.isInstance(entity)) {
            return true;
        }
        String id = Worlds.entityTypeId(entity.getType());
        if (id == null || id.isEmpty()) {
            return false;
        }
        String low = id.toLowerCase(Locale.ROOT);
        return "simpleenemymod:pmcunit".equals(low) || "tacz_sewv:pmc_commander".equals(low);
    }

    private static boolean isRuUnit(Entity entity) {
        if (RU_UNIT_CLASS != null && RU_UNIT_CLASS.isInstance(entity)) {
            return true;
        }
        String id = Worlds.entityTypeId(entity.getType());
        if (id == null || id.isEmpty()) {
            return false;
        }
        String low = id.toLowerCase(Locale.ROOT);
        return "simpleenemymod:ruunit".equals(low)
                || low.startsWith("tacz_sewv:ru_");
    }

    private static boolean isUsUnit(Entity entity) {
        if (US_UNIT_CLASS != null && US_UNIT_CLASS.isInstance(entity)) {
            return true;
        }
        String id = Worlds.entityTypeId(entity.getType());
        if (id == null || id.isEmpty()) {
            return false;
        }
        String low = id.toLowerCase(Locale.ROOT);
        return "simpleenemymod:usunit".equals(low)
                || low.startsWith("tacz_sewv:us_");
    }

    private static boolean readBooleanConfig(Field field) {
        if (field == null) {
            return false;
        }
        try {
            Object raw = field.get(null);
            if (raw == null) {
                return false;
            }
            if (raw instanceof Boolean) {
                return ((Boolean) raw).booleanValue();
            }
            Method get = (CONFIG_VALUE_GET != null && CONFIG_VALUE_GET.getDeclaringClass().isInstance(raw))
                    ? CONFIG_VALUE_GET
                    : findMethod(raw.getClass(), "get");
            if (get != null) {
                Object val = get.invoke(raw);
                return Boolean.TRUE.equals(val);
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static Class<?> loadClass(String name) {
        try {
            return Class.forName(name, false, SemCompat.class.getClassLoader());
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Field findStaticField(Class<?> cls, String name) {
        if (cls == null) {
            return null;
        }
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                if (!Modifier.isStatic(f.getModifiers())) {
                    continue;
                }
                ensureAccessible(f);
                return f;
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static EntityDataAccessor<?> resolveInCombatAccessor() {
        if (inCombatAccessorResolved) {
            return cachedInCombatAccessor;
        }
        EntityDataAccessor<?> acc = null;
        if (IS_IN_COMBAT_FIELD != null
                && EntityDataAccessor.class.isAssignableFrom(IS_IN_COMBAT_FIELD.getType())) {
            try {
                Object val = IS_IN_COMBAT_FIELD.get(null);
                if (val instanceof EntityDataAccessor<?>) {
                    acc = (EntityDataAccessor<?>) val;
                }
            } catch (Throwable ignored) {
            }
        }
        cachedInCombatAccessor = acc;
        inCombatAccessorResolved = true;
        return acc;
    }

    private static Method findStaticMethod(Class<?> cls, String name, Class<?>... params) {
        Method m = findMethod(cls, name, params);
        return (m != null && Modifier.isStatic(m.getModifiers())) ? m : null;
    }

    private static Method findMethod(Class<?> cls, String name, Class<?>... params) {
        if (cls == null) {
            return null;
        }
        try {
            Method m = cls.getMethod(name, params);
            ensureAccessible(m);
            return m;
        } catch (Throwable ignored) {
        }
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                Method m = c.getDeclaredMethod(name, params);
                ensureAccessible(m);
                return m;
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static Method findSingleEnumParamMethod(Class<?> cls, String name) {
        if (cls == null) {
            return null;
        }
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                for (Method m : c.getDeclaredMethods()) {
                    if (name.equals(m.getName())
                            && m.getParameterCount() == 1
                            && m.getParameterTypes()[0].isEnum()) {
                        ensureAccessible(m);
                        return m;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static Method findSingleObjectParamMethod(Class<?> cls, String name) {
        if (cls == null) {
            return null;
        }
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                for (Method m : c.getDeclaredMethods()) {
                    if (name.equals(m.getName())
                            && m.getParameterCount() == 1
                            && !m.getParameterTypes()[0].isPrimitive()) {
                        ensureAccessible(m);
                        return m;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static Object findEnumConstant(Class<?> enumCls, String constantName) {
        if (enumCls == null || !enumCls.isEnum()) {
            return null;
        }
        Object[] constants = enumCls.getEnumConstants();
        if (constants == null) {
            return null;
        }
        for (Object c : constants) {
            if (c instanceof Enum<?> && constantName.equals(((Enum<?>) c).name())) {
                return c;
            }
        }
        return null;
    }

    private static Object invokeQuietly(Method method, Object target, Object... args) {
        if (method == null) {
            return null;
        }
        try {
            return method.invoke(target, args);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void ensureAccessible(Method m) {
        if (m != null && (!Modifier.isPublic(m.getModifiers())
                || !Modifier.isPublic(m.getDeclaringClass().getModifiers()))) {
            try {
                m.setAccessible(true);
            } catch (Throwable ignored) {
            }
        }
    }

    private static void ensureAccessible(Field f) {
        if (f != null && (!Modifier.isPublic(f.getModifiers())
                || !Modifier.isPublic(f.getDeclaringClass().getModifiers()))) {
            try {
                f.setAccessible(true);
            } catch (Throwable ignored) {
            }
        }
    }
}
