package io.github.auuruum.stresspreview.client;

import net.minecraftforge.common.ForgeConfigSpec;

public final class ClientConfig {
    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();

    public static final ForgeConfigSpec.BooleanValue ENABLED = BUILDER
        .comment("Show the forecast while holding a mechanism.")
        .define("enabled", true);
    public static final ForgeConfigSpec.BooleanValue REQUIRE_GOGGLES = BUILDER
        .comment("Only show the forecast while wearing Engineer's Goggles.")
        .define("requireGoggles", true);

    static final ForgeConfigSpec SPEC = BUILDER.build();

    private ClientConfig() {}
}
