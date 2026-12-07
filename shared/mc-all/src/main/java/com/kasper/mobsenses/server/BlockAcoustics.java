package com.kasper.mobsenses.server;

import com.kasper.mobsenses.AcousticMaterial;
import com.kasper.mobsenses.RayBundle;
import com.kasper.mobsenses.TacticalTargets;
import com.kasper.mobsenses.VoxelRay;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Locale;

/**
 * Maps Minecraft {@link BlockState}s to {@link AcousticMaterial}s and traces 5-ray acoustic
 * occlusion bundles between a noise source and a listening mob's ears.
 */
public final class BlockAcoustics {

    private BlockAcoustics() {
    }

    public static String blockId(BlockState state) {
        if (state == null) {
            return "";
        }
        return Worlds.blockId(state);
    }

    public static AcousticMaterial material(BlockState state) {
        return material(state, blockId(state));
    }

    public static AcousticMaterial material(BlockState state, String id) {
        if (state == null || state.isAir()) {
            return AcousticMaterial.THIN;
        }
        if (!state.getFluidState().isEmpty() && state.getBlock().defaultBlockState().getFluidState().isSource()) {
            return AcousticMaterial.LIQUID;
        }
        String lower = id == null ? "" : id.toLowerCase(Locale.ROOT);
        if (state.getBlock() instanceof DoorBlock
                || state.getBlock() instanceof TrapDoorBlock
                || state.getBlock() instanceof FenceGateBlock
                || lower.contains("door")
                || lower.contains("fence_gate")) {
            return AcousticMaterial.DOOR;
        }
        if (lower.contains("leaves")) {
            return AcousticMaterial.LEAVES;
        }
        if (lower.contains("wool")
                || lower.contains("carpet")
                || lower.contains("sponge")
                || lower.contains("sculk")) {
            return AcousticMaterial.WOOL;
        }
        if (lower.contains("ice")) {
            return AcousticMaterial.ICE;
        }
        if (lower.contains("glass") || lower.contains("tinted_glass")) {
            return AcousticMaterial.GLASS;
        }
        if (lower.contains("bed")
                || lower.contains("banner")
                || lower.contains("snow")
                || lower.contains("moss")
                || lower.contains("hay_block")
                || lower.contains("honeycomb")) {
            return AcousticMaterial.SOFT;
        }
        if (lower.contains("planks")
                || lower.contains("log")
                || lower.contains("wood")
                || lower.contains("stem")
                || lower.contains("hyphae")
                || lower.contains("bamboo")
                || lower.contains("barrel")
                || lower.contains("chest")
                || lower.contains("bookshelf")) {
            return AcousticMaterial.WOOD;
        }
        if (lower.contains("rail")
                || lower.contains("iron")
                || lower.contains("copper")
                || lower.contains("netherite")
                || lower.contains("gold_block")
                || lower.contains("chain")
                || lower.contains("anvil")
                || lower.contains("cauldron")
                || lower.contains("hopper")) {
            return AcousticMaterial.METAL;
        }
        if (lower.contains("dirt")
                || lower.contains("grass_block")
                || lower.contains("podzol")
                || lower.contains("mycelium")
                || lower.contains("sand")
                || lower.contains("gravel")
                || lower.contains("clay")
                || lower.contains("mud")
                || lower.contains("soul_sand")
                || lower.contains("soul_soil")
                || lower.contains("farmland")) {
            return AcousticMaterial.EARTH;
        }

        SoundType sound = state.getSoundType();
        if (sound == SoundType.WOOL) {
            return AcousticMaterial.WOOL;
        }
        if (sound == SoundType.SNOW
                || sound == SoundType.SLIME_BLOCK
                || sound == SoundType.HONEY_BLOCK
                || sound == SoundType.WET_GRASS
                || sound == SoundType.LILY_PAD) {
            return AcousticMaterial.SOFT;
        }
        if (sound == SoundType.WOOD
                || sound == SoundType.BAMBOO
                || sound == SoundType.STEM) {
            return AcousticMaterial.WOOD;
        }
        if (sound == SoundType.GLASS) {
            return AcousticMaterial.GLASS;
        }
        if (sound == SoundType.METAL
                || sound == SoundType.CHAIN
                || sound == SoundType.ANVIL
                || sound == SoundType.LANTERN
                || sound == SoundType.NETHERITE_BLOCK
                || sound == SoundType.LODESTONE) {
            return AcousticMaterial.METAL;
        }
        if (sound == SoundType.SAND
                || sound == SoundType.GRAVEL
                || sound == SoundType.SOUL_SAND
                || sound == SoundType.SOUL_SOIL
                || sound == SoundType.GRASS) {
            return AcousticMaterial.EARTH;
        }
        if (sound == SoundType.CROP
                || sound == SoundType.VINE
                || sound == SoundType.WEEPING_VINES
                || sound == SoundType.TWISTING_VINES) {
            return AcousticMaterial.THIN;
        }
        return AcousticMaterial.STONE;
    }

    public static boolean isOpenableOpen(BlockState state) {
        if (state == null) {
            return false;
        }
        return (state.getBlock() instanceof DoorBlock && Boolean.TRUE.equals(state.getValue(DoorBlock.OPEN)))
                || (state.getBlock() instanceof TrapDoorBlock && Boolean.TRUE.equals(state.getValue(TrapDoorBlock.OPEN)))
                || (state.getBlock() instanceof FenceGateBlock && Boolean.TRUE.equals(state.getValue(FenceGateBlock.OPEN)));
    }

    public static boolean isOpenForSound(Level level, int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z);
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || isOpenableOpen(state)) {
            return true;
        }
        return state.getCollisionShape(level, pos).isEmpty();
    }

    /**
     * Traces the 5-ray acoustic bundle from the noise source {@code (sx, sy, sz)} to the
     * listener's ear {@code (ex, ey, ez)}, returning effective wall weight.
     */
    public static double traceBundle(Level level, double sx, double sy, double sz, double ex, double ey, double ez) {
        return RayBundle.trace(
                (ax, ay, az, bx, by, bz) -> traceSingleRay(level, new Vec3(ax, ay, az), new Vec3(bx, by, bz)),
                (x, y, z) -> isOpenForSound(level, x, y, z),
                sx, sy, sz, ex, ey, ez);
    }

    public static double traceSingleRay(Level level, Vec3 start, Vec3 end) {
        int sx = (int) Math.floor(start.x);
        int sy = (int) Math.floor(start.y);
        int sz = (int) Math.floor(start.z);
        int ex = (int) Math.floor(end.x);
        int ey = (int) Math.floor(end.y);
        int ez = (int) Math.floor(end.z);
        if (sx == ex && sy == ey && sz == ez) {
            return 0.0;
        }
        double[] total = {0.0};
        VoxelRay.walk(start.x, start.y, start.z, end.x, end.y, end.z, 96, (x, y, z) -> {
            if ((x == sx && y == sy && z == sz) || (x == ex && y == ey && z == ez)) {
                return false;
            }
            BlockPos pos = new BlockPos(x, y, z);
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) {
                return false;
            }
            AcousticMaterial mat = material(state);
            double weight = mat.wallWeight();
            if (weight <= 0.0) {
                return false;
            }
            if (mat == AcousticMaterial.DOOR) {
                boolean open = (state.getBlock() instanceof DoorBlock && Boolean.TRUE.equals(state.getValue(DoorBlock.OPEN)))
                        || (state.getBlock() instanceof TrapDoorBlock && Boolean.TRUE.equals(state.getValue(TrapDoorBlock.OPEN)))
                        || (state.getBlock() instanceof FenceGateBlock && Boolean.TRUE.equals(state.getValue(FenceGateBlock.OPEN)));
                VoxelShape shape = state.getCollisionShape(level, pos);
                boolean hitShape = !shape.isEmpty() && shape.clip(start, end, pos) != null;
                if (open && !hitShape) {
                    return false;
                }
                total[0] += weight * AcousticMaterial.panelShare(open);
            } else {
                VoxelShape shape = state.getCollisionShape(level, pos);
                if (shape.isEmpty()) {
                    return false;
                }
                double chord = chordInShape(shape, pos, start, end);
                if (chord <= 0.0) {
                    return false;
                }
                total[0] += weight * RayBundle.chordWeight(chord);
            }
            return total[0] >= RayBundle.MAX_RAY_THICKNESS;
        });
        return Math.min(total[0], RayBundle.MAX_RAY_THICKNESS);
    }

    private static double chordInShape(VoxelShape shape, BlockPos pos, Vec3 start, Vec3 end) {
        BlockHitResult entry = shape.clip(start, end, pos);
        if (entry == null) {
            return 0.0;
        }
        BlockHitResult exit = shape.clip(end, start, pos);
        if (exit == null) {
            return 0.0;
        }
        return entry.getLocation().distanceTo(exit.getLocation());
    }

    /**
     * Optical line-of-sight check between {@code start} and {@code end} for flashlight beams and
     * visual glare. Unlike {@link #traceSingleRay}, lets light pass through air, fluids,
     * non-tinted glass, open doors/trapdoors/gates, iron bars, fences, chains, and empty collision
     * shapes, while blocking on {@code tinted_glass}, closed doors/trapdoors, and solid occluding
     * blocks.
     */
    public static boolean hasLightLineOfSight(Level level, Vec3 start, Vec3 end) {
        if (level == null || start == null || end == null) {
            return false;
        }
        int sx = (int) Math.floor(start.x);
        int sy = (int) Math.floor(start.y);
        int sz = (int) Math.floor(start.z);
        int ex = (int) Math.floor(end.x);
        int ey = (int) Math.floor(end.y);
        int ez = (int) Math.floor(end.z);
        if (sx == ex && sy == ey && sz == ez) {
            return true;
        }
        boolean[] blocked = {false};
        VoxelRay.walk(start.x, start.y, start.z, end.x, end.y, end.z, 96, (x, y, z) -> {
            boolean endpoint = (x == sx && y == sy && z == sz) || (x == ex && y == ey && z == ez);
            BlockPos pos = new BlockPos(x, y, z);
            BlockState state = level.getBlockState(pos);
            if (state == null || state.isAir()) {
                return false;
            }
            boolean isDoorOrTrapdoor = state.getBlock() instanceof DoorBlock
                    || state.getBlock() instanceof TrapDoorBlock;
            if (endpoint && !isDoorOrTrapdoor) {
                return false;
            }
            VoxelShape shape = state.getCollisionShape(level, pos);
            if (!state.getFluidState().isEmpty() && shape.isEmpty()) {
                return false;
            }
            if (shape.isEmpty() || isOpenableOpen(state)) {
                return false;
            }
            String lower = blockId(state).toLowerCase(Locale.ROOT);
            if (lower.contains("glass") && !lower.contains("tinted_glass")) {
                return false;
            }
            if (lower.contains("iron_bars")
                    || lower.contains("_bars")
                    || lower.contains("fence")
                    || (lower.contains("chain") && !lower.contains("command_block"))) {
                return false;
            }
            if (shape.clip(start, end, pos) == null) {
                return false;
            }
            if (lower.contains("tinted_glass")
                    || isDoorOrTrapdoor
                    || lower.endsWith("_door")
                    || lower.endsWith(":door")
                    || lower.contains("trapdoor")
                    || state.canOcclude()) {
                blocked[0] = true;
                return true;
            }
            return false;
        });
        return !blocked[0];
    }

    public static BlockPos blockUnderEvent(Level level, BlockPos pos) {
        BlockState at = level.getBlockState(pos);
        if (!at.isAir()) {
            return pos;
        }
        BlockPos below = pos.relative(Direction.DOWN);
        return level.getBlockState(below).isAir() ? pos : below;
    }

    /** Whether {@code pos} contains water (excluding lava). */
    public static boolean isWaterAt(Level level, BlockPos pos) {
        if (level == null || pos == null) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        if (state == null || state.getFluidState().isEmpty()) {
            return false;
        }
        String id = blockId(state).toLowerCase(Locale.ROOT);
        return !id.contains("lava");
    }

    private static boolean isDirectHazardBlock(BlockState state) {
        if (state == null || state.isAir()) {
            return false;
        }
        String id = blockId(state).toLowerCase(Locale.ROOT);
        return id.endsWith(":fire") || id.contains("soul_fire") || id.contains("campfire")
                || id.contains("lava") || id.contains("magma") || id.contains("cactus")
                || id.contains("sweet_berry_bush") || id.contains("wither_rose")
                || id.contains("powder_snow") || id.contains("pointed_dripstone");
    }

    private static boolean isOpenPitfallTrap(BlockState state) {
        if (state == null) {
            return false;
        }
        if (state.getBlock() instanceof TrapDoorBlock && Boolean.TRUE.equals(state.getValue(TrapDoorBlock.OPEN))) {
            return true;
        }
        return state.getBlock() instanceof FenceGateBlock && Boolean.TRUE.equals(state.getValue(FenceGateBlock.OPEN));
    }

    /** Whether block {@code (x, y, z)} is a hazard (fire, lava, magma, campfire, cactus, berries, wither rose, powder snow, or open trapdoor/fence-gate drop). */
    public static boolean isHazardousState(Level level, int x, int y, int z) {
        if (level == null) {
            return false;
        }
        BlockPos pos = new BlockPos(x, y, z);
        BlockState state = level.getBlockState(pos);
        if (state == null || state.isAir()) {
            return false;
        }
        if (isDirectHazardBlock(state)) {
            return true;
        }
        if (isOpenPitfallTrap(state)) {
            int dropDepth = 0;
            for (int dy = 1; dy <= 3; dy++) {
                BlockPos belowPos = new BlockPos(x, y - dy, z);
                BlockState below = level.getBlockState(belowPos);
                if (isDirectHazardBlock(below)) {
                    return true;
                }
                if (!isOpenPitfallTrap(below)
                        && below.getFluidState().isEmpty()
                        && !below.getCollisionShape(level, belowPos).isEmpty()) {
                    break;
                }
                dropDepth++;
            }
            return dropDepth >= 3;
        }
        return false;
    }

    /** Returns a {@link TacticalTargets.HazardWorld} view of {@code level} for {@code safe_goal_filter}. */
    public static TacticalTargets.HazardWorld hazardWorld(final Level level) {
        if (level == null) {
            return null;
        }
        return new TacticalTargets.HazardWorld() {
            @Override
            public boolean isHazardous(int x, int y, int z) {
                return isHazardousState(level, x, y, z);
            }

            @Override
            public boolean isStandable(int x, int y, int z) {
                if (isHazardousState(level, x, y, z)
                        || isHazardousState(level, x, y - 1, z)
                        || isHazardousState(level, x, y + 1, z)) {
                    return false;
                }
                BlockPos feet = new BlockPos(x, y, z);
                BlockPos head = new BlockPos(x, y + 1, z);
                BlockPos floor = new BlockPos(x, y - 1, z);
                BlockState feetSt = level.getBlockState(feet);
                BlockState headSt = level.getBlockState(head);
                BlockState floorSt = level.getBlockState(floor);
                if (!feetSt.getFluidState().isEmpty() || !headSt.getFluidState().isEmpty()) {
                    return false;
                }
                if (!feetSt.getCollisionShape(level, feet).isEmpty()
                        || !headSt.getCollisionShape(level, head).isEmpty()) {
                    return false;
                }
                if (isOpenPitfallTrap(floorSt)) {
                    return false;
                }
                return !floorSt.getCollisionShape(level, floor).isEmpty();
            }
        };
    }
}
