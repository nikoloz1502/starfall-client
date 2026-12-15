package dev.starfall.client.mixin;

import dev.starfall.client.module.ModuleManager;
import net.minecraft.client.util.Window;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWVidMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Borderless fullscreen: F11 stretches an undecorated window over the monitor at its current resolution instead of
 * taking the display into exclusive mode. No video mode switch, so no black screen when entering, leaving or alt-tabbing
 * (this matters most with HDR, where every mode switch blanks the monitor).
 */
@Mixin(Window.class)
public abstract class WindowMixin {
	@Unique
	private boolean starfall$borderless;

	@Unique
	private static boolean starfall$wantBorderless() {
		if (GLFW.glfwGetPlatform() != GLFW.GLFW_PLATFORM_WIN32) return false;
		return ModuleManager.INTERFACE == null || ModuleManager.INTERFACE.borderlessFullscreen.on();
	}

	/** While borderless, vanilla must still see "was fullscreen", or it would save the full-screen size as the windowed size. */
	@WrapOperation(method = "updateWindowRegion", at = @At(value = "INVOKE", target = "Lorg/lwjgl/glfw/GLFW;glfwGetWindowMonitor(J)J", remap = false))
	private long starfall$monitor(long window, Operation<Long> original) {
		long monitor = original.call(window);
		return monitor == 0L && starfall$borderless ? 1L : monitor;
	}

	/** A game started in fullscreen opens as a normal window first; updateWindowRegion then makes it borderless. */
	@ModifyArg(method = "<init>", at = @At(value = "INVOKE", target = "Lorg/lwjgl/glfw/GLFW;glfwCreateWindow(IILjava/lang/CharSequence;JJ)J", remap = false), index = 3, require = 0)
	private long starfall$createWindowed(long monitor) {
		return starfall$wantBorderless() ? 0L : monitor;
	}

	@WrapOperation(method = "updateWindowRegion", at = @At(value = "INVOKE", target = "Lorg/lwjgl/glfw/GLFW;glfwSetWindowMonitor(JJIIIII)V", remap = false))
	private void starfall$setMonitor(long window, long monitor, int x, int y, int width, int height, int refresh, Operation<Void> original) {
		if (monitor != 0L && starfall$wantBorderless()) {
			GLFWVidMode mode = GLFW.glfwGetVideoMode(monitor); // the desktop mode, so nothing is switched
			if (mode != null) {
				int[] mx = new int[1], my = new int[1];
				GLFW.glfwGetMonitorPos(monitor, mx, my);
				GLFW.glfwSetWindowAttrib(window, GLFW.GLFW_DECORATED, GLFW.GLFW_FALSE);
				GLFW.glfwSetWindowMonitor(window, 0L, mx[0], my[0], mode.width(), mode.height(), GLFW.GLFW_DONT_CARE);
				starfall$borderless = true;
				return;
			}
		}
		if (starfall$borderless) {
			GLFW.glfwSetWindowAttrib(window, GLFW.GLFW_DECORATED, GLFW.GLFW_TRUE);
			starfall$borderless = false;
		}
		original.call(window, monitor, x, y, width, height, refresh);
	}
}
