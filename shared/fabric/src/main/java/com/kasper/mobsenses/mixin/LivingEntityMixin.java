package com.kasper.mobsenses.mixin;

import com.kasper.mobsenses.ModLog;
import com.kasper.mobsenses.server.ServerHearing;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Scales entity visibility on Fabric (Minecraft 1.16.5 - 1.21.11) using Mob Senses stealth rules.
 */
@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {

    @Inject(
            method = "getVisibilityPercent(Lnet/minecraft/world/entity/Entity;)D",
            at = @At("RETURN"),
            cancellable = true)
    private void mobsenses$getVisibilityPercent(Entity lookingEntity, CallbackInfoReturnable<Double> cir) {
        try {
            double mod = ServerHearing.visibilityModifierFor((LivingEntity) (Object) this, lookingEntity);
            if (mod < 1.0) {
                cir.setReturnValue(Math.max(0.0, cir.getReturnValueD() * mod));
            }
        } catch (Throwable t) {
            ModLog.failure("Computing entity visibility", t);
        }
    }
}
