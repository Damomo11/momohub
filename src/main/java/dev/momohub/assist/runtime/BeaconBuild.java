package dev.momohub.assist.runtime;

import dev.momohub.assist.BeaconPlan;
import dev.momohub.assist.BeaconPlan.Cell;
import dev.momohub.assist.BeaconPlan.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

final class BeaconBuild {
    private static final Direction[] FACES={Direction.UP,Direction.NORTH,Direction.SOUTH,Direction.WEST,Direction.EAST};
    final LocalPlayer owner;
    final ClientLevel world;
    final BlockPos center,top;
    private final int selected;
    private Material material=Material.NONE;
    private int slot,waitTicks,cooldown;
    private BlockPos pending;
    private String result;
    int remaining,layer;
    String status="";
    BlockPos obstruction,target;
    boolean warning;
    private BlockHitResult hit;

    BeaconBuild(Minecraft client,BlockPos center) {
        this.owner=client.player;
        this.world=client.level;
        this.center=center;
        this.top=center.above(BeaconPlan.LEVELS);
        this.selected=owner.getInventory().getSelectedSlot();
    }

    private BlockPos pos(Cell cell) {
        return center.offset(cell.x(),cell.y(),cell.z());
    }

    private void check(BlockPos pos,boolean beacon) {
        if(obstruction!=null) return;
        if(!world.isInWorldBounds(pos) || !world.getWorldBorder().isWithinBounds(pos)) status="超出建造范围";
        else if(!world.hasChunkAt(pos)) status="请靠近以加载区块";
        else {
            var state=world.getBlockState(pos);
            if(state.canBeReplaced() || (beacon && state.is(Blocks.BEACON))) return;
            status="方块遮挡";
        }
        obstruction=pos;
    }

    boolean inspect() {
        obstruction=target=null;
        hit=null;
        warning=true;
        var plan=BeaconPlan.remaining(cell->{
            var at=pos(cell);
            if(world.getBlockState(at).is(BlockTags.BEACON_BASE_BLOCKS)) return true;
            check(at,false);
            return false;
        });
        remaining=plan.count();
        layer=plan.layer().getFirst().y();
        check(top,true);
        if(obstruction==null) {
            BlockPos.MutableBlockPos beam=new BlockPos.MutableBlockPos();
            for(int y=top.getY()+1;y<=world.getMaxY();y++) {
                beam.set(top.getX(),y,top.getZ());
                var state=world.getBlockState(beam);
                if(state.getLightDampening()>=15 && !state.is(Blocks.BEDROCK)) {
                    obstruction=beam.immutable();
                    status="光柱被挡";
                    break;
                }
            }
        }
        if(obstruction!=null) {
            status+=" · "+obstruction.toShortString();
            return false;
        }
        if(remaining==0 && world.getBlockState(top).is(Blocks.BEACON)) {
            status="满级信标已就位";
            return false;
        }
        if(remaining>0) {
            int iron=0,emerald=0,ironSlot=-1,emeraldSlot=-1;
            var inv=owner.getInventory();
            for(int i=0;i<36;i++) {
                var stack=inv.getItem(i);
                if(stack.is(Items.IRON_BLOCK)) { iron+=stack.getCount(); ironSlot=i; }
                if(stack.is(Items.EMERALD_BLOCK)) { emerald+=stack.getCount(); emeraldSlot=i; }
            }
            boolean creative=owner.getAbilities().instabuild;
            material=plan.choose(iron,emerald,creative,material);
            if(material==Material.NONE) {
                int need=creative?1:remaining;
                status="铁块还差 "+(need-iron)+" 个 · 或绿宝石块还差 "+(need-emerald)+" 个";
                return false;
            }
            slot=owner.inventoryMenu.findSlot(inv,material==Material.IRON?ironSlot:emeraldSlot).orElse(-1);
            if(slot<0) { status="无法切换材料"; return false; }
        } else slot=-1;
        if(!owner.mayBuild()) { status="当前模式无法建造"; return false; }
        warning=false;
        status=remaining==0?"放置信标":(material==Material.IRON?"铁块":"绿宝石块")+" × "+remaining;
        findTarget(plan);
        return true;
    }

    private void findTarget(BeaconPlan.Remaining plan) {
        Vec3 eye=owner.getEyePosition();
        double reach=owner.blockInteractionRange();
        double best=Double.MAX_VALUE,closestOutside=Double.MAX_VALUE;
        BlockPos occupied=null,unsupported=null;
        for(var cell:plan.layer()) {
            var at=pos(cell);
            double distance=eye.distanceToSqr(Vec3.atCenterOf(at));
            if(!world.isUnobstructed(Blocks.IRON_BLOCK.defaultBlockState(),at,CollisionContext.empty())) {
                occupied=at;
                continue;
            }
            boolean support=false;
            for(var face:FACES) {
                BlockPos base=at.relative(face.getOpposite());
                var state=world.getBlockState(base);
                if(face!=Direction.UP && !state.is(BlockTags.BEACON_BASE_BLOCKS)) continue;
                if(state.canBeReplaced() || state.hasBlockEntity() || state.getMenuProvider(world,base)!=null
                    || !state.isFaceSturdy(world,base,face) || !world.mayInteract(owner,base)) continue;
                support=true;
                Vec3 contact=Vec3.atCenterOf(base).relative(face,.5);
                if(eye.distanceToSqr(contact)>reach*reach || distance>=best) continue;
                hit=new BlockHitResult(contact,face,base,false);
                target=at;
                best=distance;
                break;
            }
            if(!support) unsupported=at;
            else if(hit==null && distance<closestOutside) { target=at; closestOutside=distance; }
        }
        if(hit!=null) return;
        if(target!=null) status="走近高亮位置";
        else if(occupied!=null) { target=occupied; status="请让开高亮位置"; }
        else { target=unsupported; status="请补充支撑方块"; }
        if(target!=null) status+=" · "+target.toShortString();
    }

    void confirm(BlockPos pos,BlockState state) {
        if(!pos.equals(pending)) return;
        pending=null;
        boolean beacon=pos.equals(top);
        if(!(beacon?state.is(Blocks.BEACON):state.is(BlockTags.BEACON_BASE_BLOCKS)))
            result="放置未获确认，已停止 · "+pos.toShortString();
        else if(beacon) result="信标已放置 · 右键信标选择效果";
    }

    String advance(Minecraft client) {
        if(result!=null) return result;
        if(pending!=null) return ++waitTicks>100?"放置确认超时，已停止":null;
        if(owner.getInventory().getSelectedSlot()!=selected || !owner.getMainHandItem().is(Items.BEACON))
            return "已停止部署信标";
        if(cooldown>0) { cooldown--; return null; }
        if(!inspect()) return status;
        if(hit==null || owner.isUsingItem() || client.gameMode.isDestroying()) return null;
        if(slot>=0) swap(client);
        try {
            var item=remaining==0?Items.BEACON:material==Material.IRON?Items.IRON_BLOCK:Items.EMERALD_BLOCK;
            if(!owner.getMainHandItem().is(item)) return "切换材料失败，已停止";
            pending=target;
            waitTicks=0;
            if(!client.gameMode.useItemOn(owner,InteractionHand.MAIN_HAND,hit).consumesAction())
                return "无法放置 · "+target.toShortString();
            cooldown=1;
            return null;
        } finally {
            if(slot>=0) swap(client);
        }
    }

    private void swap(Minecraft client) {
        client.gameMode.handleContainerInput(owner.inventoryMenu.containerId,slot,selected,ContainerInput.SWAP,owner);
    }
}
