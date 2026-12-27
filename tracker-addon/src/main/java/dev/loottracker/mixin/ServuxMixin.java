package dev.loottracker.mixin;

import dev.loottracker.Servux;
import dev.momohub.store.runtime.StoreServux;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// The host passes all incoming payloads here before the owning mod consumes them.
@Mixin(value=StoreServux.class,remap=false)
abstract class ServuxMixin {
    @Inject(method="shared",at=@At("HEAD"))
    private static void lootTracker$receive(CustomPacketPayload payload,CallbackInfo ci) {
        Servux.receive(payload);
    }
}
