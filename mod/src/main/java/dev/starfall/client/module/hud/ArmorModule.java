package dev.starfall.client.module.hud;

import dev.starfall.client.module.HudModule;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.ModeSetting;
import dev.starfall.client.util.Render;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import java.util.ArrayList;
import java.util.List;

public class ArmorModule extends HudModule {
	private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

	private final ModeSetting mode = add(new ModeSetting("mode", "Прочность", 0, "Число", "Проценты", "Скрыть"));
	private final BoolSetting hand = add(new BoolSetting("hand", "Предмет в руке", true));
	private final BoolSetting durabilityColor = add(new BoolSetting("dur_color", "Цвет по прочности", true));

	private List<ItemStack> preview;

	public ArmorModule() {
		super("armor", "Броня", "Броня и предмет в руке с прочностью", true, 0.005f, 0.52f);
	}

	private List<ItemStack> preview() {
		if (preview == null) {
			preview = new ArrayList<>();
			preview.add(damaged(new ItemStack(Items.DIAMOND_HELMET), 0.1f));
			preview.add(damaged(new ItemStack(Items.DIAMOND_CHESTPLATE), 0.35f));
			preview.add(damaged(new ItemStack(Items.DIAMOND_LEGGINGS), 0.6f));
			preview.add(damaged(new ItemStack(Items.DIAMOND_BOOTS), 0.85f));
			preview.add(new ItemStack(Items.DIAMOND_SWORD));
		}
		return preview;
	}

	private List<ItemStack> items(boolean editor) {
		List<ItemStack> out = new ArrayList<>();
		PlayerEntity p = mc().player;
		if (p != null) {
			for (EquipmentSlot slot : SLOTS) {
				ItemStack s = p.getEquippedStack(slot);
				if (!s.isEmpty()) out.add(s);
			}
			if (hand.on() && !p.getMainHandStack().isEmpty()) out.add(p.getMainHandStack());
		}
		if (out.isEmpty() && editor) {
			List<ItemStack> pv = preview();
			out.addAll(hand.on() ? pv : pv.subList(0, 4));
		}
		return out;
	}

	private static ItemStack damaged(ItemStack s, float wear) {
		s.setDamage((int) (s.getMaxDamage() * wear));
		return s;
	}

	@Override
	public boolean shouldRender() {
		return !items(false).isEmpty();
	}

	private String label(ItemStack s) {
		if (s.isDamageable()) {
			int left = s.getMaxDamage() - s.getDamage();
			return switch (mode.get()) {
				case 0 -> String.valueOf(left);
				case 1 -> Math.round(left * 100f / s.getMaxDamage()) + "%";
				default -> "";
			};
		}
		return s.getCount() > 1 ? "x" + s.getCount() : "";
	}

	@Override
	public int getWidth(boolean editor) {
		int w = 0;
		for (ItemStack s : items(editor)) w = Math.max(w, font().getWidth(label(s)));
		return 16 + 6 + (w > 0 ? w + 4 : 0);
	}

	@Override
	public int getHeight(boolean editor) {
		return Math.max(1, items(editor).size()) * 18 + 2;
	}

	@Override
	public void draw(DrawContext ctx, boolean editor) {
		List<ItemStack> list = items(editor);
		drawBackground(ctx, getWidth(editor), getHeight(editor));
		int y = 2;
		for (ItemStack s : list) {
			ctx.drawItem(s, 3, y);
			String l = label(s);
			if (!l.isEmpty()) {
				int c = textColor(y * 0.01f);
				if (durabilityColor.on() && s.isDamageable() && !chroma.on()) {
					float f = 1f - s.getDamage() / (float) s.getMaxDamage();
					c = Render.hsv(f / 3f, 0.75f, 1f);
				}
				text(ctx, l, 22, y + 4, c);
			}
			y += 18;
		}
	}
}
