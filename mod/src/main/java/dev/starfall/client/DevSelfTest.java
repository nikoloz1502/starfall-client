package dev.starfall.client;

import dev.starfall.client.combat.CombatTracker;
import dev.starfall.client.gui.StarfallScreen;
import dev.starfall.client.gui.StarfallTitleScreen;
import dev.starfall.client.gui.ToolsScreen;
import dev.starfall.client.gui.games.BattleshipScreen;
import dev.starfall.client.gui.games.BlockfallGame;
import dev.starfall.client.gui.games.GamesScreen;
import dev.starfall.client.gui.games.MergeGame;
import dev.starfall.client.gui.games.MinesGame;
import dev.starfall.client.hotkeys.Hotkeys;
import dev.starfall.client.hotkeys.HotkeysScreen;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.replay.Replay;
import dev.starfall.client.social.FriendsScreen;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.CreateWorldScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.text.TranslatableTextContent;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Development-only walkthrough, enabled with -Dstarfall.selftest=true (gradlew runClient -Pselftest).
 * Opens the screens, creates a world, exercises the modules and saves screenshots, then quits. Inert in normal play.
 */
final class DevSelfTest {
	private record Step(int waitAfter, Consumer<MinecraftClient> action) {
	}

	private static final List<Step> STEPS = new ArrayList<>();
	private static int index;
	private static int wait = -1;
	private static boolean waitWorld;

	private DevSelfTest() {
	}

	private static void step(int waitAfter, Consumer<MinecraftClient> action) {
		STEPS.add(new Step(waitAfter, action));
	}

	private static void shot(String name) {
		step(3, mc -> ScreenshotRecorder.saveScreenshot(mc.runDirectory, "selftest_" + name + ".png", mc.getFramebuffer(), 1,
			msg -> StarfallClient.LOG.info("[selftest] {}", msg.getString())));
	}

	private static void command(MinecraftClient mc, String cmd) {
		mc.getServer().execute(() -> {
			try {
				mc.getServer().getCommandManager().getDispatcher().execute(cmd, mc.getServer().getCommandSource());
			} catch (Exception e) {
				StarfallClient.LOG.warn("[selftest] command failed: {} ({})", cmd, e.getMessage());
			}
		});
	}

	static void register() {
		if (!Boolean.getBoolean("starfall.selftest")) return;
		StarfallClient.LOG.info("[selftest] enabled");

		shot("01_title");
		step(5, mc -> ModuleManager.INTERFACE.wallpaper.set(2));
		step(20, mc -> {
		});
		shot("02_title_nebula");
		step(25, mc -> mc.setScreen(new OptionsScreen(mc.currentScreen, mc.options)));
		shot("03_options_themed");
		step(5, mc -> {
			ModuleManager.INTERFACE.theme.set(5);
			ModuleManager.INTERFACE.wallpaper.set(1);
			mc.setScreen(new StarfallScreen(new StarfallTitleScreen()));
		});
		step(30, mc -> {
		});
		shot("04_menu_glass");
		step(25, mc -> mc.setScreen(new ToolsScreen(null)));
		shot("05_tools");
		step(25, mc -> mc.setScreen(new GamesScreen(null)));
		shot("06_games");
		step(25, mc -> {
			MinesGame g = new MinesGame(null);
			mc.setScreen(g);
		});
		step(5, mc -> mc.currentScreen.mouseClicked(new net.minecraft.client.gui.Click(mc.currentScreen.width / 2.0, mc.currentScreen.height / 2.0,
			new net.minecraft.client.input.MouseInput(0, 0)), false));
		shot("07_mines");
		step(20, mc -> mc.setScreen(new MergeGame(null)));
		step(2, mc -> {
			for (int k : new int[]{GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_UP})
				mc.currentScreen.keyPressed(new KeyInput(k, 0, 0));
		});
		step(10, mc -> {
		});
		shot("08_merge");
		step(40, mc -> mc.setScreen(new BlockfallGame(null)));
		shot("09_blockfall");
		step(20, mc -> mc.setScreen(new BattleshipScreen(null, null)));
		shot("10_battleship");
		step(20, mc -> {
			Hotkeys.add().key = GLFW.GLFW_KEY_G;
			mc.setScreen(new HotkeysScreen(null));
		});
		shot("11_hotkeys");
		step(20, mc -> mc.setScreen(new FriendsScreen(null)));
		shot("12_friends");

		// world
		step(40, mc -> CreateWorldScreen.show(mc, () -> mc.setScreen(new StarfallTitleScreen())));
		step(20, mc -> {
			for (ClickableWidget w : Screens.getButtons(mc.currentScreen)) {
				if (w instanceof ButtonWidget b && b.getMessage().getContent() instanceof TranslatableTextContent t && t.getKey().equals("selectWorld.create")) {
					b.onPress(new KeyInput(GLFW.GLFW_KEY_ENTER, 0, 0));
				}
			}
			waitWorld = true;
		});
		step(140, mc -> {
			command(mc, "time set 1000");
			ModuleManager.SKY.setEnabled(true);
			ModuleManager.SKY.style.set(2);
			ModuleManager.SKY.nightOnly.set(false);
			mc.player.setPitch(-5f);
		});
		shot("20_sky_sunset_day_fog");
		step(10, mc -> {
			ModuleManager.SKY.setEnabled(false);
			ModuleManager.COLOR_GRADE.setEnabled(true);
			ModuleManager.BLOCK_OUTLINE.setEnabled(true);
			ModuleManager.HITBOX.setEnabled(true);
			mc.player.setPitch(45f);
			double x = mc.player.getX() + 3, y = mc.player.getY(), z = mc.player.getZ();
			command(mc, "summon zombie " + x + " " + y + " " + z + " {NoAI:1b}");
		});
		step(20, mc -> {
			for (var e : mc.world.getEntities()) {
				if (e instanceof ZombieEntity z) {
					mc.player.setYaw(-90f);
					mc.player.setPitch(10f);
					CombatTracker.simulateHit((LivingEntity) z);
				}
			}
		});
		step(4, mc -> {
		});
		shot("21_target_hud_hitbox_grade");
		step(2, mc -> command(mc, "kill @e[type=zombie]"));
		step(6, mc -> {
		});
		shot("22_kill_effects");
		step(30, mc -> mc.setScreen(new InventoryScreen(mc.player)));
		shot("23_inventory_themed");
		step(10, mc -> {
			mc.setScreen(null);
			ModuleManager.COLOR_GRADE.setEnabled(false);
			ModuleManager.HITBOX.setEnabled(false);
		});
		step(60, mc -> Replay.saveClip(mc));
		step(5, mc -> {
			if (mc.currentScreen != null) mc.currentScreen.close();
			ModuleManager.INTERFACE.resetToDefaults();
			ModuleManager.SKY.resetToDefaults();
			ModuleManager.BLOCK_OUTLINE.setEnabled(false);
			Hotkeys.all().clear();
			StarfallClient.LOG.info("[selftest] done");
			mc.scheduleStop();
		});

		ClientTickEvents.END_CLIENT_TICK.register(DevSelfTest::tick);
	}

	private static void tick(MinecraftClient mc) {
		if (wait < 0) {
			if (mc.currentScreen instanceof StarfallTitleScreen) wait = 60;
			return;
		}
		if (waitWorld) {
			if (mc.player == null || mc.world == null || mc.currentScreen != null) return;
			waitWorld = false;
		}
		if (wait > 0) {
			wait--;
			return;
		}
		if (index >= STEPS.size()) return;
		Step s = STEPS.get(index++);
		try {
			s.action().accept(mc);
		} catch (Exception e) {
			StarfallClient.LOG.error("[selftest] step {} failed", index, e);
		}
		wait = s.waitAfter();
	}
}
