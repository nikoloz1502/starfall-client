package dev.starfall.client.mixin;

import net.minecraft.client.network.ClientPlayerInteractionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Sends the selected hotbar slot to the server right away (vanilla does it at the start of the next action). */
@Mixin(ClientPlayerInteractionManager.class)
public interface InteractionManagerInvoker {
	@Invoker("syncSelectedSlot")
	void starfall$syncSelectedSlot();
}
