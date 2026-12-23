package dev.momohub.reply;

import java.util.ArrayList;
import java.util.List;

public final class ReplyOptions {

    public int replyDelayMs = 500;
    public List<ReplyRule> rules = new ArrayList<>(List.of(ReplyRule.example()));

    public void normalize() {
        replyDelayMs = Math.max(0, Math.min(5000, replyDelayMs));
        if (rules == null) {
            rules = new ArrayList<>();
        }
        rules.removeIf(rule -> rule == null);
        for (ReplyRule rule : rules) {
            if (rule.id == null || rule.id.isBlank()) {
                rule.id = java.util.UUID.randomUUID().toString();
            }
            rule.name = rule.name == null ? "" : rule.name;
            rule.matchMode = rule.matchMode == null ? RuleMatchMode.MESSAGE : rule.matchMode;
            rule.regex = rule.regex == null ? "" : rule.regex;
            if (rule.replies == null) {
                rule.replies = new ArrayList<>();
            }
            rule.replies = new ArrayList<>(rule.replies.stream().filter(r -> r!=null && !r.isBlank()).toList());
        }
    }

    public static ReplyOptions importRules(java.nio.file.Path dir) {
        for (String file : List.of("damomo-auto-reply.json","momo-chat.json")) {
            var path=dir.resolve(file);
            if (!java.nio.file.Files.isRegularFile(path)) continue;
            try (var reader=java.nio.file.Files.newBufferedReader(path)) {
                var root=com.google.gson.JsonParser.parseReader(reader).getAsJsonObject();
                if (!root.has("rules")) continue;
                for (var element:root.getAsJsonArray("rules")) {
                    if (!element.isJsonObject()) continue;
                    var rule=element.getAsJsonObject();
                    if (!rule.has("matchMode")) rule.addProperty("matchMode","MESSAGE");
                    if (!rule.has("replies") && rule.has("reply")) {
                        var replies=new com.google.gson.JsonArray();
                        replies.add(rule.get("reply"));
                        rule.add("replies",replies);
                    }
                }
                ReplyOptions options=new com.google.gson.Gson().fromJson(root,ReplyOptions.class);
                options.normalize();
                return options;
            } catch (java.io.IOException | RuntimeException ignored) { }
        }
        return new ReplyOptions();
    }
}
