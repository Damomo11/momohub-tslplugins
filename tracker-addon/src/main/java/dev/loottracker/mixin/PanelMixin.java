package dev.loottracker.mixin;

import dev.loottracker.AddonClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// The standard extension editor only supports numbers and switches.
@Mixin(targets="dev.momohub.ui.PluginPanel",remap=false)
abstract class PanelMixin {
    @Inject(method="open",at=@At("HEAD"),cancellable=true,require=0)
    private void lootTracker$configure(String id,CallbackInfo ci) {
        if(AddonClient.open(id)) ci.cancel();
    }
}
