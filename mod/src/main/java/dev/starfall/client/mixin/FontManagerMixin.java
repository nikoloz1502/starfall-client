package dev.starfall.client.mixin;

import dev.starfall.client.util.CustomSmoothFont;
import net.minecraft.client.font.FontManager;
import net.minecraft.client.font.FontStorage;
import net.minecraft.client.texture.TextureManager;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;

@Mixin(FontManager.class)
public abstract class FontManagerMixin {
	private static final Identifier SMOOTH = Identifier.of("starfall", "smooth");
	private static final Identifier DEFAULT = Identifier.ofVanilla("default");

	@Shadow
	@Final
	private Map<Identifier, FontStorage> fontStorages;

	@Shadow
	@Final
	private TextureManager textureManager;

	/** Resolves Starfall's selectable / user-imported smooth font, or falls back safely to default. */
	@Inject(method = "getStorageInternal", at = @At("HEAD"), cancellable = true, require = 0)
	private void starfall$smoothFallback(Identifier id, CallbackInfoReturnable<FontStorage> cir) {
		if (SMOOTH.equals(id)) {
			FontStorage custom = CustomSmoothFont.resolveStorage(fontStorages, textureManager, SMOOTH);
			if (custom != null) {
				cir.setReturnValue(custom);
				return;
			}
			if (!fontStorages.containsKey(id)) {
				FontStorage fallback = fontStorages.get(DEFAULT);
				if (fallback != null) cir.setReturnValue(fallback);
			}
		}
	}
}
