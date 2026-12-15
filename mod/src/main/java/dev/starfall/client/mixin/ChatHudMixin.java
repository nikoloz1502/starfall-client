package dev.starfall.client.mixin;

import dev.starfall.client.waypoints.Waypoints;
import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Coordinates in incoming chat messages become clickable (GPS). */
@Mixin(ChatHud.class)
public abstract class ChatHudMixin {
	@ModifyVariable(method = "addMessage(Lnet/minecraft/text/Text;Lnet/minecraft/network/message/MessageSignatureData;Lnet/minecraft/client/gui/hud/MessageIndicator;)V",
		at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private Text starfall$coords(Text message) {
		try {
			return Waypoints.linkify(message);
		} catch (RuntimeException e) {
			return message;
		}
	}
}
