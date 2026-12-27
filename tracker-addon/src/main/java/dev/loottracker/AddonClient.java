package dev.loottracker;

import dev.momohub.plugin.PluginExtension;
import dev.momohub.plugin.Plugins;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientBlockEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

public final class AddonClient implements ClientModInitializer {
    public static final String ID="loot-tracker";
    private static String server="";
    private static Path file;
    static Profile profile;
    private static boolean requested;

    @Override public void onInitializeClient() {
        PluginExtension.register(ID,new PluginExtension("1.0.0",List.of(),List.of(
            "输入 /loottracker 选择物品和容器。","仅查询服务器允许 Servux 读取的容器。")));
        ClientCommandRegistrationCallback.EVENT.register((dispatcher,context)->
            dispatcher.register(literal("loottracker").executes(ctx->{ open(ID); return 1; })));
        ClientBlockEntityEvents.BLOCK_ENTITY_LOAD.register(Tracker::load);
        ClientBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register(Tracker::unload);
        ClientTickEvents.END_CLIENT_TICK.register(AddonClient::tick);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("momohub","loot_tracker"),
            (g,delta)->Tracker.render(g,Minecraft.getInstance()));
    }

    public static boolean open(String id) {
        if(!ID.equals(id) || Plugins.live()==null || Plugins.live().extension(ID)==null) return false;
        requested=true;
        return true;
    }

    private static void tick(Minecraft client) {
        var plugins=Plugins.live();
        if(plugins==null) return;
        String current=client.level==null?"":plugins.server;
        if(!current.equals(server)) {
            server=current;
            profile=null;
            if(!current.isEmpty()) {
                var key=UUID.nameUUIDFromBytes(server.getBytes(StandardCharsets.UTF_8));
                file=FabricLoader.getInstance().getConfigDir().resolve("momohub-plugins/loot-tracker/"+key+".json");
                try { profile=Profile.load(file); }
                catch(IOException e) { plugins.notice="容器寻物设置读取失败，请检查 "+file.getFileName(); }
            }
        }
        Tracker.tick(client,plugins.enabled(ID)?profile:null);
        if(requested) {
            requested=false;
            if(profile==null) {
                plugins.notice=current.isEmpty()?"请先进入世界":"寻物设置读取失败，请检查 "+file.getFileName();
                plugins.revision++;
            } else client.setScreen(new TrackerScreen(client.screen,server,profile.copy()));
        }
    }

    static void save(String owner,Profile draft) throws IOException {
        if(!server.equals(owner) || server.isEmpty()) throw new IOException("服务器已切换");
        draft.save(file);
        profile=draft;
    }
}
