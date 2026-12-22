package dev.bqm.api;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/** Client display SPI. Providers return localized text and never grant progress. */
public final class ResearchHints {

    public interface Provider {

        String describe(UUID questId, String researchId, UUID viewer);
    }

    private static final List<Provider> PROVIDERS = new CopyOnWriteArrayList<>();

    private ResearchHints() {}

    public static void register(Provider provider) {
        PROVIDERS.add(Objects.requireNonNull(provider));
    }

    public static String describe(UUID quest, String research, UUID viewer) {
        for (Provider provider : PROVIDERS) {
            String label = provider.describe(quest, research, viewer);
            if (label != null && !label.trim()
                .isEmpty()) {
                return label;
            }
        }
        return research;
    }
}
