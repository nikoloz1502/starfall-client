package dev.starfall.client.gui;

import dev.starfall.client.mixin.MultiplayerScreenAccessor;
import dev.starfall.client.util.L;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerServerListWidget;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.option.ServerList;
import net.minecraft.client.toast.SystemToast;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableTextContent;

import java.util.ArrayList;
import java.util.List;

/**
 * "Популярные" tab of the multiplayer screen: the vanilla screen (icons, MOTD, online, ping, join on double click)
 * over a list of popular servers that is never saved. Joining does not touch your own list; "В мои серверы" copies
 * the selected server into it.
 */
public class PopularServersScreen extends MultiplayerScreen {
	/** Name, address, languages ("ru,en"). Same list as the launcher's Servers tab. */
	public static final String[][] SERVERS = {
		{"FunTime", "play.funtime.su", "ru,en"}, {"ReallyWorld", "mc.reallyworld.ru", "ru"}, {"SpookyTime", "mc.spookytime.net", "ru"},
		{"HolyWorld", "mc.holyworld.ru", "ru"}, {"MineBlaze", "mc.mineblaze.ru", "ru"}, {"DexLand", "mc.dexland.org", "ru"},
		{"MasedWorld", "mc.masedworld.net", "ru"}, {"MineLand", "mc.mineland.net", "ru"}, {"AresMine", "mc.aresmine.ru", "ru"},
		{"SaturnX", "mc.saturn-x.space", "ru"}, {"TeslaCraft", "mc.teslacraft.ru", "ru"}, {"FP", "join.fpmc.pro", "ru"},
		{"MineLandy", "mc.minelandy.com", "ru"}, {"LuckyDayz", "mc.luckydayz.ru", "ru"}, {"SpotyMC", "mc.spotymc.ru", "ru"},
		{"Hypixel", "mc.hypixel.net", "en"}, {"Minemen Club", "minemen.club", "en"}, {"Minehut", "minehut.com", "en"},
		{"PikaNetwork", "play.pika-network.net", "en"}, {"Complex Gaming", "hub.mc-complex.com", "en"}, {"WildPrison", "play.wildprison.net", "en"},
		{"Minecadia", "play.minecadia.com", "en"}, {"AkumaMC", "play.akumamc.net", "en"}, {"Wynncraft", "play.wynncraft.com", "en"},
		{"ManaCube", "play.manacube.com", "en"}, {"2b2t", "2b2t.org", "en"}, {"CubeCraft", "play.cubecraft.net", "en"},
		{"Hoplite", "hoplite.gg", "en"}, {"JartexNetwork", "jartexnetwork.com", "en"}, {"OPBlocks", "play.opblocks.com", "en"},
		{"FadeCloud", "fadecloud.com", "en"}, {"BlocksMC", "blocksmc.com", "en"}, {"Cosmic Sky", "cosmicsky.com", "en"},
		{"MCC Island", "play.mccisland.net", "en"}, {"ExtremeCraft", "play.extremecraft.net", "en"}, {"Stray", "stray.gg", "en"},
		{"Purple Prison", "purpleprison.net", "en"}, {"Applemc", "play.applemc.fun", "en"}, {"Gamster", "gamster.org", "en"},
		{"Vortex Network", "play.vortexnetwork.net", "en"}, {"EarthMC", "org.earthmc.net", "en"}, {"Lifesteal SMP", "play.lifestealsmp.com", "en"},
		{"Lemon Cloud", "play.lemoncloud.net", "en"}, {"MineSuperior", "play.minesuperior.com", "en"}, {"PvP Legacy", "pvplegacy.net", "en"},
		{"Minewind", "minewind.com", "en"}, {"Lifesteal Network", "lifesteal.net", "en"}, {"InvadedLands", "play.invadedlands.net", "en"},
		{"SaicoPvP", "play.saicopvp.com", "en"}, {"Mineplex", "us.mineplex.com", "en"}, {"SkyBlock Network", "skyblock.net", "en"},
		{"Foxcraft", "play.foxcraft.net", "en"}, {"9b9t", "9b9t.com", "en"}, {"PvPWars", "play.pvpwars.net", "en"},
		{"Ghostly", "ghostly.live", "en"}, {"Origin Realms", "play.originrealms.com", "en"}, {"6b6t", "6b6t.org", "en"},
		{"Bedwars Practice", "bedwarspractice.club", "en"}, {"PvP Land", "pvp.land", "en"}, {"8b8t", "8b8t.me", "en"},
		{"Constantiam", "constantiam.net", "en"}, {"GrieferGames", "griefergames.net", "de"}, {"GommeHD", "gommehd.net", "de"},
		{"Cytooxien", "cytooxien.de", "de"}, {"Twerion", "mc.twerion.net", "de"}, {"Timolia", "timolia.de", "de"},
		{"Cubeside", "cubeside.de", "de"}, {"Universocraft", "mc.universocraft.com", "es"}, {"HylexMC", "mc.hylexmc.net", "es"},
		{"MineLatino", "play.minelatino.com", "es"}, {"LibreCraft", "mc.librecraft.com", "es"}, {"Craftlandia", "jogar.craftlandia.com.br", "pt"},
		{"Mush", "jogar.mush.com.br", "pt"}, {"BawMC", "bawmc.net", "pt"}, {"MundoMC", "mundomc.net", "pt"},
		{"BrasilCraft", "jogarbrasilcraft.com", "pt"}, {"Rapy.pl", "mc.rapy.pl", "pl"}, {"CraftCube", "craftcube.pl", "pl"},
		{"Mineplay", "mineplay.pl", "pl"}, {"Rinaorc", "mc.rinaorc.com", "fr"}, {"Minemalia", "play.minemalia.com", "fr"},
		{"ZenitMC", "oyna.zenitmc.com", "tr"}, {"MC4FUN", "mp.mc4fun.net", "tr"}, {"RebornCraft", "play.reborncraft.pw", "tr"},
		{"CraftLuna", "oyna.craftluna.com", "tr"}, {"projects.gg", "mc.projects.gg", "tr"}, {"Navelya", "play.navelya.net", "tr"},
		{"Provanas", "play.provanas.com", "tr"}, {"AtlantikMC", "oyna.atlantikmc.com", "tr"},
	};
	/** Server language filter, in picker order; "all" shows every server. Names are in their own language, like in the launcher. */
	private static final String[] LANGS = {"all", "ru", "en", "de", "es", "pt", "pl", "fr", "tr"};
	private static final String[] LANG_NAMES = {"Все", "Русские", "English", "Deutsch", "Español", "Português", "Polski", "Français", "Türkçe"};
	/** Chosen filter for this game session; null = pick from the interface language. */
	private static String lang;


	private ButtonWidget addMine;

	public PopularServersScreen(Screen parent) {
		super(parent);
	}

	/** A server list that lives only in memory: loading and saving do nothing. */
	private static final class PopularList extends ServerList {
		PopularList(MinecraftClient client, String lang) {
			super(client);
			for (String[] s : SERVERS)
				if (lang.equals("all") || ("," + s[2] + ",").contains("," + lang + ","))
					super.add(new ServerInfo(s[0], s[1], ServerInfo.ServerType.OTHER), false);
		}

		@Override
		public void loadFile() {
		}

		@Override
		public void saveFile() {
		}
	}

	private static String key(ButtonWidget b) {
		return b.getMessage().getContent() instanceof TranslatableTextContent t ? t.getKey() : "";
	}

	private static String currentLang() {
		if (lang == null) {
			String ui = L.code();
			lang = "all";
			for (String l : LANGS) if (l.equals(ui)) lang = ui;
		}
		return lang;
	}

	private static String langName(String l) {
		int i = java.util.Arrays.asList(LANGS).indexOf(l);
		return i <= 0 ? L.t("Все") : LANG_NAMES[i];
	}

	@Override
	protected void init() {
		super.init();
		ServerList list = new PopularList(client, currentLang());
		((MultiplayerScreenAccessor) this).starfall$setServerList(list);
		serverListWidget.setServers(list);

		// Add / Edit / Delete / Refresh would change this list: hide them, put "В мои серверы" and our refresh there
		ButtonWidget add = null, refresh = null;
		List<ButtonWidget> hide = new ArrayList<>();
		for (Element e : children()) {
			if (!(e instanceof ButtonWidget b)) continue;
			switch (key(b)) {
				case "selectServer.add" -> add = b;
				case "selectServer.refresh" -> refresh = b;
				case "selectServer.edit", "selectServer.delete" -> hide.add(b);
				default -> {
				}
			}
		}
		Screen parent = ((MultiplayerScreenAccessor) this).starfall$getParent();
		if (add != null) {
			add.visible = false;
			addMine = addDrawableChild(ButtonWidget.builder(Text.literal(L.t("В мои серверы")), b -> addSelected())
				.dimensions(add.getX(), add.getY(), add.getWidth(), add.getHeight()).build());
		}
		if (refresh != null) {
			refresh.visible = false;
			addDrawableChild(ButtonWidget.builder(refresh.getMessage(), b -> client.setScreen(new PopularServersScreen(parent)))
				.dimensions(refresh.getX(), refresh.getY(), refresh.getWidth(), refresh.getHeight()).build());
		}
		for (ButtonWidget b : hide) b.visible = false;
		// language filter in the place of the hidden Edit + Delete buttons
		MultiplayerScreenAccessor acc = (MultiplayerScreenAccessor) this;
		ButtonWidget edit = acc.starfall$getButtonEdit(), delete = acc.starfall$getButtonDelete();
		if (edit != null && delete != null) {
			int x1 = Math.min(edit.getX(), delete.getX()), x2 = Math.max(edit.getX() + edit.getWidth(), delete.getX() + delete.getWidth());
			addDrawableChild(ButtonWidget.builder(Text.literal(L.t("Язык") + ": " + langName(currentLang()) + " ▾"), b -> client.setScreen(new LanguagePicker(parent)))
				.dimensions(x1, edit.getY(), x2 - x1, edit.getHeight()).build());
		}
		updateButtonActivationStates();
	}

	@Override
	protected void updateButtonActivationStates() {
		super.updateButtonActivationStates();
		MultiplayerScreenAccessor acc = (MultiplayerScreenAccessor) this;
		if (acc.starfall$getButtonEdit() != null) acc.starfall$getButtonEdit().visible = false;
		if (acc.starfall$getButtonDelete() != null) acc.starfall$getButtonDelete().visible = false;
		if (addMine != null) addMine.active = serverListWidget != null && serverListWidget.getSelectedOrNull() instanceof MultiplayerServerListWidget.ServerEntry;
	}

	/**
	 * Picks the server language from a list. The choice opens a fresh Popular screen: re-initialising the old one
	 * kept its server entries and pings alive, and the rows were drawn on top of each other.
	 */
	private static final class LanguagePicker extends Screen {
		private final Screen parent;

		LanguagePicker(Screen parent) {
			super(Text.literal(L.t("Язык")));
			this.parent = parent;
		}

		@Override
		protected void init() {
			int w = 200, h = 20, gap = 4;
			int total = (LANGS.length + 1) * (h + gap);
			int y = Math.max(32, (height - total) / 2);
			String current = currentLang();
			for (int i = 0; i < LANGS.length; i++) {
				String code = LANGS[i];
				String label = (code.equals(current) ? "✔ " : "") + langName(code);
				ButtonWidget b = addDrawableChild(ButtonWidget.builder(Text.literal(label), btn -> {
					lang = code;
					client.setScreen(new PopularServersScreen(parent));
				}).dimensions((width - w) / 2, y, w, h).build());
				b.active = !code.equals(current);
				y += h + gap;
			}
			addDrawableChild(ButtonWidget.builder(Text.translatable("gui.back"), btn -> close())
				.dimensions((width - w) / 2, y + gap, w, h).build());
		}

		@Override
		public void render(net.minecraft.client.gui.DrawContext ctx, int mouseX, int mouseY, float delta) {
			super.render(ctx, mouseX, mouseY, delta);
			ctx.drawCenteredTextWithShadow(textRenderer, title, width / 2, Math.max(12, (height - (LANGS.length + 1) * 24) / 2 - 18), 0xFFFFFFFF);
		}

		@Override
		public void close() {
			client.setScreen(new PopularServersScreen(parent));
		}
	}

	private void addSelected() {
		if (!(serverListWidget.getSelectedOrNull() instanceof MultiplayerServerListWidget.ServerEntry entry)) return;
		ServerInfo s = entry.getServer();
		ServerList mine = new ServerList(client);
		mine.loadFile();
		boolean added;
		if (mine.tryUnhide(s.address) != null) added = true; // it was there hidden after a quick join
		else if (mine.get(s.address) != null) added = false;
		else {
			ServerInfo copy = new ServerInfo(s.name, s.address, ServerInfo.ServerType.OTHER);
			copy.setFavicon(s.getFavicon());
			mine.add(copy, false);
			added = true;
		}
		if (added) mine.saveFile();
		SystemToast.show(client.getToastManager(), SystemToast.Type.PERIODIC_NOTIFICATION, Text.literal(s.name),
			Text.literal(added ? L.t("Добавлен в «Мои серверы»") : L.t("Уже есть в «Мои серверы»")));
	}
}
