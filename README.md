# Quarkus RAG Service

HTTP-сервис на Quarkus: принимает вопрос, ищет подходящие фрагменты в документации Quarkus и отвечает языковой моделью только по найденному тексту.

История переписки не хранится — каждый запрос обрабатывается отдельно.

## Как это работает

1. **Индексация** — сервис скачивает страницы документации, режет их на небольшие куски текста и сохраняет в PostgreSQL. К каждому куску привязан набор чисел, который отражает смысл текста (так база умеет искать «похожее по смыслу», а не только по точному совпадению слов). Запускается вручную через `POST /api/ingest`.

2. **Запрос** — вопрос пользователя тоже превращается в такой же набор чисел, в базе находятся несколько самых близких по смыслу кусков документации.

3. **Ответ** — найденный текст передаётся языковой модели вместе с вопросом. Модель формулирует ответ и возвращает ссылки на страницы-источники.

Если подходящих кусков нет — модель не вызывается, чтобы не выдумывать ответ.

Документация на **английском**, вопросы можно задавать **на русском**. Поиск идёт по смыслу текста, ответ модель формулирует на языке вопроса.

## Структура проекта

| Пакет | Что делает |
|-------|------------|
| `api` | HTTP API сервиса (`RagApi`) |
| `config` | настройки из `application.properties` |
| `ingestion` | скачивание страниц и загрузка их в базу |
| `rag` | поиск по базе и вызов модели для ответа |

## Что нужно для запуска

- Java 21
- Maven 3.9+
- Docker

## Запуск

### 1. База данных

```powershell
docker compose up -d
```

PostgreSQL с pgvector на порту **5433**. Таблицу с кусками документации создаёт приложение при первой индексации документации.

### 2. Сборка

```powershell
mvn package -DskipTests
```

### 3. Запуск сервиса

Все настройки — в `src/main/resources/application.properties`. Перед первым запуском подставьте свой ключ в `quarkus.langchain4j.openai.api-key`.

#### Cloud.ru (профиль по умолчанию)

```powershell
java -jar target/quarkus-app/quarkus-run.jar
```

#### LM Studio

В LM Studio включите OpenAI Compatible Server и загрузите две модели. Их имена и URL — в секции `%lm-studio` в `application.properties`.

```powershell
java "-Dquarkus.profile=lm-studio" -jar target/quarkus-app/quarkus-run.jar
```

> У разных моделей для поиска (embeddings) разная размерность вектора — например 1536 и 384. В базе для этого разные таблицы. Если сменили модель в `application.properties`, нужен новый `POST /api/ingest`.

### 4. Индексация и проверка

```powershell
curl -X POST http://localhost:8080/api/ingest

curl http://localhost:8080/api/health

curl -X POST http://localhost:8080/api/query `
  -H "Content-Type: application/json" `
  -d "{\"query\":\"Как создать REST endpoint в Quarkus?\"}"
```

## Эндпоинты

### `GET /api/health`

Статус сервиса и сколько кусков документации лежит в базе. Если там 0 — вызовите `POST /api/ingest`.

### `POST /api/query`

Тело запроса:

```json
{
  "query": "Что такое режим разработки в Quarkus?"
}
```

Ответ:

```json
{
  "answer": "...",
  "sources": [
    {
      "title": "Getting Started with Quarkus",
      "url": "https://quarkus.io/guides/getting-started"
    }
  ]
}
```

### `POST /api/ingest`

Повторная индексация документации.
## Какие страницы индексируются

По заданию взяты **три** страницы официальной документации Quarkus:

| Страница | Зачем выбрана |
|----------|---------------|
| [Getting Started](https://quarkus.io/guides/getting-started) | базовые команды, режим разработки, структура проекта |
| [REST](https://quarkus.io/guides/rest) | пример REST API на Quarkus |
| [Hibernate ORM](https://quarkus.io/guides/hibernate-orm) | работа с базой через JPA, настройка без `persistence.xml` |

Список задаётся в `application.properties` (`rag.guides.urls`), менять код для смены страниц не нужно.

## Что хотел бы доработать

Основное по заданию сделано. Ниже — примеры проблем, с которыми столкнулся на этих трёх страницах.

### Дубли в тексте после скачивания страницы

На странице код обычно лежит так: `<pre><code>...</code></pre>`. Парсер в `GuideFetcher` обходит и `<pre>`, и вложенный `<code>` **отдельно** — поэтому один пример попадает в текст дважды.

На [странице про REST](https://quarkus.io/guides/rest) в индексе может оказаться, например:

```text
## Creating a resource

```

```
@Path("/fruits")
public class FruitResource {
    @GET
    public List<Fruit> list() { ... }
}
```

```
@Path("/fruits")
public class FruitResource {
    @GET
    public List<Fruit> list() { ... }
}
```

Тот же `@Path` и тело класса — два раза подряд. Аналогично дублируется блок Maven-зависимости для `quarkus-rest`: сначала из `<pre>`, потом из `<code>` внутри него.

При поиске оба куска могут попасть в контекст — лишний шум, хотя смысл один и тот же. Хотел бы при парсинге пропускать `<code>`, если он уже внутри `<pre>`.

### Обрыв примеров при нарезке на куски

Сейчас текст режется на куски по **1000** символов. На [странице Getting Started](https://quarkus.io/guides/getting-started) один из кусков может обрываться **посередине** `pom.xml`:

```xml
<dependencyManagement>
    <dependencies>
        <dependency>
            <groupId>${quarkus.platform.group-id}</groupId>
            ...
            <scope>import</scope>
        </dependency>
    </dependencies>
<!-- здесь кусок обрывается, закрывающих тегов нет -->
```

На странице про REST многие куски заканчиваются на середине команды, аннотации или блока кода; на [Hibernate ORM](https://quarkus.io/guides/hibernate-orm) — похожая картина с обрывами внутри `pom.xml` и Java-классов с `@Entity`. Границы нарезки не всегда попадают между логическими блоками.

### Пустая база, если индексация упала

Перед записью таблица в PostgreSQL удаляется. Если индексация прервётся на середине, в `/api/health` будет 0 кусков до следующего успешного запуска — так было при первой отладке.

### Остальное

- **Описание API** — нет страницы с документацией эндпоинтов для проверки руками, добавил бы, например swagger.
- **Тесты** — сейчас только проверка поля `query`; полноценный сценарий с Docker и `/api/query` не покрыт.

## Настройки

Все значения задаются в `application.properties`:

| Свойство | Что задаёт |
|----------|------------|
| `quarkus.langchain4j.openai.api-key` | ключ API моделей |
| `quarkus.langchain4j.openai.base-url` | адрес API |
| `quarkus.langchain4j.openai.chat-model.model-name` | модель для ответов |
| `quarkus.langchain4j.openai.embedding-model.model-name` | модель для поиска |
| `quarkus.langchain4j.pgvector.dimension` | размер «отпечатка» текста (1536 или 384) |
| `quarkus.datasource.jdbc.url` | адрес PostgreSQL |
| `rag.max-results` | сколько кусков подставлять в ответ |
| `rag.min-score` | порог близости по смыслу (0–1) |
| `rag.guides.urls` | какие страницы индексировать |

Для LM Studio — секция `%lm-studio` в том же файле.

## Примеры запросов

Готовые HTTP-запросы — в файле `examples/requests.http` (можно запускать из IntelliJ IDEA).
