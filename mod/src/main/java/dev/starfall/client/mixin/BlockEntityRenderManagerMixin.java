package dev.starfall.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.starfall.client.module.ModuleManager;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.render.block.entity.BlockEntityRenderManager;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BlockEntityRenderManager.class)
public abstract class BlockEntityRenderManagerMixin {
	@WrapOperation(method = "getRenderState", require = 0, at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/render/block/entity/BlockEntityRenderer;isInRenderDistance(Lnet/minecraft/block/entity/BlockEntity;Lnet/minecraft/util/math/Vec3d;)Z"))
	private boolean starfall$limitDistance(BlockEntityRenderer<?, ?> renderer, BlockEntity blockEntity, Vec3d pos, Operation<Boolean> original) {
		return original.call(renderer, blockEntity, pos) && ModuleManager.OPTIMIZE.blockEntityVisible(blockEntity, pos);
	}
}
