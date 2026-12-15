package dev.starfall.client.module.visual;

import dev.starfall.client.gui.SkinsScreen;
import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.setting.ActionSetting;
import dev.starfall.client.setting.ModeSetting;
import dev.starfall.client.skins.WeaponSkins.Kind;
import net.minecraft.client.MinecraftClient;

/** Weapon and armor skins (see dev.starfall.client.skins.WeaponSkins). */
public class SkinsModule extends Module {
	private final ActionSetting pick = add(new ActionSetting("pick", "Выбрать скины", "Открыть", () -> {
		MinecraftClient mc = MinecraftClient.getInstance();
		mc.setScreen(new SkinsScreen(mc.currentScreen));
	}));
	public final ModeSetting sword = add(new ModeSetting("sword", "Меч", 0, Kind.SWORD.options()));
	public final ModeSetting axe = add(new ModeSetting("axe", "Топор", 0, Kind.AXE.options()));
	public final ModeSetting mace = add(new ModeSetting("mace", "Булава", 0, Kind.MACE.options()));
	public final ModeSetting armor = add(new ModeSetting("armor", "Броня", 0, Kind.ARMOR.options()));

	public SkinsModule() {
		super("skins", "Скины оружия и брони", "Свой вид для мечей, топоров, булавы и брони. Видишь только ты", Category.VISUAL, true);
	}

	public ModeSetting setting(Kind kind) {
		return switch (kind) {
			case SWORD -> sword;
			case AXE -> axe;
			case MACE -> mace;
			case ARMOR -> armor;
		};
	}
}
