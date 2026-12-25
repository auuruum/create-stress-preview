package io.github.auuruum.stresspreview.client;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class ClientConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue ENABLED = BUILDER
        .comment("Show the forecast while holding a mechanism.")
        .define("enabled", true);
    public static final ModConfigSpec.BooleanValue REQUIRE_GOGGLES = BUILDER
        .comment("Only show the forecast while wearing Engineer's Goggles.")
        .define("requireGoggles", true);

    static final ModConfigSpec SPEC = BUILDER.build();

    private ClientConfig() {}
}
