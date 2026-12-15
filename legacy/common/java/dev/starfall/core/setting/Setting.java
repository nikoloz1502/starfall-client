package dev.starfall.core.setting;

import com.google.gson.JsonElement;
import dev.starfall.core.util.L;

public abstract class Setting<T> {
	public final String id;
	public final String name;
	public final T defaultValue;
	protected T value;
	private Visible visible;

	public interface Visible {
		boolean get();
	}

	protected Setting(String id, String name, T defaultValue) {
		this.id = id;
		this.name = name;
		this.defaultValue = defaultValue;
		this.value = defaultValue;
	}

	/** Name translated for display. */
	public String label() {
		return L.t(name);
	}

	public T get() {
		return value;
	}

	public void set(T value) {
		this.value = value;
	}

	public void reset() {
		set(defaultValue);
	}

	public boolean isVisible() {
		return visible == null || visible.get();
	}

	@SuppressWarnings("unchecked")
	public <S extends Setting<T>> S visibleWhen(Visible supplier) {
		this.visible = supplier;
		return (S) this;
	}

	public abstract JsonElement toJson();

	public abstract void fromJson(JsonElement element);
}
