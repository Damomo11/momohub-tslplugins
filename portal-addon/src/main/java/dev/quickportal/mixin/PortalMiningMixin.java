package dev.quickportal.mixin;

import dev.quickportal.PortalCleanup;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class PortalMiningMixin {
    @Inject(method="continueAttack",at=@At("HEAD"),cancellable=true)
    private void momohub$keepPortalMining(boolean attackHeld,CallbackInfo ci) {
        if(PortalCleanup.ownsMining(Minecraft.getInstance(),attackHeld)) ci.cancel();
    }
}
