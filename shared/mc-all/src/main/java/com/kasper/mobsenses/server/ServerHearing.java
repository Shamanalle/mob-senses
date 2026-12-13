package com.kasper.mobsenses.server;

import com.kasper.mobsenses.AcousticMaterial;
import com.kasper.mobsenses.MobSenses;
import com.kasper.mobsenses.ModLog;
import com.kasper.mobsenses.NoiseCoalescer;
import com.kasper.mobsenses.NoiseModel;
import com.kasper.mobsenses.Preset;
import com.kasper.mobsenses.ScentModel;
import com.kasper.mobsenses.ServerSettings;
import com.kasper.mobsenses.SightModel;
import com.kasper.mobsenses.StealthHudState;
import com.kasper.mobsenses.TacticalTargets;
import com.kasper.mobsenses.VoxelRay;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bridges Minecraft server game events and world ticks to {@link MobSenses}'s hearing, voice,
 * sight/light, and blood-scent models, ray-bundle occlusion, and {@link InvestigateGoal}.
 */
public final class ServerHearing {

    private static final int SENSE_TICK_INTERVAL = 10;
    private static final long HORDE_RALLY_COOLDOWN_MS = 4000L;
    private static final long VEHICLE_HORN_COOLDOWN_MS = 800L;
    private static final double TURRET_SCAN_RADIUS = 64.0;
    private static final double PLAYER_ALERT_NOTIFY_RADIUS = 28.0;
    private static long serverTickCounter;
    private static final int RECENT_BULLET_RING_SIZE = 128;
    private static final int[] RECENT_BULLET_IDS = new int[RECENT_BULLET_RING_SIZE];
    private static int recentBulletCursor;
    private static final Map<UUID, String> LAST_FIREARM_KEY = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> LAST_FIREARM_AMMO = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_RALLY_MS = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_DECOY_DROP_MS = new ConcurrentHashMap<>();
    private static final Map<Integer, DecoyTrack> TRACKED_DECOYS = new ConcurrentHashMap<>();
    private static final Map<Integer, Integer> LAST_HURT_STAMP = new ConcurrentHashMap<>();
    private static final Map<Integer, PursuitStamp> LEGITIMATE_PURSUIT = new ConcurrentHashMap<>();
    private static final Map<Integer, Long> LAST_VEHICLE_HORN_MS = new ConcurrentHashMap<>();
    private static final Map<UUID, CachedSight> PLAYER_SIGHT_CACHE = new ConcurrentHashMap<>();
    private static int cleanupCounter;
    private static final Method ITEM_GET_TAG;
    private static final Method ITEM_GET_COMPONENTS;
    private static final Method ITEM_GET_ENCHANTMENTS;
    private static final Method ITEM_GET_ENCHANTMENT_TAGS;
    private static final Method ENTITY_LEVEL_METHOD = findZeroArgMethod(
            new Class<?>[]{Entity.class},
            Level.class,
            true,
            new String[]{"level", "method_37908", "m_9236_", "getCommandSenderWorld", "method_5770", "m_20193_", "func_130014_f_"});
    private static final Field ENTITY_LEVEL_FIELD = findFieldByType(Entity.class, Level.class);
    private static final Method PLAYER_GET_INVENTORY = findZeroArgMethod(
            new Class<?>[]{Player.class},
            Inventory.class,
            true,
            new String[]{"getInventory", "method_31548", "m_150109_"});
    private static final Field PLAYER_INVENTORY_FIELD = findFieldByType(Player.class, Inventory.class);
    private static final Method INVENTORY_GET_SELECTED_SLOT = findZeroArgMethod(
            new Class<?>[]{Inventory.class},
            int.class,
            false,
            new String[]{"getSelectedSlot", "method_67532"});
    private static final Field INVENTORY_SELECTED_FIELD = findIntFieldByNames(
            Inventory.class, "selected", "field_7545", "f_35977_", "field_70461_c");
    private static final Method PLAYER_IS_CREATIVE = findZeroArgMethod(
            new Class<?>[]{Player.class, ServerPlayer.class},
            boolean.class,
            false,
            new String[]{"isCreative", "method_68878", "method_7337", "m_7500_", "func_184812_l_"});
    private static final Method PROJECTILE_GET_OWNER = findZeroArgMethod(
            new Class<?>[]{Projectile.class},
            Entity.class,
            true,
            new String[]{"getOwner", "method_24921", "m_19749_", "m_37282_", "func_234616_v_"});
    private static final List<Method> SILENCED_FIRE_HELPERS = findSilencedFireHelpers();
    private static final List<Field> ITEM_ENTITY_INT_FIELDS = findItemEntityIntFields();
    private static final Map<Class<?>, Optional<Method>> MAGAZINE_CAPACITY_METHODS = new ConcurrentHashMap<>();
    private static final Method SERVER_LEVEL_GET_ENTITY_UUID = findServerLevelGetEntityByUuid();
    private static final Map<Class<?>, OwnerProbe> OWNER_PROBES = new ConcurrentHashMap<>();

    private static final class DecoyTrack {
        final UUID ownerId;
        final String worldId;
        final long startedAtMs;

        DecoyTrack(UUID ownerId, String worldId, long startedAtMs) {
            this.ownerId = ownerId;
            this.worldId = worldId;
            this.startedAtMs = startedAtMs;
        }
    }

    private static final class PursuitStamp {
        final UUID playerId;
        final long atMs;

        PursuitStamp(UUID playerId, long atMs) {
            this.playerId = playerId;
            this.atMs = atMs;
        }
    }

    private static final class CachedSight {
        final long serverTick;
        final int playerTick;
        final Preset preset;
        final double baseSight;
        final double effectiveSight;
        final boolean inArmoredCabin;

        CachedSight(
                long serverTick,
                int playerTick,
                Preset preset,
                double baseSight,
                double effectiveSight,
                boolean inArmoredCabin) {
            this.serverTick = serverTick;
            this.playerTick = playerTick;
            this.preset = preset;
            this.baseSight = baseSight;
            this.effectiveSight = effectiveSight;
            this.inArmoredCabin = inArmoredCabin;
        }
    }

    private static List<Method> findSilencedFireHelpers() {
        List<Method> helpers = new ArrayList<>();
        String[] helperClasses = {
                "top.ribs.scguns.util.GunModifierHelper",
                "com.mrcrayfish.guns.util.GunModifierHelper",
                "ttv.migami.jeg.util.GunModifierHelper"
        };
        for (String clsName : helperClasses) {
            try {
                Class<?> helper = Class.forName(clsName);
                for (Method m : helper.getMethods()) {
                    if ("isSilencedFire".equals(m.getName()) && m.getParameterCount() == 1
                            && ItemStack.class.isAssignableFrom(m.getParameterTypes()[0])) {
                        helpers.add(m);
                        break;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return helpers;
    }

    private static List<Field> findItemEntityIntFields() {
        List<Field> fields = new ArrayList<>();
        try {
            for (Field f : ItemEntity.class.getDeclaredFields()) {
                if (!Modifier.isStatic(f.getModifiers()) && f.getType() == int.class) {
                    if (!Modifier.isPublic(f.getModifiers())) {
                        f.setAccessible(true);
                    }
                    fields.add(f);
                }
            }
        } catch (Throwable ignored) {
        }
        return fields;
    }

    private static Method findZeroArgMethod(
            Class<?>[] owners,
            Class<?> returnType,
            boolean assignableReturn,
            String[] names) {
        if (owners == null || returnType == null || names == null) {
            return null;
        }
        for (Class<?> owner : owners) {
            if (owner == null) {
                continue;
            }
            for (String name : names) {
                try {
                    Method m = owner.getMethod(name);
                    if (m.getParameterCount() == 0
                            && matchesReturnType(m.getReturnType(), returnType, assignableReturn)) {
                        return m;
                    }
                } catch (Throwable ignored) {
                }
            }
            for (Class<?> c = owner; c != null && c != Object.class; c = c.getSuperclass()) {
                for (String name : names) {
                    try {
                        Method m = c.getDeclaredMethod(name);
                        if (m.getParameterCount() != 0
                                || !matchesReturnType(m.getReturnType(), returnType, assignableReturn)) {
                            continue;
                        }
                        if (!Modifier.isPublic(m.getModifiers())) {
                            m.setAccessible(true);
                        }
                        return m;
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
        return null;
    }

    private static boolean matchesReturnType(Class<?> actual, Class<?> expected, boolean assignable) {
        return assignable ? expected.isAssignableFrom(actual) : actual == expected;
    }

    private static Field findFieldByType(Class<?> owner, Class<?> fieldType) {
        if (owner == null || fieldType == null) {
            return null;
        }
        for (Class<?> c = owner; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                for (Field f : c.getDeclaredFields()) {
                    if (!Modifier.isStatic(f.getModifiers()) && f.getType() == fieldType) {
                        if (!Modifier.isPublic(f.getModifiers())) {
                            f.setAccessible(true);
                        }
                        return f;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static Field findIntFieldByNames(Class<?> owner, String... names) {
        if (owner == null || names == null) {
            return null;
        }
        for (String name : names) {
            for (Class<?> c = owner; c != null && c != Object.class; c = c.getSuperclass()) {
                try {
                    Field f = c.getDeclaredField(name);
                    if (!Modifier.isStatic(f.getModifiers()) && f.getType() == int.class) {
                        if (!Modifier.isPublic(f.getModifiers())) {
                            f.setAccessible(true);
                        }
                        return f;
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        return null;
    }

    private static Level entityLevel(Entity entity) {
        if (entity == null) {
            return null;
        }
        if (ENTITY_LEVEL_METHOD != null) {
            try {
                Object res = ENTITY_LEVEL_METHOD.invoke(entity);
                if (res instanceof Level) {
                    return (Level) res;
                }
            } catch (Throwable ignored) {
            }
        }
        if (ENTITY_LEVEL_FIELD != null) {
            try {
                Object res = ENTITY_LEVEL_FIELD.get(entity);
                if (res instanceof Level) {
                    return (Level) res;
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    /**
     * Cross-version safe hotbar slot index ({@code 0..8}) for {@code player}, or {@code -1} if
     * unavailable. Works across MC {@code 1.16.5-26.x} ({@code Player.inventory} vs
     * {@code getInventory()}, {@code Inventory.selected} vs {@code getSelectedSlot()}).
     */
    public static int selectedHotbarSlot(Player player) {
        if (player == null) {
            return -1;
        }
        Inventory inv = null;
        if (PLAYER_GET_INVENTORY != null) {
            try {
                Object res = PLAYER_GET_INVENTORY.invoke(player);
                if (res instanceof Inventory) {
                    inv = (Inventory) res;
                }
            } catch (Throwable ignored) {
            }
        }
        if (inv == null && PLAYER_INVENTORY_FIELD != null) {
            try {
                Object res = PLAYER_INVENTORY_FIELD.get(player);
                if (res instanceof Inventory) {
                    inv = (Inventory) res;
                }
            } catch (Throwable ignored) {
            }
        }
        if (inv == null) {
            return -1;
        }
        if (INVENTORY_GET_SELECTED_SLOT != null) {
            try {
                Object res = INVENTORY_GET_SELECTED_SLOT.invoke(inv);
                if (res instanceof Number) {
                    return ((Number) res).intValue();
                }
            } catch (Throwable ignored) {
            }
        }
        if (INVENTORY_SELECTED_FIELD != null) {
            try {
                return INVENTORY_SELECTED_FIELD.getInt(inv);
            } catch (Throwable ignored) {
            }
        }
        return -1;
    }

    /**
     * Unified crawling / prone detector across vanilla 1-block crawl, TaCZ, GoProne, ParCool,
     * Personality, and Fewizz's Crawl mod without false positives on shrunk standing players.
     */
    public static boolean isCrawling(Player player) {
        if (player == null
                || player.isInWater()
                || player.isSwimming()
                || player.isInLava()
                || player.isSleeping()
                || player.isFallFlying()
                || player.isPassenger()) {
            return false;
        }
        if (player.isVisuallyCrawling()) {
            return true;
        }
        Pose pose = player.getPose();
        if (pose != null) {
            String poseName = pose.name();
            if ("CRAWLING".equals(poseName) || "PRONE".equals(poseName)) {
                return true;
            }
        }
        if (!player.isCrouching()) {
            float width = player.getBbWidth();
            float height = player.getBbHeight();
            if (width > 0.0F && height > 0.0F && height <= width * 1.15F) {
                return true;
            }
        }
        return false;
    }

    /**
     * Returns {@code mob}'s active combat target, checking {@link Mob#getTarget()} first and
     * falling back to {@code Brain.ATTACK_TARGET} for Brain-driven mobs (Hoglin/Zoglin/Piglin/Breeze).
     */
    public static LivingEntity getCombatTarget(Mob mob) {
        return InvestigateGoal.combatTarget(mob);
    }

    /** Outdoor-gated weather muffling multiplier at {@code pos} (returns {@code 1.0} indoors/underground/dry biomes). */
    public static double weatherMultiplierAt(Level level, BlockPos pos, ServerSettings cfg) {
        if (cfg == null || !BlockAcoustics.isWeatherExposed(level, pos)) {
            return 1.0;
        }
        return cfg.weatherMultiplier(level.isRaining(), level.isThundering());
    }

    private static boolean isCreativePlayer(Player player) {
        if (player == null || PLAYER_IS_CREATIVE == null) {
            return false;
        }
        try {
            Object res = PLAYER_IS_CREATIVE.invoke(player);
            return Boolean.TRUE.equals(res);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static Entity projectileOwner(Projectile proj) {
        if (proj == null || PROJECTILE_GET_OWNER == null) {
            return null;
        }
        try {
            Object res = PROJECTILE_GET_OWNER.invoke(proj);
            return res instanceof Entity ? (Entity) res : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    static {
        Arrays.fill(RECENT_BULLET_IDS, -1);
        java.lang.reflect.Method getTag = null;
        java.lang.reflect.Method getComponents = null;
        java.lang.reflect.Method getEnchantments = null;
        java.lang.reflect.Method getEnchantmentTags = null;
        for (java.lang.reflect.Method m : ItemStack.class.getMethods()) {
            if (m.getParameterCount() != 0) {
                continue;
            }
            String name = m.getName();
            if (!isMinecraftReturnType(m)) {
                continue;
            }
            if ("getTag".equals(name) || "method_7969".equals(name) || "m_41783_".equals(name)
                    || "func_77978_p".equals(name)) {
                getTag = preferMinecraftDeclaringClass(getTag, m);
            } else if ("getComponents".equals(name) || "method_57353".equals(name)) {
                getComponents = preferMinecraftDeclaringClass(getComponents, m);
            } else if ("getEnchantments".equals(name) || "method_58657".equals(name)) {
                getEnchantments = preferMinecraftDeclaringClass(getEnchantments, m);
            } else if ("getEnchantmentTags".equals(name) || "method_7921".equals(name)
                    || "m_41785_".equals(name) || "func_77986_q".equals(name)) {
                getEnchantmentTags = preferMinecraftDeclaringClass(getEnchantmentTags, m);
            }
        }
        ITEM_GET_TAG = getTag;
        ITEM_GET_COMPONENTS = getComponents;
        ITEM_GET_ENCHANTMENTS = getEnchantments;
        ITEM_GET_ENCHANTMENT_TAGS = getEnchantmentTags;
    }

    private static boolean isMinecraftReturnType(Method m) {
        return m != null && m.getReturnType().getName().startsWith("net.minecraft.");
    }

    private static Method preferMinecraftDeclaringClass(Method current, Method candidate) {
        if (current == null) {
            return candidate;
        }
        String currentDecl = current.getDeclaringClass().getName();
        String candDecl = candidate.getDeclaringClass().getName();
        if (!currentDecl.startsWith("net.minecraft.") && candDecl.startsWith("net.minecraft.")) {
            return candidate;
        }
        return current;
    }

    private static final Set<String> DEFAULT_LISTENERS = new HashSet<>(Arrays.asList(
            "minecraft:zombie",
            "minecraft:zombie_villager",
            "minecraft:husk",
            "minecraft:drowned",
            "minecraft:zombified_piglin",
            "minecraft:skeleton",
            "minecraft:stray",
            "minecraft:bogged",
            "minecraft:wither_skeleton",
            "minecraft:creeper",
            "minecraft:spider",
            "minecraft:cave_spider",
            "minecraft:pillager",
            "minecraft:vindicator",
            "minecraft:evoker",
            "minecraft:illusioner",
            "minecraft:ravager",
            "minecraft:witch",
            "minecraft:piglin",
            "minecraft:piglin_brute",
            "minecraft:enderman",
            "minecraft:blaze",
            "minecraft:breeze"
    ));

    private ServerHearing() {
    }

    /** Clears all entity-ID and player tracking caches when a server starts or stops. */
    public static synchronized void clear() {
        Arrays.fill(RECENT_BULLET_IDS, -1);
        recentBulletCursor = 0;
        serverTickCounter = 0L;
        cleanupCounter = 0;
        LAST_FIREARM_KEY.clear();
        LAST_FIREARM_AMMO.clear();
        LAST_RALLY_MS.clear();
        LAST_DECOY_DROP_MS.clear();
        TRACKED_DECOYS.clear();
        LAST_HURT_STAMP.clear();
        LEGITIMATE_PURSUIT.clear();
        LAST_VEHICLE_HORN_MS.clear();
        PLAYER_SIGHT_CACHE.clear();
        SbwVehicleCompat.clearServerState();
    }

    /**
     * Records a world game event with full block/posture context if caused by a player or an
     * inherently loud world event (explosions, bells, note blocks, player projectiles).
     */
    public static void onGameEvent(
            ServerLevel level,
            String eventId,
            double x, double y, double z,
            Entity sourceEntity,
            BlockState affectedState) {
        if (level == null || eventId == null) {
            return;
        }
        try {
            NoiseModel.Kind kind = NoiseModel.classifyEvent(eventId);
            if (kind == null) {
                return;
            }
            Player player = responsiblePlayer(level, sourceEntity, kind, x, y, z);
            if (player != null && BypassPermission.hasBypass(player)) {
                if (kind.requiresPlayerSource()
                        || player == sourceEntity
                        || (sourceEntity instanceof Projectile proj && projectileOwner(proj) == player)) {
                    return;
                }
                player = null;
            }
            boolean playerInvolved = player != null || !kind.requiresPlayerSource();
            if (!playerInvolved) {
                return;
            }
            String worldId = Worlds.id(level);
            Preset preset = MobSenses.settings().presetOf(worldId);
            if (preset == Preset.OFF) {
                return;
            }

            NoiseModel.Posture posture = NoiseModel.Posture.WALKING;
            if (player != null) {
                if (isCrawling(player)) {
                    posture = NoiseModel.Posture.CRAWLING;
                } else if (player.isShiftKeyDown() || player.isCrouching()) {
                    posture = NoiseModel.Posture.SNEAKING;
                } else if (player.isSprinting()) {
                    posture = NoiseModel.Posture.SPRINTING;
                }
            }

            BlockPos eventPos = new BlockPos(Mth.floor(x), Mth.floor(y), Mth.floor(z));
            BlockState surface = affectedState;
            if (surface == null || surface.isAir()
                    || (kind == NoiseModel.Kind.STEP && BlockAcoustics.isPassableNonFloor(level, eventPos, surface))) {
                BlockPos surfacePos = BlockAcoustics.blockUnderEvent(level, eventPos);
                surface = level.getBlockState(surfacePos);
            }
            String blockId = BlockAcoustics.blockId(surface);
            AcousticMaterial material = BlockAcoustics.material(surface, blockId);

            String effectiveEvent = resolveFirearmEvent(eventId, sourceEntity, player);
            String contextId = blockId;
            if (effectiveEvent.startsWith("mobsenses:gunshot")) {
                ItemStack firearm = findActiveFirearmForShoot(player);
                if (firearm == null) {
                    firearm = findHeldFirearm(player);
                }
                if (firearm != null) {
                    contextId = itemId(firearm) + " " + itemTagSummary(firearm);
                }
            }
            double envMult = weatherMultiplierAt(level, eventPos, MobSenses.settings());
            if (kind == NoiseModel.Kind.STEP && hasStealthEnchant(player)) {
                envMult *= Math.max(0.0, 1.0 - MobSenses.settings().featherFallingMuffling());
            }
            MobSenses.gameEvent(
                    effectiveEvent, worldId, x, y, z,
                    posture, material, contextId,
                    player != null, envMult,
                    player != null ? player.getUUID() : null);
        } catch (Throwable t) {
            ModLog.failure("Handling a game event", t);
        }
    }

    /**
     * Dispatches all coalesced noises, voice events, sight checks, and scent trails across every
     * loaded dimension.
     */
    public static void tickServer(MinecraftServer server) {
        if (server == null) {
            return;
        }
        if (++cleanupCounter % 200 == 0) {
            try {
                long nowCleanup = System.currentTimeMillis();
                if (!LAST_FIREARM_KEY.isEmpty()) {
                    for (java.util.UUID id : new ArrayList<>(LAST_FIREARM_KEY.keySet())) {
                        if (server.getPlayerList().getPlayer(id) == null) {
                            LAST_FIREARM_KEY.remove(id);
                            LAST_FIREARM_AMMO.remove(id);
                        }
                    }
                }
                if (!LAST_RALLY_MS.isEmpty()) {
                    LAST_RALLY_MS.entrySet().removeIf(e -> (nowCleanup - e.getValue()) > 30_000L);
                }
                if (!LAST_DECOY_DROP_MS.isEmpty()) {
                    LAST_DECOY_DROP_MS.entrySet().removeIf(e -> (nowCleanup - e.getValue()) > 5_000L);
                }
                if (!TRACKED_DECOYS.isEmpty()) {
                    TRACKED_DECOYS.entrySet().removeIf(e -> (nowCleanup - e.getValue().startedAtMs) > 12_000L);
                }
                if (!LEGITIMATE_PURSUIT.isEmpty()) {
                    LEGITIMATE_PURSUIT.entrySet().removeIf(e -> (nowCleanup - e.getValue().atMs) > 15_000L);
                }
                if (!LAST_VEHICLE_HORN_MS.isEmpty()) {
                    LAST_VEHICLE_HORN_MS.entrySet().removeIf(e -> (nowCleanup - e.getValue()) > 10_000L);
                }
                if (!PLAYER_SIGHT_CACHE.isEmpty()) {
                    for (java.util.UUID id : new ArrayList<>(PLAYER_SIGHT_CACHE.keySet())) {
                        if (server.getPlayerList().getPlayer(id) == null) {
                            PLAYER_SIGHT_CACHE.remove(id);
                        }
                    }
                }
                if (LAST_HURT_STAMP.size() > 512) {
                    LAST_HURT_STAMP.clear();
                }
            } catch (Throwable t) {
                ModLog.failure("Server hearing tick cleanup", t);
            }
        }
        boolean runSenses = (++serverTickCounter % SENSE_TICK_INTERVAL) == 0;
        try {
            for (ServerLevel level : server.getAllLevels()) {
                tickLevel(level, runSenses);
            }
        } catch (Throwable t) {
            ModLog.failure("Server hearing tick", t);
        }
    }

    public static void tickLevel(ServerLevel level) {
        tickLevel(level, true);
    }

    private static void tickLevel(ServerLevel level, boolean runSenses) {
        if (level == null) {
            return;
        }
        try {
        String worldId = Worlds.id(level);
        Preset preset = MobSenses.settings().presetOf(worldId);
        if (preset == Preset.OFF) {
            MobSenses.coalescer().drainWorld(worldId);
            return;
        }
        long now = System.currentTimeMillis();

        // 1. Drain pending Simple Voice Chat frames for players in this dimension
        if (MobSenses.settings().voice()) {
            for (ServerPlayer player : level.players()) {
                if (player.isSpectator() || BypassPermission.hasBypass(player)) {
                    MobSenses.voice().pollPendingRange(player.getUUID(), now);
                    continue;
                }
                double voiceRange = MobSenses.voice().pollPendingRange(player.getUUID(), now);
                if (voiceRange > 0.0) {
                    MobSenses.voiceEvent(worldId, player.getX(), player.getEyeY(), player.getZ(), voiceRange, player.getUUID());
                }
            }
        }

        // 1b. Detect newly spawned gun bullets (e.g. TaCZ EntityKineticBullet, PointBlank, CGM, Scorched Guns)
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator() || (isCreativePlayer(player) && !MobSenses.debug()) || BypassPermission.hasBypass(player)) {
                continue;
            }
            detectPlayerGunshots(level, worldId, player);
        }

        // 1c. Track ridden SBW/generic vehicles (engine, horn, dual-layer weapons) & nearby unmanned SBW turrets
        tickVehicles(level, worldId, now, runSenses);

        // 1d. Track Q-dropped decoy items until they hit ground or water
        tickDroppedItemDecoys(level, worldId, now);

        // 1e. Poll active speakers, radios, cinemas, and portable audio blocks once per second
        if ((serverTickCounter % 20L) == 0L) {
            AudioBlockCompat.tickLevel(level, worldId);
        }

        // 2. Dispatch coalesced hearing & voice events through wall occlusion
        List<NoiseCoalescer.Alerted<Mob>> alertedList = MobSenses.coalescer().dispatchWorld(
                worldId,
                noise -> findCandidateListeners(level, noise),
                (sx, sy, sz, tx, ty, tz) -> BlockAcoustics.traceBundle(level, sx, sy, sz, tx, ty, tz));

        double normalSpeed = MobSenses.settings().investigateSpeed();
        double urgentSpeed = MobSenses.settings().urgentInvestigateSpeed();
        TacticalTargets.HazardWorld hazardWorld = BlockAcoustics.hazardWorld(level);
        boolean safeFilter = MobSenses.settings().safeGoalFilter();
        boolean suspicionOn = MobSenses.settings().suspicionEnabled();
        for (NoiseCoalescer.Alerted<Mob> alerted : alertedList) {
            Mob mob = alerted.mob();
            NoiseCoalescer.CoalescedNoise noise = alerted.noise();
            Player noisePlayer = resolveNoisePlayer(level, noise);
            if (!isHostileListenerFor(mob, noisePlayer)) {
                continue;
            }
            double speed = TacticalTargets.isUrgentEvent(noise.kind(), noise.eventId()) ? urgentSpeed : normalSpeed;
            TacticalTargets.Point3 safeGoal = TacticalTargets.resolveSafeGoal(
                    hazardWorld, safeFilter, noise.x(), noise.y(), noise.z(),
                    mob.getX(), mob.getY(), mob.getZ());
            if (safeGoal == null) {
                continue;
            }
            if (TacticalTargets.shouldPauseSuspiciously(
                    noise.kind(), noise.eventId(), alerted.distance() * alerted.distance(),
                    alerted.audibleRange(), suspicionOn)
                    && InvestigateGoal.makeSuspicious(mob, safeGoal.x(), safeGoal.y(), safeGoal.z())) {
                MobSenses.alerted().record(now);
                notifyPlayersNearAlert(level, mob, mob.getX(), mob.getY(), mob.getZ(),
                        StealthHudState.ALERT_SUSPICIOUS, now);
                if (MobSenses.debug()) {
                    ParticleSender.sendHearingTrace(
                            level, noise.x(), noise.y(), noise.z(),
                            mob.getX(), mob.getEyeY(), mob.getZ());
                }
                continue;
            }
            boolean lure = TacticalTargets.isIntentionalLure(noise.eventId());
            if (InvestigateGoal.alert(mob, safeGoal.x(), safeGoal.y(), safeGoal.z(), speed, false, lure)) {
                if (SemCompat.isSemUnit(mob)
                        && (noise.kind() == NoiseModel.Kind.GUNSHOT
                        || noise.kind() == NoiseModel.Kind.EXPLOSION)) {
                    SemCompat.notifyCombatNoise(mob, safeGoal.x(), safeGoal.y(), safeGoal.z());
                }
                MobSenses.alerted().record(now);
                notifyPlayersNearAlert(level, mob, mob.getX(), mob.getY(), mob.getZ(),
                        StealthHudState.ALERT_SEARCHING, now);
                if (MobSenses.debug()) {
                    ParticleSender.sendHearingTrace(
                            level,
                            noise.x(), noise.y(), noise.z(),
                            mob.getX(), mob.getEyeY(), mob.getZ());
                }
                rallyHordeAround(level, mob, noisePlayer, safeGoal.x(), safeGoal.y(), safeGoal.z(), speed,
                        false, now, hazardWorld, safeFilter);
            }
        }

        // 2b. Unseen stealth ambush reactions (clear X-ray aggro, sweep incoming sector or flee when low HP)
        tickAmbushReactions(level, preset, now);

        // 2c. Per-tick darkness stealth & LKP: suppress X-ray targets against hidden players before aggro HUD checks
        tickDarknessStealth(level, preset, now);

        // 3. Sight (held light / darkness + sneaking) and Scent (wounded blood trail)
        if (runSenses) {
            for (ServerPlayer player : level.players()) {
                if (player.isSpectator() || (isCreativePlayer(player) && !MobSenses.debug())) {
                    continue;
                }
                tickPlayerSightAndScent(level, worldId, player, preset, now);
            }
        }
        } catch (Throwable t) {
            ModLog.failure("Server hearing tick", t);
        }
    }

    private static double effectiveSightRangeFor(ServerLevel level, Player player, Preset preset, double baseSight) {
        return getOrComputeSight(level, player, preset, baseSight).effectiveSight;
    }

    private static CachedSight getOrComputeSight(ServerLevel level, Player player, Preset preset, double baseSight) {
        long tick = serverTickCounter;
        int playerTick = player.tickCount;
        UUID uuid = player.getUUID();
        CachedSight cached = PLAYER_SIGHT_CACHE.get(uuid);
        if (cached != null
                && cached.serverTick == tick
                && cached.playerTick == playerTick
                && cached.preset == preset
                && Math.abs(cached.baseSight - baseSight) < 1.0e-6) {
            return cached;
        }
        ServerSettings cfg = MobSenses.settings();
        boolean inArmoredCabin = SbwVehicleCompat.isOpaqueArmoredSeat(player.getVehicle(), player);
        int heldLight = PlayerLightResolver.resolve(player, cfg).heldLight();
        double effectiveSight = effectiveSightRangeFor(level, player, preset, baseSight, heldLight, inArmoredCabin);
        CachedSight fresh = new CachedSight(tick, playerTick, preset, baseSight, effectiveSight, inArmoredCabin);
        PLAYER_SIGHT_CACHE.put(uuid, fresh);
        return fresh;
    }

    private static double effectiveSightRangeFor(
            ServerLevel level,
            Player player,
            Preset preset,
            double baseSight,
            int heldLight,
            boolean inArmoredCabin) {
        int[] ambient = BlockAcoustics.sampleAmbientLight(level, player);
        int blockLight = ambient[0];
        int skyLight = ambient[1];
        boolean crawling = isCrawling(player);
        boolean sneaking = !crawling && (player.isShiftKeyDown() || player.isCrouching());
        boolean sprinting = !crawling && !sneaking && player.isSprinting();
        double effectiveSight = SightModel.effectiveSightRange(
                baseSight, blockLight, skyLight, heldLight, sneaking, crawling, sprinting, preset);
        if (player.isInvisible() && heldLight == 0) {
            effectiveSight *= 0.15;
        }
        if (inArmoredCabin && MobSenses.settings().darknessStealthEnabled()) {
            effectiveSight = Math.min(effectiveSight, 2.0);
        }
        return effectiveSight;
    }

    private static boolean isDirectlyHurtBy(Mob mob, Player player) {
        int hurtStamp = mob.getLastHurtByMobTimestamp();
        return mob.getLastHurtByMob() == player
                && hurtStamp > 0
                && mob.tickCount >= hurtStamp
                && (mob.tickCount - hurtStamp) <= 100;
    }

    private static boolean hasLegitimatePursuit(Mob mob, Player player, long now) {
        PursuitStamp existing = LEGITIMATE_PURSUIT.get(mob.getId());
        return existing != null
                && existing.playerId.equals(player.getUUID())
                && (now - existing.atMs) <= 8_000L;
    }

    private static boolean isWithinMobFov(Mob mob, Player player, ServerSettings cfg) {
        return SightModel.isWithinFov(
                mob.getX(), mob.getEyeY(), mob.getZ(), mob.getYHeadRot(),
                player.getX(), player.getEyeY(), player.getZ(), cfg);
    }

    private static boolean isNavigatingToward(Mob mob, Player player) {
        BlockPos navTarget = mob.getNavigation().getTargetPos();
        if (navTarget == null) {
            Path path = mob.getNavigation().getPath();
            if (path != null) {
                navTarget = path.getTarget();
            }
        }
        if (navTarget == null) {
            return false;
        }
        double dx = (navTarget.getX() + 0.5) - player.getX();
        double dy = (navTarget.getY() + 0.5) - player.getY();
        double dz = (navTarget.getZ() + 0.5) - player.getZ();
        return (dx * dx + dy * dy + dz * dz) <= 16.0;
    }

    /**
     * Pre-acquisition visibility multiplier ({@code 0.0..1.0}) invoked by Forge/NeoForge
     * {@code LivingVisibilityEvent} and Fabric {@code LivingEntityMixin#getVisibilityPercent}.
     * Prevents targeting sensors and {@code LookAtPlayerGoal} from acquiring hidden, dark,
     * crawling, armored-cabin, or out-of-FOV players before any combat or stare state begins.
     */
    public static double visibilityModifierFor(LivingEntity target, Entity lookingEntity) {
        if (!(target instanceof ServerPlayer) || !(lookingEntity instanceof Mob)) {
            return 1.0;
        }
        ServerPlayer player = (ServerPlayer) target;
        Mob mob = (Mob) lookingEntity;
        Level rawLevel = entityLevel(player);
        if (!(rawLevel instanceof ServerLevel) || rawLevel.isClientSide()) {
            return 1.0;
        }
        if (player.isSpectator() || isCreativePlayer(player) || BypassPermission.hasBypass(player)) {
            return 1.0;
        }
        ServerLevel level = (ServerLevel) rawLevel;
        ServerSettings cfg = MobSenses.settings();
        Preset preset = cfg.presetOf(Worlds.id(level));
        if (preset == Preset.OFF) {
            return 1.0;
        }
        if (!isHostileListenerFor(mob, player)) {
            return 1.0;
        }
        long now = System.currentTimeMillis();
        if (isDirectlyHurtBy(mob, player) || hasLegitimatePursuit(mob, player, now)) {
            return 1.0;
        }
        double sightMult = cfg.sight();
        double configuredSight = cfg.sightRange();
        if (!(sightMult > 0.0) || !(configuredSight > 0.0)) {
            return 1.0;
        }
        double baseSight = configuredSight * sightMult;
        CachedSight cached = getOrComputeSight(level, player, preset, baseSight);
        if (cached.inArmoredCabin) {
            return 0.0;
        }
        if (cfg.isFovActive() && !isWithinMobFov(mob, player, cfg)) {
            return 0.0;
        }
        if (cfg.darknessStealthEnabled() && cached.effectiveSight < baseSight * 0.99) {
            double distSq = mob.distanceToSqr(player);
            if (distSq > cached.effectiveSight * cached.effectiveSight) {
                return 0.0;
            }
        }
        return 1.0;
    }

    /**
     * Pre-assignment target veto invoked by Forge/NeoForge {@code LivingChangeTargetEvent} and
     * Fabric {@code MobMixin#setTarget}. Returns {@code true} when {@code mob} must NOT acquire
     * {@code newTarget} due to armored cabin concealment, directional FOV blind spot, or
     * darkness/posture/invisibility stealth.
     */
    public static boolean shouldVetoTargetChange(Mob mob, LivingEntity newTarget) {
        if (mob == null || !(newTarget instanceof ServerPlayer)) {
            return false;
        }
        ServerPlayer player = (ServerPlayer) newTarget;
        Level rawLevel = entityLevel(player);
        if (!(rawLevel instanceof ServerLevel) || rawLevel.isClientSide()) {
            return false;
        }
        if (player.isSpectator() || isCreativePlayer(player) || BypassPermission.hasBypass(player)) {
            return false;
        }
        if (getCombatTarget(mob) == player) {
            return false;
        }
        ServerLevel level = (ServerLevel) rawLevel;
        ServerSettings cfg = MobSenses.settings();
        Preset preset = cfg.presetOf(Worlds.id(level));
        if (preset == Preset.OFF) {
            return false;
        }
        if (!isHostileListenerFor(mob, player)) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (isDirectlyHurtBy(mob, player) || hasLegitimatePursuit(mob, player, now)) {
            return false;
        }
        double sightMult = cfg.sight();
        double configuredSight = cfg.sightRange();
        if (!(sightMult > 0.0) || !(configuredSight > 0.0)) {
            return false;
        }
        double baseSight = configuredSight * sightMult;
        CachedSight cached = getOrComputeSight(level, player, preset, baseSight);
        double distSq = mob.distanceToSqr(player);
        if (cached.inArmoredCabin && distSq > 6.25) {
            return true;
        }
        if (cfg.isFovActive() && !isWithinMobFov(mob, player, cfg)) {
            return true;
        }
        if (cfg.darknessStealthEnabled() && cached.effectiveSight < baseSight * 0.78) {
            double vetoDist = Math.max(2.0, cached.effectiveSight);
            if (distSq > vetoDist * vetoDist) {
                return true;
            }
        }
        return false;
    }

    /**
     * Suppresses vanilla X-ray target locks onto sneaking/crawling/dark-hidden players and out-of-FOV
     * targets behind a mob's back every tick. Mobs that had recently pursued a player while visible
     * transition into urgent Last Known Position search when darkness hides them and keep 360°
     * awareness during active combat; unaware mobs never leak the player's location or flash
     * {@code ALERT_HUNTED}.
     */
    private static void tickDarknessStealth(ServerLevel level, Preset preset, long now) {
        ServerSettings cfg = MobSenses.settings();
        boolean darknessOn = cfg.darknessStealthEnabled();
        boolean fovOn = cfg.isFovActive();
        if ((!darknessOn && !fovOn) || level.players().isEmpty()) {
            return;
        }
        double sightMult = cfg.sight();
        double configuredSightRange = cfg.sightRange();
        if (!(sightMult > 0.0) || !(configuredSightRange > 0.0)) {
            return;
        }
        double baseSight = configuredSightRange * sightMult;
        double checkRadius = Math.max(64.0, Math.max(configuredSightRange, baseSight) + 32.0);
        double lkpSpeed = cfg.urgentInvestigateSpeed();
        TacticalTargets.HazardWorld hazardWorld = BlockAcoustics.hazardWorld(level);
        boolean safeFilter = cfg.safeGoalFilter();
        boolean sweepIdleLook = (serverTickCounter & 3L) == 0L;

        for (ServerPlayer player : level.players()) {
            if (!player.isAlive() || player.isSpectator()
                    || (isCreativePlayer(player) && !MobSenses.debug())
                    || BypassPermission.hasBypass(player)) {
                continue;
            }
            double px = player.getX();
            double py = player.getY();
            double pz = player.getZ();
            double eyeY = player.getEyeY();
            AABB box = new AABB(
                    px - checkRadius, py - 24.0, pz - checkRadius,
                    px + checkRadius, py + 24.0, pz + checkRadius);
            List<Mob> pursuers = level.getEntitiesOfClass(Mob.class, box,
                    m -> getCombatTarget(m) == player && isHostileListenerFor(m, player));
            CachedSight cached = null;
            if (!pursuers.isEmpty()) {
                cached = getOrComputeSight(level, player, preset, baseSight);
                double effectiveSight = cached.effectiveSight;
                boolean hiddenInDark = darknessOn && effectiveSight < baseSight * 0.78;
                double loseDistSq = Math.max(4.0, effectiveSight) * Math.max(4.0, effectiveSight);
                for (Mob mob : pursuers) {
                    boolean directlyHurt = isDirectlyHurtBy(mob, player);
                    boolean hasLegitimatePursuit = hasLegitimatePursuit(mob, player, now);
                    double distSq = mob.distanceToSqr(player);
                    boolean cabinConceal = cached.inArmoredCabin && !directlyHurt && distSq > 6.25;
                    boolean darknessLose = !directlyHurt && (cabinConceal || (hiddenInDark && distSq > loseDistSq));
                    float preTickHeadYaw = mob.getViewYRot(0.0F);
                    boolean blindSpotSuppress = fovOn && !directlyHurt && !hasLegitimatePursuit
                            && !SightModel.isWithinFov(
                                    mob.getX(), mob.getEyeY(), mob.getZ(), preTickHeadYaw,
                                    px, eyeY, pz, cfg);
                    if (darknessLose || blindSpotSuppress) {
                        InvestigateGoal.clearCombatTarget(mob, false, player);
                        boolean launchedLkp = false;
                        if (darknessLose) {
                            PursuitStamp stamp = LEGITIMATE_PURSUIT.remove(mob.getId());
                            if (stamp != null && stamp.playerId.equals(player.getUUID())
                                    && (now - stamp.atMs) <= 8_000L) {
                                TacticalTargets.Point3 lkp = TacticalTargets.resolveSafeGoal(
                                        hazardWorld, safeFilter, px, py, pz, mob.getX(), mob.getY(), mob.getZ());
                                if (lkp != null && InvestigateGoal.alert(mob, lkp.x(), lkp.y(), lkp.z(), lkpSpeed, true)) {
                                    MobSenses.recordPlayerAlert(player.getUUID(), StealthHudState.ALERT_SEARCHING, now);
                                    launchedLkp = true;
                                }
                            }
                        }
                        if (!launchedLkp && !InvestigateGoal.isActivelyControlling(mob)) {
                            mob.setYHeadRot(preTickHeadYaw);
                            if (isNavigatingToward(mob, player)) {
                                mob.getNavigation().stop();
                            }
                            double rad = Math.toRadians(preTickHeadYaw);
                            mob.getLookControl().setLookAt(
                                    mob.getX() - Math.sin(rad) * 4.0,
                                    mob.getEyeY(),
                                    mob.getZ() + Math.cos(rad) * 4.0);
                        }
                    } else {
                        LEGITIMATE_PURSUIT.put(mob.getId(), new PursuitStamp(player.getUUID(), now));
                    }
                }
            }

            // Periodically break idle LookAtPlayerGoal stares when the player hides or steps out of FOV
            if (sweepIdleLook) {
                if (cached == null) {
                    cached = getOrComputeSight(level, player, preset, baseSight);
                }
                boolean hidden = cached.inArmoredCabin
                        || (darknessOn && cached.effectiveSight < baseSight * 0.99);
                if (hidden || fovOn) {
                    AABB lookBox = new AABB(px - 10.0, py - 6.0, pz - 10.0, px + 10.0, py + 6.0, pz + 10.0);
                    List<Mob> idlers = level.getEntitiesOfClass(Mob.class, lookBox,
                            m -> getCombatTarget(m) == null && isHostileListenerFor(m, player));
                    for (Mob mob : idlers) {
                        if (isDirectlyHurtBy(mob, player) || hasLegitimatePursuit(mob, player, now)) {
                            continue;
                        }
                        boolean outOfFov = fovOn && !isWithinMobFov(mob, player, cfg);
                        boolean tooDark = darknessOn
                                && cached.effectiveSight < baseSight * 0.99
                                && mob.distanceToSqr(player) > cached.effectiveSight * cached.effectiveSight;
                        if (cached.inArmoredCabin || outOfFov || tooDark) {
                            InvestigateGoal.stopLookAtPlayer(mob, player);
                        }
                    }
                }
            }
        }
    }

    /**
     * Evaluates a player's wounded scent trail and light/posture visibility against nearby mobs.
     */
    public static void tickPlayerSightAndScent(
            ServerLevel level, String worldId, Player player, Preset preset, long now) {
        if (level == null || player == null || preset == null || preset == Preset.OFF
                || BypassPermission.hasBypass(player)) {
            return;
        }
        double px = player.getX();
        double py = player.getY();
        double pz = player.getZ();
        ServerSettings cfg = MobSenses.settings();
        double investigateSpeed = cfg.investigateSpeed();
        TacticalTargets.HazardWorld hazardWorld = BlockAcoustics.hazardWorld(level);
        boolean safeFilter = cfg.safeGoalFilter();

        // Active aggro HUD indicator: if any nearby hostile listener currently targets this player, mark HUNTED
        double hunterRadius = Math.max(48.0, cfg.sightRange() * 2.5);
        AABB huntedBox = new AABB(
                px - hunterRadius, py - 20.0, pz - hunterRadius,
                px + hunterRadius, py + 20.0, pz + hunterRadius);
        List<Mob> activeHunters = level.getEntitiesOfClass(Mob.class, huntedBox,
                m -> m.isAlive() && getCombatTarget(m) == player && isHostileListenerFor(m, player));
        if (!activeHunters.isEmpty()) {
            MobSenses.recordPlayerAlert(player.getUUID(), StealthHudState.ALERT_HUNTED, now);
        }

        // Scent: badly wounded players leave a trail (washed off by swimming, weakened by rain,
        // and suppressed inside sealed opaque armored vehicle hulls)
        boolean inArmoredCabin = SbwVehicleCompat.isOpaqueArmoredSeat(player.getVehicle(), player);
        BlockPos feetPos = player.blockPosition();
        boolean inWater = player.isInWater() || BlockAcoustics.isWaterAt(level, feetPos);
        boolean inRain = !inWater && level.isRainingAt(feetPos.above());
        double scentRange = inArmoredCabin
                ? 0.0
                : MobSenses.scent().recordPlayer(
                        worldId, player.getUUID(), px, py, pz,
                        player.getHealth(), player.getMaxHealth(), preset, now, inWater, inRain);
        List<ScentModel.Crumb> playerCrumbs = MobSenses.scent().activePlayerCrumbs(worldId, player.getUUID(), now);
        if (scentRange > 0.0 || !playerCrumbs.isEmpty()) {
            double boxPad = scentRange > 0.0 ? scentRange : cfg.scentMaxRange();
            double minX = px;
            double maxX = px;
            double minY = py;
            double maxY = py;
            double minZ = pz;
            double maxZ = pz;
            for (ScentModel.Crumb c : playerCrumbs) {
                minX = Math.min(minX, c.x());
                maxX = Math.max(maxX, c.x());
                minY = Math.min(minY, c.y());
                maxY = Math.max(maxY, c.y());
                minZ = Math.min(minZ, c.z());
                maxZ = Math.max(maxZ, c.z());
                boxPad = Math.max(boxPad, c.range());
            }
            if (scentRange > 0.0 && cfg.bloodParticles()) {
                int start = Math.max(0, playerCrumbs.size() - 3);
                for (int i = start; i < playerCrumbs.size(); i++) {
                    ScentModel.Crumb c = playerCrumbs.get(i);
                    ParticleSender.sendBloodCrumb(level, c.x(), c.y(), c.z());
                }
            }
            AABB scentBox = new AABB(
                    minX - boxPad, minY - 6.0, minZ - boxPad,
                    maxX + boxPad, maxY + 6.0, maxZ + boxPad);
            List<Mob> trackers = level.getEntitiesOfClass(Mob.class, scentBox,
                    m -> m.isAlive() && !m.isNoAi() && getCombatTarget(m) == null
                            && isScentTrackerMob(m) && !isAlliedOrNonHostile(m, player));
            int alertedCount = 0;
            for (Mob mob : trackers) {
                ScentModel.Crumb crumb = MobSenses.scent().findNearestScent(
                        worldId, mob.getX(), mob.getY(), mob.getZ(), mob.getEyeY(), now,
                        (fx, fy, fz, tx, ty, tz) -> BlockAcoustics.traceBundle(level, fx, fy, fz, tx, ty, tz));
                if (crumb == null) {
                    continue;
                }
                TacticalTargets.Point3 safeCrumb = TacticalTargets.resolveSafeGoal(
                        hazardWorld, safeFilter, crumb.x(), crumb.y(), crumb.z(),
                        mob.getX(), mob.getY(), mob.getZ());
                if (safeCrumb != null && InvestigateGoal.alert(mob, safeCrumb.x(), safeCrumb.y(), safeCrumb.z(), investigateSpeed)) {
                    MobSenses.alerted().record(now);
                    MobSenses.recordPlayerAlert(player.getUUID(), StealthHudState.ALERT_SEARCHING, now);
                    rallyHordeAround(level, mob, player, safeCrumb.x(), safeCrumb.y(), safeCrumb.z(), investigateSpeed,
                            true, now, hazardWorld, safeFilter);
                    if (MobSenses.debug()) {
                        ParticleSender.sendScentTrace(
                                level, crumb.x(), crumb.y(), crumb.z(),
                                mob.getX(), mob.getEyeY(), mob.getZ());
                    }
                    if (++alertedCount >= 6) {
                        break;
                    }
                }
            }
        }

        // Sight & Light: holding a torch/lantern/flashlight increases detection range; darkness + sneaking hides
        double sightMult = cfg.sight();
        double configuredSightRange = cfg.sightRange();
        if (!(sightMult > 0.0) || !(configuredSightRange > 0.0)) {
            return;
        }
        PlayerLightResolver.ActiveLight light = PlayerLightResolver.resolve(player, cfg);
        double baseSight = configuredSightRange * sightMult;
        double effectiveSight = effectiveSightRangeFor(
                level, player, preset, baseSight, light.heldLight(), inArmoredCabin);

        if (effectiveSight > Math.min(SightModel.DEFAULT_SIGHT_RANGE, configuredSightRange)) {
            AABB sightBox = new AABB(
                    px - effectiveSight, py - 8.0, pz - effectiveSight,
                    px + effectiveSight, py + 8.0, pz + effectiveSight);
            List<Mob> watchers = level.getEntitiesOfClass(Mob.class, sightBox,
                    m -> isHostileListenerFor(m, player) && getCombatTarget(m) == null);
            int spotted = 0;
            for (Mob mob : watchers) {
                double dx = px - mob.getX();
                double dy = player.getEyeY() - mob.getEyeY();
                double dz = pz - mob.getZ();
                if (dx * dx + dy * dy + dz * dz > effectiveSight * effectiveSight) {
                    continue;
                }
                if (!SightModel.isWithinFov(
                        mob.getX(), mob.getEyeY(), mob.getZ(), mob.getYHeadRot(),
                        px, player.getEyeY(), pz, cfg)) {
                    continue;
                }
                boolean lineOfSight = BlockAcoustics.hasLightLineOfSight(
                        level,
                        new Vec3(mob.getX(), mob.getEyeY(), mob.getZ()),
                        new Vec3(px, player.getEyeY(), pz));
                if (!lineOfSight) {
                    continue;
                }
                TacticalTargets.Point3 safeSpot = TacticalTargets.resolveSafeGoal(
                        hazardWorld, safeFilter, px, py, pz, mob.getX(), mob.getY(), mob.getZ());
                if (safeSpot != null && InvestigateGoal.alert(mob, safeSpot.x(), safeSpot.y(), safeSpot.z(), investigateSpeed)) {
                    MobSenses.alerted().record(now);
                    MobSenses.recordPlayerAlert(player.getUUID(), StealthHudState.ALERT_SEARCHING, now);
                    rallyHordeAround(level, mob, player, safeSpot.x(), safeSpot.y(), safeSpot.z(), investigateSpeed,
                            true, now, hazardWorld, safeFilter);
                    if (MobSenses.debug()) {
                        ParticleSender.sendSightTrace(
                                level, px, player.getEyeY(), pz,
                                mob.getX(), mob.getEyeY(), mob.getZ());
                    }
                    if (++spotted >= 6) {
                        break;
                    }
                }
            }
        }

        // Directional flashlight / headlamp beam detection (darkness-contrast gated, glass-safe LOS, no X-ray)
        if (cfg.heldLightEnabled() && cfg.flashlightBeamEnabled() && light.hasBeam() && !inArmoredCabin) {
            tickPlayerFlashlightBeam(
                    level, player, preset, cfg, light, sightMult,
                    investigateSpeed, hazardWorld, safeFilter, now);
        }
    }

    private static void tickPlayerFlashlightBeam(
            ServerLevel level,
            Player player,
            Preset preset,
            ServerSettings cfg,
            PlayerLightResolver.ActiveLight light,
            double sightMult,
            double investigateSpeed,
            TacticalTargets.HazardWorld hazardWorld,
            boolean safeFilter,
            long now) {
        double maxRange = Math.min(40.0,
                Math.min(light.beamRange(), cfg.flashlightBeamRange()) * preset.sight() * sightMult);
        double halfAngle = Math.min(light.beamHalfAngleDeg(), cfg.flashlightBeamAngle());
        if (!(maxRange >= 2.0) || !(halfAngle > 0.0)) {
            return;
        }
        Vec3 look = player.getLookAngle();
        double dirLen = look != null ? look.length() : 0.0;
        if (!(dirLen > 1.0e-6)) {
            return;
        }
        double dx = look.x / dirLen;
        double dy = look.y / dirLen;
        double dz = look.z / dirLen;

        double px = player.getX();
        double py = player.getY();
        double pz = player.getZ();
        double ox = px;
        double oy = player.getEyeY();
        double oz = pz;
        Vec3 origin = new Vec3(ox, oy, oz);

        double halfRange = maxRange * 0.5;
        double midX = ox + dx * halfRange;
        double midY = oy + dy * halfRange;
        double midZ = oz + dz * halfRange;
        double boxXZ = halfRange + 2.0;
        double boxY = Math.max(10.0, Math.abs(dy) * halfRange + 4.0);
        AABB beamBox = new AABB(
                midX - boxXZ, midY - boxY, midZ - boxXZ,
                midX + boxXZ, midY + boxY, midZ + boxXZ);
        List<Mob> beamCandidates = level.getEntitiesOfClass(Mob.class, beamBox,
                m -> isHostileListenerFor(m, player) && getCombatTarget(m) == null);
        int reactedCount = 0;
        for (Mob mob : beamCandidates) {
            double mx = mob.getX();
            double my = mob.getEyeY();
            double mz = mob.getZ();
            if (!SightModel.isInLightBeam(ox, oy, oz, dx, dy, dz, mx, my, mz, maxRange, halfAngle)) {
                continue;
            }
            int[] mobLight = BlockAcoustics.sampleAmbientLight(level, mob);
            int mobAmbient = Math.max(mobLight[0], mobLight[1]);
            double contrast = SightModel.beamContrastFactor(mobAmbient);
            if (!(contrast > 0.0)) {
                continue;
            }
            double vx = mx - ox;
            double vy = my - oy;
            double vz = mz - oz;
            double distSq = vx * vx + vy * vy + vz * vz;
            double effectiveBeamRange = maxRange * contrast;
            if (distSq > effectiveBeamRange * effectiveBeamRange) {
                continue;
            }
            if (!BlockAcoustics.hasLightLineOfSight(level, origin, new Vec3(mx, my, mz))) {
                continue;
            }

            boolean facingPlayer = SightModel.isWithinFov(
                    mx, my, mz, mob.getYHeadRot(),
                    ox, oy, oz, cfg);
            boolean closeGlare = distSq <= 64.0;
            boolean reacted = false;
            if (facingPlayer || closeGlare) {
                TacticalTargets.Point3 safeSpot = TacticalTargets.resolveSafeGoal(
                        hazardWorld, safeFilter, px, py, pz, mob.getX(), mob.getY(), mob.getZ());
                if (safeSpot != null && InvestigateGoal.alert(
                        mob, safeSpot.x(), safeSpot.y(), safeSpot.z(), investigateSpeed)) {
                    MobSenses.alerted().record(now);
                    MobSenses.recordPlayerAlert(player.getUUID(), StealthHudState.ALERT_SEARCHING, now);
                    rallyHordeAround(level, mob, player, safeSpot.x(), safeSpot.y(), safeSpot.z(),
                            investigateSpeed, true, now, hazardWorld, safeFilter);
                    reacted = true;
                }
            } else if (cfg.suspicionEnabled() && InvestigateGoal.makeSuspicious(mob, px, py, pz)) {
                MobSenses.alerted().record(now);
                MobSenses.recordPlayerAlert(player.getUUID(), StealthHudState.ALERT_SUSPICIOUS, now);
                reacted = true;
            } else {
                TacticalTargets.Point3 safeSpot = TacticalTargets.resolveSafeGoal(
                        hazardWorld, safeFilter, px, py, pz, mob.getX(), mob.getY(), mob.getZ());
                if (safeSpot != null && InvestigateGoal.alert(
                        mob, safeSpot.x(), safeSpot.y(), safeSpot.z(), investigateSpeed)) {
                    MobSenses.alerted().record(now);
                    MobSenses.recordPlayerAlert(player.getUUID(), StealthHudState.ALERT_SEARCHING, now);
                    rallyHordeAround(level, mob, player, safeSpot.x(), safeSpot.y(), safeSpot.z(),
                            investigateSpeed, true, now, hazardWorld, safeFilter);
                    reacted = true;
                }
            }

            if (reacted) {
                if (MobSenses.debug()) {
                    ParticleSender.sendSightTrace(level, ox, oy, oz, mx, my, mz);
                }
                if (++reactedCount >= 6) {
                    break;
                }
            }
        }
    }

    public static boolean isScentTrackerMob(Mob mob) {
        if (mob == null) {
            return false;
        }
        EntityType<?> type = mob.getType();
        String key = Worlds.entityTypeId(type);
        if (MobSenses.settings().isIgnoredMob(key)) {
            return false;
        }
        if (MobSenses.settings().ignoreBosses() && !MobSenses.settings().isExtraListener(key)
                && isBossMob(mob, type, key)) {
            return false;
        }
        return ScentModel.isScentTracker(key);
    }

    private static boolean isBossMob(Mob mob, EntityType<?> type, String key) {
        return mob instanceof WitherBoss
                || mob instanceof EnderDragon
                || Worlds.isTaggedBoss(type)
                || ServerSettings.isKnownBossId(key);
    }

    public static String itemId(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return "";
        }
        return Worlds.itemId(stack);
    }

    public static String itemTagSummary(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return "";
        }
        String tagStr = "";
        if (ITEM_GET_TAG != null) {
            try {
                Object tag = ITEM_GET_TAG.invoke(stack);
                if (tag != null) {
                    tagStr = tag.toString();
                }
            } catch (Throwable ignored) {
            }
        }
        String compStr = "";
        if (ITEM_GET_COMPONENTS != null) {
            try {
                Object comp = ITEM_GET_COMPONENTS.invoke(stack);
                if (comp != null) {
                    compStr = comp.toString();
                }
            } catch (Throwable ignored) {
            }
        }
        if (!tagStr.isEmpty() && !compStr.isEmpty() && !tagStr.equals(compStr)) {
            return tagStr + " " + compStr;
        }
        return !tagStr.isEmpty() ? tagStr : compStr;
    }

    /**
     * Checks runtime item type plus {@link NoiseModel#isFirearmItem(String)} so block items cannot masquerade
     * as firearms.
     */
    public static boolean isFirearmStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        Object item = stack.getItem();
        if (item instanceof BlockItem) {
            String cls = item.getClass().getSimpleName().toLowerCase(Locale.ROOT);
            if (!cls.contains("gun")) {
                return false;
            }
        }
        if (NoiseModel.isFirearmItem(itemId(stack))) {
            return true;
        }
        if (!(item instanceof BlockItem)) {
            for (Class<?> c = item.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
                String simple = c.getSimpleName();
                if ("GunItem".equals(simple)
                        || "AbstractGunItem".equals(simple)
                        || "FirearmItem".equals(simple)
                        || "ModernKineticGunItem".equals(simple)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Checks both {@link NoiseModel#isSilencedFirearm(String, String)} and runtime gun-mod APIs
     * (such as Scorched Guns 2 {@code IAirGun}/{@code AnimatedAirGunItem} and
     * {@code GunModifierHelper#isSilencedFire(ItemStack)} across SCGuns/CGM/JEG) so air guns and
     * integrally silenced guns from datapack overrides are recognized accurately.
     */
    public static boolean isSilencedFirearmStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        String fId = itemId(stack);
        String tag = itemTagSummary(stack);
        if (NoiseModel.isSilencedFirearm(fId, tag)) {
            return true;
        }
        try {
            Object item = stack.getItem();
            for (Class<?> c = item.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
                String clsName = c.getSimpleName().toLowerCase(Locale.ROOT);
                if (clsName.contains("airgun") || clsName.contains("air_gun")) {
                    return true;
                }
                for (Class<?> iface : c.getInterfaces()) {
                    String iName = iface.getSimpleName().toLowerCase(Locale.ROOT);
                    if (iName.contains("airgun") || iName.contains("air_gun")) {
                        return true;
                    }
                }
            }
            for (Method helperMethod : SILENCED_FIRE_HELPERS) {
                Object res = helperMethod.invoke(null, stack);
                if (Boolean.TRUE.equals(res)) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /**
     * Upgrades {@code projectile_shoot} / {@code projectile_land} events to
     * {@code mobsenses:gunshot}, {@code mobsenses:gunshot_silenced}, or {@code mobsenses:bullet_impact}
     * when fired from a firearm (TaCZ, PointBlank, CGM, Scorched Guns, etc.) or caused by a bullet entity.
     */
    private static String resolveFirearmEvent(String eventId, Entity sourceEntity, Player player) {
        String norm = NoiseModel.normalizeEvent(eventId);
        boolean isShootLike = "projectile_shoot".equals(norm);
        boolean isLandLike = "projectile_land".equals(norm);
        if (!isShootLike && !isLandLike) {
            return eventId;
        }
        String sourceTypeId = sourceEntity != null ? Worlds.entityTypeId(sourceEntity.getType()) : "";
        boolean bulletSource = !sourceTypeId.isEmpty() && NoiseModel.isBulletEntity(sourceTypeId);
        if (isLandLike) {
            return bulletSource ? "mobsenses:bullet_impact" : eventId;
        }
        if (!sourceTypeId.isEmpty() && NoiseModel.isNonFirearmProjectile(sourceTypeId)) {
            return eventId;
        }
        ItemStack firearmStack = findActiveFirearmForShoot(player);
        if (!bulletSource && firearmStack == null) {
            return eventId;
        }
        if (firearmStack != null && isSilencedFirearmStack(firearmStack)) {
            return "mobsenses:gunshot_silenced";
        }
        return "mobsenses:gunshot";
    }

    private static ItemStack findActiveFirearmForShoot(Player player) {
        if (player == null) {
            return null;
        }
        if (player.isUsingItem() && !isFirearmStack(player.getUseItem())) {
            return null;
        }
        ItemStack main = player.getMainHandItem();
        if (isFirearmStack(main)) {
            return main;
        }
        if (isNonFirearmProjectileItem(itemId(main))) {
            return null;
        }
        ItemStack off = player.getOffhandItem();
        return isFirearmStack(off) ? off : null;
    }

    private static boolean isNonFirearmProjectileItem(String fullId) {
        if (fullId == null || fullId.isEmpty()) {
            return false;
        }
        if (NoiseModel.isNonFirearmProjectile(fullId)) {
            return true;
        }
        String norm = NoiseModel.normalizeEvent(fullId);
        return "bow".equals(norm) || norm.endsWith("_bow")
                || "crossbow".equals(norm) || norm.endsWith("_crossbow")
                || "fishing_rod".equals(norm) || norm.endsWith("_fishing_rod");
    }

    private static ItemStack findHeldFirearm(Player player) {
        if (player == null) {
            return null;
        }
        ItemStack main = player.getMainHandItem();
        if (isFirearmStack(main)) {
            return main;
        }
        ItemStack off = player.getOffhandItem();
        if (isFirearmStack(off)) {
            return off;
        }
        return null;
    }

    /**
     * Detects newly spawned firearm bullets (such as TaCZ's {@code tacz:bullet} / {@code EntityKineticBullet})
     * around a player holding a gun, even when the gun mod spawns the bullet directly via
     * {@code addFreshEntity} without emitting a vanilla {@code GameEvent.PROJECTILE_SHOOT}.
     */
    private static void detectPlayerGunshots(ServerLevel level, String worldId, Player player) {
        Entity vehicle = player.getVehicle();
        if (SbwVehicleCompat.isOpaqueArmoredSeat(vehicle, player)) {
            LAST_FIREARM_KEY.remove(player.getUUID());
            LAST_FIREARM_AMMO.remove(player.getUUID());
            return;
        }
        ItemStack firearm = findHeldFirearm(player);
        if (firearm == null) {
            LAST_FIREARM_KEY.remove(player.getUUID());
            LAST_FIREARM_AMMO.remove(player.getUUID());
            return;
        }
        boolean ridingSbw = SbwVehicleCompat.isSbwVehicle(vehicle);
        String fId = itemId(firearm);
        String tag = itemTagSummary(firearm);
        int slot = (firearm == player.getOffhandItem() && firearm != player.getMainHandItem())
                ? -2
                : selectedHotbarSlot(player);
        String gunKey = slot + "|" + fId + "|" + extractGunId(tag);
        int currentAmmo = resolveFirearmAmmo(firearm, tag);
        String prevGunKey = LAST_FIREARM_KEY.put(player.getUUID(), gunKey);
        Integer prevAmmo = LAST_FIREARM_AMMO.put(player.getUUID(), currentAmmo);
        boolean ammoDecremented = gunKey.equals(prevGunKey)
                && prevAmmo != null
                && prevAmmo >= 0
                && currentAmmo >= 0
                && currentAmmo < prevAmmo;

        double px = player.getX();
        double py = player.getEyeY();
        double pz = player.getZ();
        AABB box = new AABB(px - 28.0, py - 18.0, pz - 28.0, px + 28.0, py + 18.0, pz + 28.0);
        List<Entity> nearby = level.getEntitiesOfClass(Entity.class, box, e -> {
            if (e == null || e == player || e.tickCount > 2) {
                return false;
            }
            String eTypeId = Worlds.entityTypeId(e.getType());
            if (!NoiseModel.isBulletEntity(eTypeId)) {
                return false;
            }
            if (ridingSbw && (NoiseModel.isHeavyOrdnanceEntity(eTypeId) || NoiseModel.isLaserOrdnanceEntity(eTypeId))) {
                return false;
            }
            if (e instanceof Projectile proj) {
                Entity owner = projectileOwner(proj);
                if (e.distanceToSqr(player) > 25.0) {
                    return owner == player;
                }
                return owner == null || owner == player;
            }
            return e.distanceToSqr(player) <= 25.0;
        });
        boolean firedNewBullet = false;
        for (Entity bullet : nearby) {
            if (markBulletSeen(bullet.getId())) {
                firedNewBullet = true;
            }
        }
        if (firedNewBullet || ammoDecremented) {
            String event = isSilencedFirearmStack(firearm)
                    ? "mobsenses:gunshot_silenced"
                    : "mobsenses:gunshot";
            double envMult = weatherMultiplierAt(level, player.blockPosition(), MobSenses.settings());
            MobSenses.gameEvent(event, worldId, px, py, pz,
                    NoiseModel.Posture.WALKING, null, fId + " " + tag, true, envMult, player.getUUID());

            if (MobSenses.settings().bulletImpactRange() > 0.0) {
                Vec3 look = player.getLookAngle();
                double endX = px + look.x * 64.0;
                double endY = py + look.y * 64.0;
                double endZ = pz + look.z * 64.0;
                int[] hitBlock = new int[3];
                boolean[] foundHit = {false};
                VoxelRay.walk(px, py, pz, endX, endY, endZ, 68, (bx, by, bz) -> {
                    double dx = (bx + 0.5) - px;
                    double dy = (by + 0.5) - py;
                    double dz = (bz + 0.5) - pz;
                    if (dx * dx + dy * dy + dz * dz < 4.0) {
                        return false;
                    }
                    BlockPos bPos = new BlockPos(bx, by, bz);
                    BlockState st = level.getBlockState(bPos);
                    if (!st.isAir()
                            && st.getFluidState().isEmpty()
                            && !BlockAcoustics.isOpenableOpen(st)
                            && !st.getCollisionShape(level, bPos).isEmpty()) {
                        hitBlock[0] = bx;
                        hitBlock[1] = by;
                        hitBlock[2] = bz;
                        foundHit[0] = true;
                        return true;
                    }
                    return false;
                });
                if (foundHit[0]) {
                    double hx = hitBlock[0] + 0.5;
                    double hy = hitBlock[1] + 0.5;
                    double hz = hitBlock[2] + 0.5;
                    double distSq = (hx - px) * (hx - px) + (hy - py) * (hy - py) + (hz - pz) * (hz - pz);
                    if (distSq >= 144.0) {
                        MobSenses.gameEvent("mobsenses:bullet_impact", worldId, hx, hy, hz,
                                NoiseModel.Posture.WALKING, null, null, true, envMult, player.getUUID());
                    }
                }
            }
        }
    }

    /**
     * Tracks ridden Superb Warfare and generic motorized vehicles (engine noise, vehicle horns,
     * dual-layer weapon firing) plus nearby unmanned SBW autonomous turrets and artillery pieces.
     */
    private static void tickVehicles(ServerLevel level, String worldId, long now, boolean runSenses) {
        List<ServerPlayer> players = level.players();
        if (players.isEmpty()) {
            return;
        }
        ServerSettings cfg = MobSenses.settings();
        boolean engineEnabled = cfg.vehicleEngineRange() > 0.0;

        Set<Integer> engineProcessed = new HashSet<>();
        Set<Integer> hornProcessed = new HashSet<>();
        Set<Integer> handledVehicles = new HashSet<>();

        // Part A: Ridden vehicles (SBW & generic modded/minecart vehicles)
        for (ServerPlayer player : players) {
            if (!player.isAlive() || player.isSpectator()
                    || (isCreativePlayer(player) && !MobSenses.debug())
                    || BypassPermission.hasBypass(player)) {
                continue;
            }
            Entity vehicle = player.getVehicle();
            if (vehicle == null || !vehicle.isAlive()) {
                continue;
            }
            int vehicleId = vehicle.getId();
            handledVehicles.add(vehicleId);

            boolean isSbw = SbwVehicleCompat.isSbwVehicle(vehicle);
            if (isSbw && SbwVehicleCompat.isWreck(vehicle)) {
                continue;
            }
            String vId = Worlds.entityTypeId(vehicle.getType());
            double vx = vehicle.getX();
            double vy = vehicle.getY() + vehicle.getBbHeight() * 0.5;
            double vz = vehicle.getZ();
            double envMult = weatherMultiplierAt(level, vehicle.blockPosition(), cfg);

            // Engine noise (every 10 ticks, deduplicated across multi-passenger vehicles)
            if (runSenses && engineEnabled && engineProcessed.add(vehicleId)) {
                if (isSbw) {
                    String vType = SbwVehicleCompat.vehicleTypeName(vehicle);
                    NoiseModel.VehicleTier tier = NoiseModel.classifyVehicleTier(vId, vType);
                    if (tier != NoiseModel.VehicleTier.SILENT) {
                        double throttle = SbwVehicleCompat.computeSbwThrottle(vehicle, vId, vType);
                        if (throttle > 0.0) {
                            double engineMult = envMult * NoiseModel.vehicleEngineMultiplier(tier, throttle);
                            MobSenses.gameEvent(
                                    "mobsenses:vehicle_engine", worldId, vx, vy, vz,
                                    NoiseModel.Posture.WALKING, null, vId, true, engineMult, player.getUUID());
                        }
                    }
                } else if (!(vehicle instanceof LivingEntity) && !NoiseModel.isSilentVanillaMount(vId)) {
                    double horizSpeed = horizontalEntitySpeed(vehicle);
                    if (horizSpeed > 0.05) {
                        double throttle = Math.max(0.35, Math.min(1.15, horizSpeed / 0.45));
                        double engineMult = envMult * NoiseModel.vehicleEngineMultiplier(NoiseModel.VehicleTier.LIGHT, throttle);
                        MobSenses.gameEvent(
                                "mobsenses:vehicle_engine", worldId, vx, vy, vz,
                                NoiseModel.Posture.WALKING, null, vId, true, engineMult, player.getUUID());
                    }
                }
            }

            // Vehicle horn (~800ms cooldown per vehicle)
            if (isSbw && engineEnabled && hornProcessed.add(vehicleId) && SbwVehicleCompat.hornWorking(vehicle)) {
                Long prevHorn = LAST_VEHICLE_HORN_MS.get(vehicleId);
                if (prevHorn == null || (now - prevHorn) >= VEHICLE_HORN_COOLDOWN_MS) {
                    LAST_VEHICLE_HORN_MS.put(vehicleId, now);
                    MobSenses.gameEvent(
                            "mobsenses:vehicle_horn", worldId, vx, vy, vz,
                            NoiseModel.Posture.WALKING, null, vId, true, envMult, player.getUUID());
                }
            }

            // Layer A: SBW vehicle firing-state reflection (catches @ray lasers, supersonic shells, creative ammo)
            if (isSbw) {
                SbwVehicleCompat.FireKind fired = SbwVehicleCompat.pollWeaponFire(vehicle, player, false);
                if (fired != SbwVehicleCompat.FireKind.NONE) {
                    String label = SbwVehicleCompat.activeWeaponLabel(vehicle, player);
                    String ctx = label.isEmpty() ? vId : (vId + " " + label);
                    emitVehicleFire(fired, worldId, vx, vy, vz, ctx, true, envMult, player.getUUID());
                }
            }

            // Layer B: Expanded projectile scan around ridden vehicle (independent of held firearms)
            scanVehicleProjectiles(level, worldId, vehicle, player, vId, isSbw, vx, vy, vz, 48.0, 36.0, envMult);
        }

        // Part B: Unmanned SBW autonomous turrets & artillery within 64 blocks of players
        for (ServerPlayer player : players) {
            if (!player.isAlive() || player.isSpectator()) {
                continue;
            }
            double px = player.getX();
            double py = player.getY();
            double pz = player.getZ();
            AABB turretBox = new AABB(
                    px - TURRET_SCAN_RADIUS, py - 32.0, pz - TURRET_SCAN_RADIUS,
                    px + TURRET_SCAN_RADIUS, py + 32.0, pz + TURRET_SCAN_RADIUS);
            List<Entity> turrets = level.getEntitiesOfClass(Entity.class, turretBox, e ->
                    e != null && e.isAlive()
                            && !handledVehicles.contains(e.getId())
                            && SbwVehicleCompat.isAutoAimableOrArtillery(e)
                            && !SbwVehicleCompat.isWreck(e));
            for (Entity turret : turrets) {
                if (!handledVehicles.add(turret.getId())) {
                    continue;
                }
                String tId = Worlds.entityTypeId(turret.getType());
                double tx = turret.getX();
                double ty = turret.getY() + turret.getBbHeight() * 0.5;
                double tz = turret.getZ();
                double envMult = weatherMultiplierAt(level, turret.blockPosition(), cfg);

                SbwVehicleCompat.FireKind fired = SbwVehicleCompat.pollWeaponFire(turret, null, false);
                if (fired != SbwVehicleCompat.FireKind.NONE) {
                    String label = SbwVehicleCompat.activeWeaponLabel(turret, null);
                    String ctx = label.isEmpty() ? tId : (tId + " " + label);
                    emitVehicleFire(fired, worldId, tx, ty, tz, ctx, false, envMult, null);
                }

                scanVehicleProjectiles(level, worldId, turret, null, tId, true, tx, ty, tz, 36.0, 32.0, envMult);
            }
        }
    }

    private static void scanVehicleProjectiles(
            ServerLevel level,
            String worldId,
            Entity vehicle,
            Player gunnerOrNull,
            String vehicleId,
            boolean isSbw,
            double vx, double vy, double vz,
            double inflateXZ, double inflateY,
            double envMult) {
        double ownerlessR = Math.max(6.0, Math.max(vehicle.getBbWidth(), vehicle.getBbHeight()) * 0.75 + 4.0);
        double ownerlessRSq = ownerlessR * ownerlessR;
        double unmannedOwnerlessR = Math.max(ownerlessR, 14.0);
        double unmannedOwnerlessRSq = unmannedOwnerlessR * unmannedOwnerlessR;
        Entity turretOwner = (gunnerOrNull == null && isSbw) ? SbwVehicleCompat.ownerEntity(vehicle) : null;
        UUID turretOwnerUuid = (gunnerOrNull == null && isSbw) ? SbwVehicleCompat.ownerUuid(vehicle) : null;
        AABB scanBox = vehicle.getBoundingBox().inflate(inflateXZ, inflateY, inflateXZ);
        List<Entity> bullets = level.getEntitiesOfClass(Entity.class, scanBox, e -> {
            if (e == null || e == vehicle || e == gunnerOrNull || e.tickCount > 2) {
                return false;
            }
            if (!NoiseModel.isBulletEntity(Worlds.entityTypeId(e.getType()))) {
                return false;
            }
            if (e instanceof Projectile) {
                Entity owner = projectileOwner((Projectile) e);
                if (gunnerOrNull != null) {
                    if (owner == gunnerOrNull || owner == vehicle) {
                        return true;
                    }
                    return owner == null && e.distanceToSqr(vehicle) <= ownerlessRSq;
                }
                if (owner == vehicle) {
                    return true;
                }
                if (owner != null && (owner == turretOwner
                        || (turretOwnerUuid != null && turretOwnerUuid.equals(owner.getUUID())))) {
                    return true;
                }
                if (owner == null) {
                    double rSq = e.tickCount <= 1 ? unmannedOwnerlessRSq : ownerlessRSq;
                    return e.distanceToSqr(vehicle) <= rSq;
                }
                return false;
            }
            double rSq = (gunnerOrNull == null && e.tickCount <= 1) ? unmannedOwnerlessRSq : ownerlessRSq;
            return e.distanceToSqr(vehicle) <= rSq;
        });
        if (bullets.isEmpty()) {
            return;
        }
        String weaponLabel = isSbw ? SbwVehicleCompat.activeWeaponLabel(vehicle, gunnerOrNull) : "";
        UUID gunnerId = gunnerOrNull != null ? gunnerOrNull.getUUID() : null;
        boolean playerInvolved = gunnerOrNull != null;
        for (Entity bullet : bullets) {
            if (!markBulletSeen(bullet.getId())) {
                continue;
            }
            String bTypeId = Worlds.entityTypeId(bullet.getType());
            String event;
            if (NoiseModel.isLaserOrdnanceEntity(bTypeId)) {
                event = "mobsenses:vehicle_laser";
            } else if (NoiseModel.isHeavyOrdnanceEntity(bTypeId)) {
                event = "mobsenses:vehicle_cannon";
            } else {
                event = "mobsenses:gunshot";
            }
            String ctx = weaponLabel.isEmpty()
                    ? (vehicleId + " " + bTypeId)
                    : (vehicleId + " " + weaponLabel + " " + bTypeId);
            MobSenses.gameEvent(
                    event, worldId, vx, vy, vz,
                    NoiseModel.Posture.WALKING, null, ctx, playerInvolved, envMult, gunnerId);
        }
    }

    private static void emitVehicleFire(
            SbwVehicleCompat.FireKind kind,
            String worldId,
            double x, double y, double z,
            String contextId,
            boolean playerInvolved,
            double envMult,
            UUID sourcePlayerId) {
        String event;
        if (kind == SbwVehicleCompat.FireKind.LASER) {
            event = "mobsenses:vehicle_laser";
        } else if (kind == SbwVehicleCompat.FireKind.CANNON) {
            event = "mobsenses:vehicle_cannon";
        } else {
            event = "mobsenses:gunshot";
        }
        MobSenses.gameEvent(
                event, worldId, x, y, z,
                NoiseModel.Posture.WALKING, null, contextId, playerInvolved, envMult, sourcePlayerId);
    }

    private static double horizontalEntitySpeed(Entity entity) {
        Vec3 vel = entity.getDeltaMovement();
        double velHoriz = vel != null ? Math.hypot(vel.x, vel.z) : 0.0;
        double dx = entity.getX() - entity.xo;
        double dy = entity.getY() - entity.yo;
        double dz = entity.getZ() - entity.zo;
        double posHoriz = (dx * dx + dy * dy + dz * dz < 25.0) ? Math.hypot(dx, dz) : 0.0;
        return Math.max(velHoriz, posHoriz);
    }

    public static String extractGunId(String tag) {
        if (tag == null || tag.isEmpty()) {
            return "";
        }
        int idx = tag.indexOf("GunId");
        if (idx < 0) {
            return "";
        }
        int end = Math.min(tag.length(), idx + 48);
        return tag.substring(idx, end);
    }

    public static int extractFirearmAmmo(String tag) {
        return NoiseModel.extractFirearmAmmo(tag);
    }

    private static int resolveFirearmAmmo(ItemStack stack, String tag) {
        int parsed = NoiseModel.extractFirearmAmmo(tag);
        if (parsed >= 0 || stack == null || stack.isEmpty()) {
            return parsed;
        }
        try {
            Object item = stack.getItem();
            Optional<Method> methodOpt = MAGAZINE_CAPACITY_METHODS.get(item.getClass());
            if (methodOpt == null) {
                Method found = null;
                try {
                    Method m = item.getClass().getMethod("magazineCapacity");
                    if (m.getParameterCount() == 0 && (m.getReturnType() == int.class || m.getReturnType() == Integer.class)) {
                        found = m;
                    }
                } catch (NoSuchMethodException ignored) {
                }
                methodOpt = Optional.ofNullable(found);
                MAGAZINE_CAPACITY_METHODS.put(item.getClass(), methodOpt);
            }
            if (methodOpt.isPresent()) {
                Object val = methodOpt.get().invoke(item);
                if (val instanceof Number n) {
                    int cap = n.intValue();
                    return cap >= 0 ? cap : -1;
                }
            }
        } catch (Throwable ignored) {
        }
        return -1;
    }

    private static String enchantmentSummary(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return "";
        }
        String tagStr = "";
        if (ITEM_GET_ENCHANTMENT_TAGS != null) {
            try {
                Object tags = ITEM_GET_ENCHANTMENT_TAGS.invoke(stack);
                if (tags != null) {
                    tagStr = tags.toString().toLowerCase(Locale.ROOT);
                }
            } catch (Throwable ignored) {
            }
        }
        String enchStr = "";
        if (ITEM_GET_ENCHANTMENTS != null) {
            try {
                Object ench = ITEM_GET_ENCHANTMENTS.invoke(stack);
                if (ench != null) {
                    enchStr = ench.toString().toLowerCase(Locale.ROOT);
                }
            } catch (Throwable ignored) {
            }
        }
        if (!tagStr.isEmpty() && !enchStr.isEmpty() && !tagStr.equals(enchStr)) {
            return tagStr + " " + enchStr;
        }
        return !tagStr.isEmpty() ? tagStr : enchStr;
    }

    public static boolean hasStealthEnchant(Player player) {
        if (player == null) {
            return false;
        }
        String feet = enchantmentSummary(player.getItemBySlot(EquipmentSlot.FEET));
        if (feet.contains("feather_falling") || feet.contains("swift_sneak")) {
            return true;
        }
        String legs = enchantmentSummary(player.getItemBySlot(EquipmentSlot.LEGS));
        return legs.contains("swift_sneak");
    }

    private static synchronized boolean markBulletSeen(int entityId) {
        for (int existing : RECENT_BULLET_IDS) {
            if (existing == entityId) {
                return false;
            }
        }
        RECENT_BULLET_IDS[recentBulletCursor] = entityId;
        recentBulletCursor = (recentBulletCursor + 1) % RECENT_BULLET_RING_SIZE;
        return true;
    }

    public static List<NoiseCoalescer.Candidate<Mob>> findCandidateListeners(
            ServerLevel level, double x, double y, double z, double radius) {
        return findCandidateListeners(level, x, y, z, radius, null);
    }

    public static List<NoiseCoalescer.Candidate<Mob>> findCandidateListeners(
            ServerLevel level, NoiseCoalescer.CoalescedNoise noise) {
        Player sourcePlayer = resolveNoisePlayer(level, noise);
        return findCandidateListeners(level, noise.x(), noise.y(), noise.z(), noise.range(), sourcePlayer);
    }

    private static List<NoiseCoalescer.Candidate<Mob>> findCandidateListeners(
            ServerLevel level, double x, double y, double z, double radius, Player sourcePlayer) {
        AABB box = new AABB(x - radius, y - radius, z - radius, x + radius, y + radius, z + radius);
        List<Mob> mobs = level.getEntitiesOfClass(Mob.class, box,
                m -> isHostileListenerFor(m, sourcePlayer) && getCombatTarget(m) == null);
        List<NoiseCoalescer.Candidate<Mob>> candidates = new ArrayList<>(mobs.size());
        for (Mob m : mobs) {
            candidates.add(new NoiseCoalescer.Candidate<>(m, m.getX(), m.getY(), m.getZ(), m.getEyeY()));
        }
        return candidates;
    }

    private static Player resolveNoisePlayer(ServerLevel level, NoiseCoalescer.CoalescedNoise noise) {
        if (level == null || noise == null) {
            return null;
        }
        if (noise.sourcePlayerId() != null) {
            Player byId = level.getPlayerByUUID(noise.sourcePlayerId());
            return (byId != null && !byId.isSpectator()) ? byId : null;
        }
        if (noise.kind() == NoiseModel.Kind.GUNSHOT
                || noise.kind() == NoiseModel.Kind.COMBAT
                || noise.kind() == NoiseModel.Kind.STEP
                || noise.kind() == NoiseModel.Kind.VOICE
                || noise.kind() == NoiseModel.Kind.EAT) {
            return level.getNearestPlayer(noise.x(), noise.y(), noise.z(), 8.0,
                    e -> e instanceof Player && !e.isSpectator());
        }
        return null;
    }

    public static boolean isListener(Mob mob) {
        if (mob == null || !mob.isAlive() || mob.isNoAi()) {
            return false;
        }
        if (SemCompat.isAlwaysNonHostile(mob)) {
            return false;
        }
        if (mob instanceof TamableAnimal && ((TamableAnimal) mob).isTame()) {
            return false;
        }
        EntityType<?> type = mob.getType();
        String key = Worlds.entityTypeId(type);
        if (MobSenses.settings().isIgnoredMob(key)) {
            return false;
        }
        if (MobSenses.settings().isExtraListener(key)) {
            return true;
        }
        if (MobSenses.settings().ignoreBosses() && isBossMob(mob, type, key)) {
            return false;
        }
        if (Worlds.isTaggedListener(type)) {
            return true;
        }
        if (DEFAULT_LISTENERS.contains(key)) {
            return true;
        }
        return mob instanceof Enemy && !key.contains("warden");
    }

    /**
     * Whether {@code mob} is an eligible hostile stealth listener toward {@code player} (excluding
     * neutral medics, allied PMC units/commanders, config-friendly SEM factions, diplomatic/team
     * allies, and tamed or player-owned guards/summons).
     */
    public static boolean isHostileListenerFor(Mob mob, Player player) {
        return isListener(mob) && !isAlliedOrNonHostile(mob, player);
    }

    private static boolean isAlliedOrNonHostile(Mob mob, Player player) {
        if (SemCompat.isNonHostileTo(mob, player)) {
            return true;
        }
        if (player != null && mob.isAlliedTo(player)) {
            return true;
        }
        return isOwnedOrTamedByPlayer(mob, player);
    }

    private static boolean isOwnedOrTamedByPlayer(Mob mob, Player player) {
        if (mob == null) {
            return false;
        }
        if (mob instanceof TamableAnimal && ((TamableAnimal) mob).isTame()) {
            return true;
        }
        if (mob instanceof Vex) {
            return false;
        }
        OwnerProbe probe = OWNER_PROBES.computeIfAbsent(mob.getClass(), ServerHearing::buildOwnerProbe);
        if (probe.isTamed != null) {
            try {
                if (Boolean.TRUE.equals(probe.isTamed.invoke(mob))) {
                    return true;
                }
            } catch (Throwable ignored) {
            }
        }
        if (probe.getOwner != null) {
            try {
                Object owner = probe.getOwner.invoke(mob);
                if (owner instanceof Player) {
                    return true;
                }
                if (owner instanceof Mob) {
                    return false;
                }
            } catch (Throwable ignored) {
            }
        }
        UUID ownerUuid = probe.resolveOwnerUuid(mob);
        if (ownerUuid != null) {
            if (player != null && ownerUuid.equals(player.getUUID())) {
                return true;
            }
            Level lvl = entityLevel(mob);
            if (lvl instanceof ServerLevel) {
                Entity resolved = lookupEntityByUuid((ServerLevel) lvl, ownerUuid);
                if (resolved instanceof Mob) {
                    return false;
                }
            }
            return true;
        }
        return false;
    }

    private static Entity lookupEntityByUuid(ServerLevel level, UUID uuid) {
        if (level == null || uuid == null) {
            return null;
        }
        Player player = level.getPlayerByUUID(uuid);
        if (player != null) {
            return player;
        }
        if (SERVER_LEVEL_GET_ENTITY_UUID != null) {
            try {
                Object res = SERVER_LEVEL_GET_ENTITY_UUID.invoke(level, uuid);
                if (res instanceof Entity) {
                    return (Entity) res;
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static Method findServerLevelGetEntityByUuid() {
        String[] names = {"getEntity", "method_14190", "m_8791_"};
        for (Class<?> c = ServerLevel.class; c != null && c != Object.class; c = c.getSuperclass()) {
            for (String name : names) {
                try {
                    Method m = c.getDeclaredMethod(name, UUID.class);
                    if (!Modifier.isPublic(m.getModifiers())) {
                        m.setAccessible(true);
                    }
                    return m;
                } catch (Throwable ignored) {
                }
            }
        }
        return null;
    }

    private static OwnerProbe buildOwnerProbe(Class<?> cls) {
        Method getOwner = findZeroArgMethod(new Class<?>[]{cls}, Entity.class, true,
                new String[]{"getOwner", "method_24921", "method_6139", "m_21826_"});
        Method getOwnerUuid = findZeroArgMethod(new Class<?>[]{cls}, UUID.class, false,
                new String[]{"getOwnerUUID", "getOwnerId", "method_6139", "m_21805_"});
        Method getOwnerRef = null;
        Method refGetUuid = null;
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            for (String name : new String[]{"getOwnerReference", "method_66292"}) {
                try {
                    Method m = c.getDeclaredMethod(name);
                    if (m.getParameterCount() == 0 && !m.getReturnType().isPrimitive()
                            && m.getReturnType() != UUID.class && !Entity.class.isAssignableFrom(m.getReturnType())) {
                        if (!Modifier.isPublic(m.getModifiers())) {
                            m.setAccessible(true);
                        }
                        getOwnerRef = m;
                        refGetUuid = findZeroArgMethod(new Class<?>[]{m.getReturnType()}, UUID.class, false,
                                new String[]{"getUUID", "uuid", "method_66255"});
                        break;
                    }
                } catch (Throwable ignored) {
                }
            }
            if (getOwnerRef != null) {
                break;
            }
        }
        Method isTamed = cls.getName().startsWith("net.minecraft.")
                ? null
                : findZeroArgMethod(new Class<?>[]{cls}, boolean.class, false, new String[]{"isTamed", "isTame"});
        return new OwnerProbe(getOwner, getOwnerUuid, getOwnerRef, refGetUuid, isTamed);
    }

    private static final class OwnerProbe {
        final Method getOwner;
        final Method getOwnerUuid;
        final Method getOwnerRef;
        final Method refGetUuid;
        final Method isTamed;

        OwnerProbe(Method getOwner, Method getOwnerUuid, Method getOwnerRef, Method refGetUuid, Method isTamed) {
            this.getOwner = getOwner;
            this.getOwnerUuid = getOwnerUuid;
            this.getOwnerRef = getOwnerRef;
            this.refGetUuid = refGetUuid;
            this.isTamed = isTamed;
        }

        UUID resolveOwnerUuid(Mob mob) {
            if (getOwnerUuid != null) {
                try {
                    Object res = getOwnerUuid.invoke(mob);
                    if (res instanceof UUID) {
                        return (UUID) res;
                    }
                } catch (Throwable ignored) {
                }
            }
            if (getOwnerRef != null && refGetUuid != null) {
                try {
                    Object ref = getOwnerRef.invoke(mob);
                    if (ref != null) {
                        Object res = refGetUuid.invoke(ref);
                        if (res instanceof UUID) {
                            return (UUID) res;
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            return null;
        }
    }

    private static Player responsiblePlayer(ServerLevel level, Entity source, NoiseModel.Kind kind, double x, double y, double z) {
        if (source instanceof Player p) {
            return p.isSpectator() ? null : p;
        }
        if (source instanceof Projectile proj && projectileOwner(proj) instanceof Player p) {
            return p.isSpectator() ? null : p;
        }
        if (source == null && (kind == NoiseModel.Kind.DOOR
                || kind == NoiseModel.Kind.CONTAINER
                || kind == NoiseModel.Kind.BLOCK_BREAK
                || kind == NoiseModel.Kind.BLOCK_PLACE
                || kind == NoiseModel.Kind.NOTE_BLOCK
                || kind == NoiseModel.Kind.BELL)) {
            Player nearest = level.getNearestPlayer(x, y, z, 8.0, e -> e instanceof Player p && !p.isSpectator());
            if (nearest != null) {
                return nearest;
            }
        }
        return null;
    }

    private static void notifyPlayersNearAlert(ServerLevel level, Mob alertedMob, double x, double y, double z,
                                               int alertLevel, long now) {
        if (level == null || alertLevel <= StealthHudState.ALERT_CALM) {
            return;
        }
        double maxDistSq = PLAYER_ALERT_NOTIFY_RADIUS * PLAYER_ALERT_NOTIFY_RADIUS;
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator() || BypassPermission.hasBypass(player)) {
                continue;
            }
            if (alertedMob != null && isAlliedOrNonHostile(alertedMob, player)) {
                continue;
            }
            double dx = player.getX() - x;
            double dy = player.getY() - y;
            double dz = player.getZ() - z;
            if (dx * dx + dy * dy + dz * dz <= maxDistSq) {
                MobSenses.recordPlayerAlert(player.getUUID(), alertLevel, now);
            }
        }
    }

    private static void rallyHordeAround(
            ServerLevel level, Mob leader, Player targetPlayerOrNull,
            double x, double y, double z, double speed,
            boolean enforceLeaderCooldown, long now,
            TacticalTargets.HazardWorld hazardWorld, boolean safeFilter) {
        double hordeRadius = MobSenses.settings().hordeAlertRange();
        int maxAllies = MobSenses.settings().hordeMaxAllies();
        if (!(hordeRadius > 0.0) || maxAllies <= 0 || leader == null) {
            return;
        }
        if (enforceLeaderCooldown) {
            Long prev = LAST_RALLY_MS.get(leader.getUUID());
            if (prev != null && (now - prev) < HORDE_RALLY_COOLDOWN_MS) {
                return;
            }
            LAST_RALLY_MS.put(leader.getUUID(), now);
        }
        AABB hordeBox = new AABB(
                leader.getX() - hordeRadius, leader.getY() - 5.0, leader.getZ() - hordeRadius,
                leader.getX() + hordeRadius, leader.getY() + 5.0, leader.getZ() + hordeRadius);
        List<Mob> allies = level.getEntitiesOfClass(Mob.class, hordeBox,
                ally -> ally != leader
                        && isHostileListenerFor(ally, targetPlayerOrNull)
                        && getCombatTarget(ally) == null);
        int pulled = 0;
        for (Mob ally : allies) {
            TacticalTargets.Point3 offset = TacticalTargets.fanOutOffset(pulled);
            TacticalTargets.Point3 safe = TacticalTargets.resolveSafeGoal(
                    hazardWorld, safeFilter,
                    x + offset.x(), y + offset.y(), z + offset.z(),
                    ally.getX(), ally.getY(), ally.getZ());
            if (safe == null) {
                continue;
            }
            if (InvestigateGoal.alert(ally, safe.x(), safe.y(), safe.z(), speed)) {
                MobSenses.alerted().record(now);
                if (++pulled >= maxAllies) {
                    break;
                }
            }
        }
    }

    private static void tickDroppedItemDecoys(ServerLevel level, String worldId, long now) {
        if (!MobSenses.settings().decoyThrowEnabled()) {
            return;
        }
        for (ServerPlayer player : level.players()) {
            if (!player.isAlive() || player.isSpectator()
                    || (isCreativePlayer(player) && !MobSenses.debug())
                    || BypassPermission.hasBypass(player)) {
                continue;
            }
            Long lastDropMs = LAST_DECOY_DROP_MS.get(player.getUUID());
            if (lastDropMs != null && (now - lastDropMs) < 200L) {
                continue;
            }
            double px = player.getX();
            double py = player.getEyeY();
            double pz = player.getZ();
            AABB box = new AABB(px - 3.6, py - 3.6, pz - 3.6, px + 3.6, py + 3.6, pz + 3.6);
            List<ItemEntity> dropped = level.getEntitiesOfClass(ItemEntity.class, box,
                    it -> it != null && it.isAlive() && it.tickCount <= 3 && !TRACKED_DECOYS.containsKey(it.getId()));
            for (ItemEntity item : dropped) {
                if (isPlayerThrownItemEntity(player, item)) {
                    TRACKED_DECOYS.put(item.getId(), new DecoyTrack(player.getUUID(), worldId, now));
                    LAST_DECOY_DROP_MS.put(player.getUUID(), now);
                    break;
                }
            }
        }
        if (TRACKED_DECOYS.isEmpty()) {
            return;
        }
        for (java.util.Map.Entry<Integer, DecoyTrack> entry : new ArrayList<>(TRACKED_DECOYS.entrySet())) {
            DecoyTrack track = entry.getValue();
            if (!worldId.equals(track.worldId)) {
                continue;
            }
            Entity ent = level.getEntity(entry.getKey());
            if (!(ent instanceof ItemEntity item) || !item.isAlive() || (now - track.startedAtMs) > 12_000L) {
                TRACKED_DECOYS.remove(entry.getKey());
                continue;
            }
            BlockPos pos = item.blockPosition();
            if (item.tickCount >= 2 && (Worlds.isOnGround(item) || BlockAcoustics.isWaterAt(level, pos))) {
                TRACKED_DECOYS.remove(entry.getKey());
                BlockPos hitPos = BlockAcoustics.blockUnderEvent(level, pos);
                AcousticMaterial material = BlockAcoustics.material(level.getBlockState(hitPos));
                String thrownItemId = itemId(item.getItem());
                double envMult = weatherMultiplierAt(level, pos, MobSenses.settings());
                MobSenses.gameEvent(
                        "mobsenses:decoy_land",
                        worldId,
                        item.getX(), item.getY(), item.getZ(),
                        NoiseModel.Posture.WALKING,
                        material,
                        thrownItemId,
                        true,
                        envMult,
                        track.ownerId);
            }
        }
    }

    private static boolean isPlayerThrownItemEntity(ServerPlayer player, ItemEntity item) {
        if (!item.hasPickUpDelay()) {
            return false;
        }
        if (!ITEM_ENTITY_INT_FIELDS.isEmpty()) {
            boolean foundThrowDelay = false;
            for (Field f : ITEM_ENTITY_INT_FIELDS) {
                try {
                    int val = f.getInt(item);
                    if (val >= 30 && val <= 45) {
                        foundThrowDelay = true;
                        break;
                    }
                } catch (Throwable ignored) {
                }
            }
            if (!foundThrowDelay) {
                return false;
            }
        }
        double dropY = player.getEyeY() - 0.3;
        double dx = item.getX() - player.getX();
        double dy = item.getY() - dropY;
        double dz = item.getZ() - player.getZ();
        if (dx * dx + dy * dy + dz * dz > 6.25) {
            return false;
        }
        Vec3 vel = item.getDeltaMovement();
        double speedSq = vel.x * vel.x + vel.y * vel.y + vel.z * vel.z;
        if (speedSq < 0.008) {
            return false;
        }
        Vec3 look = player.getLookAngle();
        double dot = vel.x * look.x + vel.y * look.y + vel.z * look.z;
        if (dot > 0.03) {
            return true;
        }
        return look.y < -0.5 && vel.y < -0.05;
    }

    private static void tickAmbushReactions(ServerLevel level, Preset preset, long now) {
        if (level.players().isEmpty() || !MobSenses.settings().ambushReactionEnabled()) {
            return;
        }
        double sightMult = MobSenses.settings().sight();
        double configuredSight = MobSenses.settings().sightRange();
        double normalSpeed = MobSenses.settings().investigateSpeed();
        double urgentSpeed = MobSenses.settings().urgentInvestigateSpeed();
        double fleeRatio = MobSenses.settings().ambushFleeHealthThreshold() / 100.0;
        TacticalTargets.HazardWorld hazardWorld = BlockAcoustics.hazardWorld(level);
        boolean safeFilter = MobSenses.settings().safeGoalFilter();
        Set<Integer> checked = new HashSet<>();

        for (ServerPlayer player : level.players()) {
            if (player.isSpectator() || (isCreativePlayer(player) && !MobSenses.debug()) || BypassPermission.hasBypass(player)) {
                continue;
            }
            AABB box = new AABB(
                    player.getX() - 160.0, player.getY() - 64.0, player.getZ() - 160.0,
                    player.getX() + 160.0, player.getY() + 64.0, player.getZ() + 160.0);
            List<Mob> mobs = level.getEntitiesOfClass(Mob.class, box,
                    m -> isListener(m) && m.getLastHurtByMob() instanceof Player);
            for (Mob mob : mobs) {
                if (!checked.add(mob.getId())) {
                    continue;
                }
                if (!(mob.getLastHurtByMob() instanceof Player attacker) || attacker.isSpectator()
                        || (isCreativePlayer(attacker) && !MobSenses.debug())
                        || BypassPermission.hasBypass(attacker)
                        || !isHostileListenerFor(mob, attacker)) {
                    continue;
                }
                int hurtStamp = mob.getLastHurtByMobTimestamp();
                if (hurtStamp <= 0 || Math.abs(mob.tickCount - hurtStamp) > 5) {
                    continue;
                }
                Integer prevStamp = LAST_HURT_STAMP.get(mob.getId());
                if (prevStamp != null && prevStamp == hurtStamp) {
                    continue;
                }
                LAST_HURT_STAMP.put(mob.getId(), hurtStamp);

                double distSq = mob.distanceToSqr(attacker);
                if (distSq <= 9.0) {
                    continue;
                }
                double baseSight = Math.max(4.0, configuredSight * sightMult);
                double effectiveSight = effectiveSightRangeFor(level, attacker, preset, baseSight);
                double sightLimit = Math.max(3.0, effectiveSight);
                boolean blocked = BlockAcoustics.traceSingleRay(
                        level,
                        new Vec3(mob.getX(), mob.getEyeY(), mob.getZ()),
                        new Vec3(attacker.getX(), attacker.getEyeY(), attacker.getZ())) > 0.25;
                boolean inFov = SightModel.isWithinFov(
                        mob.getX(), mob.getEyeY(), mob.getZ(), mob.getViewYRot(0.0F),
                        attacker.getX(), attacker.getEyeY(), attacker.getZ(), MobSenses.settings());
                if (distSq <= sightLimit * sightLimit && !blocked && inFov) {
                    continue;
                }

                InvestigateGoal.clearCombatTarget(mob, true, attacker);
                LEGITIMATE_PURSUIT.remove(mob.getId());
                double seedUnit = ((mob.getId() * 37 + hurtStamp * 13) & 0xFF) / 255.0;
                TacticalTargets.AmbushPlan plan = TacticalTargets.planAmbushReaction(
                        mob.getX(), mob.getY(), mob.getZ(),
                        attacker.getX(), attacker.getY(), attacker.getZ(),
                        mob.getHealth(), mob.getMaxHealth(),
                        normalSpeed, urgentSpeed, seedUnit, fleeRatio);
                TacticalTargets.Point3 goal = TacticalTargets.resolveSafeGoal(
                        hazardWorld, safeFilter, plan.targetX(), plan.targetY(), plan.targetZ(),
                        mob.getX(), mob.getY(), mob.getZ());
                if (goal == null) {
                    continue;
                }
                if (InvestigateGoal.alert(mob, goal.x(), goal.y(), goal.z(), plan.speed(), true)) {
                    MobSenses.alerted().record(now);
                    MobSenses.recordPlayerAlert(attacker.getUUID(), StealthHudState.ALERT_SEARCHING, now);
                    if (!plan.flee()) {
                        rallyHordeAround(level, mob, attacker, goal.x(), goal.y(), goal.z(), plan.speed(),
                                true, now, hazardWorld, safeFilter);
                    }
                }
            }
        }
    }
}
