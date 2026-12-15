package dev.starfall.client.mixin;

import dev.starfall.client.module.ModuleManager;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** With the smooth (non-pixel) look enabled, text in the default font is drawn with Starfall's smooth TTF font. */
@Mixin(targets = "net.minecraft.client.font.FontManager$Fonts")
public abstract class FontManagerFontsMixin {
	private static final StyleSpriteSource SMOOTH = new StyleSpriteSource.Font(Identifier.of("starfall", "smooth"));

	@ModifyVariable(method = "getGlyphs", at = @At("HEAD"), argsOnly = true, require = 0)
	private StyleSpriteSource starfall$smoothFont(StyleSpriteSource source) {
		if (StyleSpriteSource.DEFAULT.equals(source) && ModuleManager.INTERFACE.smoothFontActive()) return SMOOTH;
		return source;
	}
}
