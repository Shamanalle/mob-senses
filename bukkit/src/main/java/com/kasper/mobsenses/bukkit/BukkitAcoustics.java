package com.kasper.mobsenses.bukkit;

import com.kasper.mobsenses.AcousticMaterial;
import com.kasper.mobsenses.RayBundle;
import com.kasper.mobsenses.TacticalTargets;
import com.kasper.mobsenses.VoxelRay;
import org.bukkit.Keyed;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Openable;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.util.BoundingBox;

import java.lang.reflect.Method;
import java.util.Locale;

/**
 * Maps Bukkit {@link Block}s and {@link Material}s to {@link AcousticMaterial}s and traces
 * 5-ray occlusion bundles through a Bukkit {@link World}.
 */
public final class BukkitAcoustics {

    private static final Method BLOCK_GET_BIOME;

    static {
        Method getBiome = null;
        try {
            getBiome = Block.class.getMethod("getBiome");
        } catch (Throwable ignored) {
        }
        BLOCK_GET_BIOME = getBiome;
    }

    private BukkitAcoustics() {
    }

    public static String blockId(Block block) {
        if (block == null) {
            return "minecraft:air";
        }
        return materialId(block.getType());
    }

    public static String materialId(Material type) {
        if (type == null) {
            return "minecraft:air";
        }
        return "minecraft:" + type.name().toLowerCase(Locale.ROOT);
    }

    private static boolean isLiquidMaterial(Material type) {
        if (type == null) {
            return false;
        }
        if (type == Material.WATER || type == Material.LAVA) {
            return true;
        }
        String n = type.name();
        return "BUBBLE_COLUMN".equals(n) || "KELP_PLANT".equals(n) || "SEAGRASS".equals(n) || "TALL_SEAGRASS".equals(n);
    }

    public static AcousticMaterial material(Block block) {
        if (block == null) {
            return AcousticMaterial.THIN;
        }
        Material type = block.getType();
        if (type == null || type.isAir()) {
            return AcousticMaterial.THIN;
        }
        if (isLiquidMaterial(type)) {
            return AcousticMaterial.LIQUID;
        }
        String name = type.name().toLowerCase(Locale.ROOT);
        if (name.contains("carpet") || name.contains("wool") || name.contains("sculk")) {
            return AcousticMaterial.WOOL;
        }
        if (!type.isSolid()) {
            return AcousticMaterial.THIN;
        }
        if (name.contains("ice")) {
            return AcousticMaterial.ICE;
        }
        if (name.contains("glass")) {
            return AcousticMaterial.GLASS;
        }
        if (name.contains("leaves")) {
            return AcousticMaterial.LEAVES;
        }
        if (name.contains("door") || name.contains("trapdoor") || name.contains("fence_gate")) {
            return AcousticMaterial.DOOR;
        }
        if (name.contains("sponge") || name.contains("moss") || name.contains("bed")
                || name.contains("hay") || name.contains("snow") || name.contains("wart_block")) {
            return AcousticMaterial.SOFT;
        }
        if (name.contains("dirt") || name.contains("grass_block") || name.contains("podzol")
                || name.contains("mycelium") || name.contains("sand") || name.contains("gravel")
                || name.contains("clay") || name.contains("mud") || name.contains("soul_")
                || name.contains("farmland")) {
            return AcousticMaterial.EARTH;
        }
        if (name.contains("wood") || name.contains("planks") || name.contains("log")
                || name.contains("stem") || name.contains("hyphae") || name.contains("bamboo")
                || name.contains("barrel") || name.contains("chest") || name.contains("bookshelf")
                || name.contains("fence")) {
            if (name.contains("iron") || name.contains("copper")) {
                return AcousticMaterial.METAL;
            }
            return AcousticMaterial.WOOD;
        }
        if (name.contains("iron") || name.contains("copper") || name.contains("gold")
                || name.contains("netherite") || name.contains("anvil") || name.contains("chain")
                || name.contains("lantern") || name.contains("bell") || name.contains("rail")
                || name.contains("hopper") || name.contains("cauldron")) {
            return AcousticMaterial.METAL;
        }
        return AcousticMaterial.STONE;
    }

    public static double wallWeightAt(World world, int x, int y, int z) {
        Block block = world.getBlockAt(x, y, z);
        Material type = block.getType();
        if (type == null || type.isAir()) {
            return 0.0;
        }
        if (isLiquidMaterial(type)) {
            return AcousticMaterial.LIQUID.wallWeight();
        }
        if (!type.isSolid()) {
            return 0.0;
        }
        try {
            BlockData data = block.getBlockData();
            if (data instanceof Openable && ((Openable) data).isOpen()) {
                return AcousticMaterial.DOOR.wallWeight() * AcousticMaterial.OPEN_PANEL_SHARE;
            }
        } catch (Throwable ignored) {
        }
        String name = type.name().toLowerCase(Locale.ROOT);
        AcousticMaterial mat = material(block);
        double w = mat.wallWeight();
        if (name.contains("fence") || name.contains("bars") || name.contains("pane")
                || name.contains("wall") || name.contains("grate") || name.contains("slab")
                || name.contains("stairs") || name.contains("trapdoor") || name.contains("door")) {
            w *= 0.5;
        }
        return w;
    }

    public static boolean isOpenForDetour(World world, int x, int y, int z) {
        return wallWeightAt(world, x, y, z) < 0.15;
    }

    public static double traceSingleRay(
            World world, double ax, double ay, double az, double bx, double by, double bz) {
        int startX = (int) Math.floor(ax);
        int startY = (int) Math.floor(ay);
        int startZ = (int) Math.floor(az);
        int endX = (int) Math.floor(bx);
        int endY = (int) Math.floor(by);
        int endZ = (int) Math.floor(bz);
        if (startX == endX && startY == endY && startZ == endZ) {
            return 0.0;
        }
        double[] total = {0.0};
        VoxelRay.walk(ax, ay, az, bx, by, bz, 96, (x, y, z) -> {
            if ((x == startX && y == startY && z == startZ)
                    || (x == endX && y == endY && z == endZ)) {
                return false;
            }
            double w = wallWeightAt(world, x, y, z);
            if (w <= 0.0) {
                return false;
            }
            double chord = VoxelRay.chord(ax, ay, az, bx, by, bz, x, y, z, x + 1.0, y + 1.0, z + 1.0);
            if (chord > 0.0) {
                total[0] += w * RayBundle.chordWeight(chord);
            }
            return total[0] >= RayBundle.MAX_RAY_THICKNESS;
        });
        return Math.min(total[0], RayBundle.MAX_RAY_THICKNESS);
    }

    public static double traceBundle(
            World world, double sx, double sy, double sz, double tx, double ty, double tz) {
        return RayBundle.trace(
                (ax, ay, az, bx, by, bz) -> traceSingleRay(world, ax, ay, az, bx, by, bz),
                (x, y, z) -> isOpenForDetour(world, x, y, z),
                sx, sy, sz, tx, ty, tz);
    }

    /**
     * Optical line-of-sight check between {@code from} and {@code to} for held-light detection
     * and directional flashlight beams. Passes air, liquids, clear/stained glass, open doors/gates,
     * bars, fences, chains, grates, and up to 1 leaf block, while blocking tinted glass, closed
     * doors/trapdoors, solid occluding blocks, and {@code >= 2} dense leaf blocks.
     */
    public static boolean hasLightLineOfSight(World world, Location from, Location to) {
        if (world == null || from == null || to == null) {
            return false;
        }
        if (from.getWorld() != null && from.getWorld() != world) {
            return false;
        }
        if (to.getWorld() != null && to.getWorld() != world) {
            return false;
        }
        return hasLightLineOfSight(
                world,
                from.getX(), from.getY(), from.getZ(),
                to.getX(), to.getY(), to.getZ());
    }

    public static boolean hasLightLineOfSight(
            World world, double sx, double sy, double sz, double ex, double ey, double ez) {
        if (world == null) {
            return false;
        }
        int startX = (int) Math.floor(sx);
        int startY = (int) Math.floor(sy);
        int startZ = (int) Math.floor(sz);
        int endX = (int) Math.floor(ex);
        int endY = (int) Math.floor(ey);
        int endZ = (int) Math.floor(ez);
        if (startX == endX && startY == endY && startZ == endZ) {
            return true;
        }
        final boolean[] blocked = {false};
        final int[] leafBlocks = {0};
        VoxelRay.walk(sx, sy, sz, ex, ey, ez, 96, (x, y, z) -> {
            boolean endpoint = (x == startX && y == startY && z == startZ)
                    || (x == endX && y == endY && z == endZ);
            Block block = world.getBlockAt(x, y, z);
            Material type = block.getType();
            if (type == null || type.isAir() || isLiquidMaterial(type)) {
                return false;
            }
            String lower = type.name().toLowerCase(Locale.ROOT);
            boolean isDoorOrTrapdoor = lower.endsWith("_door")
                    || "door".equals(lower)
                    || lower.contains("trapdoor");
            if (endpoint && !isDoorOrTrapdoor) {
                return false;
            }
            try {
                BlockData data = block.getBlockData();
                if (data instanceof Openable && ((Openable) data).isOpen()) {
                    return false;
                }
            } catch (Throwable ignored) {
            }
            boolean passable = !type.isSolid();
            if (!passable) {
                try {
                    passable = block.isPassable();
                } catch (Throwable ignored) {
                }
            }
            if (passable) {
                return false;
            }
            if (lower.contains("tinted_glass")) {
                blocked[0] = true;
                return true;
            }
            if (lower.contains("glass")) {
                return false;
            }
            if (lower.contains("iron_bars")
                    || lower.contains("_bars")
                    || lower.contains("fence")
                    || lower.contains("grate")
                    || (lower.contains("chain") && !lower.contains("command_block"))) {
                return false;
            }
            if (lower.contains("leaves")) {
                if (++leafBlocks[0] >= 2) {
                    blocked[0] = true;
                    return true;
                }
                return false;
            }
            try {
                BoundingBox bb = block.getBoundingBox();
                if (bb != null && bb.getVolume() > 0.0
                        && !VoxelRay.intersects(
                                sx, sy, sz, ex, ey, ez,
                                bb.getMinX(), bb.getMinY(), bb.getMinZ(),
                                bb.getMaxX(), bb.getMaxY(), bb.getMaxZ())) {
                    return false;
                }
            } catch (Throwable ignored) {
            }
            if (isDoorOrTrapdoor
                    || type.isOccluding()
                    || lower.contains("slab")
                    || lower.contains("stairs")
                    || lower.contains("wall")) {
                blocked[0] = true;
                return true;
            }
            return false;
        });
        return !blocked[0];
    }

    /**
     * Whether {@code block} is passable non-liquid foliage or decor (such as tall grass, flowers,
     * torches, vines, or buttons) that should fall through to the supporting floor block for footsteps.
     */
    public static boolean isPassableFoliageOrDecor(Block block) {
        if (block == null) {
            return false;
        }
        Material type = block.getType();
        if (type == null || type.isAir() || isLiquidMaterial(type)) {
            return false;
        }
        String lower = type.name().toLowerCase(Locale.ROOT);
        if (lower.contains("carpet") || lower.contains("wool") || "snow".equals(lower)) {
            return false;
        }
        if (!type.isSolid()) {
            return true;
        }
        try {
            return block.isPassable();
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Whether {@code (x, y, z)} contains water or waterlogged blocks (excluding lava). */
    public static boolean isWaterAt(World world, int x, int y, int z) {
        if (world == null) {
            return false;
        }
        try {
            Block block = world.getBlockAt(x, y, z);
            Material type = block.getType();
            if (type == null || type == Material.LAVA) {
                return false;
            }
            if (type == Material.WATER) {
                return true;
            }
            String n = type.name();
            if ("BUBBLE_COLUMN".equals(n) || "KELP".equals(n) || "KELP_PLANT".equals(n)
                    || "SEAGRASS".equals(n) || "TALL_SEAGRASS".equals(n)) {
                return true;
            }
            BlockData data = block.getBlockData();
            if (data instanceof Waterlogged && ((Waterlogged) data).isWaterlogged()) {
                return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean isWetBiome(Block at) {
        if (at == null) {
            return false;
        }
        try {
            if (at.getHumidity() <= 0.0 || at.getTemperature() < 0.15) {
                return false;
            }
            if (BLOCK_GET_BIOME != null) {
                Object rawBiome = BLOCK_GET_BIOME.invoke(at);
                if (rawBiome instanceof Keyed) {
                    String biome = ((Keyed) rawBiome).getKey().getKey().toLowerCase(Locale.ROOT);
                    if (biome.contains("desert") || biome.contains("savanna") || biome.contains("badlands")
                            || biome.contains("mesa") || biome.contains("snow") || biome.contains("ice")
                            || biome.contains("frozen") || "grove".equals(biome)) {
                        return false;
                    }
                }
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Whether {@code (x, y, z)} is exposed to the open sky (or bright outdoor canopy) in the Overworld. */
    public static boolean isSkyExposedAt(World world, int x, int y, int z) {
        if (world == null || world.getEnvironment() != World.Environment.NORMAL) {
            return false;
        }
        try {
            if ((y + 1) >= world.getHighestBlockYAt(x, z)) {
                return true;
            }
            int feetSky = world.getBlockAt(x, y, z).getLightFromSky();
            int aboveSky = world.getBlockAt(x, y + 1, z).getLightFromSky();
            return Math.max(feetSky, aboveSky) >= 12;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Whether outdoor rain should muffle sounds originating at {@code (x, y, z)}. */
    public static boolean isRainMufflingAt(World world, int x, int y, int z) {
        if (world == null || !world.hasStorm() || world.getEnvironment() != World.Environment.NORMAL) {
            return false;
        }
        if (!isSkyExposedAt(world, x, y, z)) {
            return false;
        }
        try {
            return isWetBiome(world.getBlockAt(x, y, z));
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Whether outdoor thunderstorms should muffle sounds originating at {@code (x, y, z)}. */
    public static boolean isThunderMufflingAt(World world, int x, int y, int z) {
        return world != null
                && world.hasStorm()
                && world.isThundering()
                && world.getEnvironment() == World.Environment.NORMAL
                && isSkyExposedAt(world, x, y, z);
    }

    /** Whether {@code (x, y, z)} is exposed to rain under the sky in a wet biome. */
    public static boolean isSkyExposedRain(World world, int x, int y, int z) {
        if (world == null || !world.hasStorm() || world.getEnvironment() != World.Environment.NORMAL) {
            return false;
        }
        try {
            Block at = world.getBlockAt(x, y, z);
            if (!isWetBiome(at)) {
                return false;
            }
            return (y + 1) >= world.getHighestBlockYAt(x, z);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isDirectHazardName(String name) {
        if (name == null || name.isEmpty()) {
            return false;
        }
        return "fire".equals(name) || name.contains("soul_fire") || name.contains("campfire")
                || name.contains("lava") || name.contains("magma") || name.contains("cactus")
                || name.contains("sweet_berry_bush") || name.contains("wither_rose")
                || name.contains("powder_snow") || name.contains("pointed_dripstone");
    }

    private static boolean isOpenPitfallTrap(Block block, String lowerName) {
        if (block == null || lowerName == null) {
            return false;
        }
        if (!lowerName.contains("trapdoor") && !lowerName.contains("fence_gate")) {
            return false;
        }
        try {
            BlockData data = block.getBlockData();
            return data instanceof Openable && ((Openable) data).isOpen();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isSupportingFloor(Block block) {
        if (block == null) {
            return false;
        }
        Material type = block.getType();
        if (type == null || type.isAir() || isLiquidMaterial(type)) {
            return false;
        }
        String name = type.name().toLowerCase(Locale.ROOT);
        if (isOpenPitfallTrap(block, name)) {
            return false;
        }
        try {
            return !block.isPassable() && type.isSolid();
        } catch (Throwable ignored) {
            return type.isSolid();
        }
    }

    /**
     * Whether block {@code (x, y, z)} is a hazard (fire, lava, magma, campfire, cactus, berry bush,
     * wither rose, powder snow, pointed dripstone, or open trapdoor/fence-gate drop).
     */
    public static boolean isHazardousBlock(World world, int x, int y, int z) {
        if (world == null) {
            return false;
        }
        try {
            Block block = world.getBlockAt(x, y, z);
            Material type = block.getType();
            if (type == null || type.isAir()) {
                return false;
            }
            String name = type.name().toLowerCase(Locale.ROOT);
            if (isDirectHazardName(name)) {
                return true;
            }
            if (isOpenPitfallTrap(block, name)) {
                int dropDepth = 0;
                for (int dy = 1; dy <= 3; dy++) {
                    Block below = world.getBlockAt(x, y - dy, z);
                    Material btype = below.getType();
                    String bname = btype != null ? btype.name().toLowerCase(Locale.ROOT) : "";
                    if (isDirectHazardName(bname)) {
                        return true;
                    }
                    if (isSupportingFloor(below)) {
                        break;
                    }
                    dropDepth++;
                }
                return dropDepth >= 3;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** Returns a {@link TacticalTargets.HazardWorld} view of {@code world} for {@code safe_goal_filter}. */
    public static TacticalTargets.HazardWorld hazardWorld(final World world) {
        if (world == null) {
            return null;
        }
        return new TacticalTargets.HazardWorld() {
            @Override
            public boolean isHazardous(int x, int y, int z) {
                return isHazardousBlock(world, x, y, z);
            }

            @Override
            public boolean isStandable(int x, int y, int z) {
                if (isHazardousBlock(world, x, y, z)
                        || isHazardousBlock(world, x, y - 1, z)
                        || isHazardousBlock(world, x, y + 1, z)) {
                    return false;
                }
                Block feet = world.getBlockAt(x, y, z);
                Block head = world.getBlockAt(x, y + 1, z);
                Block floor = world.getBlockAt(x, y - 1, z);
                if (isWaterAt(world, x, y, z) || isWaterAt(world, x, y + 1, z)
                        || isLiquidMaterial(feet.getType()) || isLiquidMaterial(head.getType())) {
                    return false;
                }
                try {
                    if (!feet.isPassable() || !head.isPassable()) {
                        return false;
                    }
                } catch (Throwable ignored) {
                    if (feet.getType().isSolid() || head.getType().isSolid()) {
                        return false;
                    }
                }
                return isSupportingFloor(floor);
            }
        };
    }
}
