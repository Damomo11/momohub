package dev.momohub.smoke;

import dev.momohub.Feature;
import dev.momohub.MomoHub;
import dev.momohub.ui.Hub;
import dev.momohub.ui.HubScreen;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;

/** 26.1.2 integration checks. Only loaded in the isolated -Psmoke -Pcompat run. */
public final class ClientCheck implements ClientModInitializer {
    private int ticks;
    @Override public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if(client.getOverlay()!=null) return;
            if(++ticks==12) {
                // This isolated client stays at the title screen, before server registry sync.
                BuiltInRegistries.ITEM.listElements().forEach(holder->{
                    if(!holder.areComponentsBound()) holder.bindComponents(DataComponentMap.builder()
                        .set(DataComponents.MAX_STACK_SIZE,1).build());
                });
                client.setScreen(MomoHub.screen(client.screen));
            }
            if(ticks==30 || ticks==40 || ticks==50) {
                if(!(client.screen instanceof HubScreen screen)) throw new AssertionError("Menu missing");
                if(MomoHub.enabled(Feature.SHULKER)!=(ticks==40)) {
                    double scale=.965*Math.min(screen.width/(double)Hub.CANVAS_W,screen.height/(double)Hub.CANVAS_H);
                    double x=screen.width/2.0+((ticks==40?150:360)-Hub.WIDTH/2.0)*scale;
                    double y=screen.height/2.0+(269-Hub.HEIGHT/2.0)*scale;
                    var event=new MouseButtonEvent(x,y,new MouseButtonInfo(0,0));
                    screen.mouseClicked(event,false);
                    screen.mouseReleased(event);
                }
                if(MomoHub.enabled(Feature.SHULKER)!=(ticks==40)) throw new AssertionError("Switch failed");
                try { check(ticks==40); }
                catch(ReflectiveOperationException e) { throw new AssertionError(e); }
            }
            if(ticks==55) client.stop();
        });
    }

    private static void check(boolean on) throws ReflectiveOperationException {
        ItemStack a=new ItemStack(Items.RED_SHULKER_BOX);
        ItemStack b=a.copy();
        var tag=new CompoundTag();
        tag.putString("axshulkers:id","test-id");
        var data=CustomData.of(tag);
        b.set(DataComponents.CUSTOM_DATA,data);
        compare(a,b,on);
        compare(b,a,on);
        compare(a,a.copy(),true);
        compare(a,new ItemStack(Items.BLUE_SHULKER_BOX),false);
        ItemStack full=b.copy();
        full.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIAMOND))));
        compare(a,full,false);
        ItemStack named=b.copy();
        named.set(DataComponents.CUSTOM_NAME,Component.literal("Other"));
        compare(a,named,false);
        ItemStack normal=new ItemStack(Items.STONE);
        ItemStack custom=normal.copy();
        custom.set(DataComponents.CUSTOM_DATA,data);
        compare(normal,custom,false);
        if(a.has(DataComponents.CUSTOM_DATA) || !data.equals(b.get(DataComponents.CUSTOM_DATA)))
            throw new AssertionError("Stack mutated");
        System.out.println("MomoHub shulker checks passed: enabled="+on+
            ", IPN="+FabricLoader.getInstance().isModLoaded("inventoryprofilesnext"));
    }

    private static void compare(ItemStack a,ItemStack b,boolean expected) throws ReflectiveOperationException {
        var scroller=Class.forName("fi.dy.masa.itemscroller.util.InventoryUtils")
            .getMethod("areStacksEqual",ItemStack.class,ItemStack.class);
        if(!scroller.invoke(null,a,b).equals(expected)) throw new AssertionError("Item Scroller: "+a+" vs "+b);
        var menu=new AbstractContainerMenu(null,0) {
            { addSlot(new Slot(new SimpleContainer(a),0,0,0)); }
            @Override public boolean stillValid(Player player) { return true; }
            @Override public ItemStack quickMoveStack(Player player,int index) { return ItemStack.EMPTY; }
        };
        var find=Class.forName("fi.dy.masa.tweakeroo.util.InventoryUtils")
            .getMethod("findSlotWithItem",AbstractContainerMenu.class,ItemStack.class,boolean.class,boolean.class);
        if(!find.invoke(null,menu,b,true,false).equals(expected?0:-1)) throw new AssertionError("Tweakeroo: "+a+" vs "+b);
        if(FabricLoader.getInstance().isModLoaded("inventoryprofilesnext")) {
            var key=Class.forName("org.anti_ad.mc.ipnext.ingame.VanillaAccessorsKt")
                .getMethod("get(itemType)",ItemStack.class);
            Object left=key.invoke(null,a), right=key.invoke(null,b);
            if(left.equals(right)!=expected || (expected && left.hashCode()!=right.hashCode()))
                throw new AssertionError("IPN: "+a+" vs "+b);
        }
    }
}
