package dev.starfall.client.mixin;

import dev.starfall.client.gui.WaypointEditScreen;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.waypoints.Waypoints;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** GPS button in chat, and clicks on coordinates that Starfall made clickable. */
@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin extends Screen {
	protected ChatScreenMixin(Text title) {
		super(title);
	}

	@Inject(method = "init", at = @At("TAIL"))
	private void starfall$gpsButton(CallbackInfo ci) {
		if (!ModuleManager.WAYPOINTS.isEnabled() || !ModuleManager.WAYPOINTS.chatButton.on() || client == null || client.player == null) return;
		addDrawableChild(ButtonWidget.builder(Text.literal("GPS"), b -> client.setScreen(new WaypointEditScreen(null, null)))
			.dimensions(width - 48, height - 36, 44, 18).build());
	}

	@Inject(method = "handleClickEvent(Lnet/minecraft/text/Style;Z)Z", at = @At("HEAD"), cancellable = true)
	private void starfall$gpsClick(Style style, boolean insert, CallbackInfoReturnable<Boolean> cir) {
		if (style != null && style.getClickEvent() instanceof ClickEvent.Custom c && Waypoints.CLICK_ID.equals(c.id())) {
			Waypoints.onChatClick(c.payload());
			cir.setReturnValue(true);
		}
	}
}
