package dev.momohub.ui;

import dev.momohub.Preferences;
import dev.momohub.reply.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import static dev.momohub.ui.ConfigForm.*;

final class ReplyForm {
    private final ReplyOptions options;
    private final ReplyQueue queue;
    private int index;
    private ReplyRule deleting;

    private ReplyForm(Preferences prefs) {
        options=prefs.replyOptions();
        queue=prefs.queue;
    }

    static ConfigForm create(Preferences prefs) {
        var form=new ReplyForm(prefs);
        var o=form.options;
        return new ConfigForm(List.of(
            new Section("规则",form::rules),
            new Section("发送",List.of(
                new Numeric("回复延迟","秒",0,5000,1000,true,()->o.replyDelayMs,v->o.replyDelayMs=v))),
            new Section("按键",List.of(new Key("启动或停止","reply")))
        ));
    }

    private Row selector() {
        List<String> names=new ArrayList<>();
        int number=0;
        for(var rule:options.rules) names.add((++number)+" · "+(rule.name.isBlank()?"未命名":rule.name));
        return new Choice("当前规则",names,()->index,i->{
            index=i;
            deleting=null;
        });
    }

    private void add() {
        var r=new ReplyRule();
        index=options.rules.size();
        r.name="规则 "+(index+1);
        options.rules.add(r);
        deleting=null;
    }

    private List<Row> rules() {
        if(options.rules.isEmpty()) return empty();
        var r=options.rules.get(index);
        return List.of(new Pair(selector(),actions(r)),
            new Text("规则名称",()->r.name,v->r.name=v),
            new Pair(new Choice("匹配来源",List.of("按钮命令","聊天文本"),()->r.matchMode==RuleMatchMode.MESSAGE?1:0,
                i->{r.matchMode=i==0?RuleMatchMode.BUTTON_COMMAND:RuleMatchMode.MESSAGE;queue.clear();}),
                new Toggle("启用此规则",()->r.enabled,v->{r.enabled=v;queue.clear();})),
            new Text("匹配正则",()->r.regex,v->{r.regex=v;queue.clear();},v->{
                try { Pattern.compile(v); return null; }
                catch(PatternSyntaxException ex) { return "正则有误，位置 "+Math.max(1,ex.getIndex()+1); }
            }),
            new Pair(new TextList("依次回复",()->r.replies,v->{r.replies=new ArrayList<>(v);queue.clear();}),
                new Trial("匹配测试",()->ReplyRule.EXAMPLE_REGEX.equals(r.regex)?"hello Alex":"",
                    input->ReplyQueue.expand(r,input))));
    }

    private List<Row> empty() {
        return List.of(new Actions("回复规则",List.of(
            new Action("添加示例",()->options.rules.add(ReplyRule.example())),
            new Action("＋ 新建规则",this::add))));
    }

    private Actions actions(ReplyRule r) {
        List<Action> actions=new ArrayList<>();
        if(index>0) actions.add(new Action("上移",()->move(-1)));
        if(index+1<options.rules.size()) actions.add(new Action("下移",()->move(1)));
        actions.add(new Action("新建",this::add));
        actions.add(new Action(deleting==r?"确认删除":"删除",()->{
            if(deleting!=r) { deleting=r; return; }
            options.rules.remove(index);
            index=Math.max(0,index-1);
            deleting=null;
            queue.clear();
        }));
        return new Actions("",actions);
    }

    private void move(int delta) {
        Collections.swap(options.rules,index,index+delta);
        index+=delta;
        deleting=null;
    }
}
