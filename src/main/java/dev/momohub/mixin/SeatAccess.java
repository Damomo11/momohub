package dev.momohub.mixin;

import com.google.common.collect.ImmutableList;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Entity.class)
public interface SeatAccess {
    @Accessor("passengers")
    void momohub$restoreSeats(ImmutableList<Entity> passengers);
}
