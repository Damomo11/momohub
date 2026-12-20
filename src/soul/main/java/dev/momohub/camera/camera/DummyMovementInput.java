package dev.momohub.camera.camera;

import net.minecraft.client.player.ClientInput;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import dev.momohub.camera.movement.BodyWalkController;

/**
 * Body input while soul-out is active: neutral unless a walking route is running.
 * Camera keys (including Shift descent) never sneak or dismount the real body.
 */
public class DummyMovementInput extends ClientInput {
    @Override
    public void tick() {
        BodyWalkController.Motion motion = BodyWalkController.tick();
        this.keyPresses = new Input(motion.forward() > 0, motion.forward() < 0,
                motion.strafe() > 0, motion.strafe() < 0, motion.jump(), false, false);
        this.moveVector = new Vec2(motion.strafe(), motion.forward());
    }

    @Override
    public boolean hasForwardImpulse() {
        return this.moveVector.y > 1.0E-5F;
    }

    @Override
    public Vec2 getMoveVector() {
        return this.moveVector;
    }

    @Override
    public void makeJump() {
    }
}
