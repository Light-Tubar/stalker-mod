package net.light.stalkermod.mixin;

import net.light.stalkermod.SaveManager;
import net.light.stalkermod.StalkerMod;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayerEntity.class)
public abstract class PlayerDeathMixin {

    @Inject(method = "damage", at = @At("HEAD"), cancellable = true)
    private void preventDeathAndTriggerLoad(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        ServerPlayerEntity player = (ServerPlayerEntity) (Object) this;

        if (player.getServer() == null) return;

        int mode = player.getServer().getGameRules().getInt(StalkerMod.SAVE_MODE);

        if (mode > 0 && player.getHealth() - amount <= 0.0f) {
            SaveManager.triggerLoad(player.getServer(), mode, 0);

            player.setHealth(1.0f);
            cir.setReturnValue(false);
        }
    }
}