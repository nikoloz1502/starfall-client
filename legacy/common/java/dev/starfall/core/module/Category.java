package dev.starfall.core.module;

import dev.starfall.core.util.L;

public enum Category {
	HUD("HUD"),
	COMBAT("Бой"),
	GAMEPLAY("Геймплей"),
	VISUAL("Визуал"),
	PERFORMANCE("Оптимизация"),
	/** Client settings; shown as its own sidebar entry, not as a card. */
	CLIENT("Интерфейс");

	public final String title;

	Category(String title) {
		this.title = title;
	}

	public String label() {
		return L.t(title);
	}

	public boolean listed() {
		return this != CLIENT;
	}
}
