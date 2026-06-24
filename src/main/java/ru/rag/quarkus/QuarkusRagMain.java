package ru.rag.quarkus;

import io.quarkus.runtime.Quarkus;
import io.quarkus.runtime.annotations.QuarkusMain;

/** Точка входа приложения. */
@QuarkusMain
public class QuarkusRagMain {

    public static void main(String... args) {
        Quarkus.run(args);
    }
}
