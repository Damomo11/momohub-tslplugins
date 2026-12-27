package dev.momohub.ui;

import dev.loottracker.Profile;
import dev.loottracker.Profile.Rule;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import java.util.function.BiFunction;
import static dev.momohub.ui.Pen.*;

/** Uses MomoHub's own artwork, typography, line editor and design coordinates. */
public final class TrackerPanel {
    public record Entry(Rule rule,String title,String group) {
        String subtitle() {
            if(!rule.enchantment().isEmpty()) return rule.enchantment();
            return rule.id().isEmpty()?"任意 ID · 精确名称":rule.id();
        }
    }
    public record Icon(String id,int x,int y) {}
    private record Control(Rectangle area,Runnable action) {}
    private static final int BLUE=0x2167AC,INK=0x193456,SUB=0x486482,RED=0xBC415B;
    private static final int ROWS=7,TOP=242,STEP=49;
    private final Profile draft;
    private final List<Entry> items,blocks;
    private final List<Entry> left=new ArrayList<>(),right=new ArrayList<>();
    private final List<Control> controls=new ArrayList<>();
    private final List<Icon> icons=new ArrayList<>();
    private final Runnable cancel,save;
    private final BiFunction<String,String,Rule> create;
    private final LineEdit query=new LineEdit(),id=new LineEdit(),name=new LineEdit();
    private LineEdit focus;
    private boolean containers,dialog,dirty=true;
    private String group="全部",message="",status="";
    private int mx,my,hover=-1,unopened;
    private final int[] offset={0,0};
    private final double[] wheel={0,0};
    private int drag=-1;
    public int caretX,caretY;

    public TrackerPanel(Profile draft,List<Entry> items,List<Entry> blocks,BiFunction<String,String,Rule> create,
                        Runnable cancel,Runnable save) {
        this.draft=draft;
        this.items=items;
        this.blocks=blocks;
        this.create=create;
        this.cancel=cancel;
        this.save=save;
        refresh();
    }

    public LineEdit focus() { return focus; }
    public List<Icon> icons() { return icons; }
    public void error(String text) { message=text;dirty=true; }
    private void refresh() {
        var all=new LinkedHashMap<Rule,Entry>();
        var selected=new LinkedHashSet<Rule>();
        if(containers) draft.containers.forEach(key->selected.add(Rule.item(key)));
        else selected.addAll(draft.items);
        if(!containers) for(var r:draft.custom)
            all.put(r,new Entry(r,r.name().isEmpty()?r.id():r.name(),"自定义"));
        for(var e:containers?blocks:items) all.putIfAbsent(e.rule,e);
        String q=query.text().strip().toLowerCase(Locale.ROOT);
        left.clear();
        right.clear();
        for(var e:all.values()) {
            if(selected.contains(e.rule) || !(group.equals("全部") || group.equals(e.group))) continue;
            if(q.isEmpty() || e.title.toLowerCase(Locale.ROOT).contains(q) ||
                e.rule.id().contains(q) || e.rule.enchantment().contains(q)) left.add(e);
        }
        for(var r:selected) right.add(all.getOrDefault(r,new Entry(r,r.id(),"")));
        for(int i=0;i<2;i++) offset[i]=Math.min(offset[i],max(i));
        dirty=true;
    }

    private void select(Rule rule,boolean add) {
        if(containers) {
            if(add) draft.containers.add(rule.id()); else draft.containers.remove(rule.id());
        } else if(add) draft.items.add(rule); else draft.items.remove(rule);
        refresh();
        if(add) offset[1]=max(1);
    }
    private void tab(boolean blocks) {
        containers=blocks;
        group="全部";
        offset[0]=offset[1]=0;
        query.reset("",false);
        refresh();
    }
    private int max(int side) { return Math.max(0,(side==0?left:right).size()-ROWS); }
    private int hit(int x,int y) {
        for(int i=controls.size()-1;i>=0;i--) if(controls.get(i).area.contains(x,y)) return i;
        return -1;
    }
    public boolean update(int x,int y,String current,int unopened) {
        mx=x;my=y;
        if(this.unopened!=unopened) { dirty=true;this.unopened=unopened; }
        if(!status.equals(current)) { dirty=true;status=current; }
        return dirty || hover!=hit(x,y);
    }
    public void click(int x,int y) {
        mx=x;my=y;
        int i=hit(x,y);
        focus=null;
        dirty=true;
        message="";
        if(i>=0) controls.get(i).action.run();
    }
    public void release() { drag=-1; }
    public void drag(int y) {
        if(drag<0) return;
        int thumb=thumb(drag);
        offset[drag]=Math.clamp(Math.round((y-TOP-thumb/2f)*max(drag)/(ROWS*STEP-thumb)),0,max(drag));
        dirty=true;
    }
    private int thumb(int side) { return Math.max(24,ROWS*STEP*ROWS/(max(side)+ROWS)); }
    public void scroll(int x,int y,double amount) {
        if(dialog || y<TOP || y>=TOP+ROWS*STEP) return;
        int side=x<605?0:1;
        wheel[side]+=amount;
        int step=(int)wheel[side];
        wheel[side]-=step;
        offset[side]=Math.clamp(offset[side]-step,0,max(side));
        dirty=true;
    }
    public void escape() {
        if(dialog) { dialog=false;focus=null;message=""; }
        else if(focus!=null) focus=null;
        else cancel.run();
        dirty=true;
    }
    public void nextField() {
        focus=dialog?(focus==id?name:id):query;
        focus.selectAll();
        dirty=true;
    }
    public void edited() {
        message="";
        if(focus==query) { offset[0]=0;refresh(); }
        dirty=true;
    }
    public void enter() {
        if(dialog) {
            try {
                var rule=create.apply(id.text(),name.text());
                if(items.stream().noneMatch(e->e.rule.equals(rule))) draft.custom.add(rule);
                select(rule,true);
                dialog=false;
                message="";
            } catch(IllegalArgumentException e) { error(e.getMessage());return; }
        } else if(focus==query && left.size()==1) select(left.getFirst().rule,true);
        focus=null;
        dirty=true;
    }

    private boolean control(int x,int y,int w,int h,Runnable action) {
        var area=new Rectangle(x,y,w,h);
        controls.add(new Control(area,action));
        return area.contains(mx,my);
    }
    private void button(Pen p,int x,int y,int w,String text,boolean active,Runnable action) {
        boolean hot=control(x,y-18,w,36,action);
        p.fill(round(x,y-18,w,36,17),active?col(hot?0x175996:BLUE):alpha(hot?0xCDE6FF:0xFFFFFF,210));
        p.center(text,x+w/2,y,17,active?0xFFFFFF:BLUE);
    }
    private void field(Pen p,int x,int y,int w,LineEdit edit,String hint) {
        int start=x+(edit==query?44:14);
        boolean hot=control(x,y-21,w,42,()->{focus=edit;edit.point(mx-start,false,Pen::inputWidth);});
        var shape=round(x,y-21,w,42,14);
        p.fill(shape,0xFFFFFF);
        p.line(shape,alpha(BLUE,edit==focus?200:hot?110:46),1.5);
        if(edit==query) Glyph.SEARCH.at(p,x+22,y,21,BLUE);
        int available=x+w-start-14;
        Shape clip=p.g.getClip();
        p.g.clipRect(start,y-17,available,34);
        int sx=start-edit.offset(available,Pen::inputWidth);
        if(edit==focus) {
            int a=sx+inputWidth(edit.text().substring(0,edit.left()));
            int b=sx+inputWidth(edit.text().substring(0,edit.right()));
            p.fill(round(a,y-12,b-a,24,2),0xCCE6FF);
            caretX=sx+inputWidth(edit.text().substring(0,edit.caret()));
            caretY=y;
        }
        p.g.setFont(INPUT_FONT);
        p.g.setColor(col(edit.text().isEmpty()?0x748BA5:INK));
        p.g.drawString(edit.text().isEmpty()?hint:edit.text(),sx,y+6);
        p.g.setClip(clip);
    }
    private void list(Pen p,int x,int width,int side,List<Entry> entries) {
        boolean add=side==0;
        p.title((add?"可添加":"已选择")+"  "+entries.size(),x+8,219,18,BLUE);
        if(entries.isEmpty()) p.center(add?"没有可添加的结果":"从左侧选择"+(containers?"容器":"物品"),x+width/2,398,18,SUB);
        for(int i=offset[side];i<Math.min(entries.size(),offset[side]+ROWS);i++) {
            var e=entries.get(i);
            int y=TOP+(i-offset[side])*STEP+22;
            int end=x+width-12;
            boolean hot=control(x,y-22,width-12,44,()->select(e.rule,add));
            var shape=round(x,y-22,width-12,44,13);
            p.fill(shape,alpha(hot?0xD7EAFF:0xFFFFFF,hot?250:184));
            if(hot) p.line(shape,alpha(BLUE,100),1);
            if(!dialog) icons.add(new Icon(e.rule.id(),x+26,y));
            boolean removable=add && e.group.equals("自定义");
            int space=width-(removable?168:114);
            p.title(p.fit(e.title,space,17,true),x+51,y-8,17,INK);
            p.label(p.fit(e.subtitle(),space,14,false),x+51,y+10,14,SUB);
            if(removable) {
                boolean over=control(end-100,y-19,52,38,()->{draft.custom.remove(e.rule);refresh();});
                p.center("删除",end-74,y,15,over?RED:SUB);
            }
            int c=add?BLUE:RED;
            p.fill(oval(end-39,y-14,28,28),alpha(c,23));
            p.fill(round(end-32,y-1,14,2,1),c);
            if(add) p.fill(round(end-26,y-7,2,14,1),c);
        }
        if(max(side)>0) {
            int bar=x+width-6,h=ROWS*STEP,thumb=thumb(side);
            boolean hot=control(bar-5,TOP,14,h,()->{drag=side;drag(my);});
            p.fill(round(bar,TOP,6,h,3),alpha(BLUE,24));
            p.fill(round(bar,TOP+(h-thumb)*offset[side]/max(side),6,thumb,3),alpha(BLUE,hot?180:110));
        }
    }

    public void paint(BufferedImage image) {
        dirty=false;
        controls.clear();
        icons.clear();
        Pen p=new Pen(image);
        p.g.setComposite(AlphaComposite.Clear);
        p.g.fillRect(0,0,image.getWidth(),image.getHeight());
        p.g.setComposite(AlphaComposite.SrcOver);
        p.g.scale(image.getWidth()/(double)Hub.WIDTH,image.getHeight()/(double)Hub.HEIGHT);
        p.g.clip(round(0,0,Hub.WIDTH,Hub.HEIGHT,26));
        Art.backdrop(p);
        var sheet=round(24,23,1012,636,24);
        p.fill(sheet,new GradientPaint(0,23,alpha(0xFFFFFF,241),0,659,alpha(0xEFF7FF,228)));
        p.line(sheet,alpha(0xFFFFFF,215),2);
        Art.pie(p,44,32,52);
        p.title("容器寻物",105,58,25,INK);
        button(p,265,59,139,"物品  "+draft.items.size(),!containers,()->tab(false));
        button(p,413,59,139,"容器  "+draft.containers.size(),containers,()->tab(true));
        p.label(status,591,59,16,SUB);
        button(p,811,59,91,"取消",false,cancel);
        button(p,914,59,98,"保存",true,save);
        p.fill(round(48,90,964,1,0),alpha(BLUE,42));
        field(p,48,126,537,query,containers?"搜索容器名称或 ID":"搜索物品、附魔名称或 ID");
        String[] groups=containers?new String[]{"全部","储物","潜影盒","功能"}:
            new String[]{"全部","附魔书","物品","方块","模组","自定义"};
        int x=48;
        for(String text:groups) {
            int w=text.length()==3?92:76;
            button(p,x,175,w,text,text.equals(group),()->{group=text;offset[0]=0;refresh();});
            x+=w+8;
        }
        p.fill(round(603,111,1,474,1),alpha(BLUE,30));
        p.title("水平范围",627,126,17,SUB);
        button(p,779,126,48,"−",false,()->draft.range=Math.max(16,draft.range-16));
        p.center(draft.range+" 格",896,126,18,INK);
        button(p,962,126,48,"+",false,()->draft.range=Math.min(512,draft.range+16));
        if(!containers) button(p,625,175,161,"+  自定义物品",false,()->{
            dialog=true;id.reset("",false);name.reset("",false);focus=id;
        });
        p.label(containers?"仅读取已加载的容器":"附魔书匹配任意等级",815,175,16,SUB);
        list(p,48,537,0,left);
        list(p,625,387,1,right);
        p.fill(round(48,598,964,1,0),alpha(BLUE,42));
        String hint=draft.items.isEmpty() || draft.containers.isEmpty()?"物品和容器都至少选择一项后才会查询":
            "左侧添加，右侧移除。设置仅对当前服务器生效。";
        p.label(message.isEmpty()?hint:message,54,626,17,message.isEmpty()?SUB:RED);
        if(unopened>0 && message.isEmpty())
            p.label(unopened+" 个容器仅返回战利品表，等待物品生成",636,626,16,SUB);
        if(dialog) {
            controls.clear();
            p.fill(round(0,0,1060,682,24),alpha(0x102342,117));
            p.fill(round(244,154,572,374,25),0xF4F9FF);
            p.title("自定义物品",277,196,24,INK);
            p.label("至少填一项。两项都填时，ID 和显示名称必须同时匹配。",277,234,17,SUB);
            field(p,277,288,506,id,"物品 ID，例如 minecraft:paper");
            field(p,277,353,506,name,"物品名称，精确匹配游戏内显示名");
            p.label(message,277,412,16,RED);
            button(p,526,477,102,"取消",false,this::escape);
            button(p,640,477,143,"添加并选中",true,this::enter);
        }
        p.g.dispose();
        hover=hit(mx,my);
    }
}
