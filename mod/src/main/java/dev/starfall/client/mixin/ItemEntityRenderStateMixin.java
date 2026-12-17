package dev.starfall.client.mixin;

import dev.starfall.client.render.ItemPhysicsState;
import net.minecraft.client.render.entity.state.ItemEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ItemEntityRenderState.class)
public abstract class ItemEntityRenderStateMixin implements ItemPhysicsState {
	@Unique private boolean starfall$onGround;
	@Unique private boolean starfall$inWater;
	@Unique private boolean starfall$isBlock;
	@Unique private float starfall$pitch;
	@Unique private float starfall$yaw;
	@Unique private float starfall$roll;

	@Override public boolean starfall$onGround() { return starfall$onGround; }
	@Override public void starfall$setOnGround(boolean v) { starfall$onGround = v; }
	@Override public boolean starfall$inWater() { return starfall$inWater; }
	@Override public void starfall$setInWater(boolean v) { starfall$inWater = v; }
	@Override public boolean starfall$isBlock() { return starfall$isBlock; }
	@Override public void starfall$setIsBlock(boolean v) { starfall$isBlock = v; }
	@Override public float starfall$pitch() { return starfall$pitch; }
	@Override public void starfall$setPitch(float v) { starfall$pitch = v; }
	@Override public float starfall$yaw() { return starfall$yaw; }
	@Override public void starfall$setYaw(float v) { starfall$yaw = v; }
	@Override public float starfall$roll() { return starfall$roll; }
	@Override public void starfall$setRoll(float v) { starfall$roll = v; }
}
