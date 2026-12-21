package dev.momohub.store.runtime;

import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;

/** One source per tick. A partial stack always returns its remainder to the source within this tick. */
final class BarrelTransfer {
    private final Minecraft client;
    private final AbstractContainerMenu menu;
    private final Stock key;
    private final boolean deposit;

    BarrelTransfer(Minecraft client,AbstractContainerMenu menu,Stock key,boolean deposit) {
        this.client=client;
        this.menu=menu;
        this.key=key;
        this.deposit=deposit;
    }
    private void pick(int slot,int button) {
        client.gameMode.handleContainerInput(menu.containerId,slot,button,ContainerInput.PICKUP,client.player);
    }

    int move(int limit) {
        return move(limit,-1);
    }
    int move(int limit,int reserved) {
        if(limit<=0 || !menu.getCarried().isEmpty()) return 0;
        int src=-1,dst=-1,room=0;
        for(int i=0;i<63;i++) {
            var slot=menu.getSlot(i);
            var stack=slot.getItem();
            if((i>=27)==deposit) {
                if(key.matches(stack) && slot.mayPickup(client.player)) {
                    src=i;
                    if(stack.getCount()<=limit) break;
                }
            }
        }
        if(src<0) return 0;
        var source=menu.getSlot(src).getItem();
        for(int i=deposit?0:27;i<(deposit?27:63);i++) {
            if(i==reserved) continue;
            var slot=menu.getSlot(i);
            var stack=slot.getItem();
            if(!slot.mayPlace(source) || (!stack.isEmpty() &&
                !net.minecraft.world.item.ItemStack.isSameItemSameComponents(source,stack))) continue;
            int space=Math.min(source.getMaxStackSize(),slot.getMaxStackSize(source))-stack.getCount();
            if(space>0 && (dst<0 || !stack.isEmpty())) {
                dst=i; room=space;
                if(!stack.isEmpty()) break;
            }
        }
        if(dst<0) return 0;
        int size=menu.getSlot(src).getItem().getCount();
        int n=Math.min(size,Math.min(limit,room));
        int half=(size+1)/2;
        boolean split=n<=half && n<room;
        pick(src,split?1:0);
        int held=menu.getCarried().getCount();
        if(held<=n || room==n) pick(dst,0);
        else if(n<=held-n) {
            for(int i=0;i<n;i++) pick(dst,1);
        } else {
            for(int i=0;i<held-n;i++) pick(src,1);
            pick(dst,0);
        }
        if(!menu.getCarried().isEmpty()) pick(src,0);
        return size-menu.getSlot(src).getItem().getCount();
    }
}
