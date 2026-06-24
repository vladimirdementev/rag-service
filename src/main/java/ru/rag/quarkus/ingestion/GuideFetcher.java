package ru.rag.quarkus.ingestion;

import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.Metadata;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import ru.rag.quarkus.config.RagConfig;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Скачивает страницы quarkus.io/guides и извлекает из них текст. */
@ApplicationScoped
public class GuideFetcher {

    private static final Logger LOG = Logger.getLogger(GuideFetcher.class);
    private static final String USER_AGENT = "quarkus-rag-service/1.0";
    private static final int DEFAULT_FETCH_TIMEOUT_MS = 120_000;

    @Inject
    RagConfig ragConfig;

    public List<Document> fetchGuides(List<String> guideUrls) throws IOException {
        List<Document> documents = new ArrayList<>();
        for (String url : guideUrls) {
            documents.add(fetchGuide(url));
        }
        return documents;
    }

    public Document fetchGuide(String url) throws IOException {
        int timeoutMs = ragConfig != null
                ? ragConfig.guides().fetchTimeoutMs()
                : DEFAULT_FETCH_TIMEOUT_MS;
        LOG.infof("Загрузка страницы: %s (таймаут %d мс)", url, timeoutMs);

        try {
            var doc = Jsoup.connect(url)
                    .userAgent(USER_AGENT)
                    .timeout(timeoutMs)
                    .get();

            String title = doc.selectFirst("h1") != null
                    ? doc.selectFirst("h1").text()
                    : titleFromUrl(url);

            String content = extractText(doc);
            if (content.isBlank()) {
                throw new IOException("Пустой текст страницы: " + url);
            }

            LOG.infof("Страница загружена: %s (%d символов)", url, content.length());
            return Document.from(content, Metadata.from(Map.of(
                    "source_url", url,
                    "title", title
            )));
        } catch (IOException e) {
            throw new IOException("Не удалось скачать " + url + ": " + e.getMessage(), e);
        }
    }

    private String extractText(org.jsoup.nodes.Document html) {
        Element main = html.selectFirst("div.guides");
        if (main == null) {
            main = html.selectFirst("main");
        }
        if (main == null) {
            main = html.selectFirst("article");
        }
        if (main == null) {
            main = html.body();
        }

        main.select("script, style, nav, footer, .toolbar, .edit-this-page, .breadcrumbs").remove();

        StringBuilder text = new StringBuilder();
        Elements blocks = main.select("h1, h2, h3, h4, h5, h6, p, li, pre, code, table");
        if (blocks.isEmpty()) {
            return main.text().trim();
        }

        for (Element node : blocks) {
            String value = node.text().trim();
            if (value.isEmpty()) {
                continue;
            }
            String tag = node.tagName();
            if (tag.startsWith("h")) {
                text.append("\n## ").append(value).append("\n\n");
            } else if ("pre".equals(tag) || "code".equals(tag)) {
                text.append("```\n").append(value).append("\n```\n\n");
            } else {
                text.append(value).append("\n\n");
            }
        }
        return text.toString().trim();
    }

    private String titleFromUrl(String url) {
        String path = URI.create(url).getPath();
        String slug = path.substring(path.lastIndexOf('/') + 1);
        return slug.replace('-', ' ');
    }
}
