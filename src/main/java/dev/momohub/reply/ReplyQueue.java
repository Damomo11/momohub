package dev.momohub.reply;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** One client-thread queue. Never retain incoming messages or write expanded text to disk. */
public final class ReplyQueue {
    private static final int MAX_PENDING=128, MAX_LENGTH=256;
    private record Pending(ReplyRule rule, long at, String text) {}
    private final ArrayDeque<Pending> pending=new ArrayDeque<>();
    private Object connection;
    private long nextTrigger, nextSend;

    public void clear() {
        connection=null;
        pending.clear();
        nextTrigger=nextSend=0;
    }

    public static List<String> expand(ReplyRule rule,String input) {
        if (!rule.isValid()) return List.of();
        try {
            var match=rule.pattern().matcher(input);
            if (!match.find()) return List.of();
            List<String> replies=new ArrayList<>();
            for(String template:rule.replies) {
                String value=ReplyTemplate.expand(template,match).strip();
                if(value.isEmpty() || value.equals("/") || value.codePoints().anyMatch(Character::isISOControl)) continue;
                // Captured player text cannot turn a plain reply into a command.
                if(value.startsWith("/") && !template.stripLeading().startsWith("/")) continue;
                // Minecraft counts UTF-16 units. Do not split a supplementary character.
                if(value.length()>MAX_LENGTH) {
                    int end=Character.isHighSurrogate(value.charAt(MAX_LENGTH-1))?MAX_LENGTH-1:MAX_LENGTH;
                    value=value.substring(0,end);
                }
                replies.add(value);
            }
            return replies;
        } catch(IllegalArgumentException | StackOverflowError invalid) { return List.of(); }
    }

    public void accept(Object session,ReplyOptions options,List<String> buttons,String message,long now) {
        if(session!=connection) { clear(); connection=session; }
        if(session==null || now<nextTrigger || pending.size()>=MAX_PENDING) return;
        for (var mode:List.of(RuleMatchMode.BUTTON_COMMAND,RuleMatchMode.MESSAGE)) {
            var inputs=mode==RuleMatchMode.MESSAGE ? List.of(message) : buttons;
            for (var rule:options.rules) {
                if (!rule.enabled || rule.matchMode!=mode) continue;
                for (String input:inputs) {
                    var lines=expand(rule,input);
                    if (lines.isEmpty()) continue;
                    nextTrigger=now+300;
                    long at=now+options.replyDelayMs;
                    for (String line:lines) {
                        if(pending.size()>=MAX_PENDING) break;
                        pending.add(new Pending(rule,at,line));
                        at+=350;
                    }
                    return;
                }
            }
        }
    }

    public void tick(Object session, ReplyOptions options, long now, Consumer<String> send) {
        if(session==null || session!=connection) { clear(); return; }
        while (!pending.isEmpty()) {
            var p=pending.peek();
            if(!p.rule.enabled || !options.rules.contains(p.rule)) { pending.remove(); continue; }
            if(now<p.at || now<nextSend) return;
            pending.remove();
            nextSend=now+350;
            send.accept(p.text);
            return;
        }
    }
}
