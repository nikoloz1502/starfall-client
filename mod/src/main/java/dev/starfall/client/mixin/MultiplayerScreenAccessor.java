package dev.starfall.client.mixin;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.option.ServerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MultiplayerScreen.class)
public interface MultiplayerScreenAccessor {
	@Accessor("parent")
	Screen starfall$getParent();

	@Accessor("serverList")
	@Mutable
	void starfall$setServerList(ServerList list);

	@Accessor("buttonEdit")
	ButtonWidget starfall$getButtonEdit();

	@Accessor("buttonDelete")
	ButtonWidget starfall$getButtonDelete();
}
