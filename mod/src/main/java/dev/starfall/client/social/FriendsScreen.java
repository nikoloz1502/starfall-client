package dev.starfall.client.social;

import dev.starfall.client.util.L;
import dev.starfall.client.gui.Panels;
import dev.starfall.client.gui.StarfallWindow;
import dev.starfall.client.gui.games.BattleshipScreen;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** Friends: send requests by nickname, accept/decline incoming ones, chat with a friend, invite to sea battle. */
public class FriendsScreen extends StarfallWindow {
	private static final int ROW = 22, LIST_W = 150;
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault());

	private record Row(String name, int kind) { // 0 incoming request, 1 invite, 2 outgoing request, 3 friend
	}

	private TextFieldWidget nameField, chatField;
	private String message = "";
	private int messageColor;
	@Nullable
	private String selected;
	private final List<Row> rows = new ArrayList<>();
	private int scroll, chatScroll;

	public FriendsScreen(@Nullable Screen parent) {
		super(parent, "Друзья");
	}

	@Override
	protected int prefWidth() {
		return 470;
	}

	@Override
	protected int prefHeight() {
		return 300;
	}

	public boolean isChatOpenWith(String name) {
		return selected != null && selected.equalsIgnoreCase(name);
	}

	@Override
	protected void initContent() {
		nameField = new TextFieldWidget(textRenderer, contentX(), contentY() + 2, LIST_W - 4, 16, Text.literal(L.t("Ник")));
		nameField.setMaxLength(16);
		nameField.setPlaceholder(Text.literal(L.t("Ник игрока...")));
		addDrawableChild(nameField);
		int cx = chatX();
		chatField = new TextFieldWidget(textRenderer, cx + 4, contentY() + contentH() - 18, chatW() - 62, 16, Text.literal(L.t("Сообщение")));
		chatField.setMaxLength(120);
		chatField.setPlaceholder(Text.literal(L.t("Сообщение...")));
		chatField.visible = selected != null;
		addDrawableChild(chatField);
	}

	private int chatX() {
		return contentX() + LIST_W + 8;
	}

	private int chatW() {
		return contentW() - LIST_W - 8;
	}

	private void sendRequest() {
		String result = Friends.request(nameField.getText());
		message = result;
		messageColor = Friends.lastRequestOk ? 0xFF5BE37D : 0xFFFF9A4D;
		if (messageColor == 0xFF5BE37D) nameField.setText("");
	}

	private void sendChat() {
		if (selected == null) return;
		String err = Friends.send(selected, chatField.getText());
		if (err != null) {
			message = err;
			messageColor = 0xFFFF9A4D;
		} else {
			chatField.setText("");
			chatScroll = 0;
		}
	}

	private void collect() {
		rows.clear();
		for (String n : Friends.incoming()) rows.add(new Row(n, 0));
		for (String n : Friends.invites()) rows.add(new Row(n, 1));
		for (String n : Friends.outgoing()) rows.add(new Row(n, 2));
		List<String> sorted = new ArrayList<>(Friends.all());
		sorted.sort((a, b) -> Boolean.compare(Friends.isOnline(b), Friends.isOnline(a)));
		for (String n : sorted) rows.add(new Row(n, 3));
	}

	private int listY() {
		return contentY() + 34;
	}

	@Override
	protected void renderContent(DrawContext ctx, int mx, int my, float delta, float a) {
		collect();
		int x = contentX();
		Panels.labeledButton(ctx, textRenderer, L.t("Отправить заявку"), x, contentY() + 20, LIST_W - 4, 13, mx, my, a);

		int ly = listY() + 2, lh = contentY() + contentH() - ly;
		ctx.enableScissor(x, ly, x + LIST_W, ly + lh);
		for (int i = 0; i < rows.size(); i++) {
			Row r = rows.get(i);
			int y = ly + i * ROW - scroll;
			boolean sel = r.kind() == 3 && r.name().equalsIgnoreCase(selected == null ? "" : selected);
			boolean hov = Render.inside(mx, my, x, y, LIST_W - 4, ROW - 2);
			int bg = sel ? Render.lerpColor(Theme.CARD, Theme.accent, 0.25f) : r.kind() < 3 ? Render.lerpColor(Theme.CARD, Theme.accent, 0.1f) : hov ? Theme.CARD_HOVER : Theme.CARD;
			Render.roundT(ctx, x, y, LIST_W - 4, ROW - 2, Render.mulAlpha(bg, a));
			PlayerListEntry entry = Friends.entry(r.name());
			if (entry != null && a > 0.5f) PlayerSkinDrawer.draw(ctx, entry.getSkinTextures(), x + 3, y + 3, 14);
			else Render.round(ctx, x + 3, y + 3, 14, 14, Render.mulAlpha(Theme.LINE, a), 2);
			String name = r.name();
			if (Friends.usesStarfall(name)) name = "✦ " + name;
			ctx.drawText(textRenderer, textRenderer.trimToWidth(name, LIST_W - 60), x + 21, y + 3, Render.mulAlpha(Theme.TEXT, a), false);
			String sub = switch (r.kind()) {
				case 0 -> L.t("хочет в друзья");
				case 1 -> L.t("зовёт в морской бой");
				case 2 -> L.t("заявка отправлена");
				default -> entry != null ? (Friends.usesStarfall(r.name()) ? L.t("§aв сети · Starfall") : L.t("§aв сети")) : L.t("не в сети");
			};
			ctx.drawText(textRenderer, sub, x + 21, y + 12, Render.mulAlpha(Theme.SUBTEXT, a), false);
			int unread = r.kind() == 3 ? Friends.unread(r.name()) : 0;
			if (unread > 0) {
				String u = String.valueOf(unread);
				Render.round(ctx, x + LIST_W - 22, y + 4, 14, 12, Render.mulAlpha(Theme.accent, a), 6);
				ctx.drawCenteredTextWithShadow(textRenderer, u, x + LIST_W - 15, y + 6, Render.mulAlpha(0xFFFFFFFF, a));
			}
			int bx = x + LIST_W - 6;
			for (String b : rowButtons(r)) {
				int bw = textRenderer.getWidth(b) + 8;
				bx -= bw;
				Panels.labeledButton(ctx, textRenderer, b, bx, y + 3, bw, 14, mx, my, a);
				bx -= 2;
			}
		}
		ctx.disableScissor();
		if (rows.isEmpty()) ctx.drawText(textRenderer, L.t("Добавьте друга по нику"), x + 2, ly + 6, Render.mulAlpha(Theme.MUTED, a), false);

		renderChat(ctx, mx, my, a);
	}

	private static List<String> rowButtons(Row r) {
		return switch (r.kind()) {
			case 0 -> List.of("✗", "✓");
			case 1 -> List.of("✗", L.t("Играть"));
			case 2 -> List.of(L.t("Отмена"));
			default -> List.of();
		};
	}

	private void renderChat(DrawContext ctx, int mx, int my, float a) {
		int cx = chatX(), cy = contentY(), cw = chatW(), ch = contentH();
		Render.roundT(ctx, cx, cy, cw, ch, Render.mulAlpha(Render.lerpColor(Theme.CARD, 0xFF000000, 0.2f), a));
		chatField.visible = selected != null;
		if (selected == null) {
			ctx.drawCenteredTextWithShadow(textRenderer, L.t("Выберите друга слева, чтобы написать ему"), cx + cw / 2, cy + ch / 2 - 4, Render.mulAlpha(Theme.MUTED, a));
			if (!message.isEmpty()) ctx.drawCenteredTextWithShadow(textRenderer, message, cx + cw / 2, cy + ch / 2 + 10, Render.mulAlpha(messageColor, a));
			return;
		}
		boolean online = Friends.isOnline(selected);
		ctx.drawText(textRenderer, (Friends.usesStarfall(selected) ? "✦ " : "") + selected, cx + 6, cy + 6, Render.mulAlpha(Theme.TEXT, a), false);
		ctx.drawText(textRenderer, online ? L.t("§aв сети") : L.t("не в сети"), cx + 6, cy + 16, Render.mulAlpha(Theme.SUBTEXT, a), false);
		int bx = cx + cw - 4;
		for (String b : chatButtons(online)) {
			int bw = textRenderer.getWidth(b) + 10;
			bx -= bw;
			Panels.labeledButton(ctx, textRenderer, b, bx, cy + 5, bw, 15, mx, my, a);
			bx -= 3;
		}
		ctx.fill(cx + 4, cy + 27, cx + cw - 4, cy + 28, Render.mulAlpha(Theme.LINE, a));

		// messages, newest at the bottom
		List<Friends.Message> msgs = Friends.chat(selected);
		Friends.markRead(selected);
		int top = cy + 31, bottom = cy + ch - 22;
		ctx.enableScissor(cx, top, cx + cw, bottom);
		int y = bottom - 2 + chatScroll;
		int maxW = cw - 40;
		for (int i = msgs.size() - 1; i >= 0 && y > top - 200; i--) {
			Friends.Message m = msgs.get(i);
			var lines = textRenderer.wrapLines(Text.literal(m.text()), maxW);
			int bh = lines.size() * 9 + 12;
			int bw = 0;
			for (var l : lines) bw = Math.max(bw, textRenderer.getWidth(l));
			bw = Math.max(bw, 30) + 10;
			y -= bh + 3;
			int bxm = m.mine() ? cx + cw - 6 - bw : cx + 6;
			int col = m.mine() ? Render.withAlpha(Theme.accent, 0xC0) : (Theme.glass ? 0x40FFFFFF : Theme.CARD_HOVER);
			Render.round(ctx, bxm, y, bw, bh, Render.mulAlpha(col, a), 4);
			int ty = y + 3;
			for (var l : lines) {
				ctx.drawText(textRenderer, l, bxm + 5, ty, Render.mulAlpha(0xFFFFFFFF, a), false);
				ty += 9;
			}
			String t = TIME.format(Instant.ofEpochMilli(m.time()));
			ctx.drawText(textRenderer, t, bxm + bw - 5 - textRenderer.getWidth(t), y + bh - 9, Render.mulAlpha(0xA0FFFFFF, a), false);
		}
		ctx.disableScissor();
		if (msgs.isEmpty()) ctx.drawCenteredTextWithShadow(textRenderer, L.t("Сообщений пока нет"), cx + cw / 2, (top + bottom) / 2, Render.mulAlpha(Theme.MUTED, a));

		Panels.labeledButton(ctx, textRenderer, L.t("Отправить"), cx + cw - 56, cy + ch - 18, 52, 16, mx, my, a);
		int bytes = chatField.getText().getBytes(StandardCharsets.UTF_8).length;
		if (bytes > Friends.MAX_MESSAGE_BYTES * 0.8) {
			String left = (Friends.MAX_MESSAGE_BYTES - bytes) + "";
			ctx.drawText(textRenderer, left, cx + cw - 70 - textRenderer.getWidth(left), cy + ch - 14, Render.mulAlpha(bytes > Friends.MAX_MESSAGE_BYTES ? 0xFFFF5B6E : Theme.MUTED, a), false);
		}
		if (!message.isEmpty()) ctx.drawText(textRenderer, message, cx + 6, top + 2, Render.mulAlpha(messageColor, a), false);
	}

	private static List<String> chatButtons(boolean online) {
		return online ? List.of(L.t("Удалить"), L.t("Морской бой"), L.t("⚡ Меню")) : List.of(L.t("Удалить"));
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (super.mouseClicked(click, doubled)) return true;
		double mx = click.x(), my = click.y();
		int x = contentX();
		if (Render.inside(mx, my, x, contentY() + 20, LIST_W - 4, 13)) {
			click();
			sendRequest();
			return true;
		}
		int ly = listY() + 2;
		for (int i = 0; i < rows.size(); i++) {
			Row r = rows.get(i);
			int y = ly + i * ROW - scroll;
			if (y < ly - ROW || y > contentY() + contentH()) continue;
			int bx = x + LIST_W - 6;
			for (String b : rowButtons(r)) {
				int bw = textRenderer.getWidth(b) + 8;
				bx -= bw;
				if (Render.inside(mx, my, bx, y + 3, bw, 14)) {
					click();
					rowAction(r, b);
					return true;
				}
				bx -= 2;
			}
			if (r.kind() == 3 && Render.inside(mx, my, x, y, LIST_W - 4, ROW - 2)) {
				click();
				selected = r.name();
				message = "";
				chatScroll = 0;
				chatField.visible = true;
				setFocused(chatField);
				chatField.setFocused(true);
				return true;
			}
		}
		if (selected != null) {
			int cx = chatX(), cy = contentY(), cw = chatW(), ch = contentH();
			if (Render.inside(mx, my, cx + cw - 56, cy + ch - 18, 52, 16)) {
				click();
				sendChat();
				return true;
			}
			int bx = cx + cw - 4;
			boolean online = Friends.isOnline(selected);
			for (String b : chatButtons(online)) {
				int bw = textRenderer.getWidth(b) + 10;
				bx -= bw;
				if (Render.inside(mx, my, bx, cy + 5, bw, 15)) {
					click();
					if (b.equals(chatButtons(online).get(0))) {
						Friends.remove(selected);
						selected = null;
					} else if (b.equals(L.t("⚡ Меню"))) {
						PlayerListEntry pe = Friends.entry(selected);
						if (pe != null) {
							client.setScreen(new dev.starfall.client.gui.RemoteMenuControlScreen(this, selected, pe.getProfile().id()));
						}
					} else {
						client.setScreen(new BattleshipScreen(this, BattleNet.invite(selected)));
					}
					return true;
				}
				bx -= 3;
			}
		}
		return false;
	}

	private void rowAction(Row r, String button) {
		switch (r.kind()) {
			case 0 -> {
				if (button.equals("✓")) Friends.accept(r.name());
				else Friends.decline(r.name());
			}
			case 1 -> {
				if (button.equals("✗")) Friends.invites().remove(r.name());
				else client.setScreen(new BattleshipScreen(this, BattleNet.join(r.name())));
			}
			case 2 -> Friends.cancel(r.name());
			default -> {
			}
		}
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double h, double v) {
		if (mouseX >= chatX()) {
			chatScroll = Math.max(0, chatScroll + (int) (v * 18));
		} else {
			int max = Math.max(0, rows.size() * ROW - (contentH() - 36));
			scroll = Math.max(0, Math.min(max, scroll - (int) (v * 18)));
		}
		return true;
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		boolean enter = input.key() == GLFW.GLFW_KEY_ENTER || input.key() == GLFW.GLFW_KEY_KP_ENTER;
		if (enter && nameField.isFocused()) {
			sendRequest();
			return true;
		}
		if (enter && chatField.isFocused()) {
			sendChat();
			return true;
		}
		return super.keyPressed(input);
	}
}
