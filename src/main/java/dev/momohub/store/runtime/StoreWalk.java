package dev.momohub.store.runtime;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class StoreWalk {
    private static final Direction[] CARDINALS={Direction.NORTH,Direction.SOUTH,Direction.WEST,Direction.EAST};
    private final Deque<Vec3> path;
    private double closest=Double.POSITIVE_INFINITY;
    private int stalled;
    // A diameter of 256 blocks at maximum scan radius, plus room for detours.
    private static final int MAX_STEPS=320;
    private static final double ARRIVAL_SQR=.09*.09;

    StoreWalk() { this(List.of()); }
    StoreWalk(Collection<Vec3> steps) { path=new ArrayDeque<>(steps); }

    void stop() { path.clear(); stalled=0; closest=Double.POSITIVE_INFINITY; }
    boolean moving() { return !path.isEmpty(); }

    static boolean atStation(BlockPos station,BlockPos feet) {
        return station!=null && station.getX()==feet.getX() && station.getZ()==feet.getZ();
    }

    // Once the last planned stand is reached the caller has already tested the
    // actual eye ray. Replanning here would exclude this cell and send us back.
    boolean advance(Vec3 feet) {
        if(!moving()) return false;
        double distance=path.getFirst().distanceToSqr(feet);
        if(distance<(path.size()==1?ARRIVAL_SQR:.05)) {
            path.remove();
            stalled=0;
            closest=Double.POSITIVE_INFINITY;
        } else if(distance<closest-.001) {
            closest=distance;
            stalled=0;
        } else if(++stalled>=20) stop();
        return moving();
    }

    static BlockHitResult barrelHit(LocalPlayer player,Vec3 eye,BlockPos barrel,double reach,StoreRoute route) {
        if(new AABB(barrel).distanceToSqr(eye)>reach*reach) return null;
        boolean layered=route.sameAisle(BlockPos.containing(eye),barrel);
        var hit=trace(player,eye,Vec3.atCenterOf(barrel),barrel,reach,layered);
        if(hit!=null) return hit;
        // At grazing angles a ray through the center can hit the adjacent barrel.
        // Try the nearest point on each surface facing the player.
        for(var face:Direction.values()) {
            var point=surface(eye,barrel,face);
            if(point==null) continue;
            hit=trace(player,eye,point,barrel,reach,layered);
            if(hit!=null) return hit;
        }
        return null;
    }

    static Vec3 surface(Vec3 eye,BlockPos barrel,Direction face) {
        var center=Vec3.atCenterOf(barrel);
        var delta=eye.subtract(center);
        if(delta.x*face.getStepX()+delta.y*face.getStepY()+delta.z*face.getStepZ()<=.5) return null;
        return center.add(face.getStepX()!=0?face.getStepX()*.49999:Math.clamp(delta.x,-.49,.49),
            face.getStepY()!=0?face.getStepY()*.49999:Math.clamp(delta.y,-.49,.49),
            face.getStepZ()!=0?face.getStepZ()*.49999:Math.clamp(delta.z,-.49,.49));
    }

    private static BlockHitResult trace(LocalPlayer player,Vec3 eye,Vec3 point,BlockPos barrel,double reach,boolean layered) {
        var hit=player.level().clip(new ClipContext(eye,point,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,player) {
            @Override public VoxelShape getBlockShape(BlockState state,BlockGetter level,BlockPos pos) {
                // Dense cylinders stack barrels behind each other. Other walls still block use.
                if(layered && !pos.equals(barrel) && state.is(Blocks.BARREL)) return Shapes.empty();
                return super.getBlockShape(state,level,pos);
            }
        });
        return hit.getType()==HitResult.Type.BLOCK && hit.getBlockPos().equals(barrel)
            && hit.getLocation().distanceToSqr(eye)<=reach*reach?hit:null;
    }

    boolean step(Minecraft client,BlockPos goal,double reach,StoreRoute route) {
        var player=client.player;
        if(player.isPassenger() || player.getAbilities().flying || player.isInWater() || player.isInLava()) return false;
        if(moving()) return advance(player.position());
        if(!player.onGround()) return false;
        plan(player,goal,reach,route);
        return moving();
    }

    boolean jump(LocalPlayer player) {
        return moving() && player.onGround() && path.peek().y-player.getY()>player.maxUpStep()+.001;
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

    private void plan(LocalPlayer player,BlockPos goal,double reach,StoreRoute route) {
        double eyeHeight=player.getEyeY()-player.getY();
        var start=player.blockPosition();
        var station=route.station(goal,start.getY());
        var center=new Vec3(start.getX()+.5,player.getY(),start.getZ()+.5);
        if(atStation(station,start)) {
            // Don't search adjacent sections for a barrel beyond the aisle's reach.
            if(center.distanceToSqr(player.position())>=ARRIVAL_SQR &&
                barrelHit(player,center.add(0,eyeHeight,0),goal,reach,route)!=null) {
                path.add(center);
                closest=Double.POSITIVE_INFINITY;
            }
            return;
        }
        var destination=station==null?goal:station;
        var queue=new PriorityQueue<Node>(Comparator.comparingDouble(Node::score).thenComparingInt(n->-n.steps));
        var best=new HashMap<BlockPos,Integer>();
        queue.add(new Node(start,player.position(),null,0,0));
        best.put(start,0);
        for(int searched=0;searched<4096 && !queue.isEmpty();searched++) {
            var current=queue.remove();
            if(current.steps>best.get(current.pos)) continue;
            if(current.previous!=null && (station!=null ? atStation(station,current.pos)
                : barrelHit(player,current.feet.add(0,eyeHeight,0),goal,reach,route)!=null)) {
                for(var node=current;node.previous!=null;node=node.previous) path.addFirst(node.feet);
                closest=Double.POSITIVE_INFINITY;
                return;
            }
            if(current.steps>=MAX_STEPS) continue;
            for(var direction:CARDINALS) {
                var next=current.pos.relative(direction);
                if(!player.level().hasChunkAt(next)) continue;
                var feet=standingPoint(player,next,current.feet);
                if(feet==null) continue;
                next=BlockPos.containing(feet);
                if(best.getOrDefault(next,Integer.MAX_VALUE)<=current.steps+1) continue;
                best.put(next,current.steps+1);
                var score=current.steps+1+Math.abs(next.getX()-destination.getX())+Math.abs(next.getZ()-destination.getZ());
                queue.add(new Node(next,feet,current,current.steps+1,score));
            }
        }
    }

    private static Vec3 standingPoint(LocalPlayer player,BlockPos cell,Vec3 previous) {
        var world=player.level();
        double previousY=previous.y;
        double x=cell.getX()+.5,z=cell.getZ()+.5;
        var support=new AABB(x-.22,previousY-1.01,z-.22,x+.22,previousY+1.01,z+.22);
        var floor=world.getBlockCollisions(player,support);
        double y=Double.NEGATIVE_INFINITY;
        for(var shape:floor) y=Math.max(y,shape.max(Direction.Axis.Y));
        if(y<previousY-1 || y>previousY+1 || !world.getFluidState(BlockPos.containing(x,y+.1,z)).isEmpty()) return null;
        var feet=new Vec3(x,y,z);
        var box=player.getBoundingBox().move(feet.subtract(player.position())).deflate(1e-5);
        if(world.getBlockCollisions(player,box).iterator().hasNext()) return null;
        if(y>previousY+.001) {
            double lift=y-previousY>player.maxUpStep()?1.26:y-previousY;
            var above=player.getBoundingBox().move(previous.subtract(player.position())).expandTowards(0,lift,0).deflate(1e-5);
            if(world.getBlockCollisions(player,above).iterator().hasNext()) return null;
        }
        return feet;
    }
}
