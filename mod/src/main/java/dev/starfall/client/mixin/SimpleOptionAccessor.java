package dev.starfall.client.mixin;

import net.minecraft.client.option.SimpleOption;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(SimpleOption.class)
public interface SimpleOptionAccessor {
	/** Sets the value directly, bypassing the slider's 0..1 range check (used by Fullbright). */
	@Accessor("value")
	void starfall$setValue(Object value);
}
