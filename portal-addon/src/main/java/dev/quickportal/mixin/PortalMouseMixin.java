package dev.quickportal.mixin;

import dev.quickportal.PortalCleanup;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import static com.mojang.blaze3d.platform.InputConstants.*;

@Mixin(value=MouseHandler.class,priority=2000)
abstract class PortalMouseMixin {
    @Inject(method="onButton",at=@At("HEAD"),cancellable=true)
    private void momohub$portalBrush(long window,MouseButtonInfo event,int action,CallbackInfo ci) {
        var client=Minecraft.getInstance();
        if(event.button()==MOUSE_BUTTON_MIDDLE && window==client.getWindow().handle()
            && (action==PRESS || action==RELEASE)
            && PortalCleanup.middle(client,action==PRESS)) ci.cancel();
    }
}
