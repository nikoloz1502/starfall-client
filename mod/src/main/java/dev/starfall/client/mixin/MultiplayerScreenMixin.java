package dev.starfall.client.mixin;

import dev.starfall.client.gui.PopularServersScreen;
import dev.starfall.client.util.L;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextWidget;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Two tabs at the top of the multiplayer screen: "Мои серверы" (vanilla list) and "Популярные" (Starfall list). */
@Mixin(MultiplayerScreen.class)
public abstract class MultiplayerScreenMixin extends Screen {
	protected MultiplayerScreenMixin(Text title) {
		super(title);
	}

	@Inject(method = "init", at = @At("TAIL"))
	private void starfall$tabs(CallbackInfo ci) {
		boolean popular = (Object) this instanceof PopularServersScreen;
		// the tabs take the place of the "Play Multiplayer" title
		for (Element e : children()) if (e instanceof TextWidget t && t.getY() < 30) t.visible = false;
		Screen parent = ((MultiplayerScreenAccessor) this).starfall$getParent();
		int w = Math.min(120, width / 2 - 8), x = width / 2 - w - 2;
		ButtonWidget mine = addDrawableChild(ButtonWidget.builder(Text.literal(L.t("Мои серверы")),
			b -> client.setScreen(new MultiplayerScreen(parent))).dimensions(x, 6, w, 20).build());
		ButtonWidget top = addDrawableChild(ButtonWidget.builder(Text.literal(L.t("Популярные")),
			b -> client.setScreen(new PopularServersScreen(parent))).dimensions(x + w + 4, 6, w, 20).build());
		mine.active = popular; // the open tab is shown pressed (inactive)
		top.active = !popular;
	}
}
