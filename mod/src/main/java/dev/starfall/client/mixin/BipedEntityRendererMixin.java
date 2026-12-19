package dev.starfall.client.mixin;

import dev.starfall.client.skins.WeaponSkins;
import dev.starfall.client.skins.WingFlap;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.item.ItemModelManager;
import net.minecraft.client.render.entity.BipedEntityRenderer;
import net.minecraft.client.render.entity.state.BipedEntityRenderState;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import java.util.UUID;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Armor and wing skins: applies to both the local player AND synced Starfall friends! */
@Mixin(BipedEntityRenderer.class)
public abstract class BipedEntityRendererMixin {
	@Inject(method = "updateBipedRenderState", at = @At("TAIL"))
	private static void starfall$armorSkin(LivingEntity entity, BipedEntityRenderState state, float tickDelta, ItemModelManager models, CallbackInfo ci) {
		if (!(entity instanceof PlayerEntity player)) {
			if (state instanceof WingFlap w) w.starfall$setFlap(false);
			return;
		}
		UUID ownerId = entity == MinecraftClient.getInstance().player ? null : player.getUuid();
		if (state instanceof WingFlap w) {
			w.starfall$setFlap(WeaponSkins.kindOf(state.equippedChestStack) == WeaponSkins.Kind.ELYTRA
				&& WeaponSkins.skinOf(ownerId, state.equippedChestStack) != null);
		}
		try {
			state.equippedHeadStack = WeaponSkins.wornFor(state.equippedHeadStack, ownerId);
			state.equippedChestStack = WeaponSkins.wornFor(state.equippedChestStack, ownerId);
			state.equippedLegsStack = WeaponSkins.wornFor(state.equippedLegsStack, ownerId);
			state.equippedFeetStack = WeaponSkins.wornFor(state.equippedFeetStack, ownerId);
		} catch (RuntimeException ignored) {
		}
	}
}
