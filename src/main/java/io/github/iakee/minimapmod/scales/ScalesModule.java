package io.github.iakee.minimapmod.scales;

public final class ScalesModule {
	private ScalesModule() {
	}

	public static void init() {
		io.github.iakee.minimapmod.scales.hires.HiResSyncService.init();
	}
}
