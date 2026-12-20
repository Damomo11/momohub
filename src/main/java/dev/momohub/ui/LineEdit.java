package dev.momohub.ui;

import java.util.ArrayDeque;
import java.util.function.ToIntFunction;

/** A single-line edit buffer. Offsets always fall on code-point boundaries. */
public final class LineEdit {
    private record State(String text,int anchor,int caret) {}
    private final ArrayDeque<State> undo=new ArrayDeque<>(),redo=new ArrayDeque<>();
    private String text="";
    private int caret,anchor,scroll;
    private long blink;
    public String text() { return text; }
    public int left() { return Math.min(anchor,caret); }
    public int right() { return Math.max(anchor,caret); }
    public String selected() { return text.substring(left(),right()); }
    public void reset(String value,boolean select) {
        text=value;
        anchor=select?0:value.length();
        caret=value.length();
        scroll=0;
        undo.clear(); redo.clear();
        blink=System.nanoTime();
    }
    public void selectAll() { anchor=0; seek(text.length(),true); }
    private void seek(int position,boolean shift) {
        caret=position;
        if(!shift) anchor=caret;
        blink=System.nanoTime();
    }
    public void move(int direction,boolean shift,boolean word) {
        if(Math.abs(direction)==2) { seek(direction<0?0:text.length(),shift); return; }
        if(!shift && anchor!=caret) { seek(direction<0?left():right(),false); return; }
        int i=caret;
        while(direction<0?i>0:i<text.length()) {
            int point=direction<0?text.codePointBefore(i):text.codePointAt(i);
            i=text.offsetByCodePoints(i,direction);
            if(!word || Character.isWhitespace(point)) break;
        }
        seek(i,shift);
    }
    public void remove(boolean forward,boolean word) {
        if(left()==right()) move(forward?1:-1,true,word);
        if(left()!=right()) insert("",Integer.MAX_VALUE);
    }
    public void insert(String raw,int limit) {
        String value=raw.replaceAll("\\p{Cc}","");
        int space=limit-text.codePointCount(0,left())-text.codePointCount(right(),text.length());
        int keep=Math.min(Math.max(0,space),value.codePointCount(0,value.length()));
        value=value.substring(0,value.offsetByCodePoints(0,keep));
        if(value.isEmpty() && !raw.isEmpty()) return;
        undo.push(new State(text,anchor,caret));
        if(undo.size()>60) undo.removeLast();
        redo.clear();
        int next=left()+value.length();
        text=text.substring(0,left())+value+text.substring(right());
        seek(next,false);
    }
    public void undo(boolean reverse) {
        var from=reverse?redo:undo;
        if(from.isEmpty()) return;
        (reverse?undo:redo).push(new State(text,anchor,caret));
        var prior=from.pop();
        text=prior.text; anchor=prior.anchor; seek(prior.caret,true);
    }
    public void point(int x,boolean shift,ToIntFunction<String> width) {
        int px=x+scroll;
        int start=0,end=text.codePointCount(0,text.length());
        while(start<end) {
            int mid=(start+end)/2;
            int pos=text.offsetByCodePoints(0,mid);
            int next=text.offsetByCodePoints(pos,1);
            if(width.applyAsInt(text.substring(0,pos))+width.applyAsInt(text.substring(0,next))<px*2)
                start=mid+1;
            else end=mid;
        }
        seek(text.offsetByCodePoints(0,start),shift);
    }
    public int offset(int available,ToIntFunction<String> width) {
        int x=width.applyAsInt(text.substring(0,caret));
        scroll=Math.clamp(scroll,Math.max(0,x-available+2),x);
        scroll=Math.min(scroll,Math.max(0,width.applyAsInt(text)-available+2));
        return scroll;
    }
    public int caret() { return caret; }
    public boolean visible() { return (System.nanoTime()-blink)%1_000_000_000L<560_000_000L; }
}
