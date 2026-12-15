package dev.starfall.client.mixin;

import dev.starfall.client.skins.WeaponSkins;
import dev.starfall.client.skins.WingFlap;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.item.ItemModelManager;
import net.minecraft.client.render.entity.BipedEntityRenderer;
import net.minecraft.client.render.entity.state.BipedEntityRenderState;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Armor and wing skins: what you wear is drawn with the skin's texture. Other players are left alone. */
@Mixin(BipedEntityRenderer.class)
public abstract class BipedEntityRendererMixin {
	@Inject(method = "updateBipedRenderState", at = @At("TAIL"))
	private static void starfall$armorSkin(LivingEntity entity, BipedEntityRenderState state, float tickDelta, ItemModelManager models, CallbackInfo ci) {
		boolean mine = entity == MinecraftClient.getInstance().player;
		if (state instanceof WingFlap w) {
			w.starfall$setFlap(mine && WeaponSkins.kindOf(state.equippedChestStack) == WeaponSkins.Kind.ELYTRA && WeaponSkins.skinOf(state.equippedChestStack) != null);
		}
		if (!mine) return;
		try {
			state.equippedHeadStack = WeaponSkins.worn(state.equippedHeadStack);
			state.equippedChestStack = WeaponSkins.worn(state.equippedChestStack);
			state.equippedLegsStack = WeaponSkins.worn(state.equippedLegsStack);
			state.equippedFeetStack = WeaponSkins.worn(state.equippedFeetStack);
		} catch (RuntimeException ignored) {
		}
	}
}
