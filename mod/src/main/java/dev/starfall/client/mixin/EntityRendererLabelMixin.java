package dev.starfall.client.mixin;

import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.social.Friends;
import dev.starfall.client.util.Theme;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.text.TextColor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
public abstract class EntityRendererLabelMixin {
	/** Puts a ✦ in front of the name tag of players who use Starfall (you, and friends seen online with it). */
	@Inject(method = "updateRenderState", at = @At("TAIL"), require = 0)
	private void starfall$badge(Entity entity, EntityRenderState state, float tickProgress, CallbackInfo ci) {
		if (!(entity instanceof PlayerEntity player) || state.displayName == null) return;
		var m = ModuleManager.NAMETAGS;
		if (!m.isEnabled() || !m.badge.on() || !Friends.usesStarfall(player.getGameProfile().name())) return;
		state.displayName = Text.literal("✦ ").styled(s -> s.withColor(TextColor.fromRgb(Theme.accent & 0xFFFFFF))).append(state.displayName);
	}
}
