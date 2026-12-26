package dev.starfall.client.social;

import dev.starfall.client.gui.Panels;
import dev.starfall.client.gui.StarfallWindow;
import dev.starfall.client.gui.games.BattleshipScreen;
import dev.starfall.client.util.L;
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

/**
 * Global Friends & Group Chat window!
 * Works ANYTIME (Title Screen, Singleplayer, any multiplayer server) via always-on Starfall MQTT.
 * Supports direct friend chats, group chat creation with shareable codes (SF-XXXX), joining by code,
 * inviting friends to groups, live Starfall online indicators, and zero server /msg traffic.
 */
public class FriendsScreen extends StarfallWindow {
	private static final int ROW = 24, LIST_W = 166;
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault());

	private record Row(String id, String subtitle, int kind) { // Friends tab: 0 inc, 1 bsinv, 2 out, 3 friend | Groups tab: 10 ginv, 11 group
	}

	private int mode = 0; // 0 = Friends, 1 = Groups
	private TextFieldWidget nameField, chatField;
	private String message = "";
	private int messageColor;
	@Nullable
	private String selectedFriend;
	@Nullable
	private String selectedGroup;
	private boolean pickingInviteFriend = false;
	private final List<Row> rows = new ArrayList<>();
	private int scroll, chatScroll;

	public FriendsScreen(@Nullable Screen parent) {
		super(parent, "Друзья и Групповые чаты");
	}

	@Override
	protected int prefWidth() {
		return 520;
	}

	@Override
	protected int prefHeight() {
		return 334;
	}

	public boolean isChatOpenWith(String name) {
		return mode == 0 && selectedFriend != null && selectedFriend.equalsIgnoreCase(name);
	}

	public boolean isGroupOpen(String code) {
		return mode == 1 && selectedGroup != null && selectedGroup.equalsIgnoreCase(code);
	}

	@Override
	protected void initContent() {
		nameField = new TextFieldWidget(textRenderer, contentX(), contentY() + 21, LIST_W - 4, 16, Text.literal(L.t("Ник или группа")));
		nameField.setMaxLength(26);
		updateFieldPlaceholder();
		addDrawableChild(nameField);

		int cx = chatX();
		chatField = new TextFieldWidget(textRenderer, cx + 4, contentY() + contentH() - 18, chatW() - 62, 16, Text.literal(L.t("Сообщение")));
		chatField.setMaxLength(180);
		chatField.setPlaceholder(Text.literal(L.t("Написать сообщение...")));
		chatField.visible = hasActiveChat();
		addDrawableChild(chatField);
	}

	private void updateFieldPlaceholder() {
		if (nameField == null) return;
		nameField.setPlaceholder(Text.literal(mode == 0 ? L.t("Ник игрока...") : L.t("Название или код SF-...")));
	}

	private boolean hasActiveChat() {
		return (mode == 0 && selectedFriend != null) || (mode == 1 && selectedGroup != null && Friends.group(selectedGroup) != null);
	}

	private int chatX() {
		return contentX() + LIST_W + 8;
	}

	private int chatW() {
		return contentW() - LIST_W - 8;
	}

	private int listY() {
		return contentY() + 56;
	}

	private void sendRequest() {
		String result = Friends.request(nameField.getText());
		message = result;
		messageColor = Friends.lastRequestOk ? 0xFF5BE37D : 0xFFFF9A4D;
		if (Friends.lastRequestOk) nameField.setText("");
	}

	private void createGroup() {
		String raw = nameField.getText().trim();
		Friends.GroupChat g = Friends.createGroup(raw.isEmpty() ? L.t("Чат друзей") : raw);
		selectedGroup = g.code;
		nameField.setText("");
		message = L.t("Группа создана! Код: ") + g.code;
		messageColor = 0xFF5BE37D;
		chatScroll = 0;
	}

	private void joinGroup() {
		String raw = nameField.getText().trim();
		Friends.GroupChat g = Friends.joinGroupByCode(raw, null);
		if (g == null) {
			message = L.t("Введите код вида SF-XXXX");
			messageColor = 0xFFFF9A4D;
		} else {
			selectedGroup = g.code;
			nameField.setText("");
			message = L.t("Вы вошли в группу ") + g.code;
			messageColor = 0xFF5BE37D;
			chatScroll = 0;
		}
	}

	private void sendChat() {
		String txt = chatField.getText();
		if (txt.isBlank()) return;
		String err = mode == 0
			? (selectedFriend != null ? Friends.send(selectedFriend, txt) : null)
			: (selectedGroup != null ? Friends.sendGroup(selectedGroup, txt) : null);
		if (err != null) {
			message = err;
			messageColor = 0xFFFF9A4D;
		} else {
			chatField.setText("");
			chatScroll = 0;
			message = "";
		}
	}

	private void collect() {
		rows.clear();
		if (mode == 0) {
			for (String n : Friends.incoming()) rows.add(new Row(n, L.t("хочет в друзья"), 0));
			for (String n : Friends.invites()) rows.add(new Row(n, L.t("зовёт в морской бой"), 1));
			for (String n : Friends.outgoing()) rows.add(new Row(n, L.t("заявка отправлена"), 2));
			List<String> sorted = new ArrayList<>(Friends.all());
			sorted.sort((a, b) -> Boolean.compare(Friends.isGloballyOnline(b), Friends.isGloballyOnline(a)));
			for (String n : sorted) {
				boolean srv = Friends.isOnline(n);
				boolean glob = GlobalChat.isFriendGloballyOnline(n);
				String where = srv ? null : GlobalChat.friendWhere(n);
				String sub = srv ? L.t("§aна этом сервере") : where != null ? where : (glob ? L.t("§bв сети · Starfall") : L.t("не в сети (чат доступен)"));
				rows.add(new Row(n, sub, 3));
			}
		} else {
			for (Friends.GroupInvite gi : Friends.groupInvites()) {
				rows.add(new Row(gi.code(), L.t("от ") + gi.from(), 10));
			}
			for (Friends.GroupChat g : Friends.groups()) {
				rows.add(new Row(g.code, g.code + " · " + Math.max(1, g.members.size()) + " уч.", 11));
			}
		}
	}

	@Override
	protected void renderContent(DrawContext ctx, int mx, int my, float delta, float a) {
		collect();
		int x = contentX(), y0 = contentY();

		// Top 2 tabs on the left: Friends & Groups
		int tabW = (LIST_W - 8) / 2;
		int fUnread = Friends.totalFriendsUnread() + Friends.incoming().size();
		int gUnread = Friends.totalGroupsUnread() + Friends.groupInvites().size();
		String fLbl = L.t("Друзья") + (fUnread > 0 ? " (" + fUnread + ")" : "");
		String gLbl = L.t("Группы") + (gUnread > 0 ? " (" + gUnread + ")" : "");
		drawSubTab(ctx, x, y0, tabW, 17, fLbl, mode == 0, mx, my, a);
		drawSubTab(ctx, x + tabW + 4, y0, tabW, 17, gLbl, mode == 1, mx, my, a);

		// Action button(s) below text input
		if (mode == 0) {
			Panels.labeledButton(ctx, textRenderer, "+ " + L.t("Добавить друга"), x, y0 + 39, LIST_W - 4, 14, mx, my, a);
		} else {
			int bw = (LIST_W - 8) / 2;
			Panels.labeledButton(ctx, textRenderer, "+ " + L.t("Создать"), x, y0 + 39, bw, 14, mx, my, a);
			Panels.labeledButton(ctx, textRenderer, L.t("По коду"), x + bw + 4, y0 + 39, bw, 14, mx, my, a);
		}

		// Left list
		int ly = listY(), lh = contentY() + contentH() - ly - 12;
		ctx.enableScissor(x, ly, x + LIST_W, ly + lh);
		for (int i = 0; i < rows.size(); i++) {
			Row r = rows.get(i);
			int y = ly + i * ROW - scroll;
			if (y + ROW < ly || y > ly + lh) continue;
			boolean sel = (r.kind() == 3 && r.id().equalsIgnoreCase(selectedFriend == null ? "" : selectedFriend))
				|| (r.kind() == 11 && r.id().equalsIgnoreCase(selectedGroup == null ? "" : selectedGroup));
			boolean hov = Render.inside(mx, my, x, y, LIST_W - 4, ROW - 2);
			int bg = sel ? Render.lerpColor(Theme.CARD, Theme.accent, 0.28f)
				: (r.kind() == 0 || r.kind() == 1 || r.kind() == 10) ? Render.lerpColor(Theme.CARD, Theme.accent, 0.12f)
				: hov ? Theme.CARD_HOVER : Theme.CARD;
			Render.roundT(ctx, x, y, LIST_W - 4, ROW - 2, Render.mulAlpha(bg, a));

			if (mode == 0) {
				PlayerListEntry entry = Friends.entry(r.id());
				if (entry != null && a > 0.5f) {
					PlayerSkinDrawer.draw(ctx, entry.getSkinTextures(), x + 3, y + 4, 14);
				} else {
					int avCol = avatarColor(r.id());
					Render.round(ctx, x + 3, y + 4, 14, 14, Render.mulAlpha(avCol, a), 3);
					ctx.drawCenteredTextWithShadow(textRenderer, r.id().substring(0, 1).toUpperCase(), x + 10, y + 7, Render.mulAlpha(0xFFFFFFFF, a));
				}
				String title = (Friends.usesStarfall(r.id()) ? "✦ " : "") + r.id();
				ctx.drawText(textRenderer, textRenderer.trimToWidth(title, LIST_W - 58), x + 21, y + 3, Render.mulAlpha(Theme.TEXT, a), false);
			} else {
				Friends.GroupChat g = Friends.group(r.id());
				String title = r.kind() == 10
					? Friends.groupInvites().stream().filter(gi -> gi.code().equals(r.id())).map(Friends.GroupInvite::name).findFirst().orElse(r.id())
					: (g != null ? g.name : r.id());
				Render.round(ctx, x + 3, y + 4, 14, 14, Render.mulAlpha(avatarColor(r.id()), a), 4);
				ctx.drawCenteredTextWithShadow(textRenderer, "#", x + 10, y + 7, Render.mulAlpha(0xFFFFFFFF, a));
				ctx.drawText(textRenderer, textRenderer.trimToWidth(title, LIST_W - 56), x + 21, y + 3, Render.mulAlpha(Theme.TEXT, a), false);
			}

			ctx.drawText(textRenderer, textRenderer.trimToWidth(r.subtitle(), LIST_W - 56), x + 21, y + 13, Render.mulAlpha(Theme.SUBTEXT, a), false);

			int unread = r.kind() == 3 ? Friends.unread(r.id())
				: (r.kind() == 11 && Friends.group(r.id()) != null ? Friends.group(r.id()).unread : 0);
			if (unread > 0) {
				String u = String.valueOf(unread);
				Render.round(ctx, x + LIST_W - 22, y + 5, 14, 12, Render.mulAlpha(Theme.accent, a), 6);
				ctx.drawCenteredTextWithShadow(textRenderer, u, x + LIST_W - 15, y + 7, Render.mulAlpha(0xFFFFFFFF, a));
			}

			int bx = x + LIST_W - 6;
			for (String b : rowButtons(r)) {
				int bw = textRenderer.getWidth(b) + 8;
				bx -= bw;
				Panels.labeledButton(ctx, textRenderer, b, bx, y + 4, bw, 14, mx, my, a);
				bx -= 2;
			}
		}
		ctx.disableScissor();

		if (rows.isEmpty()) {
			String emptyTxt = mode == 0 ? L.t("Добавьте друга по нику") : L.t("Создайте группу или войдите по коду");
			ctx.drawText(textRenderer, textRenderer.trimToWidth(emptyTxt, LIST_W - 6), x + 2, ly + 6, Render.mulAlpha(Theme.MUTED, a), false);
		}

		// Connection status footer on bottom left
		String conn = GlobalChat.isConnected() ? L.t("§a● Глобальный чат подключён") : L.t("§e● Подключение к чату...");
		ctx.drawText(textRenderer, conn, x + 2, contentY() + contentH() - 9, Render.mulAlpha(Theme.SUBTEXT, a), false);

		if (mode == 0) renderFriendChat(ctx, mx, my, a);
		else renderGroupChat(ctx, mx, my, a);
	}

	private void drawSubTab(DrawContext ctx, int x, int y, int w, int h, String label, boolean active, int mx, int my, float a) {
		boolean hov = Render.inside(mx, my, x, y, w, h);
		Panels.button(ctx, x, y, w, h, hov || active, true, a);
		if (active) Render.round(ctx, x + 2, y + h - 2, w - 4, 2, Render.mulAlpha(Theme.accent, a), 1);
		ctx.drawCenteredTextWithShadow(textRenderer, textRenderer.trimToWidth(label, w - 4), x + w / 2, y + 5,
			Render.mulAlpha(active ? Theme.accent : Theme.TEXT, a));
	}

	private static List<String> rowButtons(Row r) {
		return switch (r.kind()) {
			case 0 -> List.of("✗", "✓");
			case 1 -> List.of("✗", L.t("Играть"));
			case 2 -> List.of(L.t("Отмена"));
			case 10 -> List.of("✗", L.t("Войти"));
			default -> List.of();
		};
	}

	private void renderFriendChat(DrawContext ctx, int mx, int my, float a) {
		int cx = chatX(), cy = contentY(), cw = chatW(), ch = contentH();
		Render.roundT(ctx, cx, cy, cw, ch, Render.mulAlpha(Render.lerpColor(Theme.CARD, 0xFF000000, 0.2f), a));
		chatField.visible = selectedFriend != null;
		if (selectedFriend == null) {
			ctx.drawCenteredTextWithShadow(textRenderer, L.t("Выберите друга — чат работает отовсюду!"), cx + cw / 2, cy + ch / 2 - 6, Render.mulAlpha(Theme.MUTED, a));
			ctx.drawCenteredTextWithShadow(textRenderer, L.t("Главное меню, одиночка или разные серверы"), cx + cw / 2, cy + ch / 2 + 7, Render.mulAlpha(Theme.SUBTEXT, a));
			if (!message.isEmpty()) ctx.drawCenteredTextWithShadow(textRenderer, message, cx + cw / 2, cy + ch / 2 + 22, Render.mulAlpha(messageColor, a));
			return;
		}
		boolean onServer = Friends.isOnline(selectedFriend);
		boolean glob = GlobalChat.isFriendGloballyOnline(selectedFriend);
		ctx.drawText(textRenderer, (Friends.usesStarfall(selectedFriend) ? "✦ " : "") + selectedFriend, cx + 6, cy + 5, Render.mulAlpha(Theme.TEXT, a), false);
		String where = onServer ? null : GlobalChat.friendWhere(selectedFriend);
		String status = onServer ? L.t("§aна этом сервере") : where != null ? where : (glob ? L.t("§bв сети · Starfall (глобальный чат)") : L.t("чат готов · доставится когда в сети"));
		ctx.drawText(textRenderer, textRenderer.trimToWidth(status, cw - 110), cx + 6, cy + 16, Render.mulAlpha(Theme.SUBTEXT, a), false);

		int bx = cx + cw - 4;
		for (String b : friendChatButtons(onServer)) {
			int bw = textRenderer.getWidth(b) + 10;
			bx -= bw;
			Panels.labeledButton(ctx, textRenderer, b, bx, cy + 5, bw, 15, mx, my, a);
			bx -= 3;
		}
		ctx.fill(cx + 4, cy + 27, cx + cw - 4, cy + 28, Render.mulAlpha(Theme.LINE, a));

		List<Friends.Message> msgs = Friends.chat(selectedFriend);
		Friends.markRead(selectedFriend);
		int top = cy + 31, bottom = cy + ch - 22;
		ctx.enableScissor(cx, top, cx + cw, bottom);
		int y = bottom - 2 + chatScroll;
		int maxW = cw - 44;
		for (int i = msgs.size() - 1; i >= 0 && y > top - 200; i--) {
			Friends.Message m = msgs.get(i);
			var lines = textRenderer.wrapLines(Text.literal(m.text()), maxW);
			int bh = lines.size() * 9 + 12;
			int bw = 0;
			for (var l : lines) bw = Math.max(bw, textRenderer.getWidth(l));
			bw = Math.max(bw, 34) + 10;
			y -= bh + 3;
			int bxm = m.mine() ? cx + cw - 6 - bw : cx + 6;
			int col = m.mine() ? Render.withAlpha(Theme.accent, 0xC5) : (Theme.glass ? 0x40FFFFFF : Theme.CARD_HOVER);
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
		if (msgs.isEmpty()) ctx.drawCenteredTextWithShadow(textRenderer, L.t("Напишите первое сообщение!"), cx + cw / 2, (top + bottom) / 2, Render.mulAlpha(Theme.MUTED, a));

		drawChatInputBar(ctx, cx, cy, cw, ch, top, mx, my, a);
	}

	private void renderGroupChat(DrawContext ctx, int mx, int my, float a) {
		int cx = chatX(), cy = contentY(), cw = chatW(), ch = contentH();
		Render.roundT(ctx, cx, cy, cw, ch, Render.mulAlpha(Render.lerpColor(Theme.CARD, 0xFF000000, 0.2f), a));
		Friends.GroupChat g = selectedGroup != null ? Friends.group(selectedGroup) : null;
		chatField.visible = g != null;
		if (g == null) {
			ctx.drawCenteredTextWithShadow(textRenderer, L.t("Создайте группу или выберите слева"), cx + cw / 2, cy + ch / 2 - 6, Render.mulAlpha(Theme.MUTED, a));
			ctx.drawCenteredTextWithShadow(textRenderer, L.t("Делитесь кодом SF-XXXX с друзьями для входа"), cx + cw / 2, cy + ch / 2 + 7, Render.mulAlpha(Theme.SUBTEXT, a));
			if (!message.isEmpty()) ctx.drawCenteredTextWithShadow(textRenderer, message, cx + cw / 2, cy + ch / 2 + 22, Render.mulAlpha(messageColor, a));
			return;
		}
		g.unread = 0;

		ctx.drawText(textRenderer, "# " + textRenderer.trimToWidth(g.name, cw - 170), cx + 6, cy + 5, Render.mulAlpha(Theme.TEXT, a), false);
		ctx.drawText(textRenderer, L.t("Код: ") + g.code + " · " + Math.max(1, g.members.size()) + " уч.", cx + 6, cy + 16, Render.mulAlpha(Theme.SUBTEXT, a), false);

		int bx = cx + cw - 4;
		for (String b : groupChatButtons()) {
			int bw = textRenderer.getWidth(b) + 10;
			bx -= bw;
			Panels.labeledButton(ctx, textRenderer, b, bx, cy + 5, bw, 15, mx, my, a);
			bx -= 3;
		}
		ctx.fill(cx + 4, cy + 27, cx + cw - 4, cy + 28, Render.mulAlpha(Theme.LINE, a));

		// Optional friend invite picker bar right under header
		int top = cy + 31;
		if (pickingInviteFriend) {
			Render.round(ctx, cx + 4, top, cw - 8, 22, Render.mulAlpha(Theme.CARD_HOVER, a), 4);
			ctx.drawText(textRenderer, L.t("Пригласить:"), cx + 8, top + 7, Render.mulAlpha(Theme.SUBTEXT, a), false);
			int ix = cx + 68;
			for (String f : Friends.all()) {
				int fw = textRenderer.getWidth(f) + 10;
				if (ix + fw > cx + cw - 8) break;
				Panels.labeledButton(ctx, textRenderer, f, ix, top + 4, fw, 14, mx, my, a);
				ix += fw + 3;
			}
			if (Friends.all().isEmpty()) {
				ctx.drawText(textRenderer, L.t("нет друзей в списке"), ix, top + 7, Render.mulAlpha(Theme.MUTED, a), false);
			}
			top += 25;
		}

		int bottom = cy + ch - 22;
		ctx.enableScissor(cx, top, cx + cw, bottom);
		int y = bottom - 2 + chatScroll;
		int maxW = cw - 44;
		for (int i = g.messages.size() - 1; i >= 0 && y > top - 220; i--) {
			Friends.GroupMessage m = g.messages.get(i);
			var lines = textRenderer.wrapLines(Text.literal(m.text()), maxW);
			int extraHead = m.mine() ? 0 : 10;
			int bh = lines.size() * 9 + 12 + extraHead;
			int bw = m.mine() ? 0 : textRenderer.getWidth(m.sender());
			for (var l : lines) bw = Math.max(bw, textRenderer.getWidth(l));
			bw = Math.max(bw, 40) + 10;
			y -= bh + 3;
			int bxm = m.mine() ? cx + cw - 6 - bw : cx + 6;
			int col = m.mine() ? Render.withAlpha(Theme.accent, 0xC5) : (Theme.glass ? 0x40FFFFFF : Theme.CARD_HOVER);
			Render.round(ctx, bxm, y, bw, bh, Render.mulAlpha(col, a), 4);
			int ty = y + 3;
			if (!m.mine()) {
				ctx.drawText(textRenderer, m.sender(), bxm + 5, ty, Render.mulAlpha(avatarColor(m.sender()), a), false);
				ty += 10;
			}
			for (var l : lines) {
				ctx.drawText(textRenderer, l, bxm + 5, ty, Render.mulAlpha(0xFFFFFFFF, a), false);
				ty += 9;
			}
			String t = TIME.format(Instant.ofEpochMilli(m.time()));
			ctx.drawText(textRenderer, t, bxm + bw - 5 - textRenderer.getWidth(t), y + bh - 9, Render.mulAlpha(0xA0FFFFFF, a), false);
		}
		ctx.disableScissor();
		if (g.messages.isEmpty()) {
			ctx.drawCenteredTextWithShadow(textRenderer, L.t("Группа готова! Отправьте код ") + g.code + L.t(" друзьям"), cx + cw / 2, (top + bottom) / 2, Render.mulAlpha(Theme.MUTED, a));
		}

		drawChatInputBar(ctx, cx, cy, cw, ch, top, mx, my, a);
	}

	private void drawChatInputBar(DrawContext ctx, int cx, int cy, int cw, int ch, int top, int mx, int my, float a) {
		Panels.labeledButton(ctx, textRenderer, L.t("Отправить"), cx + cw - 56, cy + ch - 18, 52, 16, mx, my, a);
		int bytes = chatField.getText().getBytes(StandardCharsets.UTF_8).length;
		if (bytes > Friends.MAX_MESSAGE_BYTES * 0.8) {
			String left = (Friends.MAX_MESSAGE_BYTES - bytes) + "";
			ctx.drawText(textRenderer, left, cx + cw - 70 - textRenderer.getWidth(left), cy + ch - 14,
				Render.mulAlpha(bytes > Friends.MAX_MESSAGE_BYTES ? 0xFFFF5B6E : Theme.MUTED, a), false);
		}
		if (!message.isEmpty()) {
			ctx.drawText(textRenderer, message, cx + 6, top + 2, Render.mulAlpha(messageColor, a), false);
		}
	}

	private static List<String> friendChatButtons(boolean onServer) {
		return onServer ? List.of(L.t("Удалить"), L.t("Морской бой")) : List.of(L.t("Удалить"));
	}

	private static List<String> groupChatButtons() {
		return List.of(L.t("Выйти"), L.t("+ Друга"), L.t("Код"));
	}

	private static int avatarColor(String s) {
		int h = 0;
		for (int i = 0; i < s.length(); i++) h = h * 31 + s.charAt(i);
		float hue = (Math.abs(h) % 360) / 360f;
		return java.awt.Color.HSBtoRGB(hue, 0.58f, 0.88f) | 0xFF000000;
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (super.mouseClicked(click, doubled)) return true;
		double mx = click.x(), my = click.y();
		int x = contentX(), y0 = contentY();

		// Sub-tabs: Friends / Groups
		int tabW = (LIST_W - 8) / 2;
		if (Render.inside(mx, my, x, y0, tabW, 17)) {
			click();
			mode = 0;
			pickingInviteFriend = false;
			scroll = 0;
			chatScroll = 0;
			updateFieldPlaceholder();
			chatField.visible = hasActiveChat();
			return true;
		}
		if (Render.inside(mx, my, x + tabW + 4, y0, tabW, 17)) {
			click();
			mode = 1;
			pickingInviteFriend = false;
			scroll = 0;
			chatScroll = 0;
			updateFieldPlaceholder();
			chatField.visible = hasActiveChat();
			return true;
		}

		// Left panel action buttons
		if (mode == 0) {
			if (Render.inside(mx, my, x, y0 + 39, LIST_W - 4, 14)) {
				click();
				sendRequest();
				return true;
			}
		} else {
			int bw = (LIST_W - 8) / 2;
			if (Render.inside(mx, my, x, y0 + 39, bw, 14)) {
				click();
				createGroup();
				return true;
			}
			if (Render.inside(mx, my, x + bw + 4, y0 + 39, bw, 14)) {
				click();
				joinGroup();
				return true;
			}
		}

		// List rows
		int ly = listY(), lh = contentY() + contentH() - ly - 12;
		for (int i = 0; i < rows.size(); i++) {
			Row r = rows.get(i);
			int y = ly + i * ROW - scroll;
			if (y + ROW < ly || y > ly + lh) continue;
			int bx = x + LIST_W - 6;
			for (String b : rowButtons(r)) {
				int bw = textRenderer.getWidth(b) + 8;
				bx -= bw;
				if (Render.inside(mx, my, bx, y + 4, bw, 14)) {
					click();
					rowAction(r, b);
					return true;
				}
				bx -= 2;
			}
			if (r.kind() == 3 && Render.inside(mx, my, x, y, LIST_W - 4, ROW - 2)) {
				click();
				selectedFriend = r.id();
				message = "";
				chatScroll = 0;
				chatField.visible = true;
				setFocused(chatField);
				chatField.setFocused(true);
				return true;
			}
			if (r.kind() == 11 && Render.inside(mx, my, x, y, LIST_W - 4, ROW - 2)) {
				click();
				selectedGroup = r.id();
				pickingInviteFriend = false;
				message = "";
				chatScroll = 0;
				chatField.visible = true;
				setFocused(chatField);
				chatField.setFocused(true);
				return true;
			}
		}

		// Chat panel actions
		int cx = chatX(), cy = contentY(), cw = chatW(), ch = contentH();
		if (hasActiveChat()) {
			if (Render.inside(mx, my, cx + cw - 56, cy + ch - 18, 52, 16)) {
				click();
				sendChat();
				return true;
			}
		}

		if (mode == 0 && selectedFriend != null) {
			int bx = cx + cw - 4;
			boolean onServer = Friends.isOnline(selectedFriend);
			for (String b : friendChatButtons(onServer)) {
				int bw = textRenderer.getWidth(b) + 10;
				bx -= bw;
				if (Render.inside(mx, my, bx, cy + 5, bw, 15)) {
					click();
					if (b.equals(L.t("Удалить"))) {
						Friends.remove(selectedFriend);
						selectedFriend = null;
					} else {
						client.setScreen(new BattleshipScreen(this, BattleNet.invite(selectedFriend)));
					}
					return true;
				}
				bx -= 3;
			}
		} else if (mode == 1 && selectedGroup != null) {
			Friends.GroupChat g = Friends.group(selectedGroup);
			if (g != null) {
				int bx = cx + cw - 4;
				for (String b : groupChatButtons()) {
					int bw = textRenderer.getWidth(b) + 10;
					bx -= bw;
					if (Render.inside(mx, my, bx, cy + 5, bw, 15)) {
						click();
						if (b.equals(L.t("Выйти"))) {
							Friends.leaveGroup(g.code);
							selectedGroup = null;
							pickingInviteFriend = false;
						} else if (b.equals(L.t("+ Друга"))) {
							pickingInviteFriend = !pickingInviteFriend;
						} else {
							if (client != null) client.keyboard.setClipboard(g.code);
							message = L.t("Код скопирован: ") + g.code;
							messageColor = 0xFF5BE37D;
						}
						return true;
					}
					bx -= 3;
				}
				if (pickingInviteFriend) {
					int top = cy + 31;
					int ix = cx + 68;
					for (String f : Friends.all()) {
						int fw = textRenderer.getWidth(f) + 10;
						if (ix + fw > cx + cw - 8) break;
						if (Render.inside(mx, my, ix, top + 4, fw, 14)) {
							click();
							Friends.inviteFriendToGroup(f, g.code);
							pickingInviteFriend = false;
							message = L.t("Приглашение отправлено: ") + f;
							messageColor = 0xFF5BE37D;
							return true;
						}
						ix += fw + 3;
					}
				}
			}
		}
		return false;
	}

	private void rowAction(Row r, String button) {
		switch (r.kind()) {
			case 0 -> {
				if (button.equals("✓")) Friends.accept(r.id());
				else Friends.decline(r.id());
			}
			case 1 -> {
				if (button.equals("✗")) Friends.invites().remove(r.id());
				else client.setScreen(new BattleshipScreen(this, BattleNet.join(r.id())));
			}
			case 2 -> Friends.cancel(r.id());
			case 10 -> {
				if (button.equals("✗")) {
					Friends.declineGroupInvite(r.id());
				} else {
					String name = Friends.groupInvites().stream()
						.filter(gi -> gi.code().equals(r.id()))
						.map(Friends.GroupInvite::name).findFirst().orElse(r.id());
					Friends.GroupChat g = Friends.joinGroupByCode(r.id(), name);
					if (g != null) selectedGroup = g.code;
				}
			}
		}
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double h, double v) {
		if (mouseX >= chatX()) {
			chatScroll = Math.max(0, chatScroll + (int) (v * 18));
		} else {
			int max = Math.max(0, rows.size() * ROW - (contentH() - 68));
			scroll = Math.max(0, Math.min(max, scroll - (int) (v * 18)));
		}
		return true;
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		boolean enter = input.key() == GLFW.GLFW_KEY_ENTER || input.key() == GLFW.GLFW_KEY_KP_ENTER;
		if (enter && nameField.isFocused()) {
			if (mode == 0) sendRequest();
			else if (nameField.getText().trim().toUpperCase().startsWith("SF-")) joinGroup();
			else createGroup();
			return true;
		}
		if (enter && chatField.isFocused()) {
			sendChat();
			return true;
		}
		return super.keyPressed(input);
	}
}
