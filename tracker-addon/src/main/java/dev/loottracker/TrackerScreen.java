package dev.loottracker;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import dev.momohub.ui.Hub;
import dev.momohub.ui.PanelPixels;
import dev.momohub.ui.TrackerPanel;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.*;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.system.MemoryUtil;
import static com.mojang.blaze3d.platform.InputConstants.*;

final class TrackerScreen extends Screen {
    private static final Identifier ID=Identifier.fromNamespaceAndPath("momohub","loot_picker");
    private final Screen parent;
    private final TrackerPanel panel;
    private final Map<String,ItemStack> icons=new HashMap<>();
    private BufferedImage canvas;
    private DynamicTexture texture;
    private float left,top,scale;
    private boolean ime;
    private int unopened;
    private net.minecraft.client.gui.components.IMEPreeditOverlay preedit; // modern-ime

    TrackerScreen(Screen parent,String server,Profile draft) {
        super(Component.literal("容器寻物"));
        this.parent=parent;
        var level=Minecraft.getInstance().level;
        panel=new TrackerPanel(draft,Catalog.entries(level,false),Catalog.entries(level,true),
            Catalog::custom,this::onClose,()->save(server,draft));
    }

    private void save(String server,Profile draft) {
        try {
            AddonClient.save(server,draft);
            onClose();
        } catch(IOException failure) { panel.error("保存失败，请检查服务器连接和配置目录"); }
    }

    @Override protected void init() {
        scale=0.93f*Math.min(width/(float)Hub.WIDTH,height/(float)Hub.HEIGHT);
        left=(width-scale*Hub.WIDTH)/2;
        top=(height-scale*Hub.HEIGHT)/2;
        release();
    }

    private int x(double mx) { return (int)Math.floor((mx-left)/scale); }
    private int y(double my) { return (int)Math.floor((my-top)/scale); }
    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float tick) {
        extractBlurredBackground(g);
        g.fill(0,0,width,height,0x89101523);
    }

    private static DynamicTexture createTexture(String label,int w,int h) {
        return new DynamicTexture(label,w,h,true);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float tick) {
        boolean typing=panel.focus()!=null && minecraft.isWindowActive();
        if(typing!=ime) {
            ime=typing;
            minecraft.onTextInputFocusChange(this,ime); // modern-ime
        }
        if(panel.update(x(mx),y(my),Tracker.status(),unopened) || texture==null) {
            if(texture==null) {
                double density=Math.clamp(0.93*Math.min(minecraft.getWindow().getWidth()/(double)Hub.WIDTH,
                    minecraft.getWindow().getHeight()/(double)Hub.HEIGHT),1.0,2.0);
                int w=(int)Math.round(Hub.WIDTH*density),h=(int)Math.round(Hub.HEIGHT*density);
                canvas=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
                texture=createTexture("MomoHub loot tracker",w,h);
                minecraft.getTextureManager().register(ID,texture);
            }
            panel.paint(canvas);
            int w=canvas.getWidth(),h=canvas.getHeight();
            PanelPixels.convert(canvas,MemoryUtil.memIntBuffer(texture.getPixels().getPointer(),w*h),new Rectangle(0,0,w,h));
            texture.upload();
        }
        var pose=g.pose();
        pose.pushMatrix();
        pose.translate(left,top).scale(scale);
        var sampler=RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        g.blit(texture.getTextureView(),sampler,0,0,Hub.WIDTH,Hub.HEIGHT,0f,1f,0f,1f);
        for(var icon:panel.icons()) {
            pose.pushMatrix();
            pose.translate(icon.x()-13,icon.y()-13).scale(26f/16);
            g.item(icons.computeIfAbsent(icon.id(),Catalog::icon),0,0);
            pose.popMatrix();
        }
        if(typing && panel.focus().visible())
            g.fill(panel.caretX,panel.caretY-11,panel.caretX+2,panel.caretY+11,0xFF2167BC);
        pose.popMatrix();
        if(typing && preedit!=null) { // modern-ime
            preedit.updateInputPosition((int)(left+panel.caretX*scale),(int)(top+panel.caretY*scale)); // modern-ime
            g.setPreeditOverlay(preedit); // modern-ime
        } // modern-ime
    }

    @Override public void tick() {
        unopened=Tracker.unopened();
    }
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean twice) {
        if(e.button()!=MOUSE_BUTTON_LEFT) return false;
        panel.click(x(e.x()),y(e.y()));
        return true;
    }
    @Override public boolean mouseReleased(MouseButtonEvent e) { panel.release();return true; }
    @Override public boolean mouseDragged(MouseButtonEvent e,double dx,double dy) { panel.drag(y(e.y()));return true; }
    @Override public boolean mouseScrolled(double mx,double my,double dx,double dy) {
        panel.scroll(x(mx),y(my),dy);
        return true;
    }
    @Override public boolean preeditUpdated(PreeditEvent e) { // modern-ime
        preedit=e==null || e.fullText().isEmpty()?null:new net.minecraft.client.gui.components.IMEPreeditOverlay(e,font,width-16); // modern-ime
        return panel.focus()!=null; // modern-ime
    } // modern-ime
    @Override public boolean charTyped(CharacterEvent e) {
        if(panel.focus()==null || !e.isAllowedChatCharacter()) return false;
        panel.focus().insert(e.codepointAsString(),160);
        preedit=null; // modern-ime
        panel.edited();
        return true;
    }
    @Override public boolean keyPressed(KeyEvent e) {
        int key=e.key();
        var line=panel.focus();
        boolean ctrl=e.hasControlDown(),shift=e.hasShiftDown();
        if(key==KEY_ESCAPE) panel.escape();
        else if(key==KEY_TAB || (ctrl && key==KEY_F)) panel.nextField();
        else if(key==KEY_RETURN || key==KEY_NUMPADENTER) panel.enter();
        else if(line!=null) {
            if(key==KEY_BACKSPACE || key==KEY_DELETE) line.remove(key==KEY_DELETE,ctrl);
            else if(key==KEY_LEFT || key==KEY_RIGHT) line.move(key==KEY_LEFT?-1:1,shift,ctrl);
            else if(key==KEY_HOME || key==KEY_END) line.move(key==KEY_HOME?-2:2,shift,false);
            else if(ctrl && key==KEY_A) line.selectAll();
            else if(ctrl && key==KEY_V) line.insert(minecraft.keyboardHandler.getClipboard(),160);
            else if(ctrl && (key==KEY_C || key==KEY_X) && !line.selected().isEmpty()) {
                minecraft.keyboardHandler.setClipboard(line.selected());
                if(key==KEY_X) line.insert("",160);
            } else if(ctrl && (key==KEY_Z || key==KEY_Y)) line.undo(key==KEY_Y || shift);
            panel.edited();
        } else return super.keyPressed(e);
        return true;
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() {
        var client=Minecraft.getInstance();
        client.setScreen(parent);
    }
    @Override public void removed() {
        if(ime) minecraft.onTextInputFocusChange(this,false); // modern-ime
        release();
    }
    private void release() {
        if(texture!=null) minecraft.getTextureManager().release(ID);
        texture=null;
        canvas=null;
    }
}
