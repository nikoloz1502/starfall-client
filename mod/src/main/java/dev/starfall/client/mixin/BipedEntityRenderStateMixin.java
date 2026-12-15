package dev.starfall.client.mixin;

import dev.starfall.client.skins.WingFlap;
import net.minecraft.client.render.entity.state.BipedEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(BipedEntityRenderState.class)
public abstract class BipedEntityRenderStateMixin implements WingFlap {
	@Unique
	private boolean starfall$flap;

	@Override
	public boolean starfall$flap() {
		return starfall$flap;
	}

	@Override
	public void starfall$setFlap(boolean flap) {
		starfall$flap = flap;
	}
}
