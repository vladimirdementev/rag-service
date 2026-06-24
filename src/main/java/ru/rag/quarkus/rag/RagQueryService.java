package ru.rag.quarkus.rag;

import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.rag.content.Content;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;
import ru.rag.quarkus.api.dto.QueryResponse;
import ru.rag.quarkus.api.dto.DocReference;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Ищет подходящие фрагменты в базе и формирует ответ языковой моделью. */
@ApplicationScoped
public class RagQueryService {

    private static final Logger LOG = Logger.getLogger(RagQueryService.class);

    private static final String SYSTEM_PROMPT = """
            Отвечай только по переданному фрагменту документации Quarkus.
            Не используй сведения вне контекста.
            Если данных недостаточно, сообщи об этом.
            """;

    @Inject
    QuarkusContentRetriever contentRetriever;

    @Inject
    ChatModel chatModel;

    public QueryResponse query(String question) {
        List<Content> matches = contentRetriever.retrieve(question);
        LOG.infof("Найдено фрагментов: %d", matches.size());

        if (matches.isEmpty()) {
            return new QueryResponse(
                    "Подходящие фрагменты не найдены. Проверьте /api/health и переиндексируйте документацию.",
                    List.of()
            );
        }

        String context = matches.stream()
                .map(this::formatFragment)
                .collect(Collectors.joining("\n\n---\n\n"));

        String userPrompt = """
                Контекст из документации (у каждого фрагмента указана страница-источник):
                ---
                %s
                ---

                Вопрос: %s
                """.formatted(context, question);

        String answer = chatModel.chat(
                SystemMessage.from(SYSTEM_PROMPT),
                UserMessage.from(userPrompt)
        ).aiMessage().text();

        return new QueryResponse(answer, extractSources(matches));
    }

    private String formatFragment(Content content) {
        TextSegment segment = content.textSegment();
        String url = segment.metadata().getString("source_url");
        String title = segment.metadata().getString("title");

        String sourceLine = title != null && !title.isBlank() ? title : "Документация Quarkus";
        if (url != null && !url.isBlank()) {
            sourceLine += " — " + url;
        }

        return sourceLine + "\n" + segment.text();
    }

    /** Собирает уникальные ссылки на страницы-источники. */
    private List<DocReference> extractSources(List<Content> matches) {
        Map<String, DocReference> uniqueSources = new LinkedHashMap<>();
        for (Content content : matches) {
            TextSegment segment = content.textSegment();
            String url = segment.metadata().getString("source_url");
            String title = segment.metadata().getString("title");
            if (url != null && !uniqueSources.containsKey(url)) {
                uniqueSources.put(url, new DocReference(title != null ? title : url, url));
            }
        }
        return new ArrayList<>(uniqueSources.values());
    }
}
