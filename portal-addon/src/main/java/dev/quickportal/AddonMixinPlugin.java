package dev.quickportal;

import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public final class AddonMixinPlugin implements IMixinConfigPlugin {
    @Override public List<String> getMixins() {
        String variant=AddonAdapter.variant();
        return List.of(variant+"PortalMouseMixin",variant+"PortalMiningMixin",
            variant+"PortalPredictionAccess",variant+"PortalMiningDelayAccess");
    }

    @Override public void onLoad(String pkg) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public boolean shouldApplyMixin(String target,String mixin) { return true; }
    @Override public void acceptTargets(Set<String> targets,Set<String> others) {}
    @Override public void preApply(String target,ClassNode node,String mixin,IMixinInfo info) {}
    @Override public void postApply(String target,ClassNode node,String mixin,IMixinInfo info) {}
}
