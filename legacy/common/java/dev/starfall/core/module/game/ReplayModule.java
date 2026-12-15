package dev.starfall.core.module.game;

import dev.starfall.core.Sf;
import dev.starfall.core.module.Category;
import dev.starfall.core.module.Module;
import dev.starfall.core.replay.ReplayBridge;
import dev.starfall.core.setting.ActionSetting;
import dev.starfall.core.setting.BoolSetting;
import dev.starfall.core.setting.SliderSetting;
import dev.starfall.core.util.L;

/** Replays through the real Replay Mod, plus Starfall extras: clips of the last seconds on a key, markers, options. */
public class ReplayModule extends Module {
	public final SliderSetting seconds = add(new SliderSetting("clip_seconds", "Длина клипа", 10, 300, 5, 30, " с"));
	public final BoolSetting always = add(new BoolSetting("always_record", "Всегда записывать (нужно для клипов)", true));
	public final BoolSetting indicator = add(new BoolSetting("indicator", "Значок записи на экране", true));
	public final BoolSetting askName = add(new BoolSetting("ask_name", "Спрашивать имя при сохранении записи", false));
	private boolean wasDown;

	public ReplayModule() {
		super("replay", "Повторы", "Replay Mod внутри Starfall: запись игры, клипы последних секунд (F8), просмотр, камера и рендер видео",
			Category.GAMEPLAY, true);
		defaultKey(297); // GLFW F8
		add(new ActionSetting("save", "Клип последних секунд (F8)", "Сохранить", new Runnable() {
			public void run() {
				saveClip();
			}
		}));
		add(new ActionSetting("marker", "Метка в записи", "Поставить", new Runnable() {
			public void run() {
				try {
					if (!ReplayBridge.recording()) throw new IllegalStateException();
					ReplayBridge.addMarker("Starfall");
					Sf.platform.notify(L.t("✦ Метка поставлена"));
				} catch (Exception e) {
					Sf.platform.notify(L.t("Replay Mod сейчас не записывает"));
				}
			}
		}));
		add(new ActionSetting("viewer", "Просмотр и монтаж (Replay Mod)", "Открыть", new Runnable() {
			public void run() {
				if (Sf.platform.inWorld()) {
					Sf.platform.notify(L.t("Просмотр повторов — из главного меню (выйдите из мира)"));
					return;
				}
				try {
					ReplayBridge.openViewer();
				} catch (Exception e) {
					Sf.platform.notify(L.t("Не удалось открыть Replay Mod: ") + e);
				}
			}
		}));
	}

	public void saveClip() {
		if (!Sf.platform.inWorld()) {
			Sf.platform.notify(L.t("Клип сохраняется во время игры — зайдите в мир"));
			return;
		}
		Sf.platform.notify(L.t("Сохраняю клип…"));
		ReplayBridge.saveClip((int) Math.round(seconds.get()), new ReplayBridge.Callback() {
			public void done(final String message) {
				Sf.platform.runOnMain(new Runnable() {
					public void run() {
						Sf.platform.notify("✦ " + L.t(message));
					}
				});
			}
		});
	}

	@Override
	public void onTick() {
		if (!isEnabled()) return;
		ReplayBridge.applySettings(always.on(), indicator.on(), askName.on());
		boolean down = key >= 0 && Sf.platform.keyDown(key) && !Sf.platform.screenOpen() && Sf.platform.inWorld();
		if (down && !wasDown) saveClip();
		wasDown = down;
	}
}
