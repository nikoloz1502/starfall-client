package dev.starfall.core.util;

import java.util.ArrayDeque;
import java.util.Deque;

public final class ClickCounter {
	private static final Deque<Long> LEFT = new ArrayDeque<Long>();
	private static final Deque<Long> RIGHT = new ArrayDeque<Long>();

	private ClickCounter() {
	}

	public static void click(int button) {
		long now = System.currentTimeMillis();
		if (button == 0) LEFT.addLast(now);
		else if (button == 1) RIGHT.addLast(now);
	}

	public static int left() {
		return count(LEFT);
	}

	public static int right() {
		return count(RIGHT);
	}

	private static int count(Deque<Long> clicks) {
		long cutoff = System.currentTimeMillis() - 1000L;
		while (!clicks.isEmpty() && clicks.peekFirst() < cutoff) clicks.removeFirst();
		return clicks.size();
	}
}
