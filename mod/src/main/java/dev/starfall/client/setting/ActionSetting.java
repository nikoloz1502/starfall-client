package dev.starfall.client.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;

/** A button row in the settings page; it runs an action and stores nothing. */
public class ActionSetting extends Setting<Boolean> {
	public final String button;
	private final Runnable action;
	private final java.util.function.Supplier<String> liveButton;

	public ActionSetting(String id, String name, String button, Runnable action) {
		super(id, name, false);
		this.button = button;
		this.action = action;
		this.liveButton = null;
	}

	/** Button text that changes (e.g. the name of the chosen PvP set); shown as is, not translated. */
	public ActionSetting(String id, String name, java.util.function.Supplier<String> button, Runnable action) {
		super(id, name, false);
		this.button = "";
		this.action = action;
		this.liveButton = button;
	}

	public String buttonLabel() {
		return liveButton != null ? liveButton.get() : dev.starfall.client.util.L.t(button);
	}

	public void run() {
		action.run();
	}

	@Override
	public JsonElement toJson() {
		return JsonNull.INSTANCE;
	}

	@Override
	public void fromJson(JsonElement element) {
	}
}
