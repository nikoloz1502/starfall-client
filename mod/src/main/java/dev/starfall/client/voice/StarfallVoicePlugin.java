package dev.starfall.client.voice;

import de.maxhenkel.voicechat.api.VoicechatClientApi;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.ClientReceiveSoundEvent;
import de.maxhenkel.voicechat.api.events.ClientSoundEvent;
import de.maxhenkel.voicechat.api.events.ClientVoicechatConnectionEvent;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import dev.starfall.client.StarfallClient;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.module.game.VoiceModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;

import java.util.UUID;

/**
 * Simple Voice Chat plugin (loaded by the voice chat mod through the "voicechat" entrypoint, only when it is installed).
 * Applies Starfall's microphone effects and incoming-voice filters, and reports who is talking.
 */
public class StarfallVoicePlugin implements VoicechatPlugin {
	private static volatile VoicechatClientApi api;
	private final VoiceEffects effects = new VoiceEffects();

	@Override
	public String getPluginId() {
		return "starfall";
	}

	@Override
	public void registerEvents(EventRegistration registration) {
		registration.registerEvent(ClientVoicechatConnectionEvent.class, e -> api = e.getVoicechat());
		registration.registerEvent(ClientSoundEvent.class, this::onMicrophone);
		registration.registerEvent(ClientReceiveSoundEvent.EntitySound.class, e -> onReceive(e, e.getEntityId(), e.isWhispering()));
		registration.registerEvent(ClientReceiveSoundEvent.LocationalSound.class, e -> onReceive(e, e.getId(), false));
		registration.registerEvent(ClientReceiveSoundEvent.StaticSound.class, e -> onReceive(e, e.getId(), false));

		VoiceState.micState = StarfallVoicePlugin::micState;
		VoiceState.openSettings = StarfallVoicePlugin::openVoiceSettings;
		StarfallClient.LOG.info("Starfall Voice connected to Simple Voice Chat");
	}

	private static VoiceState.Mic micState() {
		VoicechatClientApi a = api;
		if (a == null || a.isDisconnected()) return VoiceState.Mic.NOT_CONNECTED;
		if (a.isDisabled()) return VoiceState.Mic.DISABLED;
		if (a.isMuted()) return VoiceState.Mic.MUTED;
		if (System.currentTimeMillis() - VoiceState.ownLast < 250) return a.isWhispering() ? VoiceState.Mic.WHISPERING : VoiceState.Mic.TALKING;
		return VoiceState.Mic.SILENT;
	}

	private void onMicrophone(ClientSoundEvent e) {
		VoiceModule m = ModuleManager.VOICE;
		short[] pcm = e.getRawAudio();
		if (pcm == null) return;
		if (m.isEnabled()) {
			int effect = m.effect.get();
			float gain = m.micGain.getFloat() / 100f, gate = m.gate.getFloat() / 100f * 0.5f;
			if (effect != 0 || gain != 1f || gate > 0) {
				effects.process(pcm, effect, gain, gate);
				e.setRawAudio(pcm);
			}
		}
		float level = VoiceState.level(pcm);
		VoiceState.ownLevel = level;
		if (level > 0.01f) VoiceState.ownLast = System.currentTimeMillis();
	}

	private void onReceive(ClientReceiveSoundEvent e, UUID speaker, boolean whisper) {
		short[] pcm = e.getRawAudio();
		if (pcm == null) return;
		VoiceModule m = ModuleManager.VOICE;
		if (m.isEnabled() && m.friendsOnly.on() && speaker != null && !VoiceState.FRIEND_IDS.contains(speaker)) {
			e.setRawAudio(new short[pcm.length]); // silence everyone who is not your friend
			return;
		}
		if (m.isEnabled()) {
			float v = m.incoming.getFloat() / 100f;
			if (v != 1f) {
				for (int i = 0; i < pcm.length; i++) pcm[i] = (short) Math.max(-32768, Math.min(32767, Math.round(pcm[i] * v)));
				e.setRawAudio(pcm);
			}
		}
		if (speaker != null) VoiceState.TALKING.put(speaker, new VoiceState.Talk(System.currentTimeMillis(), VoiceState.level(pcm), whisper));
	}

	/** Opens Simple Voice Chat's own settings screen, if its class can be found. */
	private static void openVoiceSettings() {
		MinecraftClient mc = MinecraftClient.getInstance();
		try {
			Class<?> c = Class.forName("de.maxhenkel.voicechat.gui.VoiceChatSettingsScreen");
			Object screen;
			try {
				screen = c.getConstructor(Screen.class).newInstance(mc.currentScreen);
			} catch (NoSuchMethodException ex) {
				screen = c.getConstructor().newInstance();
			}
			Object s = screen;
			mc.execute(() -> mc.setScreen((Screen) s));
		} catch (Throwable t) {
			dev.starfall.client.social.Toasts.push(dev.starfall.client.util.L.t("Голосовой чат"),
				dev.starfall.client.util.L.t("Откройте настройки клавишей V (Simple Voice Chat)"));
		}
	}
}
