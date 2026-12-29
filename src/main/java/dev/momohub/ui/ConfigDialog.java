package dev.momohub.ui;

import static dev.momohub.Texts.t;

import dev.momohub.ui.ConfigForm.*;
import java.util.*;
import static dev.momohub.ui.Hub.*;
import static dev.momohub.ui.Glyph.*;
import static dev.momohub.ui.Pen.*;

/** Modal choices, item selection, reply preview and editable lists. */
final class ConfigDialog {
    private final Hub hub;
    private final LineEdit line;
    private final VaultTrashPanel trashPanel=new VaultTrashPanel();
    private int listIndex=-1,listOffset;
    private String editError="";

    ConfigDialog(Hub hub,LineEdit line) {
        this.hub=hub;
        this.line=line;
    }

    List<ItemIcon> itemIcons() { return trashPanel.icons; }

    void changed(Row editor) {
        if(editor instanceof Trial) listOffset=0;
        if(editor instanceof Trash) trashPanel.filter(line.text());
        editError="";
    }

    void scroll(Row editor,int step) {
        if(editor instanceof Trash) trashPanel.scroll(-step);
        else {
            int size=editor instanceof MultiChoice c?c.labels().size():((Choice)editor).labels().size();
            listOffset=Math.clamp(listOffset-step,0,Math.max(0,size-5));
        }
    }

    void open(Row row) {
        if(row instanceof Trash) trashPanel.reset();
        line.reset(row instanceof Trial trial?trial.sample().get():"",row instanceof Trial);
        editError="";
        listIndex=-1;
        listOffset=row instanceof Choice choice?Math.clamp(choice.get().getAsInt()-2,0,Math.max(0,choice.labels().size()-5)):0;
    }

    void paint(Pen p,Row editor) {
        hub.scrim(p);
        if(editor instanceof Trash trash) {
            int height=trashPanel.height();
            hub.box(p,228,83,604,height);
            trashPanel.paint(hub,p,trash,hub::save,hub::dismissEditor);
            hub.editInput(p,257,137,358,t("ui.search_by_name_or_item_id","搜索名称、拼音、首字母或物品 ID"));
            if(!line.text().isEmpty()) hub.configButton(p,"trashResetSearch",627,138,106,t("ui.clear_search","清除搜索"),()->{
                line.reset("",false);
                trashPanel.filter("");
            });
            else p.label(t("ui.expand_a_category","点击分类展开"),639,156,16,SUB);
            return;
        }
        hub.box(p,266,151,528,380);
        p.title(editor.label(),299,195,25,INK);
        boolean hot=hub.target("editClose",729,170,46,46,hub::dismissEditor);
        X.at(p,752,193,22,hot?ON:INK);
        hub.rule(p,299,226,453);
        if(editor instanceof TextList list) listEditor(p,list);
        else if(editor instanceof Trial trial) {
            p.label(t("ui.preview_only","仅预览，不会发送"),422,196,16,SUB);
            hub.editInput(p,301,246,450,t("ui.enter_a_test_message","输入测试内容"));
            String draft=line.text();
            List<String> lines=draft.isEmpty()?List.of():trial.preview().apply(draft);
            if(!draft.isEmpty()) p.label(lines.isEmpty()?t("ui.no_matching_replies","无匹配回复"):t("ui.reply","回复内容"),306,313,16,SUB);
            for(int i=listOffset;i<Math.min(lines.size(),listOffset+4);i++)
                p.label(p.fit(lines.get(i),437,18,false),306,347+35*(i-listOffset),18,INK);
            listPaging(p,lines.size(),4);
        } else if(editor instanceof Choice choice) {
            optionRows(p,choice.labels(),Set.of(choice.get().getAsInt()),index->{
                choice.set().accept(index);
                hub.dismissEditor();
                hub.save();
            });
        } else if(editor instanceof MultiChoice choice) {
            p.label(t("common.selected_of","已选 %s/%s",choice.get().get().size(),choice.labels().size()),303,490,17,SUB);
            hub.configButton(p,"all",524,471,99,t("ui.select_all","全选"),()->{
                Set<Integer> all=new LinkedHashSet<>();
                for(int i=0;i<choice.labels().size();i++) all.add(i);
                choice.set().accept(all);
                hub.save();
            });
            hub.configButton(p,"none",634,471,117,t("ui.clear_all","取消全选"),()->{choice.set().accept(Set.of());hub.save();});
            optionRows(p,choice.labels(),choice.get().get(),index->{
                var selected=new LinkedHashSet<>(choice.get().get());
                if(!selected.remove(index)) selected.add(index);
                choice.set().accept(Set.copyOf(selected));
                hub.save();
            });
        }
    }

    private void optionRows(Pen p,List<String> labels,Set<Integer> selected,java.util.function.IntConsumer choose) {
        int limit=Math.min(labels.size(),listOffset+5);
        for(int i=listOffset;i<limit;i++) {
            int index=i,y=241+(i-listOffset)*43;
            boolean hot=hub.target("option"+i,300,y,451,38,()->choose.accept(index));
            boolean on=selected.contains(i);
            p.fill(round(300,y,451,38,10),alpha(ON,on?43:hot?26:12));
            p.label(p.fit(labels.get(i),390,18,false),316,y+19,18,on?ON:INK);
            if(on) CHECK.at(p,727,y+19,19,ON);
        }
        if(labels.size()>5) {
            int thumb=210*5/labels.size();
            int y=241+(210-thumb)*listOffset/(labels.size()-5);
            p.fill(round(761,241,5,210,3),alpha(INK,20));
            p.fill(round(761,y,5,thumb,3),alpha(ON,151));
        }
    }

    private void listEditor(Pen p,TextList list) {
        List<String> items=list.get().get();
        int limit=Math.min(items.size(),listOffset+4);
        for(int i=listOffset;i<limit;i++) {
            int index=i,y=239+(i-listOffset)*44;
            String value=items.get(i);
            hub.configButton(p,"item"+i,299,y,326,value,()->{listIndex=index;line.reset(value,false);editError="";});
            if(i>0) hub.configButton(p,"up"+i,631,y,50,"↑",()->{
                var changed=new ArrayList<>(list.get().get());
                Collections.swap(changed,index,index-1);
                list.set().accept(List.copyOf(changed));
                listIndex=-1;
                line.reset("",false);
                hub.save();
            });
            hub.configButton(p,"delete"+i,688,y,63,t("ui.delete","删除"),()->{
                var changed=new ArrayList<>(list.get().get());
                changed.remove(index);
                list.set().accept(List.copyOf(changed));
                if(listOffset>=changed.size()) listOffset=Math.max(0,listOffset-4);
                listIndex=-1;
                line.reset("",false);
                hub.save();
            });
        }
        hub.editInput(p,299,420,342,t("ui.new_entry","新增条目"));
        if(!editError.isEmpty()) p.label(editError,526,490,15,0xAB334F);
        hub.configButton(p,"editSave",650,420,101,listIndex<0?t("ui.add","添加"):t("ui.save","保存"),()->commit(list));
        listPaging(p,items.size(),4);
    }

    private void listPaging(Pen p,int size,int count) {
        if(listOffset>0) hub.configButton(p,"previous",299,475,95,t("ui.previous","上一页"),()->listOffset-=count);
        if(listOffset+count<size) hub.configButton(p,"next",405,475,95,t("ui.next","下一页"),()->listOffset+=count);
    }

    void commit(TextList list) {
        String draft=line.text();
        if(draft.isBlank()) return;
        String error=list.validate().apply(draft.strip());
        if(error!=null) { editError=error; return; }
        var changed=new ArrayList<>(list.get().get());
        if(listIndex<0) changed.add(draft.strip());
        else changed.set(listIndex,draft.strip());
        list.set().accept(List.copyOf(changed));
        listOffset=Math.min(((listIndex<0?changed.size()-1:listIndex)/4)*4,Math.max(0,(list.get().get().size()-1)/4*4));
        listIndex=-1;
        line.reset("",false);
        hub.save();
    }
}
