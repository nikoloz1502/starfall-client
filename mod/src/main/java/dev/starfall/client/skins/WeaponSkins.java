package dev.starfall.client.skins;

import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.setting.ModeSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.EquippableComponent;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.equipment.EquipmentAssetKeys;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.HeldItemContext;
import net.minecraft.util.Identifier;

import java.util.Optional;

/**
 * Weapon and armor skins. Only you see them: the game is told to draw another model for your sword, axe or mace,
 * and another texture for the armor you wear. Items, enchantments and damage stay the same.
 * All art is original pixel art from tools/skins.
 */
public final class WeaponSkins {
	public enum Kind {
		SWORD("Мечи", Items.DIAMOND_SWORD,
			new String[]{"starfall", "emerald", "flame", "frost", "shadow", "solar"},
			new String[]{"Звездопад", "Изумрудный шип", "Пламя", "Мороз", "Тень", "Солнце"}),
		AXE("Топоры", Items.DIAMOND_AXE,
			new String[]{"norse", "frost", "ember"},
			new String[]{"Северная секира", "Ледяная секира", "Угольная секира"}),
		MACE("Булава", Items.MACE,
			new String[]{"storm", "stone", "frost"},
			new String[]{"Молот бури", "Каменный молот", "Ледяной молот"}),
		ARMOR("Броня", Items.DIAMOND_CHESTPLATE,
			new String[]{"starfall", "emerald", "flame", "frost", "shadow", "norse"},
			new String[]{"Звёздная", "Изумрудная", "Пламенная", "Ледяная", "Теневая", "Северная"});

		public final String title;
		public final net.minecraft.item.Item icon;
		public final String[] ids, names;

		Kind(String title, net.minecraft.item.Item icon, String[] ids, String[] names) {
			this.title = title;
			this.icon = icon;
			this.ids = ids;
			this.names = names;
		}

		/** "Без скина" + skin names, for the module's mode setting. */
		public String[] options() {
			String[] o = new String[names.length + 1];
			o[0] = "Без скина";
			System.arraycopy(names, 0, o, 1, names.length);
			return o;
		}

		public String prefix() {
			return name().toLowerCase(java.util.Locale.ROOT);
		}

		/** Item model of a skin (index in ids). */
		public Identifier model(int skin) {
			return Identifier.of("starfall", "skin/" + prefix() + "_" + ids[skin]);
		}

		/** Equipment texture of an armor skin. */
		public Identifier armorTexture(int skin) {
			return Identifier.of("starfall", "textures/entity/equipment/humanoid/skin_" + ids[skin] + ".png");
		}

		public Identifier legsTexture(int skin) {
			return Identifier.of("starfall", "textures/entity/equipment/humanoid_leggings/skin_" + ids[skin] + ".png");
		}
	}

	/** True while the skins screen draws its previews: items are drawn exactly as asked. */
	public static boolean preview;

	private WeaponSkins() {
	}

	/** Chosen skin of a kind, -1 = none. */
	public static int chosen(Kind kind) {
		ModeSetting m = ModuleManager.SKINS.setting(kind);
		return ModuleManager.SKINS.isEnabled() ? m.get() - 1 : -1;
	}

	private static Kind kindOf(ItemStack stack) {
		if (stack.isIn(ItemTags.SWORDS)) return Kind.SWORD;
		if (stack.isIn(ItemTags.AXES)) return Kind.AXE;
		if (stack.isOf(Items.MACE)) return Kind.MACE;
		return null;
	}

	/** The model to draw instead of the item's own, or null. Other players' items are left alone. */
	public static Identifier modelFor(ItemStack stack, HeldItemContext holder) {
		if (preview || stack == null || stack.isEmpty()) return null;
		LivingEntity e = holder == null ? null : holder.getEntity();
		if (e != null && e != MinecraftClient.getInstance().player) return null;
		Kind k = kindOf(stack);
		if (k == null) return null;
		int s = chosen(k);
		return s < 0 ? null : k.model(s);
	}

	/** A copy of a worn armor piece that points at the chosen skin's texture (the original is not touched). */
	public static ItemStack armor(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return stack;
		int s = chosen(Kind.ARMOR);
		if (s < 0) return stack;
		if (!(stack.isIn(ItemTags.HEAD_ARMOR) || stack.isIn(ItemTags.CHEST_ARMOR) || stack.isIn(ItemTags.LEG_ARMOR) || stack.isIn(ItemTags.FOOT_ARMOR))) return stack;
		EquippableComponent eq = stack.get(DataComponentTypes.EQUIPPABLE);
		if (eq == null || eq.assetId().isEmpty()) return stack;
		RegistryKey<net.minecraft.item.equipment.EquipmentAsset> key = RegistryKey.of(EquipmentAssetKeys.REGISTRY_KEY, Identifier.of("starfall", "skin_" + Kind.ARMOR.ids[s]));
		ItemStack copy = stack.copy();
		copy.set(DataComponentTypes.EQUIPPABLE, new EquippableComponent(eq.slot(), eq.equipSound(), Optional.of(key), eq.cameraOverlay(),
			eq.allowedEntities(), eq.dispensable(), eq.swappable(), eq.damageOnHurt(), eq.equipOnInteract(), eq.canBeSheared(), eq.shearingSound()));
		return copy;
	}
}
