package ru.rag.quarkus.api;

import io.smallrye.common.annotation.Blocking;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import ru.rag.quarkus.api.dto.IngestResponse;
import ru.rag.quarkus.api.dto.QueryRequest;
import ru.rag.quarkus.api.dto.QueryResponse;
import ru.rag.quarkus.ingestion.GuideIngestionService;
import ru.rag.quarkus.rag.RagIndexHealthService;
import ru.rag.quarkus.rag.RagQueryService;

import java.io.IOException;
import java.util.Map;

/** HTTP API сервиса: вопросы, health и переиндексация документации. */
@Path("/api")
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
public class RagApi {

    @Inject
    RagQueryService ragQueryService;

    @Inject
    RagIndexHealthService indexHealthService;

    @Inject
    GuideIngestionService ingestionService;

    @ConfigProperty(name = "quarkus.langchain4j.pgvector.table")
    String pgVectorTable;

    /**
     * Принимает вопрос пользователя, ищет подходящие фрагменты в проиндексированной
     * документации и возвращает ответ языковой модели вместе со ссылками на источники.
     * Поле {@code query} проверяется через {@code @Valid}: не пустое, от 3 до 2000 символов.
     */
    @POST
    @Path("/query")
    @Consumes(MediaType.APPLICATION_JSON)
    @Blocking
    public QueryResponse query(@Valid QueryRequest request) {
        return ragQueryService.query(request.query().trim());
    }

    /**
     * Проверка, что сервис жив, и сколько кусочков документации сейчас лежит в базе.
     * Если {@code indexedChunks} равен 0 — индексация ещё не прошла или упала с ошибкой.
     */
    @GET
    @Path("/health")
    @Blocking
    public Map<String, Object> health() {
        return indexHealthService.status();
    }

    /**
     * Заново скачивает страницы из {@code rag.guides.urls}, режет их на куски
     * и записывает в базу. Старые данные перед этим удаляются.
     */
    @POST
    @Path("/ingest")
    @Blocking
    public IngestResponse ingest() throws IOException {
        int guidesProcessed = ingestionService.ingestGuides();
        return new IngestResponse(
                "ok",
                guidesProcessed,
                pgVectorTable,
                "Готово"
        );
    }
}
