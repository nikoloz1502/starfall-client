package dev.starfall.client.mixin;

import net.minecraft.client.gui.screen.ingame.HandledScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(HandledScreen.class)
public interface HandledScreenAccessor {
	@Accessor("x")
	int starfall$x();

	@Accessor("y")
	int starfall$y();

	@Accessor("backgroundWidth")
	int starfall$width();

	@Accessor("backgroundHeight")
	int starfall$height();
}
