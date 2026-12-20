package dev.quickportal.mixin;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MultiPlayerGameMode.class)
public interface PortalMiningDelayAccess {
    @Accessor("destroyDelay")
    void momohub$setDestroyDelay(int ticks);
}
