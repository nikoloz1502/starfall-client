package dev.starfall.client.skins;

import dev.starfall.client.module.ModuleManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.random.Random;

/**
 * Cosmetic particles of skins: a burst when you hit with a skinned weapon (a bigger one for a mace smash), a light aura
 * around skinned armor and a trail behind skinned wings. Client side only: nothing is sent to the server.
 */
public final class SkinEffects {
	private static final Random RNG = Random.create();
	private static int ticks;

	private SkinEffects() {
	}

	private record Look(ParticleEffect main, ParticleEffect dust) {
	}

	private static Look look(String skin) {
		String e = SkinData.EFFECTS.getOrDefault(skin, "STEEL");
		return switch (e) {
			case "STAR" -> new Look(ParticleTypes.END_ROD, new DustParticleEffect(0xB9A8FF, 0.8f));
			case "NEBULA" -> new Look(ParticleTypes.END_ROD, new DustParticleEffect(0xFF8AD8, 0.8f));
			case "NATURE" -> new Look(ParticleTypes.HAPPY_VILLAGER, new DustParticleEffect(0x5CFF9D, 0.8f));
			case "FIRE" -> new Look(ParticleTypes.FLAME, new DustParticleEffect(0xFF8A1F, 0.8f));
			case "LAVA" -> new Look(ParticleTypes.SMALL_FLAME, new DustParticleEffect(0xFF6A00, 0.9f));
			case "ICE" -> new Look(ParticleTypes.SNOWFLAKE, new DustParticleEffect(0xD6F4FF, 0.8f));
			case "SHADOW" -> new Look(ParticleTypes.SMOKE, new DustParticleEffect(0xB06AD8, 0.8f));
			case "VOID" -> new Look(ParticleTypes.REVERSE_PORTAL, new DustParticleEffect(0x6A2AB0, 0.9f));
			case "SUN" -> new Look(ParticleTypes.WAX_ON, new DustParticleEffect(0xFFD36B, 0.8f));
			case "STORM" -> new Look(ParticleTypes.ELECTRIC_SPARK, new DustParticleEffect(0x4FD2FF, 0.8f));
			case "BLOOD" -> new Look(ParticleTypes.CRIT, new DustParticleEffect(0xC42A2A, 1.0f));
			case "WATER" -> new Look(ParticleTypes.BUBBLE_POP, new DustParticleEffect(0x7FE6DC, 0.8f));
			default -> new Look(ParticleTypes.CRIT, new DustParticleEffect(0xD0D6DC, 0.7f));
		};
	}

	/** Called when you attack an entity. */
	public static void onAttack(Entity target) {
		MinecraftClient mc = MinecraftClient.getInstance();
		ClientPlayerEntity p = mc.player;
		ClientWorld w = mc.world;
		if (p == null || w == null || target == null || !ModuleManager.SKINS.hitEffects()) return;
		ItemStack hand = p.getMainHandStack();
		String skin = WeaponSkins.skinOf(hand);
		if (skin == null) return;
		Look l = look(skin);
		double x = target.getX(), y = target.getBodyY(0.55), z = target.getZ();
		for (int i = 0; i < 10; i++) {
			w.addParticleClient(i % 2 == 0 ? l.main : l.dust, x + (RNG.nextDouble() - 0.5) * 0.6, y + (RNG.nextDouble() - 0.5) * 0.8, z + (RNG.nextDouble() - 0.5) * 0.6,
				(RNG.nextDouble() - 0.5) * 0.25, RNG.nextDouble() * 0.15, (RNG.nextDouble() - 0.5) * 0.25);
		}
		if (hand.isOf(Items.MACE) && p.fallDistance > 1.5) {
			// a smash: a ring on the ground around the target
			double gy = target.getY() + 0.1;
			for (int i = 0; i < 28; i++) {
				double a = Math.PI * 2 * i / 28;
				w.addParticleClient(i % 2 == 0 ? l.main : l.dust, x + Math.cos(a) * 1.2, gy, z + Math.sin(a) * 1.2, Math.cos(a) * 0.18, 0.06, Math.sin(a) * 0.18);
			}
		}
	}

	/** Every tick: armor aura and wing trail. */
	public static void tick(MinecraftClient mc) {
		ClientPlayerEntity p = mc.player;
		ClientWorld w = mc.world;
		if (p == null || w == null || mc.isPaused() || !ModuleManager.SKINS.isEnabled()) return;
		ticks++;
		if (ModuleManager.SKINS.wingTrail() && p.isGliding()) {
			String s = WeaponSkins.skinOf(p.getEquippedStack(EquipmentSlot.CHEST));
			if (s != null && WeaponSkins.kindOf(p.getEquippedStack(EquipmentSlot.CHEST)) == WeaponSkins.Kind.ELYTRA) {
				Look l = look(s);
				var back = p.getRotationVector().multiply(-0.9);
				w.addParticleClient(ticks % 2 == 0 ? l.main : l.dust, p.getX() + back.x, p.getY() + 0.6 + back.y, p.getZ() + back.z, 0, 0, 0);
			}
		}
		if (!ModuleManager.SKINS.armorAura() || ticks % 4 != 0) return;
		String s = null;
		for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.CHEST, EquipmentSlot.HEAD, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
			ItemStack st = p.getEquippedStack(slot);
			if (WeaponSkins.kindOf(st) == WeaponSkins.Kind.ARMOR && (s = WeaponSkins.skinOf(st)) != null) break;
		}
		if (s == null) return;
		Look l = look(s);
		boolean first = mc.options.getPerspective().isFirstPerson();
		double a = RNG.nextDouble() * Math.PI * 2, r = first ? 0.7 : 0.45;
		double y = p.getY() + (first ? 0.05 + RNG.nextDouble() * 0.4 : 0.1 + RNG.nextDouble() * 1.7);
		w.addParticleClient(RNG.nextInt(3) == 0 ? l.main : l.dust, p.getX() + Math.cos(a) * r, y, p.getZ() + Math.sin(a) * r, 0, 0.015, 0);
	}
}
