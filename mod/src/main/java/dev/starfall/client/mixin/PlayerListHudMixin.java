package dev.starfall.client.mixin;

import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.social.Friends;
import dev.starfall.client.util.Theme;
import net.minecraft.client.gui.hud.PlayerListHud;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.text.Text;
import net.minecraft.text.TextColor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerListHud.class)
public abstract class PlayerListHudMixin {
	@Inject(method = "getPlayerName", at = @At("RETURN"), cancellable = true, require = 0)
	private void starfall$tabBadge(PlayerListEntry entry, CallbackInfoReturnable<Text> cir) {
		var m = ModuleManager.NAMETAGS;
		if (!m.isEnabled() || !m.badgeTab.on() || !Friends.usesStarfall(entry.getProfile().name())) return;
		cir.setReturnValue(Text.literal("✦ ").styled(s -> s.withColor(TextColor.fromRgb(Theme.accent & 0xFFFFFF))).append(cir.getReturnValue()));
	}
}
