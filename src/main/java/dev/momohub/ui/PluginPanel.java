package dev.momohub.ui;

import static dev.momohub.Texts.t;

import dev.momohub.Preferences;
import dev.momohub.plugin.*;
import dev.momohub.plugin.Atlas.*;
import java.util.*;
import static dev.momohub.ui.Pen.*;
import static dev.momohub.ui.Glyph.*;

final class PluginPanel {
    private static final int INK=0x193456,SUB=0x486482,BLUE=0x2167AC,GOLD=0xD58724;
    private final Hub hub;
    private final Plugins store;
    private final Preferences prefs;
    private int tab,section,offset,total,rows=5,columns=1,revision=-1;
    private String address="",filter="",confirm="";
    private Navigator nav;
    private String extensionId;
    private double wheel;
    private int listTop,listGap,dragButton=-1,dragY,dragOffset;
    private double scrollUnit;
    boolean holding() { return dragButton>=0; }
    boolean press(int x,int y,int button) {
        if(maxScroll()==0 || listGap==0 || y<listTop || y>=listTop+rows*listGap) return false;
        boolean scrollbar=x>=739 && x<762 && button==0;
        if(!scrollbar && (button!=2 || x<55 || x>=752)) return false;
        dragButton=button;
        dragY=y;
        if(scrollbar && (y<listTop+offset*scrollUnit || y>=listTop+(offset+rows)*scrollUnit))
            offset=Math.clamp((int)Math.round((y-listTop)/scrollUnit-rows/2.0),0,maxScroll());
        dragOffset=offset;
        return true;
    }
    void drag(int y) {
        double steps=(y-dragY)/(dragButton==0?scrollUnit:-listGap);
        offset=Math.clamp(dragOffset+(int)Math.round(steps),0,maxScroll());
    }
    boolean release(int button) {
        if(dragButton!=button) return false;
        release();
        return true;
    }
    void release() { dragButton=-1; }
    private boolean route;
    PluginPanel(Hub hub,Preferences prefs) {
        this.hub=hub;
        this.prefs=prefs;
        store=prefs.plugins==null?new Plugins(null):prefs.plugins;
        tab=store.installed().isEmpty()?(store.sources().isEmpty()?2:1):0;
    }
    boolean changed() { return store.revision!=revision; }
    private void reset() { release();offset=0;confirm="";wheel=0;store.notice=""; }
    void scroll(int x,int y,double amount) {
        wheel+=amount;
        int step=(int)wheel;wheel-=step;
        if(extensionId!=null && x>=512 && x<723) {
            var extension=store.extension(extensionId);
            int row=Math.floorDiv(y-245,54);
            if(extension!=null && step!=0 && row>=0 && row<extension.settings().size()) {
                var setting=extension.settings().get(row);
                if(!setting.toggle()) {
                    int value=store.option(extensionId,setting.key(),setting.defaultValue());
                    store.setOption(extensionId,setting.key(),Math.clamp(value+step,setting.min(),setting.max()));
                }
            }
        } else if(nav!=null && section<2 && nav.selected!=null && !route && x>=434 && x<565 && Math.abs(y-243)<23) {
            if(step!=0) nav.count(nav.count()+step);
        } else offset=Math.clamp(offset-step,0,maxScroll());
    }
    private int maxScroll() { return Math.max(0,(total+columns-1)/columns-rows); }
    private void list(Pen p,int size,int count,int cols,int top,int gap) {
        total=size;rows=count;columns=cols;listTop=top;listGap=gap;
        offset=Math.min(offset,maxScroll());
        if(maxScroll()>0) {
            int height=gap*count;
            double unit=scrollUnit=(double)height/(maxScroll()+count);
            p.fill(round(744,top,7,height,3),alpha(BLUE,20));
            p.fill(round(744,top+offset*unit,7,unit*count,3),alpha(BLUE,110));
        }
    }
    void focus() {
        if(nav==null && tab==2) hub.pluginFocus(address,55);
        else if(nav!=null && section<2 && nav.selected==null) hub.pluginFocus(filter,55);
    }
    void input(String text) { if(nav==null) address=text;else filter=text;offset=0; }
    void submit() {
        if(nav==null) store.refresh(address);
        else if(!groups().isEmpty()) select(groups().getFirst());
    }
    boolean back() {
        if(extensionId!=null) {
            extensionId=null;
            reset();
            return true;
        }
        if(nav==null) return false;
        reset();
        if(route) route=false;
        else if(nav.selected!=null && section<2) nav.search(null,false);
        else nav=null;
        return true;
    }
    void paint(Pen p) {
        revision=store.revision;
        if(nav!=null && nav!=store.active) { nav=null;reset(); }
        if(extensionId!=null && store.extension(extensionId)==null) extensionId=null;
        if(extensionId!=null) extensionSettings(p,extensionId);
        else if(nav==null) library(p);else explorer(p);
    }
    private void button(Pen p,String id,int x,int y,int w,String text,Runnable action) {
        hub.configButton(p,id,x,y-18,w,text,action);
    }
    private void pill(Pen p,String id,int x,int w,String text,boolean selected,Runnable action) {
        boolean over=hub.target(id,x,165,w,40,action);
        if(selected||over) p.fill(round(x,165,w,40,20),selected?col(BLUE):alpha(BLUE,24));
        p.text(text,x+w/2,184,17,selected?0xFFFFFF:SUB,selected,true);
    }
    private void card(Pen p,int x,int y,int w,boolean hot) {
        p.fill(round(x,y-25,w,50,14),alpha(0xFFFFFF,hot?242:154));
        if(hot) p.line(round(x,y-25,w,50,14),alpha(BLUE,95),1.2);
    }
    void open(String id) {
        tab=0;
        var def=store.definition(id);
        if(def==null) return;
        if(store.extension(id)!=null) {
            nav=null;
            extensionId=id;
            reset();
            return;
        }
        if(!store.enabled(id) || def.groups().isEmpty()) return;
        nav=store.open(id);
        section=nav.selected!=null && nav.selected.biome()?1:0;
        filter="";
        route=false;
        reset();
        if(nav.selected!=null) nav.search(nav.selected,false);
    }
    private void library(Pen p) {
        int updates=store.updateCount();
        String[] tabs={updates==0?t("ui.installed","已安装"):t("plugin.installed_updates","已安装 %s",updates),t("ui.discover","发现"),t("ui.sources","插件源")};
        for(int i=0;i<3;i++) {
            int n=i;
            pill(p,"library"+i,54+i*96,90,tabs[i],tab==i,()->{tab=n;reset();});
        }
        String msg=store.busy?(store.progress==0?t("ui.syncing_2","正在同步…"):t("plugin.sync_progress","正在同步  %s%%",store.progress)):store.notice;
        if(!msg.isEmpty()) p.label(p.fit(msg,348,16,false),387,185,16,BLUE);
        if(tab==2) {
            hub.pluginField(p,address,t("ui.github_repository","GitHub 仓库地址"),55,244,549);
            button(p,"addSource",615,244,124,t("ui.add_source","添加源"),()->store.refresh(address));
            var sources=List.copyOf(store.sources().keySet());
            list(p,sources.size(),5,1,279,57);
            for(int i=offset;i<Math.min(offset+5,total);i++) {
                int y=304+(i-offset)*57;
                String s=sources.get(i);
                card(p,55,y,684,false);
                GLOBE.at(p,82,y,22,BLUE);
                p.title(p.fit(s,342,18,true),110,y,18,INK);
                button(p,"browse"+i,456,y,84,t("ui.browse","浏览"),()->{tab=1;reset();});
                button(p,"sync"+i,550,y,84,t("ui.refresh","刷新"),()->store.refresh(s));
                button(p,"forget"+i,644,y,84,t("ui.remove","移除"),()->store.removeSource(s));
            }
            if(total==0) {
                GLOBE.at(p,397,372,52,BLUE);
                p.center(t("ui.no_sources_yet","还没有插件源"),397,427,20,SUB);
            }
            return;
        }
        record Item(String repo,Plugins.Entry e) {}
        var items=new ArrayList<Item>();
        if(tab==0) store.installed().values().forEach(i->items.add(new Item(i.source(),i.entry())));
        else store.sources().forEach((s,entries)->entries.forEach(e->items.add(new Item(s,e))));
        list(p,items.size(),6,1,221,59);
        if(items.isEmpty()) {
            p.center(tab==0?t("ui.no_add_ons_installed","还没有安装插件"):t("ui.no_add_ons_available","暂无可用插件"),397,346,21,SUB);
            button(p,"toSource",323,405,148,t("ui.manage_sources","管理插件源"),()->{tab=2;reset();});
        }
        for(int i=offset;i<Math.min(offset+6,total);i++) {
            var item=items.get(i);
            var e=item.e();
            int y=248+(i-offset)*59;
            String id=e.id();
            var installed=store.installed().get(id);
            boolean on=store.enabled(id);
            var def=store.definition(id);
            Runnable open=()->{
                if(!e.fabric() && !store.enabled(id)) store.bind(id,true);
                open(id);
            };
            boolean hot=tab==0 && def!=null && hub.target("open"+i,55,y-25,397,50,open);
            card(p,55,y,684,hot);
            GLOBE.at(p,81,y,23,on?BLUE:SUB);
            var update=tab==0?store.availableUpdate(installed):null;
            p.title(p.fit(e.name(),update==null?246:226,19,true),109,y,19,hot?BLUE:INK);
            if(update!=null) {
                button(p,"applyUpdate"+i,347,y,70,update.compatible()?t("ui.update","更新"):t("ui.update_required","需升级"),
                    ()->store.install(installed.source(),update));
            } else p.label(e.version(),381,y,16,SUB);
            if(tab==0) {
                if(def!=null) {
                    String binding="plugin."+id;
                    boolean key=hub.target("key"+binding,420,y-22,36,44,()->hub.listen(binding));
                    KEYBOARD.at(p,438,y,20,key || prefs.shortcuts.containsKey(binding)?BLUE:SUB);
                    hub.pluginReset(420,y,36,()->prefs.shortcuts.remove(binding));
                    if(store.restartRequired(id)) p.center(t("ui.restart_to_apply","重启生效"),579,y,16,BLUE);
                    else {
                        boolean toggle=hub.target("enabled"+i,459,y-23,65,46,()->store.bind(id,!on));
                        hub.toggleSwitch(p,469,y,on,toggle);
                        if(!def.groups().isEmpty()) button(p,"explore"+i,536,y,89,on?t("ui.open","打开"):t("ui.enable","启用"),open);
                        else if(store.extension(id)!=null) button(p,"extension"+i,536,y,89,t("ui.configure","配置"),open);
                        else p.center(t("ui.trade_target","交易目标"),580,y,16,SUB);
                    }
                }
                button(p,"remove"+i,634,y,94,confirm.equals(id)?t("ui.confirm_uninstall","确认卸载"):t("ui.uninstall","卸载"),()->{
                    if(confirm.equals(id)) { store.uninstall(id);confirm=""; }else confirm=id;
                });
            } else {
                p.label(String.format(Locale.ROOT,"%.1f MiB",e.bytes()/1048576.0),465,y,17,SUB);
                boolean current=installed!=null &&
                    (!e.equals(store.availableUpdate(installed)) || !installed.source().equals(item.repo()));
                button(p,"download"+i,600,y,126,current?t("ui.installed","已安装"):!e.compatible()?t("ui.update_momohub","需更新本体"):installed==null?(e.fabric()?t("ui.install_and_restart","安装并重启"):t("ui.install","安装")):t("ui.update","更新"),()->{
                    if(current) {tab=0;reset();}else store.install(item.repo(),e);
                });
            }
        }
    }
    private void extensionSettings(Pen p,String id) {
        total=0;
        var extension=store.extension(id);
        if(extension==null) return;
        BACK.at(p,73,185,23,hub.target("up",52,163,42,45,this::back)?BLUE:SUB);
        p.title(store.definition(id).name(),110,185,23,INK);
        p.title(t("ui.settings","设置"),64,235,18,BLUE);
        int y=269;
        for(var setting:extension.settings()) {
            card(p,55,y,684,false);
            p.title(setting.label(),79,y,18,INK);
            int value=store.option(id,setting.key(),setting.defaultValue());
            Runnable reset=()->store.setOption(id,setting.key(),setting.defaultValue());
            if(setting.toggle()) {
                boolean hot=hub.target("ext"+setting.key(),649,y-24,76,48,()->store.setOption(id,setting.key(),value==0?1:0));
                hub.toggleSwitch(p,664,y,value!=0,hot);
                hub.pluginReset(649,y,76,reset);
            } else {
                var field=new ConfigForm.Numeric(setting.label(),setting.unit(),setting.min(),setting.max(),setting.scale(),false,
                    ()->store.option(id,setting.key(),setting.defaultValue()),next->store.setOption(id,setting.key(),next));
                hub.field(p,"ext"+setting.key(),field,field.text(),setting.unit(),527,y,184);
                hub.pluginReset(527,y,184,reset);
            }
            y+=54;
        }
        if(!extension.instructions().isEmpty()) {
            p.title(t("ui.how_to_use","使用方法"),64,y+11,18,BLUE);
            for(String line:extension.instructions()) {
                y+=42;
                if(y>577) break;
                p.label(p.fit(line,636,18,false),79,y,18,INK);
            }
        }
    }
    private List<Group> groups() {
        String key=filter.trim().toLowerCase(Locale.ROOT);
        return nav.groups().stream().filter(g->g.biome()==(section==1) &&
            (g.name().contains(key) || g.key().contains(key))).toList();
    }
    private void select(Group g) { reset();route=false;nav.search(g,false); }
    private void explorer(Pen p) {
        BACK.at(p,73,185,23,hub.target("up",52,163,42,45,this::back)?BLUE:SUB);
        Navigator tracked=store.tracking();
        String[] titles={t("ui.structures","结构"),t("ui.biomes","群系"),t("ui.favorites","收藏"),t("plugin.track_count","追踪 %s",tracked.stops().size()),t("ui.settings","设置")};
        for(int i=0;i<titles.length;i++) {
            int n=i;
            pill(p,"exploreTab"+i,99+i*93,91,titles[i],section==i,()->{
                section=n;reset();filter="";route=false;
                if(n<2) nav.search(null,false);
            });
        }
        p.center(switch(store.dimension) {
            case "minecraft:overworld" -> t("ui.overworld","主世界");
            case "minecraft:the_nether" -> t("ui.nether","下界");
            case "minecraft:the_end" -> t("ui.the_end","末地");
            default -> t("ui.current_dimension","当前维度");
        },688,185,17,BLUE);
        if(section==4) {
            total=0;
            for(int i=0;i<4;i++) card(p,55,257+61*i,684,false);
            String binding="plugin."+nav.id();
            p.title(t("ui.open_add_on","打开插件"),79,440,18,INK);
            hub.shortcut(p,binding,530,440,181);
            hub.pluginReset(530,440,181,()->prefs.shortcuts.remove(binding));
            p.title(t("ui.tracker","灵动岛"),79,257,18,INK);
            boolean hot=hub.target("showIsland",649,233,76,48,()->tracked.island(!tracked.island()));
            hub.toggleSwitch(p,664,257,tracked.island(),hot);
            p.title(t("ui.expand_tracker","展开灵动岛"),79,318,18,INK);
            hub.shortcut(p,"island",530,318,181);
            hub.pluginReset(649,257,76,()->tracked.island(true));
            hub.pluginReset(530,318,181,()->prefs.shortcuts.remove("island"));
            p.title(t("plugin.visited","已到达与跳过  ·  %s",nav.visitedCount()),79,379,18,INK);
            button(p,"again",593,379,118,t("ui.explore_again","重新探索"),nav::clearVisited);
        } else if(section<2 && nav.selected==null) {
            hub.pluginField(p,filter,section==0?t("ui.search_structures_or_ids","搜索结构名称或 ID"):t("ui.search_biomes_or_ids","搜索群系名称或 ID"),55,242,hub.searchWidth());
            hub.searchSystemInput(p,filter);
            var list=groups();
            list(p,list.size(),5,2,276,58);
            for(int i=offset*2;i<Math.min(offset*2+10,total);i++) {
                int x=55+(i%2)*348,y=301+(i/2-offset)*58;
                var g=list.get(i);
                boolean hot=hub.target("group"+i,x,y-25,336,50,()->select(g));
                card(p,x,y,336,hot);
                p.title(p.fit(g.name(),268,18,true),x+18,y,18,hot?BLUE:INK);
                NEXT.at(p,x+307,y,18,hot?BLUE:SUB);
            }
            if(list.isEmpty()) p.center(t("ui.no_matching_places","没有匹配的地点"),397,372,19,SUB);
        } else points(p);
    }
    private void points(Pen p) {
        boolean queue=section==3;
        Navigator tracked=queue?store.tracking():nav;
        var points=queue?tracked.stops():section==2?nav.favorites():route?nav.plan:nav.results;
        String label=queue?(tracked.projected()?t("ui.tracking_converted_coordinates","正在追踪 · 坐标已换算"):t("ui.tracking","正在追踪")):section==2?t("ui.favorite_place","收藏地点"):nav.selected.name();
        p.title(p.fit(label,242,21,true),63,243,21,INK);
        if(section<2) {
            if(route && points.isEmpty() && !nav.loading) route=false;
            if(route && !points.isEmpty()) {
                double length=0,x=store.x,z=store.z;
                for(var q:points) {length+=q.distance(x,z);x=q.x();z=q.z();}
                button(p,"nearest",295,243,90,t("ui.back","返回"),()->select(nav.selected));
                button(p,"all",395,243,145,t("plugin.add_all","全部加入 %s",points.size()),()->{
                    if(nav.addAll(points)) { section=3;reset(); }
                    else store.notice=t("plugin.route_limit","追踪最多 %s 站，当前队列已保留",Atlas.MAX_STOPS);
                });
                button(p,"go",550,243,188,t("plugin.track_stops","开始追踪 %s 站",points.size()),()->{nav.track(points);section=3;reset();});
                p.center(store.notice.isEmpty()?t("plugin.total_distance","全程 %s m",Math.round(length)):store.notice,399,576,16,SUB);
            } else if(!route) {
                button(p,"nearest",319,243,100,t("ui.refresh_nearby","刷新附近"),()->select(nav.selected));
                var number=new ConfigForm.Numeric(t("ui.route_size","连搜站数"),t("ui.stops","站"),1,Atlas.MAX_STOPS,1,false,nav::count,nav::count);
                hub.field(p,"count",number,number.text(),t("ui.stops","站"),439,243,112);
                hub.pluginReset(439,243,112,()->nav.count(10));
                button(p,"route",570,243,168,t("ui.plan_route","规划路线"),()->{reset();route=true;nav.search(nav.selected,true);});
            }
        } else if(queue) {
            button(p,"hide",469,243,130,tracked.island()?t("ui.hide_tracker","隐藏灵动岛"):t("ui.show_tracker","显示灵动岛"),()->tracked.island(!tracked.island()));
            button(p,"stop",609,243,126,t("ui.stop_tracking","结束追踪"),()->tracked.track(List.of()));
        }
        list(p,points.size(),5,1,276,58);
        if(points.isEmpty()) p.center(nav.loading?t("ui.searching","正在查找…"):!nav.error.isEmpty()?nav.error:
            queue?t("ui.nothing_to_track","暂无追踪地点"):section==2?t("ui.no_favorites","暂无收藏"):t("ui.no_more_places","没有更多地点"),397,375,20,SUB);
        for(int i=offset;i<Math.min(offset+5,total);i++) {
            var q=points.get(i);
            int y=301+(i-offset)*58;
            card(p,55,y,684,false);
            boolean star=hub.target("fav"+i,60,y-22,44,44,()->tracked.star(q));
            STAR.at(p,82,y,20,star||tracked.starred(q)?GOLD:SUB,tracked.starred(q));
            String text=section<2?(route?(i+1)+"  ·  ":"")+q.coords():p.fit(q.name(),135,16,true);
            p.title(text,110,y,section<2?18:16,INK);
            if(section>=2) p.label(tracked.displayCoords(q),251,y,15,SUB);
            p.center(Math.round(tracked.display(q).distance(store.x,store.z))+" m",section>=2?471:439,y,16,BLUE);
            if(queue) {
                if(i==0) p.center(t("ui.next_stop","下一站"),573,y,16,BLUE);
                else button(p,"first"+i,530,y,86,t("ui.priority","优先"),()->{tracked.first(q);reset();});
                button(p,"skip"+i,626,y,99,t("ui.skip","跳过"),()->tracked.skip(q));
            } else {
                boolean added=nav.stops().stream().anyMatch(t->t.token().equals(q.token()));
                button(p,"add"+i,530,y,86,added?t("ui.added","已加入"):nav.stops().size()>=Atlas.MAX_STOPS?t("ui.full","已满"):t("ui.add_2","加入"),()->nav.add(q));
                button(p,"track"+i,626,y,99,t("ui.track","追踪"),()->{nav.track(List.of(q));section=3;reset();});
            }
        }
    }
}
