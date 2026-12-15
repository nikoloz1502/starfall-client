package dev.starfall.client.module.visual;

import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.setting.BoolSetting;

/** Name tag options: Starfall badge, hide other players' names, show your own name. */
public class NametagsModule extends Module {
	public final BoolSetting badge = add(new BoolSetting("badge", "Значок ✦ у игроков со Starfall", true));
	public final BoolSetting badgeTab = add(new BoolSetting("badge_tab", "Значок в списке игроков (Tab)", true));
	public final BoolSetting hideOthers = add(new BoolSetting("hide_others", "Скрыть ники других игроков", false));
	public final BoolSetting showOwn = add(new BoolSetting("show_own", "Показывать свой ник (вид от 3-го лица)", false));

	public NametagsModule() {
		super("nametags", "Ники", "Значок Starfall у ника, скрытие чужих ников и показ своего", Category.VISUAL, true);
	}
}
