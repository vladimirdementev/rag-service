package ru.rag.quarkus.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record QueryRequest(
        @NotBlank(message = "Поле query не должно быть пустым")
        @Size(min = 3, max = 2000, message = "Длина поля query должна быть от 3 до 2000 символов")
        String query
) {
}
