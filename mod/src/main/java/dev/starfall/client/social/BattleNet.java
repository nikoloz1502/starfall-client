package dev.starfall.client.social;

import dev.starfall.client.util.L;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Networked sea battle between two Starfall players on the same server.
 * Messages: BS_INV (invite), BS_JOIN (accepted, inviter moves first), BS_SHOT x,y, BS_RES x,y,result[,cells], BS_QUIT.
 */
public final class BattleNet {
	@Nullable
	private static BattleGame current;
	@Nullable
	private static String opponent;
	public static boolean waitingForJoin;

	private BattleNet() {
	}

	@Nullable
	public static BattleGame current() {
		return current;
	}

	@Nullable
	public static String opponent() {
		return opponent;
	}

	private static final class Remote implements BattleGame.Opponent {
		private final String name;

		Remote(String name) {
			this.name = name;
		}

		@Override
		public void fire(BattleGame game, int x, int y) {
			Net.send(name, "BS_SHOT", x + "," + y);
		}

		@Override
		public String name() {
			return name;
		}
	}

	public static BattleGame invite(String name) {
		opponent = name;
		waitingForJoin = true;
		current = new BattleGame(new Remote(name), true);
		current.status = L.t("Ждём, пока ") + name + L.t(" примет приглашение...");
		Net.send(name, "BS_INV", "");
		return current;
	}

	public static BattleGame join(String inviter) {
		Friends.invites().remove(inviter);
		opponent = inviter;
		waitingForJoin = false;
		current = new BattleGame(new Remote(inviter), false);
		current.status = L.t("Игра началась! Первым ходит ") + inviter;
		Net.send(inviter, "BS_JOIN", "");
		return current;
	}

	public static void quit() {
		if (current != null && opponent != null && !current.over) Net.send(opponent, "BS_QUIT", "");
		current = null;
		opponent = null;
		waitingForJoin = false;
	}

	static void onMessage(String from, String type, String data) {
		if (current == null || opponent == null || !opponent.equalsIgnoreCase(from)) return;
		BattleGame g = current;
		switch (type) {
			case "BS_JOIN" -> {
				waitingForJoin = false;
				g.status = from + L.t(" в игре! Ваш ход");
			}
			case "BS_SHOT" -> {
				String[] p = data.split(",");
				int x = Integer.parseInt(p[0]), y = Integer.parseInt(p[1]);
				List<Integer> sunk = new ArrayList<>();
				int r = g.onIncomingShot(x, y, sunk);
				StringBuilder sb = new StringBuilder().append(x).append(',').append(y).append(',').append(r);
				for (int c : sunk) sb.append(',').append(c);
				Net.send(from, "BS_RES", sb.toString());
			}
			case "BS_RES" -> {
				String[] p = data.split(",");
				int x = Integer.parseInt(p[0]), y = Integer.parseInt(p[1]), r = Integer.parseInt(p[2]);
				int[] cells = new int[Math.max(0, p.length - 3)];
				for (int i = 0; i < cells.length; i++) cells[i] = Integer.parseInt(p[i + 3]);
				g.onResult(x, y, r, cells);
			}
			case "BS_QUIT" -> {
				if (!g.over) {
					g.over = true;
					g.won = true;
					g.status = from + L.t(" вышел(ла) из игры");
				}
			}
			default -> {
			}
		}
	}
}
