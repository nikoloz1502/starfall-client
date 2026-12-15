package dev.starfall.core.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import dev.starfall.core.util.L;

public class SliderSetting extends Setting<Double> {
	public final double min, max, step;
	private final String suffix;

	public SliderSetting(String id, String name, double min, double max, double step, double defaultValue, String suffix) {
		super(id, name, defaultValue);
		this.min = min;
		this.max = max;
		this.step = step;
		this.suffix = suffix;
	}

	public SliderSetting(String id, String name, double min, double max, double step, double defaultValue) {
		this(id, name, min, max, step, defaultValue, "");
	}

	@Override
	public void set(Double v) {
		double clamped = Math.max(min, Math.min(max, v));
		double snapped = Math.round((clamped - min) / step) * step + min;
		this.value = Math.max(min, Math.min(max, snapped));
	}

	public float getFloat() {
		return value.floatValue();
	}

	public int getInt() {
		return (int) Math.round(value);
	}

	public double fraction() {
		return (value - min) / (max - min);
	}

	public void setFraction(double f) {
		set(min + (max - min) * Math.max(0, Math.min(1, f)));
	}

	public String display() {
		String num = step >= 1 ? String.valueOf((long) Math.round(value))
			: String.format(java.util.Locale.ROOT, step >= 0.1 ? "%.1f" : "%.2f", value);
		return num + L.t(suffix);
	}

	@Override
	public JsonElement toJson() {
		return new JsonPrimitive(value);
	}

	@Override
	public void fromJson(JsonElement element) {
		set(element.getAsDouble());
	}
}
