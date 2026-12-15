package dev.starfall.client.skins;

/** Added to the biped render state: true when the wings drawn for it are skinned wings that should flap. */
public interface WingFlap {
	boolean starfall$flap();

	void starfall$setFlap(boolean flap);
}
