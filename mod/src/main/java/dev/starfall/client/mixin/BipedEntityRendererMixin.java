package dev.starfall.client.mixin;

import dev.starfall.client.skins.WeaponSkins;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.item.ItemModelManager;
import net.minecraft.client.render.entity.BipedEntityRenderer;
import net.minecraft.client.render.entity.state.BipedEntityRenderState;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Armor skins: the armor you wear is drawn with the skin's texture. */
@Mixin(BipedEntityRenderer.class)
public abstract class BipedEntityRendererMixin {
	@Inject(method = "updateBipedRenderState", at = @At("TAIL"))
	private static void starfall$armorSkin(LivingEntity entity, BipedEntityRenderState state, float tickDelta, ItemModelManager models, CallbackInfo ci) {
		if (entity != MinecraftClient.getInstance().player) return;
		try {
			state.equippedHeadStack = WeaponSkins.armor(state.equippedHeadStack);
			state.equippedChestStack = WeaponSkins.armor(state.equippedChestStack);
			state.equippedLegsStack = WeaponSkins.armor(state.equippedLegsStack);
			state.equippedFeetStack = WeaponSkins.armor(state.equippedFeetStack);
		} catch (RuntimeException ignored) {
		}
	}
}
