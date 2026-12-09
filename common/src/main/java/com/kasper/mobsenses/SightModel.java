package com.kasper.mobsenses;

import java.util.Locale;

/**
 * Models how light and posture affect how far mobs can see a player:
 * <ul>
 *   <li>Holding a torch, lantern, flashlight, headlamp, or other active light source in the main hand,
 *       off-hand, helmet, or Curios slot lights the player up and extends the distance from which mobs
 *       notice them.</li>
 *   <li>Shining a directional flashlight or headlamp beam in darkness exposes mobs inside the cone.</li>
 *   <li>Standing or sneaking in darkness shrinks the distance from which mobs can spot the player.</li>
 * </ul>
 */
public final class SightModel {

    /** Baseline mob sight range in blocks in full daylight. */
    public static final double DEFAULT_SIGHT_RANGE = 16.0;

    /** Minimum visibility multiplier in pitch darkness while sneaking. */
    public static final double MIN_VISIBILITY_FACTOR = 0.20;

    /** Maximum visibility multiplier when holding a bright light source while sprinting. */
    public static final double MAX_VISIBILITY_FACTOR = 3.75;

    /** Ambient light visibility floor in pitch darkness before posture scaling. */
    private static final double DARK_AMBIENT_FLOOR = 0.35;

    private static final String[] PRIMARY_ON_KEYS = {
            "ison", "is_on", "active", "enabled", "lit", "on"
    };

    private static final String[] ENERGY_KEYS = {
            "batteryenergy", "energy", "battery", "charge", "power", "fuel", "gunflashlight_battery"
    };

    private SightModel() {
    }

    /**
     * Estimates the light level ({@code 0..15}) emitted by a held item from its identifier
     * (e.g. {@code "minecraft:torch"}, {@code "minecraft:lantern"}, {@code "minecraft:soul_torch"}).
     */
    public static int heldItemLight(String itemId) {
        return heldItemLight(itemId, null);
    }

    /**
     * Estimates the light level ({@code 0..15}) emitted by a held or equipped item from its identifier
     * and serialized SNBT or MC 1.20.5+ {@code DataComponentMap} string summary.
     * <p>
     * Non-light parts and explicitly OFF/dead/empty/broken variants are rejected before generic
     * {@code "torch"}/{@code "lantern"} rules, and toggleable flashlights/headlamps are evaluated
     * conservatively so unpowered or switched-off flashlights always return {@code 0}.
     */
    public static int heldItemLight(String itemId, String tagSummary) {
        if (itemId == null || itemId.isEmpty()) {
            return 0;
        }
        String full = itemId.trim().toLowerCase(Locale.ROOT);
        String name = NoiseModel.normalizeEvent(full);
        if (name.isEmpty() || "air".equals(name)) {
            return 0;
        }
        if (isExcludedNonLightName(name)) {
            return 0;
        }

        // Known toggleable flashlight mods (SNBT + MC 1.20.5+ DataComponentMap syntax)
        if ("flashlightmod:flashlight".equals(full)) {
            return evaluateFlashlightModTag(tagSummary);
        }
        if ("powered_flashlight:flashlight".equals(full)) {
            return evaluatePoweredFlashlightTag(tagSummary);
        }
        if ("flashlights:flashlight".equals(full)) {
            Boolean isOn = parseTagBoolean(tagSummary, "is_on");
            return Boolean.TRUE.equals(isOn) ? 15 : 0;
        }

        // Known item-swap ON IDs (TCT Flashlight, Another Flashlight Mod, etc.)
        if ("flashlight:flashlight".equals(full) || "flashlight:headlamp_helmet".equals(full)) {
            return 15;
        }
        boolean flashlight = isFlashlightName(name);
        boolean headlamp = isHeadlampName(name);
        if (flashlight || headlamp) {
            if (name.endsWith("_on") || name.contains("_on_")) {
                return 15;
            }
            return evaluateGenericFlashlightTag(tagSummary);
        }

        if (name.contains("soul_torch") || name.contains("soul_lantern") || name.contains("crying_obsidian")) {
            return 10;
        }
        if (name.contains("redstone_torch") || name.contains("glow_ink") || name.contains("magma_block")
                || name.contains("enchanting_table") || name.contains("ender_chest") || name.contains("glow_lichen")) {
            return 7;
        }
        if (name.contains("lantern") || name.contains("glowstone") || name.contains("shroomlight")
                || name.contains("froglight") || name.contains("jack_o_lantern") || name.contains("beacon")
                || name.contains("lava_bucket") || name.contains("conduit")) {
            return 15;
        }
        if (name.contains("torch") || name.contains("end_rod") || name.contains("glow_berries")
                || name.contains("campfire")) {
            return 14;
        }
        if (name.contains("candle") || name.contains("amethyst_cluster") || name.contains("amethyst_bud")
                || name.contains("sculk_catalyst")
                || name.contains("spectral_arrow") || name.contains("blaze_rod") || name.contains("blaze_powder")) {
            return 5;
        }
        return 0;
    }

    /**
     * Whether {@code itemId} identifies a handheld/mounted directional flashlight item (excluding
     * batteries, bulbs, lenses, casings, goggles, and headlamps).
     */
    public static boolean isFlashlightItem(String itemId) {
        if (itemId == null || itemId.isEmpty()) {
            return false;
        }
        String name = NoiseModel.normalizeEvent(itemId);
        if (name.isEmpty() || isNonLightPartName(name) || isHeadlampName(name)) {
            return false;
        }
        return isFlashlightName(name);
    }

    /**
     * Whether {@code itemId} identifies a wearable headlamp or lighted mining helmet (excluding
     * night-vision goggles, batteries, bulbs, lenses, casings, and ordinary armor helmets).
     */
    public static boolean isHeadlampItem(String itemId) {
        if (itemId == null || itemId.isEmpty()) {
            return false;
        }
        String name = NoiseModel.normalizeEvent(itemId);
        if (name.isEmpty() || isNonLightPartName(name)) {
            return false;
        }
        return isHeadlampName(name);
    }

    /**
     * Checks whether a 3D target point {@code (tx, ty, tz)} falls within a directional light beam
     * originating at {@code (ox, oy, oz)} pointing along {@code (dx, dy, dz)} up to {@code range}
     * blocks with cone half-angle {@code halfAngleDeg} degrees.
     */
    public static boolean isInLightBeam(
            double ox, double oy, double oz,
            double dx, double dy, double dz,
            double tx, double ty, double tz,
            double range, double halfAngleDeg) {
        if (!Double.isFinite(ox) || !Double.isFinite(oy) || !Double.isFinite(oz)
                || !Double.isFinite(dx) || !Double.isFinite(dy) || !Double.isFinite(dz)
                || !Double.isFinite(tx) || !Double.isFinite(ty) || !Double.isFinite(tz)
                || !Double.isFinite(range) || !Double.isFinite(halfAngleDeg)
                || !(range > 0.0) || !(halfAngleDeg > 0.0)) {
            return false;
        }
        double vx = tx - ox;
        double vy = ty - oy;
        double vz = tz - oz;
        double distSq = vx * vx + vy * vy + vz * vz;
        if (distSq > range * range) {
            return false;
        }
        if (distSq < 1.0e-12) {
            return true;
        }
        double dirLenSq = dx * dx + dy * dy + dz * dz;
        if (!(dirLenSq > 1.0e-12)) {
            return false;
        }
        if (halfAngleDeg >= 180.0) {
            return true;
        }
        double dot = (vx * dx + vy * dy + vz * dz) / Math.sqrt(distSq * dirLenSq);
        double cosHalf = Math.cos(Math.toRadians(halfAngleDeg));
        return dot >= (cosHalf - 1.0e-9);
    }

    /**
     * Contrast effectiveness multiplier ({@code 0.0..1.0}) for a directional flashlight beam at a
     * mob's ambient light level ({@code 0..15}): {@code 1.0} in darkness ({@code <= 5}), linear taper
     * from {@code 1.0} down to {@code 0.35} across {@code 6..11}, and {@code 0.0} in bright daylight
     * or well-lit rooms ({@code >= 12}).
     */
    public static double beamContrastFactor(int ambientLight) {
        if (ambientLight >= 12) {
            return 0.0;
        }
        if (ambientLight <= 5) {
            return 1.0;
        }
        return 1.0 - ((ambientLight - 5) / 6.0) * 0.65;
    }

    private static boolean isNonLightPartName(String name) {
        return name.contains("battery")
                || name.contains("bulb")
                || name.contains("lens")
                || name.contains("casing")
                || name.contains("goggles");
    }

    private static boolean isExcludedNonLightName(String name) {
        return isNonLightPartName(name)
                || name.contains("_off")
                || name.contains("dead")
                || name.contains("empty")
                || name.contains("broken")
                || name.contains("torchflower")
                || (name.contains("unlit") && !name.contains("sunlit"))
                || name.contains("extinguished");
    }

    private static boolean isFlashlightName(String name) {
        return name.contains("flashlight")
                || name.contains("flash_light")
                || name.contains("torchlight")
                || name.contains("torch_light")
                || name.contains("tactical_light")
                || name.contains("shake_light")
                || name.contains("pocket_light")
                || name.contains("hand_lamp")
                || name.contains("spotlight")
                || name.contains("searchlight");
    }

    private static boolean isHeadlampName(String name) {
        return name.contains("headlamp")
                || name.contains("head_lamp")
                || name.contains("headlight")
                || name.contains("head_light")
                || name.contains("miner_helmet")
                || name.contains("mining_helmet");
    }

    /**
     * Evaluates {@code flashlightmod:flashlight} for both keerdm's Flashier Flashlights
     * ({@code IsOn} + {@code BatterySlot}/{@code BatteryEnergy} where missing {@code BatteryEnergy}
     * means full energy) and Shen79's Immersive Flashlights ({@code enabled}, no battery).
     */
    private static int evaluateFlashlightModTag(String tagSummary) {
        if (tagSummary == null || tagSummary.isEmpty()) {
            return 0;
        }
        Boolean isOn = parseTagBoolean(tagSummary, "ison");
        if (isOn != null) {
            if (!isOn.booleanValue()) {
                return 0;
            }
            String low = tagSummary.toLowerCase(Locale.ROOT);
            String slotContent = extractCompoundValue(low, "batteryslot");
            if (slotContent != null) {
                String trimmed = slotContent.trim();
                if (trimmed.isEmpty()
                        || trimmed.contains("\"minecraft:air\"")
                        || trimmed.contains("\"air\"")) {
                    return 0;
                }
                Double count = parseTagNumber(trimmed, "count");
                if (count != null && count.doubleValue() <= 0.0) {
                    return 0;
                }
                Double batteryEnergy = parseTagNumber(trimmed, "batteryenergy");
                if (batteryEnergy != null && batteryEnergy.doubleValue() <= 0.0) {
                    return 0;
                }
                return 15;
            }
            Double topEnergy = parseTagNumber(low, "batteryenergy");
            if (topEnergy != null && topEnergy.doubleValue() <= 0.0) {
                return 0;
            }
            return 15;
        }
        Boolean enabled = parseTagBoolean(tagSummary, "enabled");
        return Boolean.TRUE.equals(enabled) ? 15 : 0;
    }

    /**
     * Evaluates {@code powered_flashlight:flashlight}: requires {@code active == true} and
     * {@code energy > 0}.
     */
    private static int evaluatePoweredFlashlightTag(String tagSummary) {
        if (tagSummary == null || tagSummary.isEmpty()) {
            return 0;
        }
        Boolean active = parseTagBoolean(tagSummary, "active");
        if (!Boolean.TRUE.equals(active)) {
            return 0;
        }
        Double energy = parseTagNumber(tagSummary.toLowerCase(Locale.ROOT), "energy");
        return (energy != null && energy.doubleValue() > 0.0) ? 15 : 0;
    }

    /**
     * Conservative generic flashlight/headlamp fallback: requires an explicit ON boolean flag and
     * no explicitly zero/depleted energy field; returns {@code 0} when no explicit ON state is found.
     */
    private static int evaluateGenericFlashlightTag(String tagSummary) {
        if (tagSummary == null || tagSummary.isEmpty()) {
            return 0;
        }
        boolean foundPrimaryTrue = false;
        for (int i = 0; i < PRIMARY_ON_KEYS.length; i++) {
            Boolean b = parseTagBoolean(tagSummary, PRIMARY_ON_KEYS[i]);
            if (Boolean.FALSE.equals(b)) {
                return 0;
            }
            if (Boolean.TRUE.equals(b)) {
                foundPrimaryTrue = true;
            }
        }
        if (!foundPrimaryTrue) {
            Boolean powered = parseTagBoolean(tagSummary, "powered");
            if (!Boolean.TRUE.equals(powered)) {
                return 0;
            }
        }
        String low = tagSummary.toLowerCase(Locale.ROOT);
        for (int i = 0; i < ENERGY_KEYS.length; i++) {
            Double energy = parseTagNumber(low, ENERGY_KEYS[i]);
            if (energy != null && energy.doubleValue() <= 0.0) {
                return 0;
            }
        }
        return 15;
    }

    private static Boolean parseTagBoolean(String tag, String lowerKey) {
        if (tag == null || tag.isEmpty()) {
            return null;
        }
        String low = tag.toLowerCase(Locale.ROOT);
        int from = 0;
        while (true) {
            int idx = low.indexOf(lowerKey, from);
            if (idx < 0) {
                return null;
            }
            int valStart = findValueStart(low, idx, lowerKey.length());
            if (valStart >= 0) {
                Boolean parsed = readBooleanToken(low, valStart);
                if (parsed != null) {
                    return parsed;
                }
            }
            from = idx + 1;
        }
    }

    private static Double parseTagNumber(String lowTag, String lowerKey) {
        if (lowTag == null || lowTag.isEmpty()) {
            return null;
        }
        int from = 0;
        while (true) {
            int idx = lowTag.indexOf(lowerKey, from);
            if (idx < 0) {
                return null;
            }
            int valStart = findValueStart(lowTag, idx, lowerKey.length());
            if (valStart >= 0) {
                Double parsed = readNumberToken(lowTag, valStart);
                if (parsed != null) {
                    return parsed;
                }
            }
            from = idx + 1;
        }
    }

    private static String extractCompoundValue(String lowTag, String lowerKey) {
        if (lowTag == null || lowTag.isEmpty()) {
            return null;
        }
        int from = 0;
        while (true) {
            int idx = lowTag.indexOf(lowerKey, from);
            if (idx < 0) {
                return null;
            }
            int valStart = findValueStart(lowTag, idx, lowerKey.length());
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

    private static int findValueStart(String low, int keyIdx, int keyLen) {
        int len = low.length();
        boolean quoted = false;
        char quoteChar = 0;
        boolean namespacedKey = false;
        int leftIdx = keyIdx - 1;
        if (leftIdx >= 0 && (low.charAt(leftIdx) == '"' || low.charAt(leftIdx) == '\'')) {
            quoted = true;
            quoteChar = low.charAt(leftIdx);
            leftIdx--;
        }
        if (leftIdx >= 0) {
            char left = low.charAt(leftIdx);
            if (isKeyIdentChar(left)) {
                return -1;
            }
            if (left == ':') {
                if (quoted) {
                    return -1;
                }
                namespacedKey = true;
                int ns = leftIdx - 1;
                while (ns >= 0 && (isKeyIdentChar(low.charAt(ns)) || low.charAt(ns) == '-' || low.charAt(ns) == '.')) {
                    ns--;
                }
                if (ns >= 0 && (low.charAt(ns) == '"' || low.charAt(ns) == '\'')) {
                    int beforeQuote = ns - 1;
                    if (beforeQuote >= 0 && (low.charAt(beforeQuote) == ':' || low.charAt(beforeQuote) == '=')) {
                        return -1;
                    }
                    quoted = true;
                    quoteChar = low.charAt(ns);
                }
            } else if (left == '=') {
                return -1;
            }
        }
        int i = keyIdx + keyLen;
        if (quoted) {
            if (i >= len || low.charAt(i) != quoteChar) {
                return -1;
            }
            i++;
        } else if (i < len && isKeyIdentChar(low.charAt(i))) {
            return -1;
        }
        while (i < len && low.charAt(i) == ' ') {
            i++;
        }
        if (i >= len) {
            return -1;
        }
        char sep = low.charAt(i);
        if (sep == ':') {
            if (namespacedKey && !quoted) {
                return -1;
            }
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

    private static Boolean readBooleanToken(String low, int start) {
        if (matchesToken(low, start, "true") || matchesToken(low, start, "1b") || matchesToken(low, start, "1")) {
            return Boolean.TRUE;
        }
        if (matchesToken(low, start, "false") || matchesToken(low, start, "0b") || matchesToken(low, start, "0")) {
            return Boolean.FALSE;
        }
        return null;
    }

    private static boolean matchesToken(String s, int start, String token) {
        int end = start + token.length();
        if (end > s.length() || !s.regionMatches(start, token, 0, token.length())) {
            return false;
        }
        return end == s.length() || isValueDelimiter(s.charAt(end));
    }

    private static Double readNumberToken(String low, int start) {
        int len = low.length();
        int i = start;
        if (i < len && (low.charAt(i) == '-' || low.charAt(i) == '+')) {
            i++;
        }
        boolean seenDigit = false;
        boolean seenDot = false;
        while (i < len) {
            char c = low.charAt(i);
            if (c >= '0' && c <= '9') {
                seenDigit = true;
                i++;
            } else if (c == '.' && !seenDot) {
                seenDot = true;
                i++;
            } else {
                break;
            }
        }
        if (!seenDigit) {
            return null;
        }
        int numEnd = i;
        if (i < len) {
            char suffix = low.charAt(i);
            if (suffix == 'b' || suffix == 's' || suffix == 'l' || suffix == 'f' || suffix == 'd') {
                i++;
            }
        }
        if (i < len && !isValueDelimiter(low.charAt(i))) {
            return null;
        }
        try {
            double val = Double.parseDouble(low.substring(start, numEnd));
            return Double.isFinite(val) ? Double.valueOf(val) : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static boolean isKeyIdentChar(char c) {
        return (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_';
    }

    private static boolean isValueDelimiter(char c) {
        return c == ',' || c == '}' || c == ']' || c == ')' || c == ';' || Character.isWhitespace(c);
    }

    /**
     * Visibility factor from ambient light ({@code 0..15}) and held light ({@code 0..15}):
     * {@code 0.35} in pitch darkness ({@code 0}), {@code 1.0} in full light ({@code 15}), and up to
     * {@code 1.50} when holding a bright light source like a torch or lantern.
     */
    public static double lightFactor(int blockLight, int skyLight, int heldLight) {
        return lightFactor(blockLight, skyLight, heldLight, MobSenses.settings());
    }

    /**
     * Visibility factor using an explicit {@link ServerSettings} instance (for client-side synced HUD state).
     */
    public static double lightFactor(int blockLight, int skyLight, int heldLight, ServerSettings cfg) {
        int b = clampLight(blockLight);
        int s = clampLight(skyLight);
        int h = (cfg != null && !cfg.heldLightEnabled()) ? 0 : clampLight(heldLight);
        int effectiveLight = Math.max(Math.max(b, s), h);
        boolean darknessStealth = cfg == null || cfg.darknessStealthEnabled();
        double ambient = darknessStealth
                ? (DARK_AMBIENT_FLOOR + (1.0 - DARK_AMBIENT_FLOOR) * (effectiveLight / 15.0))
                : 1.0;
        double bonusWeight = cfg != null ? cfg.heldLightBonus() : 0.50;
        double heldBonus = h > 0 ? (bonusWeight * (h / 15.0)) : 0.0;
        return ambient + heldBonus;
    }

    /** Posture multiplier for visual detection: sneaking lowers profile, sprinting attracts attention. */
    public static double postureFactor(boolean sneaking, boolean sprinting) {
        return postureFactor(sneaking, false, sprinting, MobSenses.settings());
    }

    /** Posture multiplier using an explicit {@link ServerSettings} instance. */
    public static double postureFactor(boolean sneaking, boolean sprinting, ServerSettings cfg) {
        return postureFactor(sneaking, false, sprinting, cfg);
    }

    /** Posture multiplier for visual detection supporting crawling/prone, sneaking, and sprinting. */
    public static double postureFactor(boolean sneaking, boolean crawling, boolean sprinting) {
        return postureFactor(sneaking, crawling, sprinting, MobSenses.settings());
    }

    /**
     * Posture multiplier using an explicit {@link ServerSettings} instance, supporting crawling/prone
     * ({@code 0.75x} of {@link ServerSettings#sneakSightMultiplier()}, default {@code 0.45}), sneaking,
     * and sprinting.
     */
    public static double postureFactor(boolean sneaking, boolean crawling, boolean sprinting, ServerSettings cfg) {
        if (crawling) {
            if (cfg != null && !cfg.darknessStealthEnabled()) {
                return 1.00;
            }
            double sneakMult = cfg != null ? cfg.sneakSightMultiplier() : 0.60;
            return Math.min(sneakMult, sneakMult * 0.75);
        }
        if (sneaking) {
            if (cfg != null && !cfg.darknessStealthEnabled()) {
                return 1.00;
            }
            return cfg != null ? cfg.sneakSightMultiplier() : 0.60;
        }
        if (sprinting) {
            return cfg != null ? cfg.sprintSightMultiplier() : 1.15;
        }
        return 1.00;
    }

    /** Combined visibility multiplier in {@code [MIN_VISIBILITY_FACTOR, MAX_VISIBILITY_FACTOR]}. */
    public static double visibilityFactor(int blockLight, int skyLight, int heldLight,
                                          boolean sneaking, boolean sprinting) {
        return visibilityFactor(blockLight, skyLight, heldLight, sneaking, false, sprinting, MobSenses.settings());
    }

    /** Combined visibility multiplier using an explicit {@link ServerSettings} instance. */
    public static double visibilityFactor(int blockLight, int skyLight, int heldLight,
                                          boolean sneaking, boolean sprinting, ServerSettings cfg) {
        return visibilityFactor(blockLight, skyLight, heldLight, sneaking, false, sprinting, cfg);
    }

    /** Combined visibility multiplier supporting crawling/prone, sneaking, and sprinting. */
    public static double visibilityFactor(int blockLight, int skyLight, int heldLight,
                                          boolean sneaking, boolean crawling, boolean sprinting) {
        return visibilityFactor(blockLight, skyLight, heldLight, sneaking, crawling, sprinting, MobSenses.settings());
    }

    /**
     * Combined visibility multiplier using an explicit {@link ServerSettings} instance.
     * <p>
     * Separates the ambient world silhouette (which shrinks when crouching or crawling) from self-emitted
     * held light (flashlights, headlamps, torches, lanterns), so crouching or crawling never dims an
     * active light source below its own brightness while preserving exact ambient stealth math when no
     * light is held.
     */
    public static double visibilityFactor(int blockLight, int skyLight, int heldLight,
                                          boolean sneaking, boolean crawling, boolean sprinting,
                                          ServerSettings cfg) {
        int b = clampLight(blockLight);
        int s = clampLight(skyLight);
        int h = (cfg != null && !cfg.heldLightEnabled()) ? 0 : clampLight(heldLight);
        boolean darknessStealth = cfg == null || cfg.darknessStealthEnabled();
        double ambientWorld = darknessStealth
                ? (DARK_AMBIENT_FLOOR + (1.0 - DARK_AMBIENT_FLOOR) * (Math.max(b, s) / 15.0))
                : 1.0;
        double heldSelf = h > 0
                ? (darknessStealth ? (DARK_AMBIENT_FLOOR + (1.0 - DARK_AMBIENT_FLOOR) * (h / 15.0)) : 1.0)
                : 0.0;
        double bonusWeight = cfg != null ? cfg.heldLightBonus() : 0.50;
        double heldBonus = h > 0 ? (bonusWeight * (h / 15.0)) : 0.0;
        double posture = postureFactor(sneaking, crawling, sprinting, cfg);
        double raw;
        if (posture <= 1.0) {
            raw = Math.max(ambientWorld * posture, heldSelf) + heldBonus;
        } else {
            raw = (Math.max(ambientWorld, heldSelf) + heldBonus) * posture;
        }
        double minVis = !darknessStealth
                ? 1.0
                : (cfg != null ? cfg.darknessMinVisibility() : MIN_VISIBILITY_FACTOR);
        return Math.max(minVis, Math.min(MAX_VISIBILITY_FACTOR, raw));
    }

    /**
     * Effective distance (in blocks) at which a mob can see a player given the light at the player's
     * position, the light of any item in the player's hands, the player's posture, and the world's preset.
     */
    public static double effectiveSightRange(double baseRange, int blockLight, int skyLight, int heldLight,
                                             boolean sneaking, boolean sprinting, Preset preset) {
        return effectiveSightRange(baseRange, blockLight, skyLight, heldLight,
                sneaking, false, sprinting, preset, MobSenses.settings());
    }

    /**
     * Effective distance (in blocks) at which a mob can see a player, including crawling/prone posture.
     */
    public static double effectiveSightRange(double baseRange, int blockLight, int skyLight, int heldLight,
                                             boolean sneaking, boolean crawling, boolean sprinting, Preset preset) {
        return effectiveSightRange(baseRange, blockLight, skyLight, heldLight,
                sneaking, crawling, sprinting, preset, MobSenses.settings());
    }

    /**
     * Effective distance (in blocks) at which a mob can see a player using an explicit {@link ServerSettings}.
     */
    public static double effectiveSightRange(double baseRange, int blockLight, int skyLight, int heldLight,
                                             boolean sneaking, boolean crawling, boolean sprinting,
                                             Preset preset, ServerSettings cfg) {
        if (baseRange <= 0.0 || preset == null || preset == Preset.OFF) {
            return Math.max(0.0, baseRange);
        }
        double minVis = (cfg != null && !cfg.darknessStealthEnabled())
                ? 1.0
                : (cfg != null ? cfg.darknessMinVisibility() : MIN_VISIBILITY_FACTOR);
        double factor = visibilityFactor(blockLight, skyLight, heldLight, sneaking, crawling, sprinting, cfg);
        double scaled = 1.0 + (factor - 1.0) * preset.sight();
        return Math.max(2.0, baseRange * Math.max(minVis, scaled));
    }

    /**
     * Light exposure percentage ({@code 0..100}) for the client Stealth HUD, optionally accounting
     * for potion invisibility when not holding a light source.
     */
    public static int lightExposurePercent(int blockLight, int skyLight, int heldLight, boolean sneaking) {
        return lightExposurePercent(blockLight, skyLight, heldLight, sneaking, false);
    }

    /**
     * Light exposure percentage ({@code 0..100}) for the client Stealth HUD.
     */
    public static int lightExposurePercent(
            int blockLight, int skyLight, int heldLight, boolean sneaking, boolean invisible) {
        return lightExposurePercent(blockLight, skyLight, heldLight, sneaking, invisible, MobSenses.settings());
    }

    /**
     * Light exposure percentage ({@code 0..100}) for the client Stealth HUD using explicit {@link ServerSettings}.
     */
    public static int lightExposurePercent(
            int blockLight, int skyLight, int heldLight, boolean sneaking, boolean invisible, ServerSettings cfg) {
        return lightExposurePercent(blockLight, skyLight, heldLight, sneaking, false, false, invisible, cfg);
    }

    /**
     * Light exposure percentage ({@code 0..100}) for the client Stealth HUD supporting crawling and sprinting.
     */
    public static int lightExposurePercent(
            int blockLight, int skyLight, int heldLight,
            boolean sneaking, boolean crawling, boolean sprinting, boolean invisible) {
        return lightExposurePercent(blockLight, skyLight, heldLight,
                sneaking, crawling, sprinting, invisible, MobSenses.settings());
    }

    /**
     * Light exposure percentage ({@code 0..100}) for the client Stealth HUD supporting crawling, sprinting,
     * and explicit {@link ServerSettings}. Returns {@code 0} when the preset is {@link Preset#OFF} or
     * {@link ServerSettings#sightRange()} is disabled ({@code <= 0}).
     */
    public static int lightExposurePercent(
            int blockLight, int skyLight, int heldLight,
            boolean sneaking, boolean crawling, boolean sprinting,
            boolean invisible, ServerSettings cfg) {
        if (cfg != null && (cfg.preset() == Preset.OFF || cfg.sightRange() <= 0.0)) {
            return 0;
        }
        int effectiveHeld = (cfg != null && !cfg.heldLightEnabled()) ? 0 : clampLight(heldLight);
        double vis = visibilityFactor(blockLight, skyLight, effectiveHeld, sneaking, crawling, sprinting, cfg);
        if (invisible && effectiveHeld <= 0) {
            vis *= 0.15;
        }
        boolean darknessStealth = cfg == null || cfg.darknessStealthEnabled();
        double minVis = darknessStealth
                ? (cfg != null ? cfg.darknessMinVisibility() : MIN_VISIBILITY_FACTOR)
                : MIN_VISIBILITY_FACTOR;
        double bonusWeight = cfg != null ? cfg.heldLightBonus() : 0.50;
        double maxVis = Math.max(1.0, 1.0 + bonusWeight);
        double span = maxVis - minVis;
        double normalized = span > 1.0e-6 ? (vis - minVis) / span : (vis >= maxVis ? 1.0 : 0.0);
        return (int) Math.round(Math.max(0.0, Math.min(1.0, normalized)) * 100.0);
    }

    /**
     * Checks whether a target position falls within a mob's directional horizontal field of view
     * (or inside its close-range sixth-sense perimeter) using the supplied {@link ServerSettings}.
     */
    public static boolean isWithinFov(
            double mobEyeX, double mobEyeY, double mobEyeZ, float mobHeadYawDeg,
            double targetX, double targetY, double targetZ, ServerSettings cfg) {
        if (cfg == null) {
            return true;
        }
        return isWithinFov(
                mobEyeX, mobEyeY, mobEyeZ, mobHeadYawDeg,
                targetX, targetY, targetZ,
                cfg.sightFovEnabled(), cfg.sightFovDegrees(), cfg.sightBackSenseRange());
    }

    /**
     * Checks whether {@code (targetX, targetY, targetZ)} lies within the horizontal cone of width
     * {@code fovDegrees} centered on {@code mobHeadYawDeg} (Minecraft convention: {@code 0°} = +Z South,
     * {@code 90°} = -X West) or within {@code backSenseRange} blocks (3D close-range awareness).
     */
    public static boolean isWithinFov(
            double mobEyeX, double mobEyeY, double mobEyeZ, float mobHeadYawDeg,
            double targetX, double targetY, double targetZ,
            boolean fovEnabled, double fovDegrees, double backSenseRange) {
        if (!fovEnabled || !(fovDegrees < 359.5) || !Float.isFinite(mobHeadYawDeg)) {
            return true;
        }
        double dx = targetX - mobEyeX;
        double dy = targetY - mobEyeY;
        double dz = targetZ - mobEyeZ;
        double distSq = dx * dx + dy * dy + dz * dz;
        if (backSenseRange > 0.0 && distSq <= backSenseRange * backSenseRange) {
            return true;
        }
        double horiz = Math.hypot(dx, dz);
        double clampedDeg = Math.max(30.0, Math.min(360.0, fovDegrees));
        if (horiz < 1.0e-4) {
            return clampedDeg >= 180.0;
        }
        double rad = Math.toRadians(mobHeadYawDeg);
        double fx = -Math.sin(rad);
        double fz = Math.cos(rad);
        double cosAngle = (dx * fx + dz * fz) / horiz;
        double cosHalf = Math.cos(Math.toRadians(clampedDeg * 0.5));
        return cosAngle >= (cosHalf - 1.0e-9);
    }

    private static int clampLight(int light) {
        return Math.max(0, Math.min(15, light));
    }
}
