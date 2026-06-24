package ru.rag.quarkus.api.dto;

/** Ссылка на страницу документации, из которой взят фрагмент для ответа. */
public record DocReference(
        String title,
        String url
) {
}
