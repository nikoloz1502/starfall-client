package dev.starfall.client.social;

import dev.starfall.client.util.L;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Sea battle rules: 10×10 board, classic fleet 4,3,3,2,2,2,1,1,1,1, ships may not touch, a hit lets you shoot again. */
public class BattleGame {
	public static final int N = 10;
	private static final int[] FLEET = {4, 3, 3, 2, 2, 2, 1, 1, 1, 1};

	public static final int MISS = 0, HIT = 1, SUNK = 2, WIN = 3;

	public interface Opponent {
		/** Fire at the opponent; the result arrives later through {@link #onResult}. */
		void fire(BattleGame game, int x, int y);

		/** Called after we answered an incoming shot. */
		default void answered(BattleGame game, int x, int y, int result, int[] cells) {
		}

		String name();
	}

	public static final class Board {
		public final int[][] ship = new int[N][N];
		public final boolean[][] shot = new boolean[N][N];
		final List<int[]> ships = new ArrayList<>(); // each: x, y, length, horizontal(1/0)

		public void randomize(Random r) {
			for (int[] row : ship) java.util.Arrays.fill(row, 0);
			ships.clear();
			int id = 1;
			for (int len : FLEET) {
				while (true) {
					boolean h = r.nextBoolean();
					int x = r.nextInt(h ? N - len + 1 : N), y = r.nextInt(h ? N : N - len + 1);
					if (canPlace(x, y, len, h)) {
						for (int i = 0; i < len; i++) ship[h ? x + i : x][h ? y : y + i] = id;
						ships.add(new int[]{x, y, len, h ? 1 : 0});
						id++;
						break;
					}
				}
			}
		}

		private boolean canPlace(int x, int y, int len, boolean h) {
			for (int i = -1; i <= len; i++)
				for (int j = -1; j <= 1; j++) {
					int cx = h ? x + i : x + j, cy = h ? y + j : y + i;
					if (cx >= 0 && cy >= 0 && cx < N && cy < N && ship[cx][cy] != 0) return false;
				}
			return true;
		}

		public int[] cellsOf(int id) {
			int[] s = ships.get(id - 1);
			int[] out = new int[s[2] * 2];
			for (int i = 0; i < s[2]; i++) {
				out[i * 2] = s[3] == 1 ? s[0] + i : s[0];
				out[i * 2 + 1] = s[3] == 1 ? s[1] : s[1] + i;
			}
			return out;
		}

		public int receive(int x, int y) {
			shot[x][y] = true;
			int id = ship[x][y];
			if (id == 0) return MISS;
			int[] cells = cellsOf(id);
			for (int i = 0; i < cells.length; i += 2) if (!shot[cells[i]][cells[i + 1]]) return HIT;
			for (int[] s : ships) {
				int sid = ships.indexOf(s) + 1;
				int[] c = cellsOf(sid);
				for (int i = 0; i < c.length; i += 2) if (!shot[c[i]][c[i + 1]]) return SUNK;
			}
			return WIN;
		}
	}

	public final Board mine = new Board();
	/** What we know about the enemy: 0 unknown, 1 miss, 2 hit, 3 sunk. */
	public final int[][] enemy = new int[N][N];
	public final Opponent opponent;
	public boolean myTurn, over, won, started, waitingAnswer;
	public String status = "";
	public int myHits, theirHits;
	private final Random random = new Random();

	public BattleGame(Opponent opponent, boolean myTurn) {
		this.opponent = opponent;
		this.myTurn = myTurn;
		mine.randomize(random);
		status = myTurn ? L.t("Ваш ход — стреляйте по правому полю") : L.t("Ход соперника...");
	}

	public void reshuffle() {
		if (!started) mine.randomize(random);
	}

	public boolean fire(int x, int y) {
		if (over || !myTurn || waitingAnswer || enemy[x][y] != 0) return false;
		started = true;
		waitingAnswer = true;
		status = L.t("Выстрел по ") + coord(x, y) + "...";
		opponent.fire(this, x, y);
		return true;
	}

	/** Result of our shot. cells: coordinates of a sunk ship (x,y pairs) or empty. */
	public void onResult(int x, int y, int result, int[] cells) {
		waitingAnswer = false;
		if (result == MISS) {
			enemy[x][y] = 1;
			myTurn = false;
			status = coord(x, y) + L.t(": мимо. Ход соперника...");
			return;
		}
		myHits++;
		enemy[x][y] = 2;
		if (result >= SUNK) {
			for (int i = 0; i + 1 < cells.length; i += 2) {
				enemy[cells[i]][cells[i + 1]] = 3;
				for (int dx = -1; dx <= 1; dx++)
					for (int dy = -1; dy <= 1; dy++) {
						int nx = cells[i] + dx, ny = cells[i + 1] + dy;
						if (nx >= 0 && ny >= 0 && nx < N && ny < N && enemy[nx][ny] == 0) enemy[nx][ny] = 1;
					}
			}
		}
		if (result == WIN) {
			over = won = true;
			status = L.t("Победа! Флот соперника уничтожен");
			return;
		}
		status = coord(x, y) + (result == SUNK ? L.t(": потоплен! Стреляйте ещё") : L.t(": попадание! Стреляйте ещё"));
	}

	/** The opponent shoots at us; returns the result and the sunk ship's cells. */
	public int onIncomingShot(int x, int y, List<Integer> sunkCells) {
		started = true;
		int r = mine.receive(x, y);
		if (r >= SUNK) for (int c : mine.cellsOf(mine.ship[x][y])) sunkCells.add(c);
		if (r != MISS) theirHits++;
		if (r == WIN) {
			over = true;
			won = false;
			status = L.t("Поражение — ваш флот потоплен");
		} else if (r == MISS) {
			myTurn = true;
			status = L.t("Соперник: ") + coord(x, y) + L.t(" мимо. Ваш ход!");
		} else {
			myTurn = false;
			status = L.t("Соперник попал в ") + coord(x, y) + (r == SUNK ? L.t(" и потопил корабль") : "") + "...";
		}
		return r;
	}

	public static String coord(int x, int y) {
		return L.t("АБВГДЕЖЗИК").charAt(x) + String.valueOf(y + 1);
	}

	public static int[] cells(List<Integer> list) {
		int[] a = new int[list.size()];
		for (int i = 0; i < a.length; i++) a[i] = list.get(i);
		return a;
	}
}
