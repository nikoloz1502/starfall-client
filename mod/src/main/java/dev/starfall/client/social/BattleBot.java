package dev.starfall.client.social;

import dev.starfall.client.util.L;
import net.minecraft.client.MinecraftClient;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Offline opponent: random shots on a checkerboard, then hunts around hits. */
public class BattleBot implements BattleGame.Opponent {
	private final BattleGame.Board board = new BattleGame.Board();
	private final int[][] known = new int[BattleGame.N][BattleGame.N];
	private final Deque<int[]> targets = new ArrayDeque<>();
	private final Random random = new Random();

	public BattleBot() {
		board.randomize(random);
	}

	@Override
	public String name() {
		return L.t("Бот");
	}

	@Override
	public void fire(BattleGame game, int x, int y) {
		int r = board.receive(x, y);
		int[] cells = r >= BattleGame.SUNK ? board.cellsOf(board.ship[x][y]) : new int[0];
		later(() -> {
			game.onResult(x, y, r, cells);
			if (!game.over && !game.myTurn) botTurn(game);
		}, 250);
	}

	private void botTurn(BattleGame game) {
		later(() -> {
			if (game.over) return;
			int[] s = pick();
			List<Integer> sunk = new ArrayList<>();
			int r = game.onIncomingShot(s[0], s[1], sunk);
			known[s[0]][s[1]] = r == BattleGame.MISS ? 1 : 2;
			if (r == BattleGame.HIT) {
				int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
				for (int[] d : dirs) targets.push(new int[]{s[0] + d[0], s[1] + d[1]});
			} else if (r >= BattleGame.SUNK) {
				targets.clear();
				for (int i = 0; i + 1 < sunk.size(); i += 2)
					for (int dx = -1; dx <= 1; dx++)
						for (int dy = -1; dy <= 1; dy++) {
							int nx = sunk.get(i) + dx, ny = sunk.get(i + 1) + dy;
							if (inside(nx, ny) && known[nx][ny] == 0) known[nx][ny] = 1;
						}
			}
			if (!game.over && !game.myTurn) botTurn(game);
		}, 650);
	}

	private int[] pick() {
		while (!targets.isEmpty()) {
			int[] t = targets.pop();
			if (inside(t[0], t[1]) && known[t[0]][t[1]] == 0) return t;
		}
		List<int[]> options = new ArrayList<>();
		for (int x = 0; x < BattleGame.N; x++)
			for (int y = 0; y < BattleGame.N; y++)
				if (known[x][y] == 0 && ((x + y) & 1) == 0) options.add(new int[]{x, y});
		if (options.isEmpty())
			for (int x = 0; x < BattleGame.N; x++)
				for (int y = 0; y < BattleGame.N; y++) if (known[x][y] == 0) options.add(new int[]{x, y});
		return options.get(random.nextInt(options.size()));
	}

	private static boolean inside(int x, int y) {
		return x >= 0 && y >= 0 && x < BattleGame.N && y < BattleGame.N;
	}

	private static void later(Runnable r, long ms) {
		CompletableFuture.delayedExecutor(ms, TimeUnit.MILLISECONDS).execute(() -> MinecraftClient.getInstance().execute(r));
	}
}
