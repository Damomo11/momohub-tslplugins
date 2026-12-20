package dev.quickportal;

import dev.momohub.plugin.PluginExtension;
import dev.momohub.plugin.PluginExtension.Setting;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

public final class AddonClient implements ClientModInitializer {
    public static final String ID="quick-portal-cleanup";

    @Override public void onInitializeClient() {
        PluginExtension.register(ID,new PluginExtension("1.1.0",List.of(
            Setting.toggle("instant","纱幕·阴",false),
            Setting.number("range","挖掘范围","格",10,640,10,45)
        ),List.of(
            "① 激活传送门",
            "② 保持插件开启，按住中键扫过黑曜石。再次按住可取消",
            "③ 引爆苦力怕"
        )));
        PortalCleanup.configure();
        ClientTickEvents.END_CLIENT_TICK.register(PortalCleanup::tick);
    }
}
