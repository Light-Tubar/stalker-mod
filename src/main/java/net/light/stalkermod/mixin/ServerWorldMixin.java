package net.light.stalkermod.mixin;

import net.light.stalkermod.SaveManager;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.BooleanSupplier;

@Mixin(ServerWorld.class)
public class ServerWorldMixin {

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void stalkermod$freezeWorldDuringSave(BooleanSupplier shouldKeepTicking, CallbackInfo ci) {
        if (SaveManager.isSaving) {
            ci.cancel();
        }
    }
}