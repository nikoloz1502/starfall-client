package dev.starfall.v116;

import dev.starfall.core.Platform;
import dev.starfall.core.gfx.Tex;
import dev.starfall.core.ui.SfScreen;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffectUtil;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.registry.Registry;
import net.minecraft.world.GameMode;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import org.lwjgl.glfw.GLFW;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class Platform116 implements Platform {
	private final MinecraftClient mc = MinecraftClient.getInstance();
	private String version;
	private List<Object> previewItems;

	@Override
	public String minecraftVersion() {
		return "1.16.5";
	}

	@Override
	public String clientVersion() {
		if (version == null) {
			version = FabricLoader.getInstance().getModContainer("starfall")
				.map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?");
		}
		return version;
	}

	@Override
	public File configDir() {
		return FabricLoader.getInstance().getConfigDir().toFile();
	}

	@Override
	public String gameLanguage() {
		return mc.options != null && mc.options.language != null ? mc.options.language : "ru_ru";
	}

	@Override
	public Tex createTexture(String key, int width, int height, int[] argb) {
		NativeImage img = new NativeImage(width, height, false);
		for (int y = 0; y < height; y++)
			for (int x = 0; x < width; x++) {
				int c = argb[y * width + x];
				// NativeImage stores ABGR
				img.setPixelColor(x, y, (c & 0xFF00FF00) | (c & 0xFF) << 16 | (c >> 16 & 0xFF));
			}
		NativeImageBackedTexture tex = new NativeImageBackedTexture(img);
		Identifier id = new Identifier("starfall", "dyn/" + key.toLowerCase(Locale.ROOT));
		mc.getTextureManager().registerTexture(id, tex);
		if (key.startsWith("font")) {
			mc.getTextureManager().bindTexture(id);
			tex.setFilter(true, false);
		}
		return new Tex(id, width, height);
	}

	@Override
	public int vanillaCharWidth(char c) {
		return mc.textRenderer.getWidth(String.valueOf(c));
	}

	@Override
	public int vanillaTextWidth(String s) {
		return mc.textRenderer.getWidth(s);
	}

	@Override
	public void openScreen(SfScreen screen) {
		mc.openScreen(new ScreenAdapter116(screen));
	}

	@Override
	public void closeTo(Object previous) {
		mc.openScreen(previous instanceof Screen ? (Screen) previous : null);
	}

	@Override
	public Object currentScreen() {
		Screen s = mc.currentScreen;
		return s instanceof ScreenAdapter116 ? ((ScreenAdapter116) s).screen : s;
	}

	@Override
	public boolean screenOpen() {
		return mc.currentScreen != null;
	}

	@Override
	public void notify(String message) {
		if (mc.player != null) mc.inGameHud.setOverlayMessage(new net.minecraft.text.LiteralText(message), false);
	}

	@Override
	public void runOnMain(Runnable task) {
		mc.execute(task);
	}

	@Override
	public void playClick(float pitch) {
		mc.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.UI_BUTTON_CLICK, pitch, 0.35f));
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
		GameMode m = mc.interactionManager.getCurrentGameMode();
		return m == GameMode.SURVIVAL || m == GameMode.ADVENTURE;
	}

	@Override
	public int fps() {
		String s = mc.fpsDebugString;
		try {
			return Integer.parseInt(s.substring(0, s.indexOf(' ')));
		} catch (Exception e) {
			return 0;
		}
	}

	@Override
	public int ping() {
		if (mc.getNetworkHandler() == null || mc.player == null) return 0;
		PlayerListEntry e = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
		return e == null ? 0 : e.getLatency();
	}

	@Override
	public double x() {
		return mc.player.getX();
	}

	@Override
	public double y() {
		return mc.player.getY();
	}

	@Override
	public double z() {
		return mc.player.getZ();
	}

	@Override
	public String facing() {
		return mc.player.getHorizontalFacing().getName();
	}

	@Override
	public String biome() {
		try {
			Biome b = mc.world.getBiome(mc.player.getBlockPos());
			Identifier id = mc.world.getRegistryManager().get(Registry.BIOME_KEY).getId(b);
			return id == null ? "?" : I18n.translate("biome." + id.getNamespace() + "." + id.getPath());
		} catch (Exception e) {
			return "?";
		}
	}

	@Override
	public boolean inNether() {
		return mc.world != null && mc.world.getRegistryKey() == World.NETHER;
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
		ItemStack s = mc.player.inventory.armor.get(3 - slot);
		return s.isEmpty() ? null : s;
	}

	@Override
	public Object mainHand() {
		ItemStack s = mc.player.getMainHandStack();
		return s.isEmpty() ? null : s;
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
		return ((ItemStack) stack).getCount();
	}

	private static Effect effect(StatusEffectInstance e) {
		String n = I18n.translate(e.getEffectType().getTranslationKey());
		if (e.getAmplifier() > 0) n += " " + I18n.translate("enchantment.level." + (e.getAmplifier() + 1));
		return new Effect(n, StatusEffectUtil.durationToString(e, 1.0f), e.getEffectType());
	}

	@Override
	public List<Effect> effects() {
		List<Effect> out = new ArrayList<Effect>();
		for (StatusEffectInstance e : mc.player.getStatusEffects()) if (e.shouldShowIcon()) out.add(effect(e));
		return out;
	}

	@Override
	public List<Effect> previewEffects() {
		List<Effect> out = new ArrayList<Effect>();
		out.add(effect(new StatusEffectInstance(StatusEffects.SPEED, 2400, 1)));
		out.add(effect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 6000, 0)));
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
			case "forward": return mc.options.keyForward;
			case "back": return mc.options.keyBack;
			case "left": return mc.options.keyLeft;
			case "right": return mc.options.keyRight;
			case "jump": return mc.options.keyJump;
			case "sneak": return mc.options.keySneak;
			case "sprint": return mc.options.keySprint;
			case "attack": return mc.options.keyAttack;
			case "use": return mc.options.keyUse;
			default: return null;
		}
	}

	@Override
	public boolean bindingDown(String name) {
		KeyBinding k = binding(name);
		return k != null && k.isPressed();
	}

	@Override
	public String bindingLabel(String name) {
		KeyBinding k = binding(name);
		return k == null ? "?" : k.getBoundKeyLocalizedText().getString();
	}

	@Override
	public boolean keyDown(int glfwKey) {
		return glfwKey >= 0 && InputUtil.isKeyPressed(mc.getWindow().getHandle(), glfwKey);
	}

	@Override
	public String keyName(int glfwKey) {
		return InputUtil.Type.KEYSYM.createFromCode(glfwKey).getLocalizedText().getString();
	}

	@Override
	public boolean bindingWasPressed(String name) {
		KeyBinding k = binding(name);
		return k != null && k.wasPressed();
	}

	@Override
	public void setBindingPressed(String name, boolean pressed) {
		KeyBinding k = binding(name);
		if (k != null) k.setPressed(pressed);
	}

	@Override
	public boolean bindingPhysicallyDown(String name) {
		KeyBinding k = binding(name);
		if (k == null) return false;
		InputUtil.Key key = InputUtil.fromTranslationKey(k.getBoundKeyTranslationKey());
		return key.getCategory() == InputUtil.Type.KEYSYM && InputUtil.isKeyPressed(mc.getWindow().getHandle(), key.getCode());
	}

	@Override
	public boolean vanillaToggleSprint() {
		return mc.options.sprintToggled;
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
		Perspective p = mc.options.getPerspective();
		return p == Perspective.FIRST_PERSON ? 0 : p == Perspective.THIRD_PERSON_BACK ? 1 : 2;
	}

	@Override
	public void setPerspective(int perspective) {
		mc.options.setPerspective(perspective == 0 ? Perspective.FIRST_PERSON : perspective == 1 ? Perspective.THIRD_PERSON_BACK : Perspective.THIRD_PERSON_FRONT);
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
		return GLFW.glfwGetMouseButton(mc.getWindow().getHandle(), button) == GLFW.GLFW_PRESS;
	}

	@Override
	public double gamma() {
		return mc.options.gamma;
	}

	@Override
	public void setGamma(double value) {
		mc.options.gamma = value;
	}

	@Override
	public void sprint() {
		if (mc.player != null) mc.player.setSprinting(true);
	}
}
