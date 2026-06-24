package ru.rag.quarkus.rag;

import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.rag.content.Content;
import dev.langchain4j.rag.content.retriever.EmbeddingStoreContentRetriever;
import dev.langchain4j.rag.query.Query;
import dev.langchain4j.store.embedding.EmbeddingStore;
import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import ru.rag.quarkus.config.RagConfig;

import java.util.List;

/** Ищет в базе фрагменты документации, близкие по смыслу к вопросу. */
@ApplicationScoped
public class QuarkusContentRetriever {

    @Inject
    EmbeddingStore<TextSegment> embeddingStore;

    @Inject
    EmbeddingModel embeddingModel;

    @Inject
    RagConfig ragConfig;

    private EmbeddingStoreContentRetriever contentRetriever;

    @PostConstruct
    void init() {
        contentRetriever = EmbeddingStoreContentRetriever.builder()
                .embeddingStore(embeddingStore)
                .embeddingModel(embeddingModel)
                .maxResults(ragConfig.maxResults())
                .minScore(ragConfig.minScore())
                .build();
    }

    public List<Content> retrieve(String queryText) {
        return contentRetriever.retrieve(Query.from(queryText));
    }
}
