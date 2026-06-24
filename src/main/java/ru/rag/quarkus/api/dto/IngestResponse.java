package ru.rag.quarkus.api.dto;

public record IngestResponse(
        String status,
        int guidesProcessed,
        String pgvectorTable,
        String message
) {
}
