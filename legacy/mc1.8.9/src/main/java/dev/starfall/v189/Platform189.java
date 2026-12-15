package dev.starfall.v189;

import dev.starfall.core.Platform;
import dev.starfall.core.gfx.Tex;
import dev.starfall.core.ui.SfScreen;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.level.LevelInfo;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class Platform189 implements Platform {
	private static final Identifier CLICK = new Identifier("gui.button.press");
	private final MinecraftClient mc = MinecraftClient.getInstance();
	private String version;
	private List<Object> previewItems;

	@Override
	public String minecraftVersion() {
		return "1.8.9";
	}

	@Override
	public String clientVersion() {
		if (version == null) {
			version = FabricLoader.getInstance().getModContainer("starfall").isPresent()
				? FabricLoader.getInstance().getModContainer("starfall").get().getMetadata().getVersion().getFriendlyString() : "?";
		}
		return version;
	}

	@Override
	public File configDir() {
		return FabricLoader.getInstance().getConfigDir().toFile();
	}

	@Override
	public String gameLanguage() {
		return mc.options != null && mc.options.language != null ? mc.options.language.toLowerCase(Locale.ROOT) : "ru_ru";
	}

	@Override
	public Tex createTexture(String key, int width, int height, int[] argb) {
		BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		img.setRGB(0, 0, width, height, argb, 0, width);
		NativeImageBackedTexture tex = new NativeImageBackedTexture(img);
		Identifier id = new Identifier("starfall", "dyn/" + key.toLowerCase(Locale.ROOT));
		mc.getTextureManager().loadTexture(id, tex);
		if (key.startsWith("font")) {
			mc.getTextureManager().bindTexture(id);
			tex.setFilter(true, false);
		}
		return new Tex(id, width, height);
	}

	@Override
	public int vanillaCharWidth(char c) {
		return mc.textRenderer.getCharWidth(c);
	}

	@Override
	public int vanillaTextWidth(String s) {
		return mc.textRenderer.getStringWidth(s);
	}

	@Override
	public void openScreen(SfScreen screen) {
		mc.setScreen(new ScreenAdapter189(screen));
	}

	@Override
	public void closeTo(Object previous) {
		mc.setScreen(previous instanceof Screen ? (Screen) previous : null);
	}

	@Override
	public Object currentScreen() {
		Screen s = mc.currentScreen;
		return s instanceof ScreenAdapter189 ? ((ScreenAdapter189) s).screen : s;
	}

	@Override
	public boolean screenOpen() {
		return mc.currentScreen != null;
	}

	@Override
	public void notify(String message) {
		if (mc.player != null) mc.inGameHud.setOverlayMessage(message, false);
	}

	@Override
	public void runOnMain(Runnable task) {
		mc.submit(task);
	}

	@Override
	public void playClick(float pitch) {
		mc.getSoundManager().play(PositionedSoundInstance.master(CLICK, pitch));
	}

	@Override
	public boolean inWorld() {
		return mc.player != null && mc.world != null;
	}

	@Override
	public boolean hudHidden() {
		return mc.options.hudHidden;
	}

	@Override
	public boolean debugHud() {
		return mc.options.debugEnabled;
	}

	@Override
	public boolean survivalLike() {
		if (mc.interactionManager == null) return false;
		LevelInfo.GameMode m = mc.interactionManager.getCurrentGameMode();
		return m == LevelInfo.GameMode.SURVIVAL || m == LevelInfo.GameMode.ADVENTURE;
	}

	@Override
	public int fps() {
		return MinecraftClient.getCurrentFps();
	}

	@Override
	public int ping() {
		if (mc.getNetworkHandler() == null || mc.player == null) return 0;
		PlayerListEntry e = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
		return e == null ? 0 : e.getLatency();
	}

	@Override
	public double x() {
		return mc.player.x;
	}

	@Override
	public double y() {
		return mc.player.y;
	}

	@Override
	public double z() {
		return mc.player.z;
	}

	@Override
	public String facing() {
		return mc.player.getHorizontalDirection().toString().toLowerCase(Locale.ROOT);
	}

	@Override
	public String biome() {
		try {
			return mc.world.getBiome(new BlockPos(mc.player.x, mc.player.y, mc.player.z)).name;
		} catch (Exception e) {
			return "?";
		}
	}

	@Override
	public boolean inNether() {
		return mc.world != null && mc.world.dimension.getType() == -1;
	}

	@Override
	public int hunger() {
		return mc.player.getHungerManager().getFoodLevel();
	}

	@Override
	public float saturation() {
		return mc.player.getHungerManager().getSaturationLevel();
	}

	@Override
	public Object armor(int slot) {
		return mc.player.inventory.armor[3 - slot];
	}

	@Override
	public Object mainHand() {
		return mc.player.getMainHandStack();
	}

	@Override
	public int durability(Object stack) {
		ItemStack s = (ItemStack) stack;
		return s.isDamageable() ? s.getMaxDamage() - s.getDamage() : -1;
	}

	@Override
	public int maxDurability(Object stack) {
		return ((ItemStack) stack).getMaxDamage();
	}

	@Override
	public int count(Object stack) {
		return ((ItemStack) stack).count;
	}

	private static Effect effect(StatusEffectInstance e) {
		StatusEffect type = StatusEffect.STATUS_EFFECTS[e.getEffectId()];
		String n = I18n.translate(type.getTranslationKey());
		if (e.getAmplifier() > 0) n += " " + I18n.translate("enchantment.level." + (e.getAmplifier() + 1));
		return new Effect(n, StatusEffect.getFormattedDuration(e), type.hasIcon() ? type.getIconLevel() : -1);
	}

	@Override
	public List<Effect> effects() {
		List<Effect> out = new ArrayList<Effect>();
		for (Object o : mc.player.getStatusEffectInstances()) out.add(effect((StatusEffectInstance) o));
		return out;
	}

	@Override
	public List<Effect> previewEffects() {
		List<Effect> out = new ArrayList<Effect>();
		out.add(effect(new StatusEffectInstance(StatusEffect.SPEED.id, 2400, 1)));
		out.add(effect(new StatusEffectInstance(StatusEffect.NIGHTVISION.id, 6000, 0)));
		return out;
	}

	private static ItemStack damaged(ItemStack s, float wear) {
		s.setDamage((int) (s.getMaxDamage() * wear));
		return s;
	}

	@Override
	public List<Object> previewItems() {
		if (previewItems == null) {
			previewItems = new ArrayList<Object>();
			previewItems.add(damaged(new ItemStack(Items.DIAMOND_HELMET), 0.1f));
			previewItems.add(damaged(new ItemStack(Items.DIAMOND_CHESTPLATE), 0.35f));
			previewItems.add(damaged(new ItemStack(Items.DIAMOND_LEGGINGS), 0.6f));
			previewItems.add(damaged(new ItemStack(Items.DIAMOND_BOOTS), 0.85f));
			previewItems.add(new ItemStack(Items.DIAMOND_SWORD));
		}
		return previewItems;
	}

	private KeyBinding binding(String name) {
		switch (name) {
			case "forward": return mc.options.forwardKey;
			case "back": return mc.options.backKey;
			case "left": return mc.options.leftKey;
			case "right": return mc.options.rightKey;
			case "jump": return mc.options.jumpKey;
			case "sneak": return mc.options.sneakKey;
			case "sprint": return mc.options.sprintKey;
			case "attack": return mc.options.attackKey;
			case "use": return mc.options.useKey;
			default: return null;
		}
	}

	private static boolean physical(int code) {
		if (code < 0) return Mouse.isCreated() && Mouse.isButtonDown(code + 100);
		return code > 0 && Keyboard.isCreated() && Keyboard.isKeyDown(code);
	}

	@Override
	public boolean bindingDown(String name) {
		KeyBinding k = binding(name);
		if (k == null) return false;
		// attack/use bindings don't track mouse buttons reliably in menus; read the device directly
		return k.isPressed() || physical(k.getCode());
	}

	@Override
	public String bindingLabel(String name) {
		KeyBinding k = binding(name);
		if (k == null) return "?";
		int code = k.getCode();
		if (code < 0) return code == -100 ? "LMB" : code == -99 ? "RMB" : "M" + (code + 101);
		return Keyboard.getKeyName(code);
	}

	@Override
	public boolean keyDown(int glfwKey) {
		int k = Keys189.toLwjgl(glfwKey);
		return k > 0 && Keyboard.isCreated() && Keyboard.isKeyDown(k);
	}

	@Override
	public String keyName(int glfwKey) {
		return Keys189.name(glfwKey);
	}

	@Override
	public boolean bindingWasPressed(String name) {
		KeyBinding k = binding(name);
		return k != null && k.wasPressed();
	}

	@Override
	public void setBindingPressed(String name, boolean pressed) {
		KeyBinding k = binding(name);
		if (k != null) KeyBinding.setKeyPressed(k.getCode(), pressed);
	}

	@Override
	public boolean bindingPhysicallyDown(String name) {
		KeyBinding k = binding(name);
		return k != null && physical(k.getCode());
	}

	@Override
	public boolean vanillaToggleSprint() {
		return false;
	}

	@Override
	public boolean sprinting() {
		return mc.player != null && mc.player.isSprinting();
	}

	@Override
	public boolean smoothCamera() {
		return mc.options.smoothCameraEnabled;
	}

	@Override
	public void setSmoothCamera(boolean on) {
		mc.options.smoothCameraEnabled = on;
	}

	@Override
	public int perspective() {
		return mc.options.perspective;
	}

	@Override
	public void setPerspective(int perspective) {
		mc.options.perspective = perspective;
	}

	@Override
	public float playerYaw() {
		return mc.player.yaw;
	}

	@Override
	public float playerPitch() {
		return mc.player.pitch;
	}

	@Override
	public boolean spectator() {
		return mc.player != null && mc.player.isSpectator();
	}

	@Override
	public boolean mouseDown(int button) {
		return Mouse.isCreated() && Mouse.isButtonDown(button);
	}

	@Override
	public double gamma() {
		return mc.options.gamma;
	}

	@Override
	public void setGamma(double value) {
		mc.options.gamma = (float) value;
	}

	@Override
	public void sprint() {
		if (mc.player != null) mc.player.setSprinting(true);
	}
}
