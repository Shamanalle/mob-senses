package com.kasper.mobsenses.mixin;

import com.kasper.mobsenses.ModLog;
import com.kasper.mobsenses.server.ServerHearing;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Prevents hostile mobs on Fabric (Minecraft 1.16.5 - 26.x) from acquiring stealth-hidden players as targets.
 */
@Mixin(Mob.class)
abstract class MobMixin {

    @Inject(
            method = "setTarget(Lnet/minecraft/world/entity/LivingEntity;)V",
            at = @At("HEAD"),
            cancellable = true)
    private void mobsenses$setTarget(LivingEntity target, CallbackInfo ci) {
        try {
            if (ServerHearing.shouldVetoTargetChange((Mob) (Object) this, target)) {
                ci.cancel();
            }
        } catch (Throwable t) {
            ModLog.failure("Checking target change", t);
        }
    }
}
