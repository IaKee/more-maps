package io.github.iakee.minimapmod.client.scales;

public final class ScalesModule {
	private ScalesModule() {
	}

	public static void initClient() {
		HiResClientStore.init();
	}
}
