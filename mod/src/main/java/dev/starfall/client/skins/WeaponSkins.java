package dev.starfall.client.skins;

import dev.starfall.client.module.ModuleManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.EquippableComponent;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.equipment.EquipmentAsset;
import net.minecraft.item.equipment.EquipmentAssetKeys;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.HeldItemContext;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

/**
 * Skins for weapons, tools, armor, wings and the totem. Only you see them: the game is told to draw another model for
 * the items you hold and another texture for what you wear. Items, enchantments and damage stay the same.
 * A skin is chosen per material (a diamond sword and a netherite sword can look different), or for all materials at once.
 */
public final class WeaponSkins {
	public static final String[] TOOL_MATERIALS = {"wooden", "stone", "copper", "iron", "golden", "diamond", "netherite"};
	public static final String[] ARMOR_MATERIALS = {"leather", "chainmail", "copper", "iron", "golden", "diamond", "netherite", "turtle"};
	private static final String[] NONE = {};

	public enum Kind {
		SWORD("sword", "Мечи", TOOL_MATERIALS),
		AXE("axe", "Топоры", TOOL_MATERIALS),
		PICKAXE("pickaxe", "Кирки", TOOL_MATERIALS),
		SHOVEL("shovel", "Лопаты", TOOL_MATERIALS),
		HOE("hoe", "Мотыги", TOOL_MATERIALS),
		SPEAR("spear", "Копья", TOOL_MATERIALS),
		MACE("mace", "Булава", NONE),
		TRIDENT("trident", "Трезубец", NONE),
		BOW("bow", "Лук", NONE),
		CROSSBOW("crossbow", "Арбалет", NONE),
		SHIELD("shield", "Щит", NONE),
		TOTEM("totem", "Тотем", NONE),
		ARMOR("armor", "Броня", ARMOR_MATERIALS),
		ELYTRA("elytra", "Элитры", NONE);

		public final String id, title;
		public final String[] materials, skins;

		Kind(String id, String title, String[] materials) {
			this.id = id;
			this.title = title;
			this.materials = materials;
			this.skins = SkinData.IDS.getOrDefault(id, NONE);
		}

		/** The vanilla item shown for this kind and material ("" = the kind's usual item). */
		public Item item(String material) {
			if (materials.length == 0) {
				return switch (this) {
					case MACE -> Items.MACE;
					case TRIDENT -> Items.TRIDENT;
					case BOW -> Items.BOW;
					case CROSSBOW -> Items.CROSSBOW;
					case SHIELD -> Items.SHIELD;
					case TOTEM -> Items.TOTEM_OF_UNDYING;
					default -> Items.ELYTRA;
				};
			}
			String m = material.isEmpty() ? "diamond" : material;
			String path = this == ARMOR ? (m.equals("turtle") ? "turtle_helmet" : m + "_chestplate") : m + "_" + id;
			Item item = Registries.ITEM.get(Identifier.ofVanilla(path));
			return item == Items.AIR ? Items.BARRIER : item;
		}

		/** Item model of a skin. */
		public Identifier model(String skin) {
			return Identifier.of("starfall", "skin/" + id + "_" + skin);
		}

		public String skinName(String skin) {
			String n = SkinData.NAMES.get(id + "/" + skin);
			return n != null ? n : SkinData.NAMES.getOrDefault(skin, skin);
		}
	}

	/** True while the skins screen draws its previews: items are drawn exactly as asked. */
	public static boolean preview;

	private WeaponSkins() {
	}

	@Nullable
	public static Kind kindOf(ItemStack s) {
		if (s == null || s.isEmpty()) return null;
		if (s.isIn(ItemTags.SWORDS)) return Kind.SWORD;
		if (s.isIn(ItemTags.AXES)) return Kind.AXE;
		if (s.isIn(ItemTags.PICKAXES)) return Kind.PICKAXE;
		if (s.isIn(ItemTags.SHOVELS)) return Kind.SHOVEL;
		if (s.isIn(ItemTags.HOES)) return Kind.HOE;
		if (s.isIn(ItemTags.SPEARS)) return Kind.SPEAR;
		if (s.isOf(Items.MACE)) return Kind.MACE;
		if (s.isOf(Items.TRIDENT)) return Kind.TRIDENT;
		if (s.isOf(Items.BOW)) return Kind.BOW;
		if (s.isOf(Items.CROSSBOW)) return Kind.CROSSBOW;
		if (s.isOf(Items.SHIELD)) return Kind.SHIELD;
		if (s.isOf(Items.TOTEM_OF_UNDYING)) return Kind.TOTEM;
		if (s.isOf(Items.ELYTRA)) return Kind.ELYTRA;
		if (s.isIn(ItemTags.HEAD_ARMOR) || s.isIn(ItemTags.CHEST_ARMOR) || s.isIn(ItemTags.LEG_ARMOR) || s.isIn(ItemTags.FOOT_ARMOR)) return Kind.ARMOR;
		return null;
	}

	/** "diamond" for diamond_sword, "turtle" for turtle_helmet, "" for items without materials. */
	public static String materialOf(ItemStack s, Kind k) {
		if (k.materials.length == 0) return "";
		String path = Registries.ITEM.getId(s.getItem()).getPath();
		int i = path.lastIndexOf('_');
		return i > 0 ? path.substring(0, i) : path;
	}

	/** Chosen skin id for this kind and material, or null. */
	@Nullable
	public static String chosen(Kind kind, String material) {
		if (!ModuleManager.SKINS.isEnabled()) return null;
		String s = ModuleManager.SKINS.choice(kind, material);
		return s == null || s.isEmpty() ? null : s;
	}

	@Nullable
	public static String skinOf(ItemStack stack) {
		Kind k = kindOf(stack);
		return k == null ? null : chosen(k, materialOf(stack, k));
	}

	/** The model to draw instead of the item's own, or null. Other players' items are left alone. */
	@Nullable
	public static Identifier modelFor(ItemStack stack, @Nullable HeldItemContext holder) {
		if (preview || stack == null || stack.isEmpty()) return null;
		LivingEntity e = holder == null ? null : holder.getEntity();
		if (e != null && e != MinecraftClient.getInstance().player) return null;
		Kind k = kindOf(stack);
		if (k == null || k == Kind.ARMOR) return null; // armor keeps its icon, the look changes on the body
		String s = chosen(k, materialOf(stack, k));
		if (s == null) return null;
		if (k == Kind.TOTEM && "self".equals(s) && TotemSkin.slim()) return k.model("self_slim");
		return k.model(s);
	}

	/** A copy of a worn armor piece or elytra that points at the chosen skin (the original is not touched). */
	public static ItemStack worn(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return stack;
		Kind k = kindOf(stack);
		if (k != Kind.ARMOR && k != Kind.ELYTRA) return stack;
		String s = chosen(k, materialOf(stack, k));
		if (s == null) return stack;
		EquippableComponent eq = stack.get(DataComponentTypes.EQUIPPABLE);
		if (eq == null || eq.assetId().isEmpty()) return stack;
		RegistryKey<EquipmentAsset> key = RegistryKey.of(EquipmentAssetKeys.REGISTRY_KEY,
			Identifier.of("starfall", (k == Kind.ELYTRA ? "wings_" : "skin_") + s));
		ItemStack copy = stack.copy();
		copy.set(DataComponentTypes.EQUIPPABLE, new EquippableComponent(eq.slot(), eq.equipSound(), Optional.of(key), eq.cameraOverlay(),
			eq.allowedEntities(), eq.dispensable(), eq.swappable(), eq.damageOnHurt(), eq.equipOnInteract(), eq.canBeSheared(), eq.shearingSound()));
		return copy;
	}

	/** True when a worn stack was given a Starfall skin by {@link #worn}. */
	public static boolean isSkinned(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return false;
		EquippableComponent eq = stack.get(DataComponentTypes.EQUIPPABLE);
		return eq != null && eq.assetId().map(k -> k.getValue().getNamespace().equals("starfall")).orElse(false);
	}

	public static Identifier armorTexture(String skin, boolean legs) {
		return Identifier.of("starfall", "textures/entity/equipment/" + (legs ? "humanoid_leggings" : "humanoid") + "/skin_" + skin + ".png");
	}

	public static Identifier wingsTexture(String skin) {
		return Identifier.of("starfall", "textures/entity/equipment/wings/wings_" + skin + ".png");
	}
}
