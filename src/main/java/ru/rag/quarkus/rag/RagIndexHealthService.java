package ru.rag.quarkus.rag;

import io.agroal.api.AgroalDataSource;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;
import ru.rag.quarkus.config.RagConfig;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

/** Формирует ответ для GET /api/health. */
@ApplicationScoped
public class RagIndexHealthService {

    private static final Logger LOG = Logger.getLogger(RagIndexHealthService.class);

    @Inject
    AgroalDataSource dataSource;

    @Inject
    RagConfig ragConfig;

    @ConfigProperty(name = "quarkus.langchain4j.pgvector.table")
    String pgVectorTable;

    public Map<String, Object> status() {
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("status", "UP");
        status.put("pgvectorTable", pgVectorTable);
        status.put("minScore", ragConfig.minScore());
        status.put("maxResults", ragConfig.maxResults());

        try {
            long indexedChunks = countIndexedChunks();
            status.put("indexedChunks", indexedChunks);
            if (indexedChunks == 0) {
                status.put("warning", "В базе нет данных — нужна индексация");
            }
        } catch (SQLException e) {
            LOG.warnf(e, "Не удалось прочитать таблицу %s", pgVectorTable);
            status.put("indexedChunks", -1);
            status.put("warning", "Ошибка чтения базы: " + e.getMessage());
        }

        return status;
    }

    private long countIndexedChunks() throws SQLException {
        String sql = "SELECT COUNT(*) FROM " + pgVectorTable;

        try (var connection = dataSource.getConnection();
             var statement = connection.createStatement();
             var resultSet = statement.executeQuery(sql)) {
            resultSet.next();
            return resultSet.getLong(1);
        } catch (SQLException e) {
            // 42P01 — таблица ещё не создана
            if ("42P01".equals(e.getSQLState())) {
                return 0;
            }
            throw e;
        }
    }
}
