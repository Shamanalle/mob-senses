package com.kasper.mobsenses.server;

import com.kasper.mobsenses.NoiseModel;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Universal zero-dependency cached reflection bridge for Superb Warfare (SBW) vehicles
 * ({@code com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity}) across
 * {@code v0.8.4} through {@code master} / MC 1.21+.
 *
 * <p>All {@link Method}, {@link Field}, and {@link EntityDataAccessor} handles are resolved once
 * per runtime {@link Class} and cached in {@link ConcurrentHashMap}s. Deliberately never calls
 * {@code VehicleEntity.getEnergy()} to avoid SBW warning spam on unpowered vehicles.
 */
public final class SbwVehicleCompat {

    private static final String VEHICLE_ENTITY_CLASS =
            "com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity";

    private static final int MAX_TRACKED_VEHICLES = 512;
    private static final int MAX_TRACKS_PER_VEHICLE = 16;
    private static final long STALE_STATE_MS = 30_000L;

    /** Classification of a vehicle weapon discharge detected via rising-edge polling. */
    public enum FireKind {
        NONE,
        MG_OR_AUTO,
        CANNON,
        LASER
    }

    private static final Set<String> STATIC_TURRET_OR_ARTILLERY_IDS = new HashSet<>(Arrays.asList(
            "mortar",
            "type_63",
            "mk_42",
            "mle_1934",
            "bl_132",
            "annihilator",
            "hpj_11",
            "laser_tower",
            "waveforce_tower",
            "tow"
    ));

    private static final Set<String> SILENT_IDS = new HashSet<>(Arrays.asList(
            "turret_wreck",
            "vehicle_assembling_table",
            "air_sheep",
            "mortar",
            "type_63",
            "mk_42",
            "mle_1934",
            "bl_132",
            "annihilator",
            "hpj_11",
            "laser_tower",
            "waveforce_tower",
            "tow"
    ));

    private static final Set<String> ARMORED_IDS = new HashSet<>(Arrays.asList(
            "lav_150",
            "lav_25",
            "lav_ad",
            "bmp_2",
            "bradley",
            "ztz_99a",
            "t_90a",
            "m_1a_2",
            "yx_100",
            "prism_tank",
            "plz_05",
            "fh_77bw"
    ));

    private static final Set<String> HELICOPTER_IDS = new HashSet<>(Arrays.asList(
            "ah_6",
            "mi_28"
    ));

    private static final Set<String> FIXED_WING_IDS = new HashSet<>(Arrays.asList(
            "a_10a",
            "j_16",
            "ju_87",
            "ac_130h"
    ));

    private static final Set<String> LIGHT_AIRCRAFT_IDS = new HashSet<>(Arrays.asList(
            "tom_6",
            "kv_16"
    ));

    private static final Set<String> DRONE_IDS = new HashSet<>(Arrays.asList(
            "drone",
            "fpv_drone"
    ));

    private static final VehicleHandles NON_SBW = new VehicleHandles(false);
    private static final ConcurrentHashMap<Class<?>, VehicleHandles> HANDLES = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Class<?>, GunDataHandles> GUN_DATA_HANDLES = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Class<?>, WeaponObjectHandles> WEAPON_OBJ_HANDLES = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Class<?>, Optional<Method>> VALUE_GET_METHODS = new ConcurrentHashMap<>();

    private static final ConcurrentHashMap<Integer, VehicleFireState> SERVER_FIRE_STATE = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Integer, VehicleFireState> CLIENT_FIRE_STATE = new ConcurrentHashMap<>();
    private static final AtomicInteger SERVER_POLL_COUNTER = new AtomicInteger();
    private static final AtomicInteger CLIENT_POLL_COUNTER = new AtomicInteger();

    private SbwVehicleCompat() {
    }

    /** Clears all cached server-side vehicle weapon firing state (e.g. on server stop/world unload). */
    public static void clearServerState() {
        SERVER_FIRE_STATE.clear();
    }

    /** Clears all cached client-side vehicle weapon firing state (e.g. on disconnect). */
    public static void clearClientState() {
        CLIENT_FIRE_STATE.clear();
    }

    /**
     * Whether {@code entity} extends {@code com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity}.
     */
    public static boolean isSbwVehicle(Entity entity) {
        return entity != null && handlesFor(entity).isSbw;
    }

    /**
     * Whether {@code entity} is an SBW autonomous turret or artillery piece ({@code AutoAimableEntity},
     * {@code ArtilleryEntity}, {@code AutoAimable}, {@code CannonEntity}, known static turret/artillery
     * entity IDs, or {@code DEFENSE}/{@code ARTILLERY} vehicle type).
     */
    public static boolean isAutoAimableOrArtillery(Entity entity) {
        if (entity == null) {
            return false;
        }
        VehicleHandles h = handlesFor(entity);
        if (!h.isSbw) {
            return false;
        }
        if (h.isAutoAimableOrArtilleryType) {
            return true;
        }
        String path = entityPath(Worlds.entityTypeId(entity.getType()));
        if (STATIC_TURRET_OR_ARTILLERY_IDS.contains(path)) {
            return true;
        }
        String typeName = vehicleTypeName(entity);
        return "DEFENSE".equalsIgnoreCase(typeName) || "ARTILLERY".equalsIgnoreCase(typeName);
    }

    /**
     * Returns the owning {@link Entity} of an SBW autonomous turret/vehicle (e.g. {@code AutoAimableEntity#getOwner()}),
     * or {@code null} if unavailable or offline.
     */
    public static Entity ownerEntity(Entity entity) {
        if (entity == null) {
            return null;
        }
        VehicleHandles h = handlesFor(entity);
        if (!h.isSbw || h.getOwner == null) {
            return null;
        }
        Object res = invokeQuietly(h.getOwner, entity);
        return res instanceof Entity ? (Entity) res : null;
    }

    /**
     * Returns the owning player's {@link UUID} for an SBW autonomous turret/vehicle (via
     * {@code getOwnerUUID()}, {@code OWNER_UUID} {@link EntityDataAccessor}, or {@link #ownerEntity(Entity)}),
     * or {@code null} if unowned or unavailable.
     */
    public static UUID ownerUuid(Entity entity) {
        if (entity == null) {
            return null;
        }
        VehicleHandles h = handlesFor(entity);
        if (!h.isSbw) {
            return null;
        }
        if (h.getOwnerUuid != null) {
            UUID id = unwrapUuid(invokeQuietly(h.getOwnerUuid, entity));
            if (id != null) {
                return id;
            }
        }
        if (h.ownerUuidAccessor != null) {
            UUID id = unwrapUuid(readEntityData(entity, h.ownerUuidAccessor));
            if (id != null) {
                return id;
            }
        }
        Entity owner = ownerEntity(entity);
        return owner != null ? owner.getUUID() : null;
    }

    /**
     * Whether {@code entity} is a destroyed SBW wreck hull ({@code isWreck()}), safely defaulting
     * to {@code false} on {@code v0.8.4}–{@code 0.8.8} where wrecks did not exist.
     */
    public static boolean isWreck(Entity entity) {
        if (entity == null) {
            return false;
        }
        VehicleHandles h = handlesFor(entity);
        if (!h.isSbw) {
            return false;
        }
        if (h.isWreck != null) {
            Object res = invokeQuietly(h.isWreck, entity);
            if (res instanceof Boolean) {
                return (Boolean) res;
            }
        }
        if (h.isWreckAccessor != null) {
            Object res = readEntityData(entity, h.isWreckAccessor);
            if (res instanceof Boolean) {
                return (Boolean) res;
            }
        }
        return false;
    }

    /**
     * Returns {@code VehicleEntity.getVehicleType().name()} on SBW {@code 0.8.8+}, or {@code null}
     * if unavailable (e.g. {@code v0.8.4} or non-SBW entity).
     */
    public static String vehicleTypeName(Entity entity) {
        if (entity == null) {
            return null;
        }
        VehicleHandles h = handlesFor(entity);
        if (!h.isSbw || h.getVehicleType == null) {
            return null;
        }
        Object type = invokeQuietly(h.getVehicleType, entity);
        if (type == null) {
            return null;
        }
        if (type instanceof Enum<?>) {
            return ((Enum<?>) type).name();
        }
        String text = type.toString();
        return text != null && !text.isEmpty() ? text : null;
    }

    /** Whether the SBW vehicle reports {@code engineRunning() == true}. */
    public static boolean engineRunning(Entity entity) {
        if (entity == null) {
            return false;
        }
        VehicleHandles h = handlesFor(entity);
        if (!h.isSbw || h.engineRunning == null) {
            return false;
        }
        return Boolean.TRUE.equals(invokeQuietly(h.engineRunning, entity));
    }

    /**
     * Returns the SBW vehicle's current engine power via {@code getPower()} or {@code v0.8.4}
     * {@code MobileVehicleEntity.POWER} {@link EntityDataAccessor}, defaulting to {@code 0f}.
     */
    public static float power(Entity entity) {
        if (entity == null) {
            return 0.0f;
        }
        VehicleHandles h = handlesFor(entity);
        if (!h.isSbw) {
            return 0.0f;
        }
        if (h.getPower != null) {
            Float v = toFiniteFloat(invokeQuietly(h.getPower, entity));
            if (v != null) {
                return v;
            }
        }
        if (h.powerAccessor != null) {
            Float v = toFiniteFloat(readEntityData(entity, h.powerAccessor));
            if (v != null) {
                return v;
            }
        }
        return 0.0f;
    }

    /**
     * Returns the SBW vehicle's synchronized propeller rotation rate via {@code getSynchedPropellerRot()}
     * or {@code SYNCHED_PROPELLER_ROT}/{@code PROPELLER_ROT} {@link EntityDataAccessor}, defaulting to {@code 0f}.
     */
    public static float synchedPropellerRot(Entity entity) {
        if (entity == null) {
            return 0.0f;
        }
        VehicleHandles h = handlesFor(entity);
        if (!h.isSbw) {
            return 0.0f;
        }
        if (h.getSynchedPropellerRot != null) {
            Float v = toFiniteFloat(invokeQuietly(h.getSynchedPropellerRot, entity));
            if (v != null) {
                return v;
            }
        }
        if (h.propellerRotAccessor != null) {
            Float v = toFiniteFloat(readEntityData(entity, h.propellerRotAccessor));
            if (v != null) {
                return v;
            }
        }
        return 0.0f;
    }

    /**
     * Returns the SBW vehicle's angular turn rate via {@code getDeltaRot()} or {@code DELTA_ROT}
     * {@link EntityDataAccessor}, defaulting to {@code 0f}.
     */
    public static float deltaRot(Entity entity) {
        if (entity == null) {
            return 0.0f;
        }
        VehicleHandles h = handlesFor(entity);
        if (!h.isSbw) {
            return 0.0f;
        }
        if (h.getDeltaRot != null) {
            Float v = toFiniteFloat(invokeQuietly(h.getDeltaRot, entity));
            if (v != null) {
                return v;
            }
        }
        if (h.deltaRotAccessor != null) {
            Float v = toFiniteFloat(readEntityData(entity, h.deltaRotAccessor));
            if (v != null) {
                return v;
            }
        }
        return 0.0f;
    }

    /**
     * Whether the SBW vehicle's horn is currently sounding ({@code hornWorking()} or
     * {@code |HORN_VOLUME| > 0.05f}).
     */
    public static boolean hornWorking(Entity entity) {
        if (entity == null) {
            return false;
        }
        VehicleHandles h = handlesFor(entity);
        if (!h.isSbw) {
            return false;
        }
        if (h.hornWorking != null) {
            Object res = invokeQuietly(h.hornWorking, entity);
            if (res instanceof Boolean) {
                return (Boolean) res;
            }
        }
        if (h.hornVolumeAccessor != null) {
            Float vol = toFiniteFloat(readEntityData(entity, h.hornVolumeAccessor));
            if (vol != null) {
                return Math.abs(vol) > 0.05f;
            }
        }
        return false;
    }

    /**
     * Whether {@code passenger} occupies an opaque armored seat inside {@code vehicle}.
     *
     * <p>Requires BOTH {@code hidePassenger(passenger)} AND {@code isEnclosed(passenger)} (with
     * {@code v0.8.4} {@code isEnclosed(getSeatIndex(passenger))} fallback) so glazed cabs
     * ({@code !hidePassenger}) and RC drones ({@code !isEnclosed}) are cleanly excluded.
     */
    public static boolean isOpaqueArmoredSeat(Entity vehicle, Entity passenger) {
        if (vehicle == null || passenger == null) {
            return false;
        }
        VehicleHandles h = handlesFor(vehicle);
        if (!h.isSbw) {
            return false;
        }

        boolean hidden = false;
        int cachedSeatIdx = Integer.MIN_VALUE;
        if (h.hidePassengerEntity != null) {
            hidden = Boolean.TRUE.equals(invokeQuietly(h.hidePassengerEntity, vehicle, passenger));
        } else if (h.hidePassengerInt != null) {
            cachedSeatIdx = readSeatIndex(h, vehicle, passenger);
            if (cachedSeatIdx >= 0) {
                hidden = Boolean.TRUE.equals(invokeQuietly(h.hidePassengerInt, vehicle, cachedSeatIdx));
            }
        }
        if (!hidden) {
            return false;
        }

        if (h.isEnclosedEntity != null) {
            return Boolean.TRUE.equals(invokeQuietly(h.isEnclosedEntity, vehicle, passenger));
        }
        if (h.isEnclosedInt != null) {
            int seatIdx = cachedSeatIdx != Integer.MIN_VALUE
                    ? cachedSeatIdx
                    : readSeatIndex(h, vehicle, passenger);
            if (seatIdx >= 0) {
                return Boolean.TRUE.equals(invokeQuietly(h.isEnclosedInt, vehicle, seatIdx));
            }
        }
        return false;
    }

    /**
     * Computes a per-tier normalized engine/movement throttle for an SBW vehicle (returning {@code 0.0}
     * when silent, wrecked, grounded RC drone, or parked).
     */
    public static double computeSbwThrottle(Entity vehicle, String entityTypeId, String vehicleTypeName) {
        if (vehicle == null || !isSbwVehicle(vehicle) || isWreck(vehicle)) {
            return 0.0;
        }

        String resolvedId = (entityTypeId == null || entityTypeId.isEmpty())
                ? Worlds.entityTypeId(vehicle.getType())
                : entityTypeId;
        String path = entityPath(resolvedId);

        if (SILENT_IDS.contains(path)) {
            return 0.0;
        }

        String resolvedType = (vehicleTypeName == null || vehicleTypeName.isEmpty())
                ? vehicleTypeName(vehicle)
                : vehicleTypeName;
        String typeUpper = resolvedType == null ? "" : resolvedType.toUpperCase(Locale.ROOT);

        double absPower = Math.abs((double) power(vehicle));
        double propRot = Math.abs((double) synchedPropellerRot(vehicle));
        double absDeltaRot = Math.abs((double) deltaRot(vehicle));
        boolean running = engineRunning(vehicle);

        Vec3 vel = vehicle.getDeltaMovement();
        double velHoriz = vel != null ? Math.hypot(vel.x, vel.z) : 0.0;
        double velSpeed = vel != null ? vel.length() : 0.0;
        double dx = vehicle.getX() - vehicle.xo;
        double dy = vehicle.getY() - vehicle.yo;
        double dz = vehicle.getZ() - vehicle.zo;
        double posSq = dx * dx + dy * dy + dz * dz;
        double posHoriz = posSq < 25.0 ? Math.hypot(dx, dz) : 0.0;
        double posSpeed = posSq < 25.0 ? Math.sqrt(posSq) : 0.0;
        double horizSpeed = Math.max(velHoriz, posHoriz);
        double speed = Math.max(velSpeed, posSpeed);

        // 1. Electric mobility: wheelchair (silent when idle/manually pushed, quiet electric motor when powered)
        if ("wheel_chair".equals(path)) {
            if (absPower <= 0.05) {
                return 0.0;
            }
            return clamp(0.45 + absPower * 0.20, 0.45, 0.65);
        }

        // 2. RC Drones (silent when grounded & props stopped; buzzing when airborne or props spinning)
        if (DRONE_IDS.contains(path) || "RC".equals(typeUpper)) {
            boolean airborne = !Worlds.isOnGround(vehicle);
            if (!airborne && propRot <= 0.02) {
                return 0.0;
            }
            double raw = Math.max(propRot / 0.15, Math.max(absPower, speed / 0.35));
            return clamp(raw, 0.85, 1.15);
        }

        // 3. Helicopters (power/propellerRot clamped to 0..0.12 in SBW -> normalize by 0.10)
        if (HELICOPTER_IDS.contains(path) || "HELICOPTER".equals(typeUpper)) {
            if (propRot <= 0.015 && !running && absPower <= 0.015) {
                return 0.0;
            }
            return clamp(Math.max(propRot, absPower) / 0.10, 0.45, 1.20);
        }

        // 4. Ultralight / light aircraft (checked before generic AIRPLANE)
        if (LIGHT_AIRCRAFT_IDS.contains(path)) {
            if (!running && absPower <= 0.02 && speed < 0.03) {
                return 0.0;
            }
            return clamp(Math.max(absPower, horizSpeed / 0.45), 0.35, 1.25);
        }

        // 5. Fixed-wing heavy aircraft
        if (FIXED_WING_IDS.contains(path) || "AIRPLANE".equals(typeUpper)) {
            if (!running && speed <= 0.15 && absPower <= 0.02) {
                return 0.0;
            }
            return clamp(absPower / 1.0, 0.45, 1.35);
        }

        // 6. Airships (parked airships report engineRunning == (health > 0) in SBW 0.8.9.2/1.21;
        //    gate strictly on power or movement so parked airships stay silent)
        if ("kirov".equals(path) || "happiest_ghast".equals(path) || "AIRSHIP".equals(typeUpper)) {
            if (absPower <= 0.02 && speed <= 0.04) {
                return 0.0;
            }
            if ("kirov".equals(path)) {
                double raw = Math.max(absPower, Math.max(absDeltaRot * 1.4, horizSpeed / 0.35));
                return clamp(raw, 0.45, 1.25);
            }
            return clamp(Math.max(absPower, horizSpeed / 0.45), 0.35, 1.25);
        }

        // 7. Armored vehicles & self-propelled artillery (checked before generic ARTILLERY silence)
        if (ARMORED_IDS.contains(path)
                || "TANK".equals(typeUpper)
                || "APC".equals(typeUpper)
                || "AA".equals(typeUpper)) {
            if (!running && absPower <= 0.02 && absDeltaRot <= 0.05 && speed < 0.03) {
                return 0.0;
            }
            double raw = Math.max(absPower, Math.max(absDeltaRot * 1.4, horizSpeed / 0.35));
            return clamp(raw, 0.45, 1.25);
        }

        // 8. Static defense/artillery/unpowered vehicle types
        if ("ARTILLERY".equals(typeUpper) || "DEFENSE".equals(typeUpper) || "EMPTY".equals(typeUpper)) {
            return 0.0;
        }

        // 9. Light ground vehicles, boats, and generic powered SBW vehicles
        if (!running && absPower <= 0.02 && speed < 0.03) {
            return 0.0;
        }
        return clamp(Math.max(absPower, horizSpeed / 0.45), 0.35, 1.25);
    }

    /**
     * Polls SBW vehicle firing telemetry for rising edges across:
     * <ol>
     *   <li>Laser/hitscan {@code @ray} signals ({@code getLaserScale()} / {@code LASER_SCALE} /
     *       {@code LASER_LENGTH} / {@code LASER_MIDDLE_LENGTH}) -&gt; {@link FireKind#LASER}</li>
     *   <li>Cannon recoil ({@code getCannonRecoilTime()} / {@code CANNON_RECOIL_TIME}) -&gt;
     *       {@link FireKind#CANNON}</li>
     *   <li>GunData {@code shootTimer} rising edge, {@code getAmmoCount} decrement (keyed by
     *       {@code vehicleId|seat|weaponIdx}), or {@code getWeaponHeat} increase -&gt;
     *       {@link FireKind#MG_OR_AUTO}</li>
     * </ol>
     *
     * <p>Maintains separate bounded server and client state maps so singleplayer integrated servers
     * and client HUD polling never interfere with each other.
     */
    public static FireKind pollWeaponFire(Entity vehicle, Entity gunnerOrNull, boolean clientSide) {
        if (vehicle == null) {
            return FireKind.NONE;
        }
        VehicleHandles h = handlesFor(vehicle);
        if (!h.isSbw || isWreck(vehicle)) {
            return FireKind.NONE;
        }

        ConcurrentHashMap<Integer, VehicleFireState> map = clientSide ? CLIENT_FIRE_STATE : SERVER_FIRE_STATE;
        AtomicInteger counter = clientSide ? CLIENT_POLL_COUNTER : SERVER_POLL_COUNTER;
        long now = System.currentTimeMillis();
        maybePrune(map, counter, now);

        int vehicleId = vehicle.getId();
        VehicleFireState state = map.computeIfAbsent(vehicleId, k -> new VehicleFireState(now));
        int tickCount = vehicle.tickCount;

        int seatIdx = resolveSeatIndex(h, vehicle, gunnerOrNull);
        int weaponIdx = seatIdx >= 0 ? readWeaponIndex(h, vehicle, seatIdx) : 0;
        String trackKey = seatIdx + "|" + weaponIdx;

        boolean needVehicleCheck;
        boolean needSeatCheck;
        synchronized (state) {
            state.lastSeenMs = now;
            needVehicleCheck = (state.lastVehicleTickCount != tickCount);
            GunTrack existing = seatIdx >= 0 ? state.gunTracks.get(trackKey) : null;
            needSeatCheck = (seatIdx >= 0) && (existing == null || existing.lastTickCount != tickCount);
        }
        if (!needVehicleCheck && !needSeatCheck) {
            return FireKind.NONE;
        }

        // Read needed telemetry outside the lock, then advance all relevant baselines atomically.
        float laserScale = 0.0f;
        Float laserScaleO = null;
        float laserLength = 0.0f;
        float cannonRecoil = 0.0f;
        if (needVehicleCheck) {
            laserScale = readLaserScale(h, vehicle);
            laserScaleO = readLaserScaleO(h, vehicle);
            laserLength = readLaserLength(h, vehicle);
            cannonRecoil = readCannonRecoil(h, vehicle);
        }

        int curShootTimer = 0;
        int curAmmo = -1;
        float curHeat = -1.0f;
        if (needSeatCheck) {
            Object gunData = readGunData(h, vehicle, gunnerOrNull, seatIdx, weaponIdx);
            curShootTimer = readShootTimer(gunData);
            curAmmo = readAmmoCount(h, vehicle, gunnerOrNull, seatIdx, gunData);
            curHeat = readWeaponHeat(h, vehicle, gunnerOrNull, seatIdx, gunData);
        }

        boolean laserFired = false;
        boolean cannonFired = false;
        boolean mgFired = false;

        synchronized (state) {
            state.lastSeenMs = now;

            // Vehicle-wide signals (laser & cannon recoil): evaluate at most once per vehicle tickCount.
            if (needVehicleCheck && state.lastVehicleTickCount != tickCount) {
                boolean wasInit = state.vehicleInitialized;
                if (laserScaleO != null && laserScale > 0.001f && laserScale > laserScaleO + 0.001f) {
                    laserFired = true;
                } else if (wasInit) {
                    if (laserScale > 0.001f && laserScale > state.lastLaserScale + 0.001f) {
                        laserFired = true;
                    } else if (laserLength > 0.01f && state.lastLaserLength <= 0.01f) {
                        laserFired = true;
                    }
                }
                if (wasInit && cannonRecoil > 0.01f && cannonRecoil > state.lastCannonRecoil + 0.01f) {
                    cannonFired = true;
                }

                state.lastLaserScale = laserScale;
                state.lastLaserLength = laserLength;
                state.lastCannonRecoil = cannonRecoil;
                state.vehicleInitialized = true;
                state.lastVehicleTickCount = tickCount;
            }

            // Per-seat/weapon signals (shootTimer, ammo decrement, heat increase) keyed by vehicleId|seat|weaponIdx.
            if (needSeatCheck) {
                GunTrack track = state.gunTracks.get(trackKey);
                if (track == null) {
                    if (state.gunTracks.size() >= MAX_TRACKS_PER_VEHICLE) {
                        state.gunTracks.clear();
                    }
                    track = new GunTrack();
                    state.gunTracks.put(trackKey, track);
                }

                if (track.lastTickCount != tickCount) {
                    boolean wasInit = track.initialized;
                    if (wasInit) {
                        boolean shootTimerRising = curShootTimer > 0
                                && (curShootTimer > track.lastShootTimer
                                || (curShootTimer >= 5 && track.lastShootTimer >= 5));
                        boolean ammoDecremented = curAmmo >= 0
                                && track.lastAmmo >= 0
                                && curAmmo < track.lastAmmo;
                        boolean heatIncreased = curHeat >= 0.0f
                                && track.lastHeat >= 0.0f
                                && curHeat > track.lastHeat + 0.01f;
                        if (shootTimerRising || ammoDecremented || heatIncreased) {
                            mgFired = true;
                        }
                    }
                    track.lastShootTimer = curShootTimer;
                    track.lastAmmo = curAmmo;
                    track.lastHeat = curHeat;
                    track.initialized = true;
                    track.lastTickCount = tickCount;
                }
            }
        }

        if (laserFired) {
            return FireKind.LASER;
        }
        if (cannonFired) {
            return FireKind.CANNON;
        }
        if (mgFired) {
            return classifyGunDataFire(vehicle, gunnerOrNull);
        }
        return FireKind.NONE;
    }

    private static FireKind classifyGunDataFire(Entity vehicle, Entity gunnerOrNull) {
        String label = activeWeaponLabel(vehicle, gunnerOrNull);
        if (!label.isEmpty()) {
            String low = label.toLowerCase(Locale.ROOT);
            if (NoiseModel.isLaserOrdnanceEntity(low)
                    || low.contains("laser")
                    || low.contains("beam")
                    || low.contains("plasma")
                    || low.contains("waveforce")) {
                return FireKind.LASER;
            }
            if (NoiseModel.isHeavyOrdnanceEntity(low) || isHeavyWeaponLabel(low)) {
                return FireKind.CANNON;
            }
            return FireKind.MG_OR_AUTO;
        }
        String path = entityPath(Worlds.entityTypeId(vehicle.getType()));
        if ("laser_tower".equals(path) || "waveforce_tower".equals(path) || "prism_tank".equals(path)) {
            return FireKind.LASER;
        }
        if ("mortar".equals(path)
                || "tow".equals(path)
                || "type_63".equals(path)
                || "mk_42".equals(path)
                || "mle_1934".equals(path)
                || "bl_132".equals(path)
                || "plz_05".equals(path)
                || "fh_77bw".equals(path)
                || "annihilator".equals(path)) {
            return FireKind.CANNON;
        }
        return FireKind.MG_OR_AUTO;
    }

    private static boolean isHeavyWeaponLabel(String low) {
        if (low.contains("missile")
                || low.contains("atgm")
                || low.contains("agm")
                || low.contains("kh_39")
                || low.contains("kh39")
                || low.contains("bomb")
                || low.contains("mk_82")
                || low.contains("mk_84")
                || low.contains("sc_250")
                || low.contains("sc_50")
                || low.contains("mortar")
                || low.contains("rocket")
                || low.contains("howitzer")
                || low.contains("artillery")
                || low.contains("grapeshot")
                || low.contains("swarm_drone")
                || low.contains("105mm")
                || low.contains("120mm")
                || low.contains("125mm")
                || low.contains("152mm")
                || low.contains("155mm")
                || "tow".equals(low)
                || low.startsWith("tow_")
                || low.endsWith("_tow")
                || low.contains("_tow_")) {
            return true;
        }
        if (low.contains("cannon")) {
            return !low.contains("autocannon")
                    && !low.contains("auto_cannon")
                    && !low.contains("small_cannon")
                    && !low.contains("20mm")
                    && !low.contains("25mm")
                    && !low.contains("30mm")
                    && !low.contains("35mm")
                    && !low.contains("rotary")
                    && !low.contains("vulcan")
                    && !low.contains("gau");
        }
        return false;
    }

    /**
     * Best-effort active weapon name or ID for {@code gun.<id>.range} overrides, returning {@code ""}
     * when unavailable.
     */
    public static String activeWeaponLabel(Entity vehicle, Entity gunnerOrNull) {
        if (vehicle == null) {
            return "";
        }
        VehicleHandles h = handlesFor(vehicle);
        if (!h.isSbw) {
            return "";
        }
        int seatIdx = resolveSeatIndex(h, vehicle, gunnerOrNull);
        if (seatIdx < 0) {
            return "";
        }
        int weaponIdx = readWeaponIndex(h, vehicle, seatIdx);

        Object gunData = readGunData(h, vehicle, gunnerOrNull, seatIdx, weaponIdx);
        if (gunData != null) {
            GunDataHandles gh = gunDataHandlesFor(gunData);
            String id = cleanLabel(readGunDataString(gunData, gh.idField, gh.idGetter));
            if (!id.isEmpty()) {
                return id;
            }
            String name = cleanLabel(readGunDataString(gunData, gh.nameField, gh.nameGetter));
            if (!name.isEmpty()) {
                return name;
            }
            Object stackObj = readFieldOrGetter(gunData, gh.stackField, gh.stackGetter);
            if (stackObj instanceof ItemStack) {
                ItemStack stack = (ItemStack) stackObj;
                if (!stack.isEmpty()) {
                    String itemId = cleanLabel(Worlds.itemId(stack));
                    if (!itemId.isEmpty()) {
                        return itemId;
                    }
                }
            }
        }

        if (h.getWeaponNameInt != null) {
            String name = cleanLabel(readStringValue(invokeQuietly(h.getWeaponNameInt, vehicle, seatIdx)));
            if (!name.isEmpty()) {
                return name;
            }
        }
        if (h.getSelectedWeaponInt != null) {
            Object weapon = invokeQuietly(h.getSelectedWeaponInt, vehicle, seatIdx);
            if (weapon != null) {
                WeaponObjectHandles wh = WEAPON_OBJ_HANDLES.computeIfAbsent(
                        weapon.getClass(), WeaponObjectHandles::inspect);
                String name = cleanLabel(readStringValue(readFieldOrGetter(weapon, wh.nameField, wh.nameGetter)));
                if (!name.isEmpty()) {
                    return name;
                }
            }
        }
        return "";
    }

    // ---- Internal state & pruning ----

    private static void maybePrune(
            ConcurrentHashMap<Integer, VehicleFireState> map,
            AtomicInteger counter,
            long now) {
        int ticks = counter.incrementAndGet();
        if ((ticks & 0xFF) != 0 && map.size() <= MAX_TRACKED_VEHICLES) {
            return;
        }
        Iterator<Map.Entry<Integer, VehicleFireState>> it = map.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, VehicleFireState> entry = it.next();
            if (now - entry.getValue().lastSeenMs > STALE_STATE_MS) {
                it.remove();
            }
        }
        if (map.size() > MAX_TRACKED_VEHICLES) {
            map.clear();
        }
    }

    private static final class VehicleFireState {
        volatile long lastSeenMs;
        boolean vehicleInitialized;
        int lastVehicleTickCount = Integer.MIN_VALUE;
        float lastLaserScale;
        float lastLaserLength;
        float lastCannonRecoil;
        final Map<String, GunTrack> gunTracks = new HashMap<>(4);

        VehicleFireState(long now) {
            this.lastSeenMs = now;
        }
    }

    private static final class GunTrack {
        boolean initialized;
        int lastTickCount = Integer.MIN_VALUE;
        int lastShootTimer;
        int lastAmmo = -1;
        float lastHeat = -1.0f;
    }

    // ---- Telemetry readers ----

    private static int resolveSeatIndex(VehicleHandles h, Entity vehicle, Entity gunnerOrNull) {
        if (gunnerOrNull == null) {
            return 0;
        }
        if (h.getSeatIndexEntity != null) {
            return readSeatIndex(h, vehicle, gunnerOrNull);
        }
        return 0;
    }

    private static int readSeatIndex(VehicleHandles h, Entity vehicle, Entity passenger) {
        if (passenger == null || h.getSeatIndexEntity == null) {
            return -1;
        }
        Object res = invokeQuietly(h.getSeatIndexEntity, vehicle, passenger);
        return res instanceof Number ? ((Number) res).intValue() : -1;
    }

    private static int readWeaponIndex(VehicleHandles h, Entity vehicle, int seatIdx) {
        if (seatIdx < 0 || h.getWeaponIndexInt == null) {
            return 0;
        }
        Object res = invokeQuietly(h.getWeaponIndexInt, vehicle, seatIdx);
        return res instanceof Number ? ((Number) res).intValue() : 0;
    }

    private static float readLaserScale(VehicleHandles h, Entity vehicle) {
        if (h.getLaserScale != null) {
            Float v = toFiniteFloat(invokeQuietly(h.getLaserScale, vehicle));
            if (v != null) {
                return v;
            }
        }
        if (h.laserScaleAccessor != null) {
            Float v = toFiniteFloat(readEntityData(vehicle, h.laserScaleAccessor));
            if (v != null) {
                return v;
            }
        }
        return 0.0f;
    }

    private static Float readLaserScaleO(VehicleHandles h, Entity vehicle) {
        if (h.getLaserScaleO == null) {
            return null;
        }
        return toFiniteFloat(invokeQuietly(h.getLaserScaleO, vehicle));
    }

    private static float readLaserLength(VehicleHandles h, Entity vehicle) {
        float maxLen = 0.0f;
        if (h.laserLengthAccessor != null) {
            Float v = toFiniteFloat(readEntityData(vehicle, h.laserLengthAccessor));
            if (v != null && v > maxLen) {
                maxLen = v;
            }
        }
        if (h.laserMiddleLengthAccessor != null) {
            Float v = toFiniteFloat(readEntityData(vehicle, h.laserMiddleLengthAccessor));
            if (v != null && v > maxLen) {
                maxLen = v;
            }
        }
        return maxLen;
    }

    private static float readCannonRecoil(VehicleHandles h, Entity vehicle) {
        if (h.getCannonRecoilTime != null) {
            Float v = toFiniteFloat(invokeQuietly(h.getCannonRecoilTime, vehicle));
            if (v != null) {
                return v;
            }
        }
        if (h.cannonRecoilAccessor != null) {
            Float v = toFiniteFloat(readEntityData(vehicle, h.cannonRecoilAccessor));
            if (v != null) {
                return v;
            }
        }
        return 0.0f;
    }

    private static Object readGunData(
            VehicleHandles h,
            Entity vehicle,
            Entity gunnerOrNull,
            int seatIdx,
            int weaponIdx) {
        if (gunnerOrNull != null) {
            if (h.getGunDataEntity != null) {
                return invokeQuietly(h.getGunDataEntity, vehicle, gunnerOrNull);
            }
            if (gunnerOrNull instanceof LivingEntity && h.getGunDataLiving != null) {
                return invokeQuietly(h.getGunDataLiving, vehicle, gunnerOrNull);
            }
            if (seatIdx < 0) {
                return null;
            }
        }
        int safeSeat = Math.max(0, seatIdx);
        if (h.getGunDataInt != null) {
            Object gd = invokeQuietly(h.getGunDataInt, vehicle, safeSeat);
            if (gd != null) {
                return gd;
            }
        }
        if (h.getGunDataIntInt != null) {
            return invokeQuietly(h.getGunDataIntInt, vehicle, safeSeat, Math.max(0, weaponIdx));
        }
        return null;
    }

    private static int readShootTimer(Object gunData) {
        if (gunData == null) {
            return 0;
        }
        GunDataHandles gh = gunDataHandlesFor(gunData);
        Object val = readFieldOrGetter(gunData, gh.shootTimerField, gh.shootTimerGetter);
        return readIntValue(val, 0);
    }

    private static int readAmmoCount(
            VehicleHandles h,
            Entity vehicle,
            Entity gunnerOrNull,
            int seatIdx,
            Object gunData) {
        if (gunnerOrNull instanceof LivingEntity && h.getAmmoCountLiving != null) {
            Object res = invokeQuietly(h.getAmmoCountLiving, vehicle, gunnerOrNull);
            if (res instanceof Number) {
                return ((Number) res).intValue();
            }
        }
        if (gunnerOrNull != null && h.getAmmoCountEntity != null) {
            Object res = invokeQuietly(h.getAmmoCountEntity, vehicle, gunnerOrNull);
            if (res instanceof Number) {
                return ((Number) res).intValue();
            }
        }
        if (seatIdx >= 0 && h.getAmmoCountInt != null) {
            Object res = invokeQuietly(h.getAmmoCountInt, vehicle, seatIdx);
            if (res instanceof Number) {
                return ((Number) res).intValue();
            }
        }
        if (gunData != null) {
            GunDataHandles gh = gunDataHandlesFor(gunData);
            Object val = readFieldOrGetter(gunData, gh.ammoField, gh.ammoGetter);
            return readIntValue(val, -1);
        }
        return -1;
    }

    private static float readWeaponHeat(
            VehicleHandles h,
            Entity vehicle,
            Entity gunnerOrNull,
            int seatIdx,
            Object gunData) {
        if (gunnerOrNull instanceof LivingEntity && h.getWeaponHeatLiving != null) {
            Float v = toFiniteFloat(invokeQuietly(h.getWeaponHeatLiving, vehicle, gunnerOrNull));
            if (v != null) {
                return v;
            }
        }
        if (gunnerOrNull != null && h.getWeaponHeatEntity != null) {
            Float v = toFiniteFloat(invokeQuietly(h.getWeaponHeatEntity, vehicle, gunnerOrNull));
            if (v != null) {
                return v;
            }
        }
        if (seatIdx >= 0 && h.getWeaponHeatInt != null) {
            Float v = toFiniteFloat(invokeQuietly(h.getWeaponHeatInt, vehicle, seatIdx));
            if (v != null) {
                return v;
            }
        }
        if (gunData != null) {
            GunDataHandles gh = gunDataHandlesFor(gunData);
            Object val = readFieldOrGetter(gunData, gh.heatField, gh.heatGetter);
            return readFloatValue(val, -1.0f);
        }
        return -1.0f;
    }

    // ---- Reflection handles & helpers ----

    private static VehicleHandles handlesFor(Entity entity) {
        return HANDLES.computeIfAbsent(entity.getClass(), VehicleHandles::inspect);
    }

    private static GunDataHandles gunDataHandlesFor(Object gunData) {
        return GUN_DATA_HANDLES.computeIfAbsent(gunData.getClass(), GunDataHandles::inspect);
    }

    private static final class VehicleHandles {
        final boolean isSbw;
        final boolean isAutoAimableOrArtilleryType;

        final Method isWreck;
        final EntityDataAccessor<?> isWreckAccessor;
        final Method getVehicleType;
        final Method engineRunning;
        final Method getPower;
        final EntityDataAccessor<?> powerAccessor;
        final Method getSynchedPropellerRot;
        final EntityDataAccessor<?> propellerRotAccessor;
        final Method getDeltaRot;
        final EntityDataAccessor<?> deltaRotAccessor;
        final Method hornWorking;
        final EntityDataAccessor<?> hornVolumeAccessor;

        final Method hidePassengerEntity;
        final Method hidePassengerInt;
        final Method isEnclosedEntity;
        final Method isEnclosedInt;
        final Method getSeatIndexEntity;
        final Method getWeaponIndexInt;

        final Method getLaserScale;
        final Method getLaserScaleO;
        final EntityDataAccessor<?> laserScaleAccessor;
        final EntityDataAccessor<?> laserLengthAccessor;
        final EntityDataAccessor<?> laserMiddleLengthAccessor;
        final Method getCannonRecoilTime;
        final EntityDataAccessor<?> cannonRecoilAccessor;

        final Method getGunDataEntity;
        final Method getGunDataLiving;
        final Method getGunDataInt;
        final Method getGunDataIntInt;
        final Method getAmmoCountLiving;
        final Method getAmmoCountEntity;
        final Method getAmmoCountInt;
        final Method getWeaponHeatLiving;
        final Method getWeaponHeatEntity;
        final Method getWeaponHeatInt;

        final Method getWeaponNameInt;
        final Method getSelectedWeaponInt;

        final Method getOwner;
        final Method getOwnerUuid;
        final EntityDataAccessor<?> ownerUuidAccessor;

        private VehicleHandles(boolean isSbw) {
            this.isSbw = isSbw;
            this.isAutoAimableOrArtilleryType = false;
            this.isWreck = null;
            this.isWreckAccessor = null;
            this.getVehicleType = null;
            this.engineRunning = null;
            this.getPower = null;
            this.powerAccessor = null;
            this.getSynchedPropellerRot = null;
            this.propellerRotAccessor = null;
            this.getDeltaRot = null;
            this.deltaRotAccessor = null;
            this.hornWorking = null;
            this.hornVolumeAccessor = null;
            this.hidePassengerEntity = null;
            this.hidePassengerInt = null;
            this.isEnclosedEntity = null;
            this.isEnclosedInt = null;
            this.getSeatIndexEntity = null;
            this.getWeaponIndexInt = null;
            this.getLaserScale = null;
            this.getLaserScaleO = null;
            this.laserScaleAccessor = null;
            this.laserLengthAccessor = null;
            this.laserMiddleLengthAccessor = null;
            this.getCannonRecoilTime = null;
            this.cannonRecoilAccessor = null;
            this.getGunDataEntity = null;
            this.getGunDataLiving = null;
            this.getGunDataInt = null;
            this.getGunDataIntInt = null;
            this.getAmmoCountLiving = null;
            this.getAmmoCountEntity = null;
            this.getAmmoCountInt = null;
            this.getWeaponHeatLiving = null;
            this.getWeaponHeatEntity = null;
            this.getWeaponHeatInt = null;
            this.getWeaponNameInt = null;
            this.getSelectedWeaponInt = null;
            this.getOwner = null;
            this.getOwnerUuid = null;
            this.ownerUuidAccessor = null;
        }

        private VehicleHandles(Class<?> cls, boolean isAutoAimableOrArtilleryType) {
            this.isSbw = true;
            this.isAutoAimableOrArtilleryType = isAutoAimableOrArtilleryType;

            this.isWreck = findMethod(cls, "isWreck");
            this.isWreckAccessor = findDataAccessor(cls, "IS_WRECK");
            this.getVehicleType = findMethod(cls, "getVehicleType");
            this.engineRunning = findMethod(cls, "engineRunning");
            this.getPower = findMethod(cls, "getPower");
            this.powerAccessor = findDataAccessor(cls, "POWER");
            this.getSynchedPropellerRot = findMethod(cls, "getSynchedPropellerRot");
            this.propellerRotAccessor = findFirstDataAccessor(cls, "SYNCHED_PROPELLER_ROT", "PROPELLER_ROT");
            this.getDeltaRot = findMethod(cls, "getDeltaRot");
            this.deltaRotAccessor = findDataAccessor(cls, "DELTA_ROT");
            this.hornWorking = findMethod(cls, "hornWorking");
            this.hornVolumeAccessor = findDataAccessor(cls, "HORN_VOLUME");

            this.hidePassengerEntity = findMethod(cls, "hidePassenger", Entity.class);
            this.hidePassengerInt = findMethod(cls, "hidePassenger", int.class);
            this.isEnclosedEntity = findMethod(cls, "isEnclosed", Entity.class);
            this.isEnclosedInt = findMethod(cls, "isEnclosed", int.class);
            this.getSeatIndexEntity = findMethod(cls, "getSeatIndex", Entity.class);
            this.getWeaponIndexInt = findMethod(cls, "getWeaponIndex", int.class);

            this.getLaserScale = findMethod(cls, "getLaserScale");
            this.getLaserScaleO = findMethod(cls, "getLaserScaleO");
            this.laserScaleAccessor = findDataAccessor(cls, "LASER_SCALE");
            this.laserLengthAccessor = findDataAccessor(cls, "LASER_LENGTH");
            this.laserMiddleLengthAccessor = findDataAccessor(cls, "LASER_MIDDLE_LENGTH");
            this.getCannonRecoilTime = findMethod(cls, "getCannonRecoilTime");
            this.cannonRecoilAccessor = findDataAccessor(cls, "CANNON_RECOIL_TIME");

            this.getGunDataEntity = findMethod(cls, "getGunData", Entity.class);
            this.getGunDataLiving = findMethod(cls, "getGunData", LivingEntity.class);
            this.getGunDataInt = findMethod(cls, "getGunData", int.class);
            this.getGunDataIntInt = findMethod(cls, "getGunData", int.class, int.class);

            this.getAmmoCountLiving = findMethod(cls, "getAmmoCount", LivingEntity.class);
            this.getAmmoCountEntity = findMethod(cls, "getAmmoCount", Entity.class);
            this.getAmmoCountInt = findMethod(cls, "getAmmoCount", int.class);

            this.getWeaponHeatLiving = findMethod(cls, "getWeaponHeat", LivingEntity.class);
            this.getWeaponHeatEntity = findMethod(cls, "getWeaponHeat", Entity.class);
            this.getWeaponHeatInt = findMethod(cls, "getWeaponHeat", int.class);

            this.getWeaponNameInt = findMethod(cls, "getWeaponName", int.class);
            this.getSelectedWeaponInt = findMethod(cls, "getSelectedWeapon", int.class);

            this.getOwner = findFirstMethodReturning(cls, Entity.class,
                    "getOwner", "m_269323_", "m_21806_", "method_24921", "method_35057", "func_70902_q");
            this.getOwnerUuid = findFirstMethod(cls,
                    "getOwnerUUID", "getOwnerUuid", "m_21805_", "method_6139", "func_184753_b");
            this.ownerUuidAccessor = findDataAccessor(cls, "OWNER_UUID");
        }

        static VehicleHandles inspect(Class<?> cls) {
            boolean sbw = false;
            boolean turretOrArty = false;
            for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
                String fullName = c.getName();
                if (VEHICLE_ENTITY_CLASS.equals(fullName)) {
                    sbw = true;
                }
                if (!turretOrArty && isTurretOrArtilleryTypeName(c.getSimpleName())) {
                    turretOrArty = true;
                }
                if (!turretOrArty && hasTurretOrArtilleryInterface(c)) {
                    turretOrArty = true;
                }
            }
            if (!sbw) {
                return NON_SBW;
            }
            return new VehicleHandles(cls, turretOrArty);
        }

        private static boolean isTurretOrArtilleryTypeName(String simpleName) {
            return "AutoAimableEntity".equals(simpleName)
                    || "ArtilleryEntity".equals(simpleName)
                    || "AutoAimable".equals(simpleName)
                    || "CannonEntity".equals(simpleName);
        }

        private static boolean hasTurretOrArtilleryInterface(Class<?> cls) {
            for (Class<?> iface : cls.getInterfaces()) {
                if (matchesTurretOrArtilleryInterface(iface)) {
                    return true;
                }
            }
            return false;
        }

        private static boolean matchesTurretOrArtilleryInterface(Class<?> iface) {
            if (isTurretOrArtilleryTypeName(iface.getSimpleName())) {
                return true;
            }
            for (Class<?> parent : iface.getInterfaces()) {
                if (matchesTurretOrArtilleryInterface(parent)) {
                    return true;
                }
            }
            return false;
        }
    }

    private static final class GunDataHandles {
        final Field shootTimerField;
        final Method shootTimerGetter;
        final Field ammoField;
        final Method ammoGetter;
        final Field heatField;
        final Method heatGetter;
        final Field idField;
        final Method idGetter;
        final Field nameField;
        final Method nameGetter;
        final Field stackField;
        final Method stackGetter;

        private GunDataHandles(Class<?> cls) {
            this.shootTimerField = findInstanceField(cls, "shootTimer");
            this.shootTimerGetter = findFirstMethod(cls, "getShootTimer", "shootTimer");
            this.ammoField = findInstanceField(cls, "ammo");
            this.ammoGetter = findFirstMethod(cls, "getAmmo", "ammo");
            this.heatField = findInstanceField(cls, "heat");
            this.heatGetter = findFirstMethod(cls, "getHeat", "heat");
            this.idField = findInstanceField(cls, "id");
            this.idGetter = findFirstMethod(cls, "getId", "id");
            this.nameField = findFirstInstanceField(cls, "name", "weaponName");
            this.nameGetter = findFirstMethod(cls, "getWeaponName", "getName", "name");
            this.stackField = findInstanceField(cls, "stack");
            this.stackGetter = findFirstMethod(cls, "getStack", "stack");
        }

        static GunDataHandles inspect(Class<?> cls) {
            return new GunDataHandles(cls);
        }
    }

    private static final class WeaponObjectHandles {
        final Field nameField;
        final Method nameGetter;

        private WeaponObjectHandles(Class<?> cls) {
            this.nameField = findFirstInstanceField(cls, "name", "id");
            this.nameGetter = findFirstMethod(cls, "getName", "getId", "name");
        }

        static WeaponObjectHandles inspect(Class<?> cls) {
            return new WeaponObjectHandles(cls);
        }
    }

    private static Object invokeQuietly(Method method, Object target, Object... args) {
        if (method == null || target == null) {
            return null;
        }
        try {
            return method.invoke(target, args);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object readFieldOrGetter(Object target, Field field, Method getter) {
        if (target == null) {
            return null;
        }
        if (getter != null) {
            Object v = invokeQuietly(getter, target);
            if (v != null) {
                return v;
            }
        }
        if (field != null) {
            try {
                return field.get(target);
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static String readGunDataString(Object gunData, Field field, Method getter) {
        return readStringValue(readFieldOrGetter(gunData, field, getter));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object readEntityData(Entity entity, EntityDataAccessor accessor) {
        if (entity == null || accessor == null) {
            return null;
        }
        try {
            SynchedEntityData data = entity.getEntityData();
            return data != null ? data.get(accessor) : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static int readIntValue(Object obj, int fallback) {
        if (obj == null) {
            return fallback;
        }
        if (obj instanceof Number) {
            return ((Number) obj).intValue();
        }
        Object inner = invokeValueGet(obj);
        return inner instanceof Number ? ((Number) inner).intValue() : fallback;
    }

    private static float readFloatValue(Object obj, float fallback) {
        if (obj == null) {
            return fallback;
        }
        Float direct = toFiniteFloat(obj);
        if (direct != null) {
            return direct;
        }
        Float inner = toFiniteFloat(invokeValueGet(obj));
        return inner != null ? inner : fallback;
    }

    private static String readStringValue(Object obj) {
        if (obj == null) {
            return "";
        }
        if (obj instanceof String) {
            return (String) obj;
        }
        if (obj instanceof Component) {
            try {
                String text = ((Component) obj).getString();
                return text != null ? text : "";
            } catch (Throwable ignored) {
                return "";
            }
        }
        Object inner = invokeValueGet(obj);
        if (inner instanceof String) {
            return (String) inner;
        }
        if (inner instanceof Component) {
            try {
                String text = ((Component) inner).getString();
                return text != null ? text : "";
            } catch (Throwable ignored) {
                return "";
            }
        }
        return obj.toString();
    }

    private static Object invokeValueGet(Object wrapper) {
        if (wrapper == null) {
            return null;
        }
        Method get = VALUE_GET_METHODS.computeIfAbsent(
                wrapper.getClass(),
                cls -> Optional.ofNullable(findMethod(cls, "get"))
        ).orElse(null);
        return get != null ? invokeQuietly(get, wrapper) : null;
    }

    private static Float toFiniteFloat(Object obj) {
        if (!(obj instanceof Number)) {
            return null;
        }
        float v = ((Number) obj).floatValue();
        return (Float.isNaN(v) || Float.isInfinite(v)) ? null : v;
    }

    private static String entityPath(String entityTypeId) {
        if (entityTypeId == null || entityTypeId.isEmpty()) {
            return "";
        }
        String lower = entityTypeId.toLowerCase(Locale.ROOT);
        int colon = lower.indexOf(':');
        return colon >= 0 ? lower.substring(colon + 1) : lower;
    }

    private static String cleanLabel(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if ("null".equals(lower) || "empty".equals(lower) || "minecraft:air".equals(lower)) {
            return "";
        }
        return trimmed;
    }

    private static double clamp(double value, double min, double max) {
        if (Double.isNaN(value) || value < min) {
            return min;
        }
        if (Double.isInfinite(value) || value > max) {
            return max;
        }
        return value;
    }

    private static UUID unwrapUuid(Object obj) {
        if (obj instanceof UUID) {
            return (UUID) obj;
        }
        if (obj instanceof Optional<?>) {
            Object inner = ((Optional<?>) obj).orElse(null);
            if (inner instanceof UUID) {
                return (UUID) inner;
            }
        }
        return null;
    }

    private static Method findFirstMethodReturning(Class<?> cls, Class<?> returnType, String... names) {
        for (String name : names) {
            Method m = findMethod(cls, name);
            if (m != null && returnType.isAssignableFrom(m.getReturnType())) {
                return m;
            }
        }
        return null;
    }

    private static Method findFirstMethod(Class<?> cls, String... names) {
        for (String name : names) {
            Method m = findMethod(cls, name);
            if (m != null) {
                return m;
            }
        }
        return null;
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

    private static Field findFirstInstanceField(Class<?> cls, String... names) {
        for (String name : names) {
            Field f = findInstanceField(cls, name);
            if (f != null) {
                return f;
            }
        }
        return null;
    }

    private static Field findInstanceField(Class<?> cls, String name) {
        if (cls == null) {
            return null;
        }
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                if (Modifier.isStatic(f.getModifiers())) {
                    continue;
                }
                ensureAccessible(f);
                return f;
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static EntityDataAccessor<?> findFirstDataAccessor(Class<?> cls, String... names) {
        for (String name : names) {
            EntityDataAccessor<?> acc = findDataAccessor(cls, name);
            if (acc != null) {
                return acc;
            }
        }
        return null;
    }

    private static EntityDataAccessor<?> findDataAccessor(Class<?> cls, String name) {
        if (cls == null) {
            return null;
        }
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                if (!Modifier.isStatic(f.getModifiers())
                        || !EntityDataAccessor.class.isAssignableFrom(f.getType())) {
                    continue;
                }
                ensureAccessible(f);
                Object val = f.get(null);
                if (val instanceof EntityDataAccessor<?>) {
                    return (EntityDataAccessor<?>) val;
                }
            } catch (Throwable ignored) {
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

    private static void ensureAccessible(Field f) {
        if (f == null) {
            return;
        }
        if (!Modifier.isPublic(f.getModifiers()) || !Modifier.isPublic(f.getDeclaringClass().getModifiers())) {
            try {
                f.setAccessible(true);
            } catch (Throwable ignored) {
            }
        }
    }
}
