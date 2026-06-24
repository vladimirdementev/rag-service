package ru.rag.quarkus.api;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import ru.rag.quarkus.api.dto.QueryRequest;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QueryRequestValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setUp() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @Test
    void validQueryShouldPassValidation() {
        Set<ConstraintViolation<QueryRequest>> violations =
                validator.validate(new QueryRequest("Как создать REST endpoint в Quarkus?"));
        assertTrue(violations.isEmpty());
    }

    @Test
    void blankQueryShouldFailValidation() {
        Set<ConstraintViolation<QueryRequest>> violations =
                validator.validate(new QueryRequest(""));
        assertFalse(violations.isEmpty());
    }

    @Test
    void shortQueryShouldFailValidation() {
        Set<ConstraintViolation<QueryRequest>> violations =
                validator.validate(new QueryRequest("ab"));
        assertFalse(violations.isEmpty());
    }
}
