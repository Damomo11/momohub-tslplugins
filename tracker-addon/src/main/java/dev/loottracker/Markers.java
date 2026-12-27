package dev.loottracker;

import dev.momohub.vault.VaultGeometry;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

final class Markers {
    private static final float LINE_WIDTH=2;
    private static final float BOX_EXPAND=0.015F;
    static void draw(GuiGraphicsExtractor g,Minecraft client,Map<BlockPos,List<ItemStack>> hits) {
        GameRenderer renderer=client.gameRenderer;
        var font=client.font;
        Camera camera=renderer.getMainCamera();
        if(!camera.isInitialized()) return;
        Vec3 eye=camera.position();
        Vector3f forward=new Vector3f(camera.forwardVector());
        int width=g.guiWidth(),height=g.guiHeight();
        int color=0xFF45E5FF;
        var labels=new java.util.ArrayList<Label>();
        for(var hit:hits.entrySet()) {
            BlockPos block=hit.getKey();
            var center=project(renderer,eye,forward,block.getX()+0.5,block.getY()+0.5,block.getZ()+0.5,width,height);
            if(center==null || center.x< -32 || center.x>width+32 || center.y< -32 || center.y>height+32) continue;
            float top=center.y;
            ScreenPoint[] corners=new ScreenPoint[8];
            for(int i=0;i<corners.length;i++) {
                corners[i]=project(renderer,eye,forward,
                    VaultGeometry.cornerX(i,block.getX(),BOX_EXPAND),
                    VaultGeometry.cornerY(i,block.getY(),BOX_EXPAND),
                    VaultGeometry.cornerZ(i,block.getZ(),BOX_EXPAND),width,height);
                if(corners[i]!=null) top=Math.min(top,corners[i].y);
            }
            for(int[] edge:VaultGeometry.BOX_EDGES) {
                var a=corners[edge[0]];
                var b=corners[edge[1]];
                if(a!=null && b!=null)
                    drawClippedLine(g,a.x,a.y,b.x,b.y,LINE_WIDTH,color,width,height);
            }
            labels.add(new Label(Math.round(center.x),Math.round(top)-23,hit.getValue()));
        }
        for(var label:labels) {
            var icons=label.icons;
            int count=Math.min(4,icons.size());
            String more=count<icons.size()?"+"+(icons.size()-count):"";
            int w=count*18+(more.isEmpty()?0:font.width(more)+3);
            int x=label.x-w/2,y=label.y;
            g.fill(x-2,y,x+w+2,y+20,0xE6EFF7FF);
            g.fill(x-2,y+19,x+w+2,y+20,color);
            for(int i=0;i<count;i++) g.item(icons.get(i),x+1+i*18,y+2);
            if(!more.isEmpty()) g.text(font,more,x+count*18,y+6,0xFF193456,false);
        }
    }

    private record Label(int x,int y,List<ItemStack> icons) {}

    private static ScreenPoint project(GameRenderer renderer, Vec3 cameraPos, Vector3f forward,
                                       double worldX, double worldY, double worldZ, int width, int height) {
        double dx = worldX - cameraPos.x;
        double dy = worldY - cameraPos.y;
        double dz = worldZ - cameraPos.z;
        if (dx * forward.x + dy * forward.y + dz * forward.z <= 0.05) return null;
        Vec3 ndc = renderer.projectPointToScreen(new Vec3(worldX, worldY, worldZ));
        if (!Double.isFinite(ndc.x) || !Double.isFinite(ndc.y)) return null;
        float nx = (float) Math.clamp(ndc.x, -32.0, 32.0);
        float ny = (float) Math.clamp(ndc.y, -32.0, 32.0);
        return new ScreenPoint((nx * 0.5F + 0.5F) * width, (0.5F - ny * 0.5F) * height);
    }

    private static void drawClippedLine(GuiGraphicsExtractor graphics, float x1, float y1, float x2, float y2,
                                        float thickness, int color, int width, int height) {
        float[] clipped = VaultGeometry.clip(x1, y1, x2, y2, 0.0F, 0.0F, width - 1.0F, height - 1.0F);
        if (clipped == null) return;
        float dx = clipped[2] - clipped[0];
        float dy = clipped[3] - clipped[1];
        float length = (float) Math.sqrt(dx * dx + dy * dy);
        if (length < 0.5F) return;
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(clipped[0], clipped[1]);
        pose.rotate((float) Math.atan2(dy, dx));
        int half = Math.max(1, Math.round(thickness * 0.5F));
        graphics.fill(0, -half, Math.max(1, (int) Math.ceil(length)), half, color);
        pose.popMatrix();
    }

    private record ScreenPoint(float x,float y) {}
}
