package com.kasper.mobsenses.server;

import com.kasper.mobsenses.AcousticMaterial;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Maps block sound groups to {@link AcousticMaterial} for Minecraft 1.16.5 - 26.3.
 * Overridden in {@code shared/mc-26.4} where {@code SoundType} was replaced by {@code BlockSoundSet}.
 */
final class BlockSounds {

    private BlockSounds() {
    }

    static AcousticMaterial materialOf(BlockState state) {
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
}
