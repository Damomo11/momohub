package dev.momohub.reply.runtime;

import dev.momohub.Preferences;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import java.util.List;

public final class ReplyClient {
    private static long now() { return System.nanoTime()/1_000_000L; }

    public static void configure(Preferences prefs) {
        ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, at)->{
            var client=Minecraft.getInstance();
            if (sender!=null && client.player!=null && sender.id().equals(client.player.getUUID())) return;
            accept(prefs,client,message,false);
        });
        ClientReceiveMessageEvents.GAME.register((message,overlay)->{
            if(!overlay) accept(prefs,Minecraft.getInstance(),message,true);
        });
        ClientTickEvents.END_CLIENT_TICK.register(client->{
            var connection=client.getConnection();
            if(!prefs.active("reply") || client.player==null || connection==null) {
                prefs.queue.clear();
                return;
            }
            prefs.queue.tick(connection,prefs.replyOptions(),now(),text->{
                if(text.startsWith("/")) connection.sendCommand(text.substring(1));
                else connection.sendChat(text);
            });
        });
    }

    private static void accept(Preferences prefs,Minecraft client,Component message,boolean buttons) {
        if(!prefs.active("reply") || client.player==null || client.getConnection()==null) return;
        prefs.queue.accept(client.getConnection(),prefs.replyOptions(),
            buttons ? ButtonCommandExtractor.extract(message) : List.of(),message.getString(),now());
    }
}
