package dev.starfall.client.mixin;

import net.minecraft.client.option.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets the PvP layout "press" a vanilla binding exactly like its own key would. */
@Mixin(KeyBinding.class)
public interface KeyBindingAccessor {
	@Accessor("timesPressed")
	int starfall$getTimesPressed();

	@Accessor("timesPressed")
	void starfall$setTimesPressed(int times);
}
