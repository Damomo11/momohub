package dev.momohub.store.runtime;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;

final class StoreWalk {
    private static final Direction[] CARDINALS={Direction.NORTH,Direction.SOUTH,Direction.WEST,Direction.EAST};
    private final Deque<Vec3> path=new ArrayDeque<>();
    private double closest;
    private int stalled;
    private Vec3 origin;

    void stop() { path.clear(); stalled=0; }
    boolean moving() { return !path.isEmpty(); }

    static BlockHitResult barrelHit(LocalPlayer player,Vec3 eye,BlockPos barrel,double reach) {
        if(new AABB(barrel).distanceToSqr(eye)>reach*reach) return null;
        var hit=player.level().clip(new ClipContext(eye,Vec3.atCenterOf(barrel),
            ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,player));
        return hit.getType()==HitResult.Type.BLOCK && hit.getBlockPos().equals(barrel)
            && hit.getLocation().distanceToSqr(eye)<=reach*reach?hit:null;
    }

    boolean step(Minecraft client,BlockPos goal,double reach) {
        var player=client.player;
        if(player.isPassenger() || player.getAbilities().flying || player.isInWater() || player.isInLava()) return false;
        if(moving()) {
            double distance=path.peek().distanceToSqr(player.position());
            if(distance<.05) {
                path.remove();
                stalled=0;
                closest=Double.POSITIVE_INFINITY;
            } else if(distance<closest-.005) {
                closest=distance;
                stalled=0;
            } else if(++stalled>=20 || origin.distanceToSqr(player.position())>10000) {
                stop();
                return false;
            }
            if(moving()) return true;
        }
        if(!player.onGround()) return false;
        double eyeY=player.getEyeY();
        if(eyeY<goal.getY()-reach-.2 || eyeY>goal.getY()+1+reach+.2) return false;
        plan(player,goal,reach);
        return moving();
    }

    Vec2 input(LocalPlayer player) {
        var next=path.peek();
        if(next==null || player.isPassenger()) return null;
        var toward=next.subtract(player.position());
        double yaw=Math.toRadians(player.getYRot());
        double x=toward.x*Math.cos(yaw)+toward.z*Math.sin(yaw);
        double z=toward.z*Math.cos(yaw)-toward.x*Math.sin(yaw);
        double largest=Math.max(Math.abs(x),Math.abs(z));
        if(largest<.04) return Vec2.ZERO;
        float sideways=Math.abs(x)>=largest*.4142?(float)Math.signum(x):0;
        float forward=Math.abs(z)>=largest*.4142?(float)Math.signum(z):0;
        return new Vec2(sideways,forward).normalized();
    }

    private record Node(BlockPos pos,Vec3 feet,Node previous,int steps,double score) { }

    private void plan(LocalPlayer player,BlockPos goal,double reach) {
        origin=player.position();
        double eyeHeight=player.getEyeY()-player.getY();
        var start=player.blockPosition();
        var queue=new PriorityQueue<Node>(Comparator.comparingDouble(Node::score));
        var visited=new HashSet<BlockPos>();
        queue.add(new Node(start,origin,null,0,0));
        visited.add(start);
        for(int searched=0;searched<1536 && !queue.isEmpty();searched++) {
            var current=queue.remove();
            if(current.previous!=null && barrelHit(player,current.feet.add(0,eyeHeight,0),goal,reach-.12)!=null) {
                for(var node=current;node.previous!=null;node=node.previous) path.addFirst(node.feet);
                closest=Double.POSITIVE_INFINITY;
                return;
            }
            if(current.steps>=96) continue;
            for(var direction:CARDINALS) {
                var next=current.pos.relative(direction);
                if(visited.contains(next) || !player.level().hasChunkAt(next)) continue;
                var feet=standingPoint(player,next,current.feet.y);
                if(feet==null) continue;
                visited.add(next);
                var score=current.steps+1+Math.sqrt(feet.distanceToSqr(Vec3.atCenterOf(goal)));
                queue.add(new Node(next,feet,current,current.steps+1,score));
            }
        }
    }

    private static Vec3 standingPoint(LocalPlayer player,BlockPos cell,double previousY) {
        var world=player.level();
        double x=cell.getX()+.5,z=cell.getZ()+.5;
        var support=new AABB(x-.22,previousY-.21,z-.22,x+.22,previousY+.21,z+.22);
        var floor=world.getBlockCollisions(player,support);
        double y=Double.NEGATIVE_INFINITY;
        for(var shape:floor) y=Math.max(y,shape.max(Direction.Axis.Y));
        if(y<previousY-.20 || y>previousY+.20 || !world.getFluidState(BlockPos.containing(x,y+.1,z)).isEmpty()) return null;
        var feet=new Vec3(x,y,z);
        var box=player.getBoundingBox().move(feet.subtract(player.position())).deflate(1e-5);
        if(world.getBlockCollisions(player,box).iterator().hasNext()) return null;
        return feet;
    }
}
