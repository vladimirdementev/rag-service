package ru.rag.quarkus.ingestion;

import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.EmbeddingStoreIngestor;
import io.agroal.api.AgroalDataSource;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;
import ru.rag.quarkus.config.RagConfig;

import java.io.IOException;
import java.sql.SQLException;
import java.util.List;

import static dev.langchain4j.data.document.splitter.DocumentSplitters.recursive;

/** Загружает страницы документации, режет на куски и сохраняет в базу для поиска. */
@ApplicationScoped
public class GuideIngestionService {

    private static final Logger LOG = Logger.getLogger(GuideIngestionService.class);

    @Inject
    EmbeddingStore<TextSegment> embeddingStore;

    @Inject
    AgroalDataSource dataSource;

    @Inject
    EmbeddingModel embeddingModel;

    @Inject
    GuideFetcher guideFetcher;

    @Inject
    RagConfig ragConfig;

    @ConfigProperty(name = "quarkus.langchain4j.pgvector.table")
    String pgVectorTable;

    @ConfigProperty(name = "quarkus.langchain4j.pgvector.dimension")
    int configuredEmbeddingDimension;

    public int ingestGuides() throws IOException {
        List<String> guideUrls = ragConfig.guides().urls();
        LOG.infof("Индексация %d страниц", guideUrls.size());

        checkEmbeddingDimension();

        List<Document> documents = guideFetcher.fetchGuides(guideUrls);
        dropIndexTable();

        EmbeddingStoreIngestor.builder()
                .embeddingStore(embeddingStore)
                .embeddingModel(embeddingModel)
                .documentSplitter(recursive(ragConfig.chunkSize(), ragConfig.chunkOverlap()))
                .build()
                .ingest(documents);

        LOG.info("Индексация завершена");
        return documents.size();
    }

    private void checkEmbeddingDimension() {
        int modelDimension = embeddingModel.dimension();
        if (modelDimension != configuredEmbeddingDimension) {
            throw new IllegalStateException(
                    "Модель для поиска возвращает " + modelDimension
                            + " чисел, а в application.properties указано " + configuredEmbeddingDimension
            );
        }
    }

    /** Удаляет таблицу перед полной переиндексацией. */
    private void dropIndexTable() {
        String sql = "DROP TABLE IF EXISTS " + pgVectorTable;

        try (var connection = dataSource.getConnection();
             var statement = connection.createStatement()) {
            statement.execute(sql);
            LOG.infof("Таблица %s удалена", pgVectorTable);
        } catch (SQLException e) {
            throw new IllegalStateException("Ошибка при очистке таблицы в базе: " + e.getMessage(), e);
        }
    }
}
