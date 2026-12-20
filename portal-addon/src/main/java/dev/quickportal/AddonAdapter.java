package dev.quickportal;

import net.fabricmc.loader.api.*;

public final class AddonAdapter implements LanguageAdapter {
    static String variant() {
        String game=FabricLoader.getInstance().getModContainer("minecraft").orElseThrow().getMetadata().getVersion().getFriendlyString();
        return switch(game) {
            case "1.21.11" -> "legacy.";
            default -> game.startsWith("26.3")?"v263.":game.startsWith("26.2")?"v262.":"";
        };
    }

    @Override public <T> T create(ModContainer mod,String name,Class<T> type) throws LanguageAdapterException {
        return LanguageAdapter.getDefault().create(mod,"dev.quickportal."+variant()+name,type);
    }
}
