package dev.starfall.client.module.combat;

import dev.starfall.client.gui.PvpLayoutScreen;
import dev.starfall.client.gui.StarfallScreen;
import dev.starfall.client.mixin.KeyBindingAccessor;
import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.setting.ActionSetting;
import dev.starfall.client.setting.KeySetting;
import dev.starfall.client.util.L;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.starfall.client.setting.Setting;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * PvP layout: while it is on and no screen is open, keys from the layout do their layout action instead of their own
 * (e.g. F → hotbar slot 9, G → offhand). Vanilla key bindings are never changed, so in the inventory and every other
 * screen keys work as set in Minecraft (F moves the hovered item to the offhand, Q drops it…). Off = plain Minecraft.
 */
public class PvpLayoutModule extends Module {
	/** Layout actions in screen order: hotbar 1–9, offhand, drop, one totem to the offhand. */
	public static final int OFFHAND = 9, DROP = 10, TOTEM = 11, COUNT = 12;

	public static final int MAX_SETS = 8, NAME_LENGTH = 16;

	/** The keys of the chosen set; the editor and the game read and change these. */
	public final KeySetting[] keys = new KeySetting[COUNT];
	private final ActionSetting edit = add(new ActionSetting("edit", "Раскладка клавиш", "Настроить", PvpLayoutModule::openEditor));
	private final ActionSetting setButton = add(new ActionSetting("set", "Сет", () -> active().name, PvpLayoutModule::openEditor));

	/** A named layout: one key per action. */
	public static final class KeySet {
		public String name;
		public final int[] keys = new int[COUNT];

		KeySet(String name) {
			this.name = name;
			java.util.Arrays.fill(keys, -1);
		}
	}

	private final List<KeySet> sets = new ArrayList<>();
	private int activeSet;

	/** Physical key → the binding it is holding down right now (released even if a screen opened meanwhile). */
	private final Map<Integer, KeyBinding> held = new HashMap<>();

	public PvpLayoutModule() {
		super("pvp_layout", "PvP раскладка", "Своя раскладка клавиш в бою; в инвентаре клавиши работают как обычно", Category.COMBAT, false);
		for (int i = 0; i < COUNT; i++) keys[i] = add(new KeySetting("key_" + i, i < 9 ? "Слот " + (i + 1) : RAW_NAMES[i - 9]));
		add(new SetsSetting());
	}

	// ------------------------------------------------------------ sets

	/** Sets, at least one (an old config without sets becomes "Сет 1" with its keys). */
	public List<KeySet> sets() {
		if (sets.isEmpty()) {
			KeySet first = new KeySet(L.t("Сет") + " 1");
			for (int i = 0; i < COUNT; i++) first.keys[i] = keys[i].get();
			sets.add(first);
			activeSet = 0;
		}
		return sets;
	}

	public int activeIndex() {
		sets();
		return Math.max(0, Math.min(activeSet, sets.size() - 1));
	}

	public KeySet active() {
		return sets().get(activeIndex());
	}

	/** Copies the live keys into the chosen set (before saving or switching). */
	private void store() {
		KeySet s = active();
		for (int i = 0; i < COUNT; i++) s.keys[i] = keys[i].get();
	}

	private void load() {
		KeySet s = active();
		for (int i = 0; i < COUNT; i++) keys[i].set(s.keys[i]);
		releaseAll();
	}

	public void select(int index) {
		if (index < 0 || index >= sets().size() || index == activeIndex()) return;
		store();
		activeSet = index;
		load();
	}

	/** A new empty set, chosen right away. False when there are already {@link #MAX_SETS}. */
	public boolean addSet() {
		if (sets().size() >= MAX_SETS) return false;
		store();
		int n = sets.size() + 1;
		while (true) {
			String name = L.t("Сет") + " " + n;
			if (sets.stream().noneMatch(s -> s.name.equals(name))) break;
			n++;
		}
		sets.add(new KeySet(L.t("Сет") + " " + n));
		activeSet = sets.size() - 1;
		load();
		return true;
	}

	/** Deletes the chosen set; the last one is never deleted. */
	public boolean deleteActive() {
		if (sets().size() <= 1) return false;
		sets.remove(activeIndex());
		activeSet = Math.max(0, activeIndex() - 1);
		load();
		return true;
	}

	public void rename(String name) {
		String n = name == null ? "" : name.strip();
		if (n.length() > NAME_LENGTH) n = n.substring(0, NAME_LENGTH);
		active().name = n.isEmpty() ? L.t("Сет") + " " + (activeIndex() + 1) : n;
	}

	/** Saves all sets in the module config: {"active":0,"list":[{"name":"…","keys":[…]}]}. */
	private final class SetsSetting extends Setting<Integer> {
		SetsSetting() {
			super("sets", "Сеты", 0);
			visibleWhen(() -> false);
		}

		@Override
		public JsonElement toJson() {
			store();
			JsonObject o = new JsonObject();
			o.addProperty("active", activeIndex());
			JsonArray list = new JsonArray();
			for (KeySet s : sets()) {
				JsonObject j = new JsonObject();
				j.addProperty("name", s.name);
				JsonArray k = new JsonArray();
				for (int key : s.keys) k.add(key);
				j.add("keys", k);
				list.add(j);
			}
			o.add("list", list);
			return o;
		}

		@Override
		public void fromJson(JsonElement element) {
			sets.clear();
			JsonObject o = element.getAsJsonObject();
			for (JsonElement e : o.getAsJsonArray("list")) {
				if (sets.size() >= MAX_SETS) break;
				JsonObject j = e.getAsJsonObject();
				String name = j.has("name") ? j.get("name").getAsString() : "";
				KeySet s = new KeySet(name.isBlank() ? L.t("Сет") + " " + (sets.size() + 1) : name.length() > NAME_LENGTH ? name.substring(0, NAME_LENGTH) : name);
				JsonArray k = j.getAsJsonArray("keys");
				for (int i = 0; i < COUNT && k != null && i < k.size(); i++) s.keys[i] = k.get(i).getAsInt();
				sets.add(s);
			}
			activeSet = o.has("active") ? o.get("active").getAsInt() : 0;
			if (!sets.isEmpty()) load();
		}

		@Override
		public void reset() {
			sets.clear();
			activeSet = 0;
			for (KeySetting k : keys) k.set(-1);
		}
	}

	private static final String[] RAW_NAMES = {"Предмет в левую руку", "Выбросить предмет", "Тотем в левую руку"};

	/** Action name in the current language. */
	public static String actionName(int i) {
		return i < 9 ? L.t("Слот") + " " + (i + 1) : L.t(RAW_NAMES[i - 9]);
	}

	/** The vanilla binding an action presses (null for the totem action, which is done here). */
	public static KeyBinding binding(MinecraftClient mc, int i) {
		if (i < 9) return mc.options.hotbarKeys[i];
		return switch (i) {
			case OFFHAND -> mc.options.swapHandsKey;
			case DROP -> mc.options.dropKey;
			default -> null;
		};
	}

	private static void openEditor() {
		MinecraftClient mc = MinecraftClient.getInstance();
		mc.setScreen(new PvpLayoutScreen(mc.currentScreen));
	}

	@Override
	protected void onEnable() {
		// first time on: open the editor straight away (only when switched on from the Starfall menu)
		MinecraftClient mc = MinecraftClient.getInstance();
		boolean empty = true;
		for (KeySetting k : keys) empty &= !k.assigned();
		if (empty && mc.currentScreen instanceof StarfallScreen) mc.send(PvpLayoutModule::openEditor);
	}

	@Override
	protected void onDisable() {
		releaseAll();
	}

	private void releaseAll() {
		for (KeyBinding kb : held.values()) kb.setPressed(false);
		held.clear();
	}

	private int actionFor(int key) {
		for (int i = 0; i < COUNT; i++) if (keys[i].get() == key) return i;
		return -1;
	}

	/** Called for every key event; true = the event was used by the layout and the game must ignore it. */
	public boolean onKey(MinecraftClient mc, int key, int action) {
		if (action == GLFW.GLFW_RELEASE) {
			KeyBinding kb = held.remove(key);
			if (kb != null) {
				kb.setPressed(false);
				return true;
			}
			return false;
		}
		if (!isEnabled() || mc.currentScreen != null || mc.player == null || key < 0) return false;
		int i = actionFor(key);
		if (i < 0) return false;
		if (action != GLFW.GLFW_PRESS) return true; // key repeat: nothing, but the key's own binding must not fire
		if (i == TOTEM) {
			swapTotem(mc);
			return true;
		}
		KeyBinding kb = binding(mc, i);
		kb.setPressed(true);
		KeyBindingAccessor acc = (KeyBindingAccessor) kb;
		acc.starfall$setTimesPressed(acc.starfall$getTimesPressed() + 1);
		held.put(key, kb);
		return true;
	}

	/**
	 * One press = one totem: takes the first totem from the inventory and swaps it into the offhand, exactly what vanilla
	 * does when you hover a totem in the inventory and press F. Nothing happens on its own: no press, no swap.
	 */
	private void swapTotem(MinecraftClient mc) {
		ClientPlayerEntity p = mc.player;
		if (p == null || mc.interactionManager == null || p.isSpectator()) return;
		if (p.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)) return; // already holding one
		PlayerInventory inv = p.getInventory();
		int slot = -1;
		for (int s = 0; s < PlayerInventory.MAIN_SIZE; s++) {
			if (inv.getStack(s).isOf(Items.TOTEM_OF_UNDYING)) {
				slot = s;
				break;
			}
		}
		if (slot < 0) {
			mc.inGameHud.setOverlayMessage(Text.literal(L.t("✦ Тотемов нет")), false);
			return;
		}
		// inventory index → slot of the player's own screen: hotbar 0–8 is 36–44, the rest 9–35 stays the same
		int screenSlot = slot < 9 ? 36 + slot : slot;
		mc.interactionManager.clickSlot(p.playerScreenHandler.syncId, screenSlot, PlayerInventory.OFF_HAND_SLOT, SlotActionType.SWAP, p);
	}
}
