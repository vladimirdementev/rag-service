package ru.rag.quarkus.config;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

import java.util.List;

/** Настройки RAG из префикса rag.* в application.properties. */
@ConfigMapping(prefix = "rag")
public interface RagConfig {

    /** Сколько фрагментов документации брать в контекст. */
    @WithDefault("5")
    int maxResults();

    /** Минимальная «близость по смыслу» при поиске (от 0 до 1). */
    @WithDefault("0.6")
    double minScore();

    /** Размер одного куска текста при нарезке, символов. */
    @WithDefault("1000")
    int chunkSize();

    /** Сколько символов соседние куски перекрывают друг друга. */
    @WithDefault("50")
    int chunkOverlap();

    Guides guides();

    interface Guides {
        List<String> urls();

        /** Таймаут скачивания одной страницы документации, мс. */
        @WithDefault("120000")
        int fetchTimeoutMs();
    }
}
