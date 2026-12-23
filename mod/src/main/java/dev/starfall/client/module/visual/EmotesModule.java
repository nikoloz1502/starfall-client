package dev.starfall.client.module.visual;

import dev.starfall.client.emotes.EmoteScreen;
import dev.starfall.client.emotes.Emotes;
import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.setting.ActionSetting;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.ModeSetting;
import net.minecraft.client.MinecraftClient;

/** Player Emotes module (Griddy, На шарнирах, Jumpstyle & more), visible to all Starfall Client users. */
public class EmotesModule extends Module {
	public final ActionSetting openPicker = add(new ActionSetting("open_emotes", "Меню эмоций (клавиша B)", "Открыть",
		() -> MinecraftClient.getInstance().setScreen(new EmoteScreen(MinecraftClient.getInstance().currentScreen))));
	public final ActionSetting stopEmote = add(new ActionSetting("stop_emote", "Остановить текущую эмоцию", "Стоп", Emotes::stop));
	public final ModeSetting menuStyle = add(new ModeSetting("menu_style", "Вид меню эмоций", 0, "Студия с 3D-превью", "Колесо эмоций"));
	public final BoolSetting autoThirdPerson = add(new BoolSetting("auto_3rd", "Вид от 3-го лица при эмоции", true));
	public final BoolSetting cancelOnMove = add(new BoolSetting("cancel_move", "Отменять при движении (кроме ходячих)", true));
	public final BoolSetting showOthers = add(new BoolSetting("show_others", "Показывать эмоции игроков Starfall", true));
	public final BoolSetting shareEmotes = add(new BoolSetting("share_emotes", "Мои эмоции видны всем со Starfall", true));

	public EmotesModule() {
		super("emotes", "Эмоции [Alpha]", "Alpha-версия: танцы и анимации (Griddy, На шарнирах, Jumpstyle и др.) — видны всем со Starfall", Category.VISUAL, true);
	}

	@Override
	public void onTick(MinecraftClient mc) {
		Emotes.tick(mc);
	}

	@Override
	protected void onDisable() {
		Emotes.stop();
	}
}
