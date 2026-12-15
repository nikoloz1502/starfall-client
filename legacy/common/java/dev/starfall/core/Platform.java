package dev.starfall.core;

import dev.starfall.core.gfx.Tex;
import dev.starfall.core.ui.SfScreen;

import java.io.File;
import java.util.List;

/**
 * Everything the shared Starfall code needs from the running Minecraft version. Item stacks, entities and keys are
 * passed around as plain Objects / GLFW key codes so the shared code never touches version-specific classes.
 */
public interface Platform {
	String minecraftVersion();

	String clientVersion();

	File configDir();

	/** The game's language code, e.g. "ru_ru". */
	String gameLanguage();

	// ---- rendering support
	Tex createTexture(String key, int width, int height, int[] argb);

	int vanillaCharWidth(char c);

	int vanillaTextWidth(String s);

	// ---- screens & sound
	void openScreen(SfScreen screen);

	/** Returns to the given previous (version-specific) screen object, or closes all screens when null. */
	void closeTo(Object previous);

	Object currentScreen();

	boolean screenOpen();

	void playClick(float pitch);

	/** Short message over the hotbar (or nowhere outside a world). */
	void notify(String message);

	void runOnMain(Runnable task);

	// ---- world & player
	boolean inWorld();

	boolean hudHidden();

	boolean debugHud();

	boolean survivalLike();

	int fps();

	int ping();

	double x();

	double y();

	double z();

	/** north / south / east / west */
	String facing();

	String biome();

	boolean inNether();

	int hunger();

	float saturation();

	/** Armor slot 0 = head … 3 = feet; null when empty. */
	Object armor(int slot);

	Object mainHand();

	/** Remaining durability, or -1 when the stack can't be damaged. */
	int durability(Object stack);

	int maxDurability(Object stack);

	int count(Object stack);

	List<Effect> effects();

	/** Example effects for the HUD editor preview. */
	List<Effect> previewEffects();

	/** Example items (four armor pieces and a sword) for the HUD editor preview. */
	List<Object> previewItems();

	// ---- input
	boolean bindingDown(String name);

	/** Short label of a key binding, e.g. "W". */
	String bindingLabel(String name);

	boolean keyDown(int glfwKey);

	/** Readable name of a GLFW key code ("C", "LALT", "RSHIFT"). */
	String keyName(int glfwKey);

	/** Vanilla key bindings by name (forward, back, left, right, jump, sneak, sprint, attack, use). */
	boolean bindingWasPressed(String name);

	void setBindingPressed(String name, boolean pressed);

	/** Whether the physical key of a binding is held (ignores Starfall forcing it down). */
	boolean bindingPhysicallyDown(String name);

	/** Vanilla "toggle sprint" option (1.16+); false where it doesn't exist. */
	boolean vanillaToggleSprint();

	boolean sprinting();

	boolean smoothCamera();

	void setSmoothCamera(boolean on);

	/** 0 first person, 1 third person back, 2 third person front. */
	int perspective();

	void setPerspective(int perspective);

	float playerYaw();

	float playerPitch();

	boolean spectator();

	boolean mouseDown(int button);

	double gamma();

	void setGamma(double value);

	void sprint();

	/** A status effect as the HUD shows it. */
	final class Effect {
		public final String name;
		public final String duration;
		public final Object icon;

		public Effect(String name, String duration, Object icon) {
			this.name = name;
			this.duration = duration;
			this.icon = icon;
		}
	}
}
