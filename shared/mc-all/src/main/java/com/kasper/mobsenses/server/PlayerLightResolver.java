package com.kasper.mobsenses.server;

import com.kasper.mobsenses.ServerSettings;
import com.kasper.mobsenses.SightModel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Unified server/client player light resolver bridging modded flashlight runtime states
 * ({@code gunflashlight}, {@code flashlightmod}, {@code taczopenlights}), Curios slots
 * ({@link CuriosBridge}), headlamps, and vanilla/modded held light sources.
 *
 * <p>Never scans general player inventory — only main hand, offhand, helmet (headlamps only),
 * and active non-cosmetic Curios slots — and forces {@link ActiveLight#NONE} inside opaque
 * armored vehicle cabins ({@link SbwVehicleCompat#isOpaqueArmoredSeat}).
 */
public final class PlayerLightResolver {

    private static final String KEERDM_FLASHLIGHT_CLASS = "com.keerdm.flashlightmod.item.FlashlightItem";
    private static final String KEERDM_CONFIG_CLASS = "com.keerdm.flashlightmod.config.FlashlightConfig";

    private static final double DEFAULT_GENERIC_BEAM_RANGE = 18.0;
    private static final double DEFAULT_GENERIC_BEAM_ANGLE = 25.0;
    private static final double DEFAULT_GUNFLASHLIGHT_ANGLE = 14.0;
    private static final double DEFAULT_KEERDM_BEAM_RANGE = 24.0;
    private static final double DEFAULT_KEERDM_BEAM_ANGLE = 25.0;
    private static final double DEFAULT_OPENLIGHTS_BEAM_RANGE = 24.0;
    private static final double DEFAULT_OPENLIGHTS_BEAM_ANGLE = 22.0;

    private static final ConcurrentHashMap<Class<?>, Boolean> KEERDM_ITEM_CLASSES = new ConcurrentHashMap<>();

    /** Immutable resolved player light emission and directional beam parameters. */
    public static final class ActiveLight {
        public static final ActiveLight NONE = new ActiveLight(0, false, 0.0, 0.0);

        private final int heldLight;
        private final boolean hasBeam;
        private final double beamRange;
        private final double beamHalfAngleDeg;

        public ActiveLight(int heldLight, boolean hasBeam, double beamRange, double beamHalfAngleDeg) {
            this.heldLight = Math.max(0, Math.min(15, heldLight));
            if (hasBeam
                    && Double.isFinite(beamRange) && beamRange > 0.0
                    && Double.isFinite(beamHalfAngleDeg) && beamHalfAngleDeg > 0.0) {
                this.hasBeam = true;
                this.beamRange = beamRange;
                this.beamHalfAngleDeg = beamHalfAngleDeg;
            } else {
                this.hasBeam = false;
                this.beamRange = 0.0;
                this.beamHalfAngleDeg = 0.0;
            }
        }

        public int heldLight() {
            return heldLight;
        }

        public boolean hasBeam() {
            return hasBeam;
        }

        public double beamRange() {
            return beamRange;
        }

        public double beamHalfAngleDeg() {
            return beamHalfAngleDeg;
        }
    }

    private PlayerLightResolver() {
    }

    /**
     * Resolves {@code player}'s active held/equipped light level ({@code 0..15}) and strongest
     * visible directional flashlight beam. Safe on both {@link ServerPlayer} and client players.
     */
    public static ActiveLight resolve(Player player, ServerSettings cfg) {
        if (player == null || (cfg != null && !cfg.heldLightEnabled())) {
            return ActiveLight.NONE;
        }
        if (SbwVehicleCompat.isOpaqueArmoredSeat(player.getVehicle(), player)) {
            return ActiveLight.NONE;
        }

        int bestLight = 0;
        boolean bestHasBeam = false;
        double bestRange = 0.0;
        double bestAngle = 0.0;

        boolean serverSide = player instanceof ServerPlayer;
        ItemStack mainHand = player.getMainHandItem();
        ItemStack offHand = player.getOffhandItem();
        List<ItemStack> curios = CuriosBridge.equippedCurios(player);

        // (a) [TaCZ Addon] Gun Flashlight runtime bridge (Weak / Strong / Strobe; IR & OFF -> 0)
        ActiveLight gunFlash = serverSide
                ? GunFlashlightServer.resolve((ServerPlayer) player)
                : GunFlashlightClient.resolve();
        if (gunFlash.heldLight() > bestLight) {
            bestLight = gunFlash.heldLight();
        }
        if (gunFlash.hasBeam() && isStrongerBeam(gunFlash.beamRange(), gunFlash.beamHalfAngleDeg(),
                bestHasBeam, bestRange, bestAngle)) {
            bestHasBeam = true;
            bestRange = gunFlash.beamRange();
            bestAngle = gunFlash.beamHalfAngleDeg();
        }

        // (b) Flashier Flashlights (keerdm) in main hand, offhand, or active Curios slots
        ActiveLight keerdm = resolveKeerdmFlashlights(mainHand, offHand, curios);
        if (keerdm.heldLight() > bestLight) {
            bestLight = keerdm.heldLight();
        }
        if (keerdm.hasBeam() && isStrongerBeam(keerdm.beamRange(), keerdm.beamHalfAngleDeg(),
                bestHasBeam, bestRange, bestAngle)) {
            bestHasBeam = true;
            bestRange = keerdm.beamRange();
            bestAngle = keerdm.beamHalfAngleDeg();
        }

        // (c) TACZ Open Lights (main-hand tacz:modern_kinetic_gun with flashlight-like AttachmentLASER)
        String mainId = ServerHearing.itemId(mainHand);
        String mainTag = mainId.isEmpty() ? "" : ServerHearing.itemTagSummary(mainHand);
        if (isTaczOpenLightActive(player, serverSide, mainId, mainTag)) {
            if (15 > bestLight) {
                bestLight = 15;
            }
            if (isStrongerBeam(DEFAULT_OPENLIGHTS_BEAM_RANGE, DEFAULT_OPENLIGHTS_BEAM_ANGLE,
                    bestHasBeam, bestRange, bestAngle)) {
                bestHasBeam = true;
                bestRange = DEFAULT_OPENLIGHTS_BEAM_RANGE;
                bestAngle = DEFAULT_OPENLIGHTS_BEAM_ANGLE;
            }
        }

        // (d) Equipped stack scan: main hand, offhand, helmet (headlamps only), and active Curios
        ActiveLight mainLight = evalStack(mainHand, mainId, mainTag, false);
        if (mainLight.heldLight() > bestLight) {
            bestLight = mainLight.heldLight();
        }
        if (mainLight.hasBeam() && isStrongerBeam(mainLight.beamRange(), mainLight.beamHalfAngleDeg(),
                bestHasBeam, bestRange, bestAngle)) {
            bestHasBeam = true;
            bestRange = mainLight.beamRange();
            bestAngle = mainLight.beamHalfAngleDeg();
        }

        ActiveLight offLight = evalStack(offHand, null, null, false);
        if (offLight.heldLight() > bestLight) {
            bestLight = offLight.heldLight();
        }
        if (offLight.hasBeam() && isStrongerBeam(offLight.beamRange(), offLight.beamHalfAngleDeg(),
                bestHasBeam, bestRange, bestAngle)) {
            bestHasBeam = true;
            bestRange = offLight.beamRange();
            bestAngle = offLight.beamHalfAngleDeg();
        }

        ItemStack head = player.getItemBySlot(EquipmentSlot.HEAD);
        ActiveLight headLight = evalStack(head, null, null, true);
        if (headLight.heldLight() > bestLight) {
            bestLight = headLight.heldLight();
        }
        if (headLight.hasBeam() && isStrongerBeam(headLight.beamRange(), headLight.beamHalfAngleDeg(),
                bestHasBeam, bestRange, bestAngle)) {
            bestHasBeam = true;
            bestRange = headLight.beamRange();
            bestAngle = headLight.beamHalfAngleDeg();
        }

        for (int i = 0; i < curios.size(); i++) {
            ActiveLight curioLight = evalStack(curios.get(i), null, null, false);
            if (curioLight.heldLight() > bestLight) {
                bestLight = curioLight.heldLight();
            }
            if (curioLight.hasBeam() && isStrongerBeam(curioLight.beamRange(), curioLight.beamHalfAngleDeg(),
                    bestHasBeam, bestRange, bestAngle)) {
                bestHasBeam = true;
                bestRange = curioLight.beamRange();
                bestAngle = curioLight.beamHalfAngleDeg();
            }
        }

        if (bestLight <= 0 && !bestHasBeam) {
            return ActiveLight.NONE;
        }
        return new ActiveLight(bestLight, bestHasBeam, bestRange, bestAngle);
    }

    private static ActiveLight evalStack(ItemStack stack, String precomputedId, String precomputedTag, boolean headlampOnly) {
        if (stack == null || stack.isEmpty()) {
            return ActiveLight.NONE;
        }
        // Keerdm Flashier Flashlights is evaluated authoritatively in bridge (b) with config battery rules.
        if (isKeerdmFlashlight(stack)) {
            return ActiveLight.NONE;
        }
        String id = precomputedId != null ? precomputedId : ServerHearing.itemId(stack);
        if (id.isEmpty()) {
            return ActiveLight.NONE;
        }
        boolean isHeadlamp = SightModel.isHeadlampItem(id);
        if (headlampOnly && !isHeadlamp) {
            return ActiveLight.NONE;
        }
        String tag = precomputedTag != null ? precomputedTag : ServerHearing.itemTagSummary(stack);
        int light = SightModel.heldItemLight(id, tag);
        if (light <= 0) {
            return ActiveLight.NONE;
        }
        boolean beam = SightModel.isFlashlightItem(id) || isHeadlamp;
        return beam
                ? new ActiveLight(light, true, DEFAULT_GENERIC_BEAM_RANGE, DEFAULT_GENERIC_BEAM_ANGLE)
                : new ActiveLight(light, false, 0.0, 0.0);
    }

    private static boolean isStrongerBeam(
            double candRange, double candAngle,
            boolean bestHasBeam, double bestRange, double bestAngle) {
        if (!bestHasBeam) {
            return true;
        }
        if (candRange > bestRange + 1.0e-6) {
            return true;
        }
        return Math.abs(candRange - bestRange) <= 1.0e-6 && candAngle > bestAngle;
    }

    // ---- (a) [TaCZ Addon] Gun Flashlight ----

    private static ActiveLight mapGunFlashlightMode(int mode, double angleDeg) {
        double angle = (Double.isFinite(angleDeg) && angleDeg > 0.0)
                ? clamp(angleDeg, 2.0, 60.0)
                : DEFAULT_GUNFLASHLIGHT_ANGLE;
        if (mode == 0) {
            return new ActiveLight(10, true, 14.4, angle);
        }
        if (mode == 1 || mode == 2) {
            return new ActiveLight(15, true, 24.0, angle);
        }
        // mode == 3 (IR) or -1 (OFF) -> invisible to mobs
        return ActiveLight.NONE;
    }

    private static final class GunFlashlightServer {
        private static final Method MODE_OF;
        private static final Method ANGLE_OF;

        static {
            Method modeOf = null;
            Method angleOf = null;
            try {
                Class<?> cls = Class.forName("com.gunflashlight.ServerEvents");
                modeOf = findDeclaredMethod(cls, "modeOf", ServerPlayer.class);
                angleOf = findDeclaredMethod(cls, "angleOf", ServerPlayer.class);
            } catch (Throwable ignored) {
            }
            MODE_OF = modeOf;
            ANGLE_OF = angleOf;
        }

        static ActiveLight resolve(ServerPlayer player) {
            if (MODE_OF == null || player == null) {
                return ActiveLight.NONE;
            }
            try {
                Object modeObj = MODE_OF.invoke(null, player);
                if (!(modeObj instanceof Number)) {
                    return ActiveLight.NONE;
                }
                int mode = ((Number) modeObj).intValue();
                if (mode < 0 || mode == 3) {
                    return ActiveLight.NONE;
                }
                double angle = DEFAULT_GUNFLASHLIGHT_ANGLE;
                if (ANGLE_OF != null) {
                    Object angleObj = ANGLE_OF.invoke(null, player);
                    if (angleObj instanceof Number) {
                        angle = ((Number) angleObj).doubleValue();
                    }
                }
                return mapGunFlashlightMode(mode, angle);
            } catch (Throwable ignored) {
                return ActiveLight.NONE;
            }
        }
    }

    private static final class GunFlashlightClient {
        private static final Field INSTANCE_FIELD;
        private static final Field LIT_FIELD;
        private static final Field SCOPED_FIELD;
        private static final Field ANGLE_FIELD;
        private static final Method EFF_MODE_METHOD;

        static {
            Field instanceField = null;
            Field litField = null;
            Field scopedField = null;
            Field angleField = null;
            Method effModeMethod = null;
            try {
                Class<?> cls = Class.forName("com.gunflashlight.ClientEvents");
                instanceField = findDeclaredField(cls, "INSTANCE");
                litField = findDeclaredField(cls, "lit");
                scopedField = findDeclaredField(cls, "scoped");
                angleField = findDeclaredField(cls, "angle");
                effModeMethod = findDeclaredMethod(cls, "effMode");
            } catch (Throwable ignored) {
            }
            INSTANCE_FIELD = instanceField;
            LIT_FIELD = litField;
            SCOPED_FIELD = scopedField;
            ANGLE_FIELD = angleField;
            EFF_MODE_METHOD = effModeMethod;
        }

        static ActiveLight resolve() {
            if (INSTANCE_FIELD == null || LIT_FIELD == null || EFF_MODE_METHOD == null) {
                return ActiveLight.NONE;
            }
            try {
                Object inst = INSTANCE_FIELD.get(null);
                if (inst == null) {
                    return ActiveLight.NONE;
                }
                boolean lit = LIT_FIELD.getBoolean(inst);
                boolean scoped = SCOPED_FIELD != null && SCOPED_FIELD.getBoolean(inst);
                if (!lit || scoped) {
                    return ActiveLight.NONE;
                }
                Object modeObj = EFF_MODE_METHOD.invoke(inst);
                if (!(modeObj instanceof Number)) {
                    return ActiveLight.NONE;
                }
                int mode = ((Number) modeObj).intValue();
                if (mode < 0 || mode == 3) {
                    return ActiveLight.NONE;
                }
                double angle = DEFAULT_GUNFLASHLIGHT_ANGLE;
                if (ANGLE_FIELD != null) {
                    Object angleObj = ANGLE_FIELD.get(inst);
                    if (angleObj instanceof Number) {
                        angle = ((Number) angleObj).doubleValue();
                    }
                }
                return mapGunFlashlightMode(mode, angle);
            } catch (Throwable ignored) {
                return ActiveLight.NONE;
            }
        }
    }

    // ---- (b) Flashier Flashlights (keerdm) ----

    private static boolean isKeerdmFlashlight(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        Class<?> itemCls = stack.getItem().getClass();
        Boolean cached = KEERDM_ITEM_CLASSES.get(itemCls);
        if (cached != null) {
            return cached.booleanValue();
        }
        boolean match = false;
        for (Class<?> c = itemCls; c != null && c != Object.class; c = c.getSuperclass()) {
            if (KEERDM_FLASHLIGHT_CLASS.equals(c.getName())) {
                match = true;
                break;
            }
        }
        KEERDM_ITEM_CLASSES.put(itemCls, Boolean.valueOf(match));
        return match;
    }

    private static ActiveLight resolveKeerdmFlashlights(
            ItemStack mainHand, ItemStack offHand, List<ItemStack> curios) {
        if (isKeerdmFlashlightActive(mainHand) || isKeerdmFlashlightActive(offHand)) {
            return KeerdmBridge.activeLight();
        }
        for (int i = 0; i < curios.size(); i++) {
            if (isKeerdmFlashlightActive(curios.get(i))) {
                return KeerdmBridge.activeLight();
            }
        }
        return ActiveLight.NONE;
    }

    private static boolean isKeerdmFlashlightActive(ItemStack stack) {
        if (!isKeerdmFlashlight(stack)) {
            return false;
        }
        String tag = ServerHearing.itemTagSummary(stack);
        boolean isOn = KeerdmBridge.isFlashlightOn(stack, tag);
        if (!isOn) {
            return false;
        }
        if (!KeerdmBridge.requireBattery()) {
            return true;
        }
        return hasChargedKeerdmBattery(tag);
    }

    private static boolean hasChargedKeerdmBattery(String tagSummary) {
        if (tagSummary == null || tagSummary.isEmpty()) {
            return false;
        }
        String low = tagSummary.toLowerCase(Locale.ROOT);
        String slot = extractCompound(low, "batteryslot");
        if (slot == null) {
            return false;
        }
        String trimmed = slot.trim();
        if (trimmed.isEmpty()
                || trimmed.contains("\"minecraft:air\"")
                || trimmed.contains("\"air\"")) {
            return false;
        }
        Double count = parseNumber(trimmed, "count");
        if (count != null && count.doubleValue() <= 0.0) {
            return false;
        }
        // Fresh battery with no BatteryEnergy key has full energy (10000 FE).
        Double energy = parseNumber(trimmed, "batteryenergy");
        return energy == null || energy.doubleValue() > 0.0;
    }

    private static final class KeerdmBridge {
        private static final Method IS_FLASHLIGHT_ON;
        private static final boolean IS_FLASHLIGHT_ON_STATIC;
        private static final Field REQUIRE_BATTERY_FIELD;
        private static final Field BEAM_RANGE_FIELD;
        private static final Field CONE_HALF_ANGLE_FIELD;
        private static final Method CONFIG_GET_METHOD;

        static {
            Method isOn = null;
            boolean isOnStatic = false;
            Field reqBat = null;
            Field beamRange = null;
            Field halfAngle = null;
            Method cfgGet = null;
            try {
                Class<?> itemCls = Class.forName(KEERDM_FLASHLIGHT_CLASS);
                isOn = findDeclaredMethod(itemCls, "isFlashlightOn", ItemStack.class);
                if (isOn != null) {
                    isOnStatic = Modifier.isStatic(isOn.getModifiers());
                }
            } catch (Throwable ignored) {
            }
            try {
                Class<?> cfgCls = Class.forName(KEERDM_CONFIG_CLASS);
                reqBat = findDeclaredField(cfgCls, "REQUIRE_BATTERY_TO_FUNCTION");
                beamRange = findDeclaredField(cfgCls, "BEAM_RANGE");
                halfAngle = findDeclaredField(cfgCls, "CONE_HALF_ANGLE_DEG");
                Field sample = reqBat != null ? reqBat : (beamRange != null ? beamRange : halfAngle);
                if (sample != null && !sample.getType().isPrimitive()) {
                    cfgGet = findMethodPublicOrDeclared(sample.getType(), "get");
                }
            } catch (Throwable ignored) {
            }
            IS_FLASHLIGHT_ON = isOn;
            IS_FLASHLIGHT_ON_STATIC = isOnStatic;
            REQUIRE_BATTERY_FIELD = reqBat;
            BEAM_RANGE_FIELD = beamRange;
            CONE_HALF_ANGLE_FIELD = halfAngle;
            CONFIG_GET_METHOD = cfgGet;
        }

        static boolean isFlashlightOn(ItemStack stack, String tag) {
            if (IS_FLASHLIGHT_ON != null) {
                try {
                    Object res = IS_FLASHLIGHT_ON_STATIC
                            ? IS_FLASHLIGHT_ON.invoke(null, stack)
                            : IS_FLASHLIGHT_ON.invoke(stack.getItem(), stack);
                    if (res instanceof Boolean) {
                        return ((Boolean) res).booleanValue();
                    }
                } catch (Throwable ignored) {
                }
            }
            return SightModel.heldItemLight("flashlightmod:flashlight", tag) > 0;
        }

        static boolean requireBattery() {
            Object val = readConfigField(REQUIRE_BATTERY_FIELD);
            return val instanceof Boolean ? ((Boolean) val).booleanValue() : true;
        }

        static ActiveLight activeLight() {
            double range = readConfigDouble(BEAM_RANGE_FIELD, DEFAULT_KEERDM_BEAM_RANGE);
            double angle = readConfigDouble(CONE_HALF_ANGLE_FIELD, DEFAULT_KEERDM_BEAM_ANGLE);
            return new ActiveLight(15, true, clamp(range, 4.0, 48.0), clamp(angle, 5.0, 60.0));
        }

        private static double readConfigDouble(Field field, double fallback) {
            Object val = readConfigField(field);
            if (val instanceof Number) {
                double d = ((Number) val).doubleValue();
                if (Double.isFinite(d) && d > 0.0) {
                    return d;
                }
            }
            return fallback;
        }

        private static Object readConfigField(Field field) {
            if (field == null) {
                return null;
            }
            try {
                Object raw = field.get(null);
                if (raw == null || raw instanceof Boolean || raw instanceof Number) {
                    return raw;
                }
                Method get = (CONFIG_GET_METHOD != null && CONFIG_GET_METHOD.getDeclaringClass().isInstance(raw))
                        ? CONFIG_GET_METHOD
                        : findMethodPublicOrDeclared(raw.getClass(), "get");
                return get != null ? get.invoke(raw) : null;
            } catch (Throwable ignored) {
                return null;
            }
        }
    }

    // ---- (c) TACZ Open Lights ----

    private static boolean isTaczOpenLightActive(
            Player player, boolean serverSide, String mainId, String mainTag) {
        if (!"tacz:modern_kinetic_gun".equalsIgnoreCase(mainId)
                || !hasFlashlightLaserAttachment(mainTag)) {
            return false;
        }
        UUID uuid = player.getUUID();
        return serverSide
                ? TaczOpenLightsServer.isEnabled(uuid)
                : TaczOpenLightsClient.isEnabled(uuid);
    }

    private static boolean hasFlashlightLaserAttachment(String tagSummary) {
        if (tagSummary == null || tagSummary.isEmpty()) {
            return false;
        }
        String low = tagSummary.toLowerCase(Locale.ROOT);
        String laser = extractCompound(low, "attachmentlaser");
        if (laser == null) {
            return false;
        }
        String trimmed = laser.trim();
        if (trimmed.isEmpty() || trimmed.contains("\"minecraft:air\"")) {
            return false;
        }
        Double count = parseNumber(trimmed, "count");
        if (count != null && count.doubleValue() <= 0.0) {
            return false;
        }
        return trimmed.contains("peq")
                || trimmed.contains("flashlight")
                || trimmed.contains("nightstick")
                || trimmed.contains("lopro")
                || trimmed.contains("light")
                || trimmed.contains("torch");
    }

    private static final class TaczOpenLightsServer {
        private static final Field SERVER_STATES_FIELD;
        private static final Method IS_ENABLED_METHOD;

        static {
            Field statesField = null;
            Method isEnabled = null;
            try {
                Class<?> netCls = Class.forName("com.cappleapple.taczflashierflashlights.network.FlashlightNetwork");
                statesField = findDeclaredField(netCls, "SERVER_STATES");
                if (statesField != null) {
                    isEnabled = findMethodPublicOrDeclared(statesField.getType(), "isEnabled", UUID.class);
                }
            } catch (Throwable ignored) {
            }
            SERVER_STATES_FIELD = statesField;
            IS_ENABLED_METHOD = isEnabled;
        }

        static boolean isEnabled(UUID uuid) {
            if (SERVER_STATES_FIELD == null || uuid == null) {
                return false;
            }
            try {
                Object states = SERVER_STATES_FIELD.get(null);
                if (states == null) {
                    return false;
                }
                Method m = IS_ENABLED_METHOD != null
                        ? IS_ENABLED_METHOD
                        : findMethodPublicOrDeclared(states.getClass(), "isEnabled", UUID.class);
                return m != null && Boolean.TRUE.equals(m.invoke(states, uuid));
            } catch (Throwable ignored) {
                return false;
            }
        }
    }

    private static final class TaczOpenLightsClient {
        private static final Method IS_ENABLED_METHOD;
        private static final boolean IS_ENABLED_STATIC;
        private static final Field INSTANCE_FIELD;

        static {
            Method isEnabled = null;
            boolean isStatic = false;
            Field instField = null;
            try {
                Class<?> cls = Class.forName("com.cappleapple.taczflashierflashlights.client.WeaponLightManager");
                isEnabled = findMethodPublicOrDeclared(cls, "isEnabled", UUID.class);
                if (isEnabled != null) {
                    isStatic = Modifier.isStatic(isEnabled.getModifiers());
                    if (!isStatic) {
                        instField = findDeclaredField(cls, "INSTANCE");
                    }
                }
            } catch (Throwable ignored) {
            }
            IS_ENABLED_METHOD = isEnabled;
            IS_ENABLED_STATIC = isStatic;
            INSTANCE_FIELD = instField;
        }

        static boolean isEnabled(UUID uuid) {
            if (IS_ENABLED_METHOD == null || uuid == null) {
                return false;
            }
            try {
                if (IS_ENABLED_STATIC) {
                    return Boolean.TRUE.equals(IS_ENABLED_METHOD.invoke(null, uuid));
                }
                if (INSTANCE_FIELD == null) {
                    return false;
                }
                Object inst = INSTANCE_FIELD.get(null);
                return inst != null && Boolean.TRUE.equals(IS_ENABLED_METHOD.invoke(inst, uuid));
            } catch (Throwable ignored) {
                return false;
            }
        }
    }

    // ---- Tag & reflection helpers ----

    private static String extractCompound(String lowTag, String lowerKey) {
        int from = 0;
        while (true) {
            int idx = lowTag.indexOf(lowerKey, from);
            if (idx < 0) {
                return null;
            }
            int valStart = findTagValueStart(lowTag, idx, lowerKey.length());
            if (valStart >= 0 && valStart < lowTag.length() && lowTag.charAt(valStart) == '{') {
                int depth = 0;
                boolean inQuote = false;
                char quoteChar = 0;
                for (int i = valStart; i < lowTag.length(); i++) {
                    char c = lowTag.charAt(i);
                    if (inQuote) {
                        if (c == '\\' && i + 1 < lowTag.length()) {
                            i++;
                        } else if (c == quoteChar) {
                            inQuote = false;
                        }
                    } else if (c == '"' || c == '\'') {
                        inQuote = true;
                        quoteChar = c;
                    } else if (c == '{') {
                        depth++;
                    } else if (c == '}') {
                        depth--;
                        if (depth == 0) {
                            return lowTag.substring(valStart + 1, i);
                        }
                    }
                }
                return lowTag.substring(valStart + 1);
            }
            from = idx + 1;
        }
    }

    private static Double parseNumber(String lowTag, String lowerKey) {
        int from = 0;
        while (true) {
            int idx = lowTag.indexOf(lowerKey, from);
            if (idx < 0) {
                return null;
            }
            int valStart = findTagValueStart(lowTag, idx, lowerKey.length());
            if (valStart >= 0) {
                int i = valStart;
                int len = lowTag.length();
                if (i < len && (lowTag.charAt(i) == '-' || lowTag.charAt(i) == '+')) {
                    i++;
                }
                boolean digit = false;
                boolean dot = false;
                while (i < len) {
                    char c = lowTag.charAt(i);
                    if (c >= '0' && c <= '9') {
                        digit = true;
                        i++;
                    } else if (c == '.' && !dot) {
                        dot = true;
                        i++;
                    } else {
                        break;
                    }
                }
                if (digit) {
                    try {
                        double v = Double.parseDouble(lowTag.substring(valStart, i));
                        if (Double.isFinite(v)) {
                            return Double.valueOf(v);
                        }
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
            from = idx + 1;
        }
    }

    private static int findTagValueStart(String low, int keyIdx, int keyLen) {
        int len = low.length();
        int left = keyIdx - 1;
        boolean quoted = false;
        char quoteChar = 0;
        if (left >= 0 && (low.charAt(left) == '"' || low.charAt(left) == '\'')) {
            quoted = true;
            quoteChar = low.charAt(left);
            left--;
        }
        if (left >= 0) {
            char lc = low.charAt(left);
            if ((lc >= 'a' && lc <= 'z') || (lc >= '0' && lc <= '9') || lc == '_') {
                return -1;
            }
        }
        int i = keyIdx + keyLen;
        if (quoted) {
            if (i >= len || low.charAt(i) != quoteChar) {
                return -1;
            }
            i++;
        } else if (i < len) {
            char rc = low.charAt(i);
            if ((rc >= 'a' && rc <= 'z') || (rc >= '0' && rc <= '9') || rc == '_') {
                return -1;
            }
        }
        while (i < len && low.charAt(i) == ' ') {
            i++;
        }
        if (i >= len) {
            return -1;
        }
        char sep = low.charAt(i);
        if (sep == ':') {
            i++;
        } else if (sep == '=') {
            i++;
            if (i < len && low.charAt(i) == '>') {
                i++;
            }
        } else {
            return -1;
        }
        while (i < len && low.charAt(i) == ' ') {
            i++;
        }
        return i < len ? i : -1;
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

    private static Method findDeclaredMethod(Class<?> cls, String name, Class<?>... params) {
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

    private static Method findMethodPublicOrDeclared(Class<?> cls, String name, Class<?>... params) {
        if (cls == null) {
            return null;
        }
        try {
            Method m = cls.getMethod(name, params);
            ensureAccessible(m);
            return m;
        } catch (Throwable ignored) {
        }
        return findDeclaredMethod(cls, name, params);
    }

    private static Field findDeclaredField(Class<?> cls, String name) {
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                ensureAccessible(f);
                return f;
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static void ensureAccessible(Method m) {
        if (m != null && (!Modifier.isPublic(m.getModifiers()) || !Modifier.isPublic(m.getDeclaringClass().getModifiers()))) {
            try {
                m.setAccessible(true);
            } catch (Throwable ignored) {
            }
        }
    }

    private static void ensureAccessible(Field f) {
        if (f != null && (!Modifier.isPublic(f.getModifiers()) || !Modifier.isPublic(f.getDeclaringClass().getModifiers()))) {
            try {
                f.setAccessible(true);
            } catch (Throwable ignored) {
            }
        }
    }
}
