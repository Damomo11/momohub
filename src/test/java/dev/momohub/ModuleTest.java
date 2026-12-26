package dev.momohub;

import dev.momohub.crossbow.RefillPlan;
import dev.momohub.reply.*;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class ModuleTest {
    @Test void refillCombinesPartialStacksWithoutChangingTheTotal() {
        int target=new Preferences().crossbowOptions().amount;
        assertEquals(64,target);
        for(int[] input:List.of(new int[]{1,20,48},new int[]{1,2,3},new int[]{1,64,4},
                new int[]{16,16,16,16},new int[]{1},new int[]{},new int[]{32,33})) {
            int[] slots=Arrays.copyOf(input,27);
            int before=Arrays.stream(slots).sum();
            for(int iteration=0;iteration<27;iteration++) {
                var plan=RefillPlan.choose(target,64,i->slots[i]);
                if(plan.donor()==-1) {
                    assertEquals(Math.min(before,64),plan.amount());
                    assertEquals(before,Arrays.stream(slots).sum());
                    if(before>0) assertEquals(plan.amount(),slots[plan.target()]);
                    break;
                }
                int move=Math.min(64-slots[plan.target()],slots[plan.donor()]);
                assertTrue(move>0);
                slots[plan.donor()]-=move;
                slots[plan.target()]+=move;
                assertTrue(iteration<26);
            }
        }
        assertEquals(16,RefillPlan.choose(64,16,i->i==5?16:0).amount());
        assertEquals(9,RefillPlan.choose(9,64,i->i==4?64:0).amount());
        assertEquals(2,RefillPlan.choose(64,64,i->i==2?64:1).target());
    }

    private static ReplyRule rule(RuleMatchMode mode,String regex,String... replies) {
        var rule=new ReplyRule();
        rule.matchMode=mode;
        rule.regex=regex;
        rule.replies=List.of(replies);
        return rule;
    }

    @Test void exampleCapturesChatAndRespectsDeletion(@TempDir Path dir) throws Exception {
        var file=dir.resolve("momohub.json");
        var p=Preferences.load(file);
        assertFalse(p.active("reply"));
        assertEquals(1,p.reply.rules.size());
        var example=p.reply.rules.getFirst();
        assertEquals("example",example.name);
        assertEquals(RuleMatchMode.MESSAGE,example.matchMode);
        assertEquals(List.of("hi 小明"),ReplyQueue.expand(example,"hello 小明"));
        assertTrue(ReplyQueue.expand(example,"hello").isEmpty());
        assertTrue(ReplyQueue.expand(example,"sayhello Alex").isEmpty());
        var session=new Object();
        var sent=new ArrayList<String>();
        p.toggle("reply");
        p.queue.accept(session,p.reply,List.of(),"<Steve> hello Alex",0);
        p.queue.tick(session,p.reply,500,sent::add);
        assertEquals(List.of("hi Alex"),sent);
        p.reply.rules.clear();
        assertTrue(p.save());
        var loaded=Preferences.load(file);
        assertTrue(loaded.reply.rules.isEmpty());
        loaded.resetModule("reply");
        assertEquals("example",loaded.reply.rules.getFirst().name);
        assertFalse(loaded.active("reply"));
    }

    @Test void buttonPriorityDelayAndOrderedReplies() {
        var options=new ReplyOptions();
        options.rules.add(rule(RuleMatchMode.MESSAGE,"go","fallback"));
        options.rules.add(rule(RuleMatchMode.BUTTON_COMMAND,"^/ask (?<name>\\w+)$","/answer $1","Hi $"+"{name}"));
        var q=new ReplyQueue();
        Object session=new Object();
        var sent=new ArrayList<String>();
        q.accept(session,options,List.of("/ask Momo"),"go",20);
        q.accept(session,options,List.of(),"go",21);
        q.tick(session,options,519,sent::add);
        assertTrue(sent.isEmpty());
        q.tick(session,options,520,sent::add);
        q.tick(session,options,869,sent::add);
        assertEquals(List.of("/answer Momo"),sent);
        q.tick(session,options,870,sent::add);
        q.tick(session,options,9000,sent::add);
        assertEquals(List.of("/answer Momo","Hi Momo"),sent);
    }

    @Test void neverSendAfterChangingServerOrDisablingARule() {
        var p=new Preferences();
        var options=p.replyOptions();
        var r=rule(RuleMatchMode.MESSAGE,"hi","hello");
        options.rules.add(r);
        p.toggle("reply");
        var sent=new ArrayList<String>();
        var session=new Object();
        p.queue.accept(session,options,List.of(),"hi",0);
        p.queue.tick(new Object(),options,600,sent::add);
        p.queue.accept(session,options,List.of(),"hi",700);
        r.enabled=false;
        p.queue.tick(session,options,1300,sent::add);
        r.enabled=true;
        p.queue.accept(session,options,List.of(),"hi",1400);
        p.toggle("reply"); p.toggle("reply");
        p.queue.tick(session,options,2000,sent::add);
        assertTrue(sent.isEmpty());
    }

    @Test void repliesFitMinecraftUtf16LimitWithoutSplittingEmoji() {
        var r=rule(RuleMatchMode.MESSAGE,"(.*)","$1");
        assertEquals(List.of("😀".repeat(128)),ReplyQueue.expand(r,"😀".repeat(129)));
        assertEquals(List.of("中".repeat(255)),ReplyQueue.expand(r,"中".repeat(255)+"😀"));
        assertEquals(List.of("x".repeat(254)+"😀"),ReplyQueue.expand(r,"x".repeat(254)+"😀!"));
    }

    @Test void largeReplyBatchesCannotOverflowQueue() {
        var options=new ReplyOptions();
        options.rules=List.of(rule(RuleMatchMode.MESSAGE,"go",java.util.Collections.nCopies(150,"ok").toArray(String[]::new)));
        var queue=new ReplyQueue();
        var session=new Object();
        var sent=new ArrayList<String>();
        queue.accept(session,options,List.of(),"go",0);
        for(int i=0;i<151;i++) queue.tick(session,options,500+i*350,sent::add);
        assertEquals(128,sent.size());
    }

    @Test void invalidTemplatesAndCapturedCommandsAreSkipped() {
        var r=rule(RuleMatchMode.MESSAGE,"(.*)","$1");
        assertTrue(ReplyQueue.expand(r,"/unexpected").isEmpty());
        assertEquals(256,ReplyQueue.expand(r,"x".repeat(300)).getFirst().length());
        r.regex="[";
        assertTrue(ReplyQueue.expand(r,"hi").isEmpty());
        r.regex="(.+)";
        r.replies=List.of("$2");
        assertTrue(ReplyQueue.expand(r,"hi").isEmpty());
    }

    @Test void migrateOnlyRulesAndOptionsAndNeverPersistIncomingText(@TempDir Path dir) throws Exception {
        var f=dir.resolve("momohub.json");
        Files.writeString(f,"""
            {"enabled":["soul","crossbow","reply","shulker"],"shortcuts":{"soul.snap":"Ctrl+G"}}
            """);
        Files.writeString(dir.resolve("momo-chat.json"),"""
            {"enabled":true,"replyDelayMs":700,"history":["privateOld"],"rules":[{"regex":"hi (.*)","reply":"welcome $1"}]}
            """);
        var p=Preferences.load(f);
        assertEquals(Set.of("shulker"),p.enabled);
        assertEquals("Ctrl+G",p.shortcuts.get("soul.snap"));
        assertEquals(700,p.reply.replyDelayMs);
        assertEquals(1,p.reply.rules.size());
        var r=p.reply.rules.getFirst();
        assertEquals(List.of("welcome Momo"),ReplyQueue.expand(r,"hi Momo"));
        p.toggle("reply");
        p.queue.accept(new Object(),p.reply,List.of(),"hi privateNew",123);
        assertTrue(p.save());
        assertFalse(Files.readString(f).contains("private"));
        assertTrue(Preferences.load(f).active("reply"));
        p.reply.rules.clear(); p.save();
        assertTrue(Preferences.load(f).reply.rules.isEmpty());
        try(var files=Files.list(dir)) { assertEquals(2,files.count()); }
    }
}
