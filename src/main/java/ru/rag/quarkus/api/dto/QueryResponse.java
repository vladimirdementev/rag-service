package ru.rag.quarkus.api.dto;

import java.util.List;

public record QueryResponse(
        String answer,
        List<DocReference> sources
) {
}
