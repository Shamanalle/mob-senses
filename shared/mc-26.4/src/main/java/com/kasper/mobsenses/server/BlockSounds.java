package com.kasper.mobsenses.server;

import com.kasper.mobsenses.AcousticMaterial;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Maps block sound sets to {@link AcousticMaterial} for Minecraft 26.4+.
 */
final class BlockSounds {

    private BlockSounds() {
    }

    static AcousticMaterial materialOf(BlockState state) {
        ResourceKey<BlockSoundSet> sound = state.getSounds().orElse(null);
        if (sound == null) {
            return AcousticMaterial.STONE;
        }
        if (sound.equals(BlockSoundSets.WOOL)) {
            return AcousticMaterial.WOOL;
        }
        if (sound.equals(BlockSoundSets.SNOW)
                || sound.equals(BlockSoundSets.POWDER_SNOW)
                || sound.equals(BlockSoundSets.SLIME_BLOCK)
                || sound.equals(BlockSoundSets.HONEY_BLOCK)
                || sound.equals(BlockSoundSets.WET_GRASS)
                || sound.equals(BlockSoundSets.LILY_PAD)) {
            return AcousticMaterial.SOFT;
        }
        if (sound.equals(BlockSoundSets.WOOD)
                || sound.equals(BlockSoundSets.BAMBOO)
                || sound.equals(BlockSoundSets.BAMBOO_WOOD)
                || sound.equals(BlockSoundSets.CHERRY_WOOD)
                || sound.equals(BlockSoundSets.NETHER_WOOD)
                || sound.equals(BlockSoundSets.STEM)) {
            return AcousticMaterial.WOOD;
        }
        if (sound.equals(BlockSoundSets.GLASS)) {
            return AcousticMaterial.GLASS;
        }
        if (sound.equals(BlockSoundSets.METAL)
                || sound.equals(BlockSoundSets.IRON)
                || sound.equals(BlockSoundSets.COPPER)
                || sound.equals(BlockSoundSets.CHAIN)
                || sound.equals(BlockSoundSets.ANVIL)
                || sound.equals(BlockSoundSets.LANTERN)
                || sound.equals(BlockSoundSets.NETHERITE_BLOCK)
                || sound.equals(BlockSoundSets.LODESTONE)) {
            return AcousticMaterial.METAL;
        }
        if (sound.equals(BlockSoundSets.SAND)
                || sound.equals(BlockSoundSets.SUSPICIOUS_SAND)
                || sound.equals(BlockSoundSets.GRAVEL)
                || sound.equals(BlockSoundSets.SUSPICIOUS_GRAVEL)
                || sound.equals(BlockSoundSets.SOUL_SAND)
                || sound.equals(BlockSoundSets.SOUL_SOIL)
                || sound.equals(BlockSoundSets.GRASS)) {
            return AcousticMaterial.EARTH;
        }
        if (sound.equals(BlockSoundSets.CROP)
                || sound.equals(BlockSoundSets.VINE)
                || sound.equals(BlockSoundSets.WEEPING_VINES)
                || sound.equals(BlockSoundSets.CAVE_VINES)) {
            return AcousticMaterial.THIN;
        }
        return AcousticMaterial.STONE;
    }
}
