package dev.momohub.crossbow;

import java.util.function.IntUnaryOperator;

/** Positive counts are the slots matching the first projectile, including its components. */
public record RefillPlan(int target,int donor,int amount) {
    public static RefillPlan choose(int desired,int maxStack,IntUnaryOperator count) {
        int limit=Math.min(desired,maxStack);
        int target=-1, donor=-1, largest=0, second=0;
        for(int i=0;i<27;i++) {
            int n=count.applyAsInt(i);
            if(n==limit) return new RefillPlan(i,-1,limit);
            if(n>largest) {
                donor=target; second=largest;
                target=i; largest=n;
            } else if(n>second) {
                donor=i; second=n;
            }
        }
        return new RefillPlan(target,largest<limit?donor:-1,Math.min(limit,largest));
    }
}
