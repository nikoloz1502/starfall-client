package dev.starfall.client.account;

import dev.starfall.client.mixin.MinecraftClientSessionAccessor;
import dev.starfall.client.social.Toasts;
import dev.starfall.client.util.L;
import dev.starfall.client.util.UiSounds;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.session.Session;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Instant in-game offline account switcher from the Minecraft Title Screen:
 * type any valid nickname (3-16 chars: letters, digits, _) to switch your active Session immediately,
 * with recent-nick history and one-click restore of your original launcher account.
 */
public final class AccountSwitcher {
	private static Session originalSession;
	private static final List<String> RECENT = new ArrayList<>();

	private AccountSwitcher() {
	}

	public static String currentName() {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc == null || mc.getSession() == null) return "Player";
		return mc.getSession().getUsername();
	}

	public static boolean hasOriginalDifferent() {
		return originalSession != null && !originalSession.getUsername().equals(currentName());
	}

	public static String originalName() {
		return originalSession != null ? originalSession.getUsername() : currentName();
	}

	public static List<String> recent() {
		return RECENT;
	}

	/**
	 * Switches the active Minecraft client Session to an offline account with the given nickname.
	 * @return null on success, or a localized error message if the nickname is invalid.
	 */
	public static String switchToNickname(String rawNick) {
		String nick = rawNick == null ? "" : rawNick.trim();
		if (nick.length() < 3 || nick.length() > 16) {
			return L.t("Ник должен быть от 3 до 16 символов");
		}
		if (!nick.matches("[A-Za-z0-9_]+")) {
			return L.t("Только латиница, цифры и _");
		}

		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc == null) return L.t("Клиент не готов");

		if (originalSession == null) {
			originalSession = mc.getSession();
			addRecent(originalSession.getUsername());
		}

		// If switching back to original account, restore the full original session (preserves Microsoft token!)
		if (originalSession != null && originalSession.getUsername().equals(nick)) {
			((MinecraftClientSessionAccessor) mc).starfall$setSession(originalSession);
			addRecent(nick);
			UiSounds.click(true);
			Toasts.push(L.t("Аккаунт"), L.t("Возвращён исходный аккаунт: ") + nick);
			return null;
		}

		UUID offlineUuid = UUID.nameUUIDFromBytes(("OfflinePlayer:" + nick).getBytes(StandardCharsets.UTF_8));
		Session next = new Session(nick, offlineUuid, "0", Optional.empty(), Optional.empty());
		((MinecraftClientSessionAccessor) mc).starfall$setSession(next);
		addRecent(nick);
		UiSounds.click(true);
		Toasts.push(L.t("Аккаунт"), L.t("Активный ник: ") + nick);
		return null;
	}

	public static void restoreOriginal() {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc != null && originalSession != null) {
			((MinecraftClientSessionAccessor) mc).starfall$setSession(originalSession);
			UiSounds.click(true);
			Toasts.push(L.t("Аккаунт"), L.t("Возвращён аккаунт: ") + originalSession.getUsername());
		}
	}

	private static void addRecent(String nick) {
		if (nick == null || nick.isEmpty()) return;
		RECENT.removeIf(s -> s.equalsIgnoreCase(nick));
		RECENT.add(0, nick);
		if (RECENT.size() > 8) {
			RECENT.remove(RECENT.size() - 1);
		}
	}
}
