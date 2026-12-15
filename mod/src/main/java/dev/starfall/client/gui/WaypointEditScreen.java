package dev.starfall.client.gui;

import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import dev.starfall.client.waypoints.Waypoints;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * New or edited waypoint: name and X Y Z (your position by default). "Вести сюда" puts the GPS there,
 * "Сохранить точку" keeps it in the list. Opened from the GPS button in chat, the module settings or the waypoint list.
 */
public class WaypointEditScreen extends StarfallWindow {
	@Nullable
	private final Waypoints.Waypoint editing;
	private TextFieldWidget name, x, y, z;
	private String error = "";

	public WaypointEditScreen(@Nullable Screen parent, @Nullable Waypoints.Waypoint editing) {
		super(parent, editing == null ? "Новая точка" : "Точка");
		this.editing = editing;
	}

	@Override
	protected int prefWidth() {
		return 320;
	}

	@Override
	protected int prefHeight() {
		return 196;
	}

	private TextFieldWidget field(String label, int fx, int fy, int w, int len, String value, boolean number) {
		Text caption = Text.literal(L.t(label));
		TextFieldWidget f = new TextFieldWidget(textRenderer, fx, fy, w, 18, caption);
		f.setPlaceholder(caption);
		f.setMaxLength(len);
		if (number) f.setTextPredicate(s -> s.matches("-?\\d{0,8}"));
		f.setText(value);
		return addDrawableChild(f);
	}

	@Override
	protected void initContent() {
		int cx = contentX(), w = contentW(), top = contentY() + 12;
		String n, vx, vy, vz;
		if (editing != null) {
			n = editing.name;
			vx = "" + editing.x;
			vy = "" + editing.y;
			vz = "" + editing.z;
		} else {
			n = name != null ? name.getText() : Waypoints.defaultName();
			var p = client.player;
			vx = p == null ? "0" : "" + p.getBlockX();
			vy = p == null ? "64" : "" + p.getBlockY();
			vz = p == null ? "0" : "" + p.getBlockZ();
		}
		name = field("Название", cx, top, w, 24, n, false);
		int fw = (w - 8) / 3;
		x = field("X", cx, top + 34, fw, 9, vx, true);
		y = field("Y", cx + fw + 4, top + 34, fw, 9, vy, true);
		z = field("Z", cx + 2 * (fw + 4), top + 34, fw, 9, vz, true);
		setInitialFocus(name);
	}

	private int buttonsY() {
		return contentY() + contentH() - 20;
	}

	@Override
	protected void renderContent(DrawContext ctx, int mx, int my, float delta, float a) {
		int cx = contentX(), w = contentW();
		ctx.drawText(textRenderer, L.t("Название"), cx + 1, contentY() + 2, Render.mulAlpha(Theme.SUBTEXT, a), false);
		ctx.drawText(textRenderer, L.t("Координаты (сейчас твои)"), cx + 1, contentY() + 36, Render.mulAlpha(Theme.SUBTEXT, a), false);
		if (!error.isEmpty()) ctx.drawText(textRenderer, error, cx + 1, contentY() + 78, Render.mulAlpha(0xFFFF5B6E, a), false);
		int by = buttonsY(), bw = (w - 8) / 3;
		Panels.labeledButton(ctx, textRenderer, L.t("Вести сюда (GPS)"), cx, by, bw, 18, mx, my, a);
		Panels.labeledButton(ctx, textRenderer, L.t("Сохранить точку"), cx + bw + 4, by, bw, 18, mx, my, a);
		Panels.labeledButton(ctx, textRenderer, L.t("Мои точки"), cx + 2 * (bw + 4), by, bw, 18, mx, my, a);
	}

	private boolean apply(boolean navigate) {
		int vx, vy, vz;
		try {
			vx = Integer.parseInt(x.getText());
			vy = Integer.parseInt(y.getText());
			vz = Integer.parseInt(z.getText());
		} catch (NumberFormatException e) {
			error = L.t("Впиши X, Y и Z числами");
			return false;
		}
		if (editing != null) {
			editing.name = name.getText().isBlank() ? editing.name : name.getText().strip();
			editing.x = vx;
			editing.y = vy;
			editing.z = vz;
			editing.temp = false;
			editing.visible = true;
			if (navigate) Waypoints.setGps(editing);
			else Waypoints.save();
		} else {
			Waypoints.add(name.getText(), vx, vy, vz, false, navigate);
		}
		return true;
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (super.mouseClicked(click, doubled)) return true;
		int cx = contentX(), by = buttonsY(), bw = (contentW() - 8) / 3;
		double mx = click.x(), my = click.y();
		if (Render.inside(mx, my, cx, by, bw, 18)) {
			click();
			if (apply(true)) client.setScreen(null);
			return true;
		}
		if (Render.inside(mx, my, cx + bw + 4, by, bw, 18)) {
			click();
			if (apply(false)) close();
			return true;
		}
		if (Render.inside(mx, my, cx + 2 * (bw + 4), by, bw, 18)) {
			click();
			client.setScreen(new WaypointListScreen(parent));
			return true;
		}
		return false;
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		if (input.key() == GLFW.GLFW_KEY_ENTER || input.key() == GLFW.GLFW_KEY_KP_ENTER) {
			if (apply(true)) client.setScreen(null);
			return true;
		}
		return super.keyPressed(input);
	}
}
