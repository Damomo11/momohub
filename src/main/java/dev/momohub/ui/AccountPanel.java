package dev.momohub.ui;

import dev.momohub.Preferences;
import dev.momohub.account.AccountStore;
import dev.momohub.account.AccountStore.Profile;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import static dev.momohub.ui.Hub.*;
import static dev.momohub.ui.Pen.*;
import static dev.momohub.ui.Glyph.*;

/** Account picker using the same scene, hit targets, keyboard editing and drawing as the main menu. */
public final class AccountPanel {
    public interface Actions {
        void login(UUID id, boolean interactive, boolean remember);
        void cancel();
        void openBrowser();
        void copy(String code);
        void close();
    }

    private enum Mode { LIST, ADD, REQUIRED, MANAGE, REMOVE, TEMPORARY, SECURITY, LOGIN }
    private static final int COLUMNS=3, ROWS=6, TOP=220, STEP=50, TRACK=ROWS*STEP-6;
    private static final int[] COLORS={0x2864AF,0x6E60AD,0x167A86,0xA65C78,0x9A6522,0x42749B};
    private final Hub hub;
    private final Preferences prefs;
    private final AccountStore store;
    private final Actions actions;
    private final UUID required;
    private UUID current;
    private String name, query="", status="", code="";
    private boolean error, remember;
    private Mode mode;
    private Profile selected;
    private List<Profile> all, matches;
    private int offset;
    private double wheel;

    public AccountPanel(Hub hub, Preferences prefs, AccountStore store, Actions actions,
                        UUID current, String name, UUID required) {
        this.hub=hub;
        this.prefs=prefs;
        this.store=store;
        this.actions=actions;
        this.required=required;
        this.current=current;
        this.name=name;
        mode=required==null?Mode.LIST:Mode.REQUIRED;
        remember=store.supportsSaving() && (required==null || store.find(required)==null || store.find(required).persisted());
        reload();
        hub.openAccounts(this);
    }

    private void reload() {
        all=store.list().stream().sorted(Comparator.comparing((Profile p)->!p.id().equals(current))
            .thenComparing(Profile::name,String.CASE_INSENSITIVE_ORDER).thenComparing(Profile::id)).toList();
        matches=all;
        query="";
        offset=Math.min(offset,maxOffset());
        hub.resetSearch();
    }

    private void filter(String text) {
        String next=text.strip().toLowerCase(Locale.ROOT);
        if(query.equals(next)) return;
        query=next;
        matches=next.isEmpty()?all:all.stream().filter(p->p.name().toLowerCase(Locale.ROOT).contains(next)).toList();
        offset=0;
        wheel=0;
    }

    boolean modal() { return mode!=Mode.LIST; }
    void submit(String text) {
        filter(text);
        if(!modal() && matches.size()==1) switchTo(matches.getFirst());
    }
    private int maxOffset() { return Math.max(0,(matches.size()+COLUMNS-1)/COLUMNS-ROWS); }
    private int thumbHeight() { return Math.max(28,TRACK*ROWS/(maxOffset()+ROWS)); }
    private int thumbTop() { return TOP+(TRACK-thumbHeight())*offset/maxOffset(); }
    int grab(int x,int y) {
        if(modal() || maxOffset()==0 || x<746 || x>765 || y<TOP || y>TOP+TRACK) return -1;
        int d=y-thumbTop();
        return d>=0 && d<thumbHeight()?d:thumbHeight()/2;
    }
    void drag(int top) {
        offset=Math.clamp(Math.round((top-TOP)*(double)maxOffset()/(TRACK-thumbHeight())),0,maxOffset());
    }
    void scroll(int x,int y,double amount) {
        if(x<40 || x>767 || y<210 || y>524) return;
        wheel+=amount;
        int step=(int)wheel;
        wheel-=step;
        offset=Math.clamp(offset-step,0,maxOffset());
    }

    private void show(Mode next) {
        mode=next;
        code=status="";
        error=false;
        if(next==Mode.LOGIN) hub.resetSearch();
        hub.repaint();
    }
    void back() {
        switch(mode) {
            case REMOVE,TEMPORARY -> show(Mode.MANAGE);
            case LOGIN -> {
                actions.cancel();
                show(required==null?Mode.LIST:Mode.REQUIRED);
                reload();
            }
            case REQUIRED,LIST -> actions.close();
            default -> show(Mode.LIST);
        }
    }
    private void switchTo(Profile p) {
        if(modal()) return;
        selected=p;
        show(Mode.LOGIN);
        actions.login(p.id(),false,p.persisted());
    }
    private void authorize() {
        UUID expected=mode==Mode.MANAGE?selected.id():required;
        selected=null;
        show(Mode.LOGIN);
        actions.login(expected,true,remember);
    }
    public void deviceCode(String value) {
        code=value;
        hub.repaint();
    }
    public void completed(UUID id,String username,String failure) {
        current=id;
        name=username;
        show(required==null?Mode.LIST:Mode.REQUIRED);
        offset=0;
        reload();
        error=failure!=null;
        status=error?failure:store.find(id).persisted()?"已登录 "+name+"  ·  凭据已加密保存":"已登录 "+name+"  ·  仅本次游戏有效";
    }
    private void changeStorage(boolean temporary) {
        boolean ok=temporary?store.sessionOnly(selected.id()):store.remove(selected.id());
        show(Mode.LIST);
        reload();
        error=!ok;
        status=!ok?"无法移除本地凭据，请检查文件权限":temporary?"已清除本地凭据，仅本次游戏有效":"已移除本地授权";
    }

    void paint(Pen p,String text) {
        filter(text);
        p.fill(round(289,99,1,29,0),alpha(INK,50));
        p.title("账号管理",308,112,22,INK);
        button(p,"add",585,94,157,"＋ 添加微软账号",true,()->{
            remember=store.supportsSaving();
            show(Mode.ADD);
        });
        p.fill(oval(55,181,12,12),0x20A181);
        p.label("当前",77,187,17,SUB);
        p.title(name,123,186,20,INK);
        String count=query.isEmpty()?"共 "+all.size()+" 个账号":"匹配 "+matches.size()+" / "+all.size();
        p.label(count,510-p.width(count,16,false),187,16,MUTED);
        hub.searchBox(p,"搜索账号");
        int first=offset*COLUMNS, end=Math.min(matches.size(),first+ROWS*COLUMNS);
        for(int i=first;i<end;i++) card(p,matches.get(i),i-first);
        if(matches.isEmpty()) empty(p);
        if(maxOffset()>0) {
            p.fill(round(752,TOP,6,TRACK,3),alpha(ACCENT,25));
            p.fill(round(752,thumbTop(),6,thumbHeight(),3),alpha(ON,145));
        }
        hub.rule(p,54,525,690);
        boolean hot=hub.target("auto",52,533,145,38,()->{ prefs.autoReconnect=!prefs.autoReconnect; hub.save(); });
        p.title("自动重连",55,551,18,INK);
        hub.toggleSwitch(p,143,552,prefs.autoReconnect,hot);
        p.label("间隔",220,551,17,SUB);
        step(p,269,-1);
        p.center(prefs.reconnectSeconds+" 秒",352,551,17,INK);
        step(p,401,1);
        boolean security=hub.target("security",608,532,134,40,()->show(Mode.SECURITY));
        lock(p,632,551,security?ON:ACCENT);
        p.title("凭据安全",652,551,17,security?ON:ACCENT);
        String hint=store.readError()?"部分凭据文件无法读取或更新，请检查本机授权":
            all.isEmpty()?"首次添加当前账号后，会话失效时可自动重新登录":"点击账号切换，点击右侧 ··· 管理授权";
        if(!modal()) p.label(status.isEmpty()?hint:status,55,582,15,error||store.readError()?0xAA3E53:MUTED);
        if(maxOffset()>0) {
            String range=(first+1)+"–"+end+" / "+matches.size();
            p.label(range,741-p.width(range,15,false),582,15,MUTED);
        }
        if(modal()) dialog(p);
    }

    private void step(Pen p,int x,int delta) {
        boolean hot=hub.target("step"+delta,x,535,34,34,()->{
            prefs.reconnectSeconds=Math.clamp(prefs.reconnectSeconds+delta,1,300);
            hub.save();
        });
        p.fill(round(x,535,34,34,11),alpha(hot?ON:0xFFFFFF,hot?35:192));
        p.center(delta>0?"+":"−",x+17,550,22,ACCENT);
    }

    private void card(Pen p,Profile profile,int index) {
        int x=52+(index%COLUMNS)*233,y=TOP+(index/COLUMNS)*STEP;
        boolean active=profile.id().equals(current);
        String id=profile.id().toString();
        boolean hot=hub.target("login"+id,x,y,191,44,()->switchTo(profile));
        boolean more=hub.target("manage"+id,x+191,y,33,44,()->{
            selected=profile;
            remember=profile.persisted();
            show(Mode.MANAGE);
        });
        var bounds=round(x,y,224,44,13);
        p.fill(bounds,active?col(ACCENT):alpha(0xFFFFFF,hot||more?248:182));
        p.line(bounds,alpha(active?0xFFFFFF:ON,hot||more?152:34),1.2);
        int accent=COLORS[Math.floorMod(profile.id().hashCode(),COLORS.length)];
        p.fill(round(x+9,y+8,28,28,9),active?alpha(0xFFFFFF,50):alpha(accent,30));
        if(active) CHECK.at(p,x+23,y+22,19,0xFFFFFF);
        else p.center(profile.name().substring(0,1).toUpperCase(Locale.ROOT),x+23,y+21,17,accent);
        String label=active&&hot?"重新登录":profile.name();
        int size=18;
        while(size>13 && p.width(label,size,true)>144) size--;
        p.title(p.fit(label,144,size,true),x+45,y+21,size,active?0xFFFFFF:hot?ON:INK);
        if(!profile.persisted()) p.fill(oval(x+30,y+31,7,7),0xE49D37);
        if(more) p.fill(round(x+192,y+8,28,28,9),alpha(active?0xFFFFFF:ON,35));
        for(int i=0;i<3;i++) p.fill(oval(x+198+i*6,y+20,3.7,3.7),active?0xFFFFFF:more?ON:MUTED);
    }

    private void empty(Pen p) {
        boolean noMatch=!query.isEmpty();
        p.fill(oval(367,281,64,64),alpha(ON,22));
        if(noMatch) SEARCH.at(p,399,313,31,ACCENT);
        else {
            p.line(oval(389,296,16,16),ACCENT,2.8);
            p.line("M 381 328 Q 381 316 397 316 Q 403 316 406 319 M 412 314 L 412 328 M 405 321 L 419 321",ACCENT,2.8);
        }
        p.center(noMatch?"没有匹配的账号":"添加你的第一个账号",399,374,24,INK);
        p.text(noMatch?"换个名字试试，或清空搜索条件":"当前正在使用 "+name+"，授权后即可在游戏内切换账号",
            399,409,17,SUB,false,true);
    }
    private void lock(Pen p,int x,int y,int color) {
        p.line(round(x-8,y-2,16,12,3),color,2);
        p.line(round(x-5,y-10,10,16,5),color,2);
        p.fill(round(x-6,y,12,8,1),BASE);
        p.fill(round(x-1,y+2,2,5,1),color);
    }
    private void button(Pen p,String id,int x,int y,int w,String title,boolean primary,Runnable action) {
        boolean hot=hub.target(id,x,y,w,40,action);
        p.fill(round(x,y,w,40,15),primary?col(hot?ON:ACCENT):alpha(ON,hot?40:19));
        p.center(title,x+w/2,y+19,17,primary?0xFFFFFF:ACCENT);
    }
    private void dialog(Pen p) {
        hub.scrim(p);
        hub.box(p,260,193,540,296);
        String title=switch(mode) {
            case MANAGE -> selected.name();
            case TEMPORARY -> "改为仅本次游戏？";
            case REMOVE -> "移除 "+selected.name()+"？";
            case ADD -> "添加微软账号";
            case REQUIRED -> "重新授权 "+name;
            case SECURITY -> "凭据安全";
            case LOGIN -> code.isEmpty()?"正在登录":"微软账号授权";
            default -> "";
        };
        p.title(title,293,234,24,INK);
        X.at(p,758,233,21,hub.target("dismissAccount",736,212,44,44,this::back)?ON:SUB);
        hub.rule(p,292,262,476);
        switch(mode) {
            case ADD,REQUIRED -> {
                p.label(mode==Mode.ADD?"在微软官网完成一次授权，之后可以直接切换。":"请授权原来的账号，成功后将自动重连。",293,294,18,SUB);
                if(store.supportsSaving()) {
                    boolean hot=hub.target("remember",292,315,467,38,()->remember=!remember);
                    p.title("在此电脑上记住账号",293,334,18,INK);
                    hub.toggleSwitch(p,709,334,remember,hot);
                } else p.title("仅本次游戏有效",293,334,18,INK);
                p.label(remember?"使用 Windows 当前用户加密保存，无需另设密码。":"退出游戏后失效。如已保存此账号，将清除本地凭据。",293,372,16,MUTED);
                if(error) p.label(status,293,401,16,0xAA3E53);
                button(p,"cancel",292,424,146,"取消",false,this::back);
                button(p,"authorize",546,424,211,mode==Mode.ADD?"继续微软授权":"授权并重连",true,this::authorize);
            }
            case LOGIN -> {
                if(code.isEmpty()) p.center(selected==null?"正在连接微软登录服务…":"正在登录 "+selected.name()+"…",530,339,21,SUB);
                else {
                    p.center("在 microsoft.com/link 输入验证码",530,295,18,SUB);
                    p.center(code,530,339,29,ACCENT);
                    p.center("仅在微软官网输入，请勿分享验证码",530,383,16,MUTED);
                    button(p,"copy",446,424,120,status.isEmpty()?"复制验证码":"已复制",false,()->{actions.copy(code);status="已复制";});
                    button(p,"browser",581,424,176,"打开微软登录页",true,actions::openBrowser);
                }
                button(p,"cancelLogin",292,424,137,"取消登录",false,this::back);
            }
            case MANAGE -> {
                p.title(selected.persisted()?"Windows 加密保存":"仅本次游戏有效",293,302,19,ACCENT);
                p.label("玩家 UUID",293,344,16,MUTED);
                p.label(selected.id().toString(),293,374,17,SUB);
                button(p,"delete",292,424,112,"移除账号",false,()->show(Mode.REMOVE));
                if(selected.persisted()) button(p,"temp",414,424,145,"改为仅本次",false,()->show(Mode.TEMPORARY));
                button(p,"renew",569,424,188,selected.persisted()||!store.supportsSaving()?"重新授权":"重新授权并保存",true,()->{
                    remember=store.supportsSaving();
                    authorize();
                });
            }
            case REMOVE,TEMPORARY -> {
                boolean temp=mode==Mode.TEMPORARY;
                p.label(temp?"会清除本机保存的凭据，退出游戏后需要重新添加。":"会清除本机保存的授权，当前游戏会话仍然有效。",293,310,17,SUB);
                p.label(temp?"本次游戏内仍可切换和自动重新登录。":"重新添加时，需要再次通过微软授权。",293,351,17,SUB);
                button(p,"cancel",292,424,141,"取消",false,this::back);
                button(p,"confirm",580,424,177,temp?"改为仅本次":"确认移除",true,()->changeStorage(temp));
            }
            case SECURITY -> {
                p.label("蓝色卡片为当前账号，橙点表示仅本次游戏有效。",293,297,17,INK);
                p.label("Windows 使用当前用户的 DPAPI 加密保存授权。",293,331,17,SUB);
                p.label("同一用户下运行的恶意程序仍有可能访问授权。",293,365,17,SUB);
                p.label("在共用电脑上，添加时可关闭「记住账号」。",293,399,17,SUB);
                button(p,"ok",610,424,147,"知道了",true,this::back);
            }
            default -> {}
        }
    }
}
