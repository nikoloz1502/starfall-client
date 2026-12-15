package dev.starfall.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.starfall.client.skins.WeaponSkins;
import net.minecraft.client.item.ItemModelManager;
import net.minecraft.component.ComponentType;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.util.HeldItemContext;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Weapon skins: your sword, axe or mace is drawn with the skin's model. */
@Mixin(ItemModelManager.class)
public abstract class ItemModelManagerMixin {
	@WrapOperation(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/item/ItemStack;get(Lnet/minecraft/component/ComponentType;)Ljava/lang/Object;", ordinal = 0))
	private Object starfall$skin(ItemStack stack, ComponentType<?> type, Operation<Object> original, @Local(argsOnly = true) HeldItemContext holder) {
		Object value = original.call(stack, type);
		if (type != DataComponentTypes.ITEM_MODEL) return value;
		if (value instanceof Identifier id && id.getNamespace().equals("starfall")) return value; // previews in the skins screen
		try {
			Identifier skin = WeaponSkins.modelFor(stack, holder);
			return skin != null ? skin : value;
		} catch (RuntimeException e) {
			return value;
		}
	}
}
