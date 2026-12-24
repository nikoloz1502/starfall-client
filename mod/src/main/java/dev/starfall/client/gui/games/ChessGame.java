package dev.starfall.client.gui.games;

import dev.starfall.client.gui.Panels;
import dev.starfall.client.gui.StarfallWindow;
import dev.starfall.client.social.Friends;
import dev.starfall.client.social.GlobalChat;
import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import dev.starfall.client.util.UiSounds;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.toast.SystemToast;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Full-featured Chess mini-game for Starfall Client:
 *  - Play vs AI Bot (3 difficulty levels: Easy, Medium, Hard with alpha-beta minimax)
 *  - Play Online vs Friends over Starfall GlobalChat MQTT (zero /msg, works across any server or singleplayer!)
 *  - Complete legal rules: castling, en passant, pawn promotion, check, checkmate & stalemate
 *  - Custom crisp hand-drawn pixel-art chess pieces (zero Unicode font issues!) + smooth move glide animation!
 */
public class ChessGame extends StarfallWindow {
	// Piece codes: +1..+6 = White (P,N,B,R,Q,K), -1..-6 = Black
	private static final int EMPTY = 0, PAWN = 1, KNIGHT = 2, BISHOP = 3, ROOK = 4, QUEEN = 5, KING = 6;
	private static final int[] VAL = {0, 100, 320, 330, 500, 900, 20000};

	// Shared online challenge state so invites arrive even when ChessGame isn't open yet!
	private static volatile String pendingInviteFrom = null;
	private static volatile ChessGame activeInstance = null;

	private record Move(int fr, int fc, int tr, int tc, int special) {
		// special: 0=normal, 1=castleK, 2=castleQ, 3=enPassant, 4=promoteQ
	}

	private int[][] board = new int[8][8];
	private boolean whiteTurn = true;
	private boolean wCastleK = true, wCastleQ = true, bCastleK = true, bCastleQ = true;
	private int epRow = -1, epCol = -1;

	private boolean vsBot = true;
	private int botLevel = 1; // 0=Easy, 1=Medium, 2=Hard
	private boolean myWhite = true;
	private String friendName = null;
	private boolean waitingFriend = false;
	private boolean botThinking = false;
	private boolean gameOver = false;
	private String statusText = "";

	private int selR = -1, selC = -1;
	private List<Move> selMoves = List.of();
	private int lastFr = -1, lastFc = -1, lastTr = -1, lastTc = -1;
	private int capturedByWhite = 0, capturedByBlack = 0;

	// Smooth piece glide animation
	private int animPiece = 0;
	private int animFr, animFc, animTr, animTc;
	private long animStartMs = 0L;

	private int friendScroll = 0;

	public ChessGame(@Nullable Screen parent) {
		super(parent, "Шахматы");
		resetBoard();
		activeInstance = this;
		if (pendingInviteFrom != null) {
			statusText = L.t("Приглашение от ") + pendingInviteFrom;
		}
	}

	@Override
	protected int prefWidth() {
		return 472;
	}

	@Override
	protected int prefHeight() {
		return 320;
	}

	@Override
	public void removed() {
		super.removed();
		if (activeInstance == this) activeInstance = null;
	}

	/** Incoming MQTT chess packet from a friend ("INV", "ACC", "MOV:fr,fc,tr,tc,sp", "RES"). */
	public static void onRemotePacket(String from, String body) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc == null || from == null || body == null) return;
		if (body.equals("INV")) {
			pendingInviteFrom = from;
			UiSounds.notification();
			SystemToast.show(mc.getToastManager(), SystemToast.Type.PERIODIC_NOTIFICATION,
				Text.literal("♟ " + L.t("Шахматы Starfall")),
				Text.literal(from + L.t(" приглашает сыграть! Открой Мини-игры → Шахматы")));
			if (activeInstance != null) {
				activeInstance.statusText = L.t("Приглашение от ") + from;
			}
		} else if (body.equals("ACC")) {
			if (activeInstance != null && from.equalsIgnoreCase(activeInstance.friendName)) {
				activeInstance.waitingFriend = false;
				activeInstance.vsBot = false;
				activeInstance.myWhite = true;
				activeInstance.resetBoard();
				activeInstance.statusText = L.t("Матч с ") + from + L.t(" — ваш ход!");
				UiSounds.notification();
			}
		} else if (body.startsWith("MOV:")) {
			if (activeInstance != null && !activeInstance.vsBot && from.equalsIgnoreCase(activeInstance.friendName)) {
				String[] p = body.substring(4).split(",");
				if (p.length >= 4) {
					try {
						int fr = Integer.parseInt(p[0]), fc = Integer.parseInt(p[1]);
						int tr = Integer.parseInt(p[2]), tc = Integer.parseInt(p[3]);
						int sp = p.length >= 5 ? Integer.parseInt(p[4]) : 0;
						activeInstance.applyMove(new Move(fr, fc, tr, tc, sp), false);
					} catch (NumberFormatException ignored) {
					}
				}
			}
		} else if (body.equals("RES")) {
			if (activeInstance != null && !activeInstance.vsBot && from.equalsIgnoreCase(activeInstance.friendName)) {
				activeInstance.gameOver = true;
				activeInstance.statusText = from + L.t(" сдался — вы победили!");
				GameScreen.record("chess", GameScreen.best("chess") + 1, false);
				UiSounds.notification();
			}
		}
	}

	private void resetBoard() {
		board = new int[][]{
			{-ROOK, -KNIGHT, -BISHOP, -QUEEN, -KING, -BISHOP, -KNIGHT, -ROOK},
			{-PAWN, -PAWN, -PAWN, -PAWN, -PAWN, -PAWN, -PAWN, -PAWN},
			{0, 0, 0, 0, 0, 0, 0, 0},
			{0, 0, 0, 0, 0, 0, 0, 0},
			{0, 0, 0, 0, 0, 0, 0, 0},
			{0, 0, 0, 0, 0, 0, 0, 0},
			{PAWN, PAWN, PAWN, PAWN, PAWN, PAWN, PAWN, PAWN},
			{ROOK, KNIGHT, BISHOP, QUEEN, KING, BISHOP, KNIGHT, ROOK}
		};
		whiteTurn = true;
		wCastleK = wCastleQ = bCastleK = bCastleQ = true;
		epRow = epCol = -1;
		selR = selC = -1;
		selMoves = List.of();
		lastFr = lastFc = lastTr = lastTc = -1;
		capturedByWhite = capturedByBlack = 0;
		gameOver = false;
		botThinking = false;
		animPiece = 0;
		statusText = vsBot
			? L.t("Ваш ход (Белые)")
			: (waitingFriend ? L.t("Ждём ответа от ") + friendName + "…" : (myWhite ? L.t("Ваш ход (Белые)") : L.t("Ход соперника…")));
	}

	private void startBotGame() {
		vsBot = true;
		myWhite = true;
		friendName = null;
		waitingFriend = false;
		resetBoard();
	}

	private void inviteFriend(String nick) {
		if (nick == null || nick.isBlank()) return;
		vsBot = false;
		myWhite = true;
		friendName = nick;
		waitingFriend = true;
		resetBoard();
		GlobalChat.sendUserPacket(nick, "CHESS", "INV");
		UiSounds.click(true);
	}

	private void acceptInvite() {
		String from = pendingInviteFrom;
		if (from == null) return;
		pendingInviteFrom = null;
		vsBot = false;
		myWhite = false;
		friendName = from;
		waitingFriend = false;
		resetBoard();
		GlobalChat.sendUserPacket(from, "CHESS", "ACC");
		UiSounds.notification();
	}

	// =========================================================================
	// CHESS ENGINE (Full legal move generator + Alpha-Beta Minimax Bot)
	// =========================================================================

	private static int[][] copyBoard(int[][] b) {
		int[][] c = new int[8][8];
		for (int i = 0; i < 8; i++) System.arraycopy(b[i], 0, c[i], 0, 8);
		return c;
	}

	private static boolean inBounds(int r, int c) {
		return r >= 0 && r < 8 && c >= 0 && c < 8;
	}

	private static boolean isAttacked(int[][] b, int r, int c, boolean byWhite) {
		int dir = byWhite ? 1 : -1; // white pawns sit at r+1 attacking r
		int pawn = byWhite ? PAWN : -PAWN;
		if (inBounds(r + dir, c - 1) && b[r + dir][c - 1] == pawn) return true;
		if (inBounds(r + dir, c + 1) && b[r + dir][c + 1] == pawn) return true;

		int knight = byWhite ? KNIGHT : -KNIGHT;
		int[][] kn = {{-2,-1},{-2,1},{-1,-2},{-1,2},{1,-2},{1,2},{2,-1},{2,1}};
		for (int[] d : kn) {
			int nr = r + d[0], nc = c + d[1];
			if (inBounds(nr, nc) && b[nr][nc] == knight) return true;
		}
		int king = byWhite ? KING : -KING;
		for (int dr = -1; dr <= 1; dr++) for (int dc = -1; dc <= 1; dc++) {
			if (dr == 0 && dc == 0) continue;
			int nr = r + dr, nc = c + dc;
			if (inBounds(nr, nc) && b[nr][nc] == king) return true;
		}
		int rook = byWhite ? ROOK : -ROOK, queen = byWhite ? QUEEN : -QUEEN, bishop = byWhite ? BISHOP : -BISHOP;
		int[][] orth = {{-1,0},{1,0},{0,-1},{0,1}};
		for (int[] d : orth) {
			for (int k = 1; k < 8; k++) {
				int nr = r + d[0] * k, nc = c + d[1] * k;
				if (!inBounds(nr, nc)) break;
				int p = b[nr][nc];
				if (p != 0) {
					if (p == rook || p == queen) return true;
					break;
				}
			}
		}
		int[][] diag = {{-1,-1},{-1,1},{1,-1},{1,1}};
		for (int[] d : diag) {
			for (int k = 1; k < 8; k++) {
				int nr = r + d[0] * k, nc = c + d[1] * k;
				if (!inBounds(nr, nc)) break;
				int p = b[nr][nc];
				if (p != 0) {
					if (p == bishop || p == queen) return true;
					break;
				}
			}
		}
		return false;
	}

	private static boolean inCheck(int[][] b, boolean white) {
		int king = white ? KING : -KING;
		for (int r = 0; r < 8; r++) for (int c = 0; c < 8; c++) {
			if (b[r][c] == king) return isAttacked(b, r, c, !white);
		}
		return false;
	}

	private static void execOnBoard(int[][] b, Move m) {
		int p = b[m.fr][m.fc];
		b[m.fr][m.fc] = 0;
		if (m.special == 3) { // En passant capture
			b[m.fr][m.tc] = 0;
		} else if (m.special == 1) { // Kingside castle
			b[m.fr][5] = b[m.fr][7];
			b[m.fr][7] = 0;
		} else if (m.special == 2) { // Queenside castle
			b[m.fr][3] = b[m.fr][0];
			b[m.fr][0] = 0;
		}
		b[m.tr][m.tc] = m.special == 4 ? (p > 0 ? QUEEN : -QUEEN) : p;
	}

	private List<Move> legalMoves(int[][] b, boolean white, boolean wk, boolean wq, boolean bk, boolean bq, int eR, int eC) {
		List<Move> pseudo = new ArrayList<>();
		int s = white ? 1 : -1;
		for (int r = 0; r < 8; r++) {
			for (int c = 0; c < 8; c++) {
				int p = b[r][c];
				if (p == 0 || (p > 0) != white) continue;
				int type = Math.abs(p);
				switch (type) {
					case PAWN -> {
						int dir = white ? -1 : 1;
						int startRow = white ? 6 : 1;
						int promRow = white ? 0 : 7;
						int nr = r + dir;
						if (inBounds(nr, c) && b[nr][c] == 0) {
							pseudo.add(new Move(r, c, nr, c, nr == promRow ? 4 : 0));
							if (r == startRow && b[r + 2 * dir][c] == 0) {
								pseudo.add(new Move(r, c, r + 2 * dir, c, 0));
							}
						}
						for (int dc : new int[]{-1, 1}) {
							int nc = c + dc;
							if (!inBounds(nr, nc)) continue;
							if (b[nr][nc] != 0 && (b[nr][nc] > 0) != white) {
								pseudo.add(new Move(r, c, nr, nc, nr == promRow ? 4 : 0));
							} else if (nr == eR && nc == eC) {
								pseudo.add(new Move(r, c, nr, nc, 3));
							}
						}
					}
					case KNIGHT -> {
						int[][] kn = {{-2,-1},{-2,1},{-1,-2},{-1,2},{1,-2},{1,2},{2,-1},{2,1}};
						for (int[] d : kn) {
							int nr = r + d[0], nc = c + d[1];
							if (inBounds(nr, nc) && (b[nr][nc] == 0 || (b[nr][nc] > 0) != white)) {
								pseudo.add(new Move(r, c, nr, nc, 0));
							}
						}
					}
					case BISHOP, ROOK, QUEEN -> {
						int[][] dirs = type == BISHOP ? new int[][]{{-1,-1},{-1,1},{1,-1},{1,1}}
							: (type == ROOK ? new int[][]{{-1,0},{1,0},{0,-1},{0,1}}
							: new int[][]{{-1,-1},{-1,1},{1,-1},{1,1},{-1,0},{1,0},{0,-1},{0,1}});
						for (int[] d : dirs) {
							for (int k = 1; k < 8; k++) {
								int nr = r + d[0] * k, nc = c + d[1] * k;
								if (!inBounds(nr, nc)) break;
								int t = b[nr][nc];
								if (t == 0) pseudo.add(new Move(r, c, nr, nc, 0));
								else {
									if ((t > 0) != white) pseudo.add(new Move(r, c, nr, nc, 0));
									break;
								}
							}
						}
					}
					case KING -> {
						for (int dr = -1; dr <= 1; dr++) for (int dc = -1; dc <= 1; dc++) {
							if (dr == 0 && dc == 0) continue;
							int nr = r + dr, nc = c + dc;
							if (inBounds(nr, nc) && (b[nr][nc] == 0 || (b[nr][nc] > 0) != white)) {
								pseudo.add(new Move(r, c, nr, nc, 0));
							}
						}
						// Castling
						int home = white ? 7 : 0;
						if (r == home && c == 4 && !isAttacked(b, home, 4, !white)) {
							if ((white ? wk : bk) && b[home][5] == 0 && b[home][6] == 0 && b[home][7] == s * ROOK
								&& !isAttacked(b, home, 5, !white) && !isAttacked(b, home, 6, !white)) {
								pseudo.add(new Move(home, 4, home, 6, 1));
							}
							if ((white ? wq : bq) && b[home][3] == 0 && b[home][2] == 0 && b[home][1] == 0 && b[home][0] == s * ROOK
								&& !isAttacked(b, home, 3, !white) && !isAttacked(b, home, 2, !white)) {
								pseudo.add(new Move(home, 4, home, 2, 2));
							}
						}
					}
				}
			}
		}
		List<Move> legal = new ArrayList<>();
		for (Move m : pseudo) {
			int[][] sim = copyBoard(b);
			execOnBoard(sim, m);
			if (!inCheck(sim, white)) legal.add(m);
		}
		return legal;
	}

	private void applyMove(Move m, boolean sendRemote) {
		int p = board[m.fr][m.fc];
		int cap = m.special == 3 ? board[m.fr][m.tc] : board[m.tr][m.tc];
		if (cap != 0) {
			if (p > 0) capturedByWhite += VAL[Math.abs(cap)] / 100;
			else capturedByBlack += VAL[Math.abs(cap)] / 100;
		}
		animPiece = m.special == 4 ? (p > 0 ? QUEEN : -QUEEN) : p;
		animFr = m.fr; animFc = m.fc; animTr = m.tr; animTc = m.tc;
		animStartMs = System.currentTimeMillis();

		// Update castling flags
		if (p == KING) { wCastleK = false; wCastleQ = false; }
		if (p == -KING) { bCastleK = false; bCastleQ = false; }
		if (m.fr == 7 && m.fc == 0 || m.tr == 7 && m.tc == 0) wCastleQ = false;
		if (m.fr == 7 && m.fc == 7 || m.tr == 7 && m.tc == 7) wCastleK = false;
		if (m.fr == 0 && m.fc == 0 || m.tr == 0 && m.tc == 0) bCastleQ = false;
		if (m.fr == 0 && m.fc == 7 || m.tr == 0 && m.tc == 7) bCastleK = false;

		if (Math.abs(p) == PAWN && Math.abs(m.tr - m.fr) == 2) {
			epRow = (m.fr + m.tr) / 2;
			epCol = m.fc;
		} else {
			epRow = epCol = -1;
		}

		execOnBoard(board, m);
		lastFr = m.fr; lastFc = m.fc; lastTr = m.tr; lastTc = m.tc;
		selR = selC = -1;
		selMoves = List.of();
		whiteTurn = !whiteTurn;
		UiSounds.click(cap == 0);

		if (sendRemote && !vsBot && friendName != null) {
			GlobalChat.sendUserPacket(friendName, "CHESS", "MOV:" + m.fr + "," + m.fc + "," + m.tr + "," + m.tc + "," + m.special);
		}

		List<Move> next = legalMoves(board, whiteTurn, wCastleK, wCastleQ, bCastleK, bCastleQ, epRow, epCol);
		boolean chk = inCheck(board, whiteTurn);
		if (next.isEmpty()) {
			gameOver = true;
			if (chk) {
				boolean whiteWon = !whiteTurn;
				boolean iWon = whiteWon == myWhite;
				statusText = iWon ? L.t("МАТ! Вы победили! ★") : L.t("МАТ! Победил соперник.");
				if (iWon) GameScreen.record("chess", GameScreen.best("chess") + 1, false);
			} else {
				statusText = L.t("ПАТ — Ничья!");
			}
			UiSounds.notification();
			return;
		}

		if (chk) {
			statusText = (whiteTurn == myWhite ? L.t("ШАХ вам! ") : L.t("ШАХ сопернику! "));
		} else {
			statusText = whiteTurn == myWhite ? L.t("Ваш ход") : (vsBot ? L.t("Бот думает…") : L.t("Ход друга…"));
		}

		if (vsBot && !gameOver && whiteTurn != myWhite) {
			triggerBotMove();
		}
	}

	private void triggerBotMove() {
		botThinking = true;
		final int[][] snap = copyBoard(board);
		final boolean wk = wCastleK, wq = wCastleQ, bk = bCastleK, bq = bCastleQ;
		final int er = epRow, ec = epCol, depth = botLevel == 0 ? 1 : (botLevel == 1 ? 2 : 3);
		CompletableFuture.runAsync(() -> {
			try { Thread.sleep(360L); } catch (InterruptedException ignored) {}
			List<Move> moves = legalMoves(snap, false, wk, wq, bk, bq, er, ec);
			Move best = null;
			int bestScore = Integer.MAX_VALUE;
			for (Move m : moves) {
				int[][] nb = copyBoard(snap);
				execOnBoard(nb, m);
				int sc = minimax(nb, depth - 1, true, Integer.MIN_VALUE + 1, Integer.MAX_VALUE - 1);
				if (botLevel == 0) sc += (int) ((Math.random() - 0.5) * 140);
				if (sc < bestScore) {
					bestScore = sc;
					best = m;
				}
			}
			final Move chosen = best;
			MinecraftClient.getInstance().execute(() -> {
				botThinking = false;
				if (chosen != null && !gameOver && vsBot && !whiteTurn) {
					applyMove(chosen, false);
				}
			});
		});
	}

	private int minimax(int[][] b, int depth, boolean white, int alpha, int beta) {
		if (depth <= 0) return evaluate(b);
		List<Move> moves = legalMoves(b, white, false, false, false, false, -1, -1);
		if (moves.isEmpty()) {
			if (inCheck(b, white)) return white ? -15000 - depth * 10 : 15000 + depth * 10;
			return 0;
		}
		if (white) {
			int best = Integer.MIN_VALUE + 1;
			for (Move m : moves) {
				int[][] nb = copyBoard(b);
				execOnBoard(nb, m);
				best = Math.max(best, minimax(nb, depth - 1, false, alpha, beta));
				alpha = Math.max(alpha, best);
				if (beta <= alpha) break;
			}
			return best;
		} else {
			int best = Integer.MAX_VALUE - 1;
			for (Move m : moves) {
				int[][] nb = copyBoard(b);
				execOnBoard(nb, m);
				best = Math.min(best, minimax(nb, depth - 1, true, alpha, beta));
				beta = Math.min(beta, best);
				if (beta <= alpha) break;
			}
			return best;
		}
	}

	private static int evaluate(int[][] b) {
		int score = 0;
		for (int r = 0; r < 8; r++) {
			for (int c = 0; c < 8; c++) {
				int p = b[r][c];
				if (p == 0) continue;
				int t = Math.abs(p);
				int v = VAL[t];
				// Center control & pawn advancement bonus
				int centerDist = Math.abs(3 - r) + Math.abs(4 - r) + Math.abs(3 - c) + Math.abs(4 - c);
				if (t == PAWN) v += (p > 0 ? (6 - r) * 12 : (r - 1) * 12);
				else if (t != KING) v += (14 - centerDist) * 4;
				score += p > 0 ? v : -v;
			}
		}
		return score;
	}

	// =========================================================================
	// RENDERING (Crisp custom pixel-art chess pieces + Minecraft board)
	// =========================================================================

	private int cellSize() {
		return Math.min(31, (contentH() - 10) / 8);
	}

	private int boardX() {
		return contentX() + 4;
	}

	private int boardY() {
		return contentY() + (contentH() - cellSize() * 8) / 2;
	}

	private int sideX() {
		return boardX() + cellSize() * 8 + 12;
	}

	private int sideW() {
		return contentX() + contentW() - sideX();
	}

	@Override
	protected void renderContent(DrawContext ctx, int mx, int my, float delta, float a) {
		int cs = cellSize();
		int bx = boardX(), by = boardY(), bs = cs * 8;

		// Board frame
		Render.round(ctx, bx - 3, by - 3, bs + 6, bs + 6, Render.mulAlpha(0xCC181B24, a), 5);
		Render.roundOutline(ctx, bx - 3, by - 3, bs + 6, bs + 6, Render.mulAlpha(Theme.LINE, a), 5);

		boolean wChk = inCheck(board, true);
		boolean bChk = inCheck(board, false);

		float animT = animPiece != 0 ? Math.min(1f, (System.currentTimeMillis() - animStartMs) / 160f) : 1f;
		if (animT >= 1f) animPiece = 0;

		for (int dr = 0; dr < 8; dr++) {
			for (int dc = 0; dc < 8; dc++) {
				int r = myWhite ? dr : 7 - dr;
				int c = myWhite ? dc : 7 - dc;
				int x = bx + dc * cs;
				int y = by + dr * cs;
				boolean lightSq = ((r + c) & 1) == 0;
				int sqCol = lightSq ? 0xFFE6D9BE : 0xFF7B634B;
				if ((r == lastFr && c == lastFc) || (r == lastTr && c == lastTc)) {
					sqCol = Render.lerpColor(sqCol, Theme.accent, 0.36f);
				}
				if (r == selR && c == selC) {
					sqCol = Render.lerpColor(sqCol, 0xFFFFD84D, 0.55f);
				}
				ctx.fill(x, y, x + cs, y + cs, Render.mulAlpha(sqCol, a));

				int p = board[r][c];
				if ((p == KING && wChk) || (p == -KING && bChk)) {
					ctx.fill(x, y, x + cs, y + cs, Render.mulAlpha(0x99FF2A3E, a));
				}

				if (p != 0 && !(animPiece != 0 && r == animTr && c == animTc)) {
					drawPiece(ctx, x, y, cs, p, a);
				}
			}
		}

		// Legal move indicators for selected piece
		for (Move m : selMoves) {
			int dr = myWhite ? m.tr : 7 - m.tr;
			int dc = myWhite ? m.tc : 7 - m.tc;
			int x = bx + dc * cs;
			int y = by + dr * cs;
			boolean capture = board[m.tr][m.tc] != 0 || m.special == 3;
			if (capture) {
				Render.outline(ctx, x + 2, y + 2, cs - 4, cs - 4, Render.mulAlpha(0xEEFF4B5C, a));
				Render.outline(ctx, x + 3, y + 3, cs - 6, cs - 6, Render.mulAlpha(0xEEFF4B5C, a));
			} else {
				int dot = Math.max(6, cs / 3);
				Render.round(ctx, x + (cs - dot) / 2, y + (cs - dot) / 2, dot, dot, Render.mulAlpha(0xAA3BE078, a), dot / 2);
			}
		}

		// Smoothly gliding animated piece on top
		if (animPiece != 0) {
			float ease = 1f - (1f - animT) * (1f - animT);
			int fdr = myWhite ? animFr : 7 - animFr, fdc = myWhite ? animFc : 7 - animFc;
			int tdr = myWhite ? animTr : 7 - animTr, tdc = myWhite ? animTc : 7 - animTc;
			int ax = Math.round(bx + (fdc + (tdc - fdc) * ease) * cs);
			int ay = Math.round(by + (fdr + (tdr - fdr) * ease) * cs);
			drawPiece(ctx, ax, ay, cs, animPiece, a);
		}

		// Side control panel
		int sx = sideX(), sw = sideW(), sy = by;
		Render.roundT(ctx, sx, sy, sw, bs, Render.mulAlpha(Theme.CARD, a));
		Render.roundOutline(ctx, sx, sy, sw, bs, Render.mulAlpha(Theme.LINE, a), Theme.radius);

		int cy = sy + 8;
		ctx.drawText(textRenderer, vsBot ? "🤖 " + L.t("Против Бота") : "👥 " + L.t("С другом"), sx + 8, cy, Render.mulAlpha(Theme.TEXT, a), true);
		cy += 13;
		ctx.drawText(textRenderer, textRenderer.trimToWidth(statusText, sw - 14), sx + 8, cy, Render.mulAlpha(Theme.accent, a), false);
		cy += 12;
		ctx.drawText(textRenderer, L.t("Очки: Белые ") + capturedByWhite + " · " + L.t("Чёрн. ") + capturedByBlack, sx + 8, cy, Render.mulAlpha(Theme.SUBTEXT, a), false);
		cy += 16;

		// Incoming friend invite banner
		if (pendingInviteFrom != null) {
			drawBtn(ctx, sx + 8, cy, sw - 16, 20, "✓ " + L.t("Принять: ") + pendingInviteFrom, true, mx, my, a);
			cy += 24;
		}

		// Mode buttons: New Bot Game + Bot Difficulty
		drawBtn(ctx, sx + 8, cy, sw - 16, 19, "♟ " + L.t("Новая игра с ботом"), vsBot, mx, my, a);
		cy += 23;
		String[] lvls = {L.t("Лёгкий"), L.t("Средний"), L.t("Сложный")};
		int lw = (sw - 20) / 3;
		for (int i = 0; i < 3; i++) {
			drawBtn(ctx, sx + 8 + i * (lw + 2), cy, lw, 17, lvls[i], vsBot && botLevel == i, mx, my, a);
		}
		cy += 24;

		if (!vsBot && !gameOver) {
			drawBtn(ctx, sx + 8, cy, sw - 16, 18, "⚑ " + L.t("Сдаться"), false, mx, my, a);
			cy += 22;
		}

		// Friends invite list
		ctx.drawText(textRenderer, L.t("Пригласить друга:"), sx + 8, cy, Render.mulAlpha(Theme.SUBTEXT, a), false);
		cy += 12;
		List<String> friends = Friends.all();
		if (friends.isEmpty()) {
			ctx.drawText(textRenderer, textRenderer.trimToWidth(L.t("Добавьте друзей в меню Друзья"), sw - 16), sx + 8, cy, Render.mulAlpha(Theme.SUBTEXT, a * 0.8f), false);
		} else {
			int maxRows = Math.max(1, (sy + bs - cy - 6) / 20);
			friendScroll = Math.max(0, Math.min(friendScroll, Math.max(0, friends.size() - maxRows)));
			for (int i = 0; i < Math.min(maxRows, friends.size() - friendScroll); i++) {
				String f = friends.get(friendScroll + i);
				boolean on = GlobalChat.isFriendGloballyOnline(f);
				drawBtn(ctx, sx + 8, cy + i * 20, sw - 16, 18, (on ? "● " : "○ ") + f, f.equalsIgnoreCase(friendName), mx, my, a);
			}
		}
	}

	private void drawBtn(DrawContext ctx, int x, int y, int w, int h, String txt, boolean active, int mx, int my, float a) {
		boolean over = Render.inside(mx, my, x, y, w, h);
		Panels.button(ctx, x, y, w, h, over || active, true, a);
		if (active) Render.roundOutline(ctx, x, y, w, h, Render.mulAlpha(Theme.accent, a), Math.max(3, Theme.radius));
		ctx.drawCenteredTextWithShadow(textRenderer, textRenderer.trimToWidth(txt, w - 6), x + w / 2, y + (h - 8) / 2, Render.mulAlpha(Theme.TEXT, a));
	}

	/** Crisp 11x11 pixel-art silhouettes for all 6 chess pieces (zero Unicode tofu risk!). */
	private static final String[][] PIECE_ART = {
		null,
		{ // 1: Pawn
			"...........",
			"....OOO....",
			"...OFFFO...",
			"....OOO....",
			"...OFFFO...",
			"....OFO....",
			"...OFFFO...",
			"..OFFFFFO..",
			"..OOOOOOO..",
			".OFFFFFFFO.",
			".OOOOOOOOO."
		},
		{ // 2: Knight
			"....OOO....",
			"...OFFOO...",
			"..OFHFFFO..",
			".OFFFFFFO..",
			".OOOFFFO...",
			"....OFO....",
			"...OFFFO...",
			"..OFFFFFO..",
			"..OOOOOOO..",
			".OFFFFFFFO.",
			".OOOOOOOOO."
		},
		{ // 3: Bishop
			".....O.....",
			"....OFO....",
			"...OFHFO...",
			"...OFFFO...",
			"....OFO....",
			"...OFFFO...",
			"...OFFFO...",
			"..OFFFFFO..",
			"..OOOOOOO..",
			".OFFFFFFFO.",
			".OOOOOOOOO."
		},
		{ // 4: Rook
			".OO.OOO.OO.",
			".OFOOFOOFO.",
			".OFFFFFFFO.",
			"..OOOOOOO..",
			"...OFFFO...",
			"...OFFFO...",
			"...OFFFO...",
			"..OFFFFFO..",
			"..OOOOOOO..",
			".OFFFFFFFO.",
			".OOOOOOOOO."
		},
		{ // 5: Queen
			".O...O...O.",
			".OO.OFO.OO.",
			".OFOFFFOFO.",
			"..OFFFFFO..",
			"..OFHFFFO..",
			"...OFFFO...",
			"...OFFFO...",
			"..OFFFFFO..",
			"..OOOOOOO..",
			".OFFFFFFFO.",
			".OOOOOOOOO."
		},
		{ // 6: King
			".....O.....",
			"....OOO....",
			".....O.....",
			"..OO.O.OO..",
			".OFOFFFOFO.",
			"..OFFFFFO..",
			"...OFFFO...",
			"..OFFFFFO..",
			"..OOOOOOO..",
			".OFFFFFFFO.",
			".OOOOOOOOO."
		}
	};

	private static void drawPiece(DrawContext ctx, int x, int y, int cs, int piece, float a) {
		String[] art = PIECE_ART[Math.abs(piece)];
		if (art == null) return;
		boolean white = piece > 0;
		int fill = Render.mulAlpha(white ? 0xFFFFFBF0 : 0xFF232836, a);
		int hi = Render.mulAlpha(white ? 0xFFFFFFFF : 0xFF56627E, a);
		int out = Render.mulAlpha(white ? 0xFF423628 : 0xFFE2ECFF, a);
		int px = Math.max(1, (cs - 4) / 11);
		int ox = x + (cs - px * 11) / 2;
		int oy = y + (cs - px * 11) / 2;
		for (int row = 0; row < 11; row++) {
			String line = art[row];
			for (int col = 0; col < 11; col++) {
				char ch = line.charAt(col);
				if (ch == '.') continue;
				int c = ch == 'O' ? out : (ch == 'H' ? hi : fill);
				ctx.fill(ox + col * px, oy + row * px, ox + (col + 1) * px, oy + (row + 1) * px, c);
			}
		}
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (super.mouseClicked(click, doubled)) return true;
		double mx = click.x(), my = click.y();
		int cs = cellSize(), bx = boardX(), by = boardY(), bs = cs * 8;

		// Board click
		if (!gameOver && !botThinking && !waitingFriend && whiteTurn == myWhite && Render.inside(mx, my, bx, by, bs, bs)) {
			int dc = (int) ((mx - bx) / cs);
			int dr = (int) ((my - by) / cs);
			int r = myWhite ? dr : 7 - dr;
			int c = myWhite ? dc : 7 - dc;

			// Execute legal move if target square matches
			for (Move m : selMoves) {
				if (m.tr == r && m.tc == c) {
					applyMove(m, true);
					return true;
				}
			}

			// Otherwise select own piece
			int p = board[r][c];
			if (p != 0 && (p > 0) == myWhite) {
				selR = r;
				selC = c;
				List<Move> all = legalMoves(board, whiteTurn, wCastleK, wCastleQ, bCastleK, bCastleQ, epRow, epCol);
				selMoves = all.stream().filter(m -> m.fr == r && m.fc == c).toList();
				UiSounds.click(true);
				return true;
			}
			selR = selC = -1;
			selMoves = List.of();
			return true;
		}

		// Side panel clicks
		int sx = sideX(), sw = sideW(), cy = by + 49;
		if (pendingInviteFrom != null) {
			if (Render.inside(mx, my, sx + 8, cy, sw - 16, 20)) {
				acceptInvite();
				return true;
			}
			cy += 24;
		}
		if (Render.inside(mx, my, sx + 8, cy, sw - 16, 19)) {
			startBotGame();
			UiSounds.click(true);
			return true;
		}
		cy += 23;
		int lw = (sw - 20) / 3;
		for (int i = 0; i < 3; i++) {
			if (Render.inside(mx, my, sx + 8 + i * (lw + 2), cy, lw, 17)) {
				botLevel = i;
				startBotGame();
				UiSounds.click(true);
				return true;
			}
		}
		cy += 24;
		if (!vsBot && !gameOver) {
			if (Render.inside(mx, my, sx + 8, cy, sw - 16, 18)) {
				gameOver = true;
				statusText = L.t("Вы сдались.");
				if (friendName != null) GlobalChat.sendUserPacket(friendName, "CHESS", "RES");
				UiSounds.click(false);
				return true;
			}
			cy += 22;
		}
		cy += 12;
		List<String> friends = Friends.all();
		int maxRows = Math.max(1, (by + bs - cy - 6) / 20);
		for (int i = 0; i < Math.min(maxRows, friends.size() - friendScroll); i++) {
			if (Render.inside(mx, my, sx + 8, cy + i * 20, sw - 16, 18)) {
				inviteFriend(friends.get(friendScroll + i));
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double hx, double vy) {
		if (mx >= sideX()) {
			friendScroll = Math.max(0, friendScroll - (int) Math.signum(vy));
			return true;
		}
		return super.mouseScrolled(mx, my, hx, vy);
	}
}
