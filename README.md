# Personal Planning Agent

Backend-first personal planning and working memory app.

## Local Development

```sh
mvn test
```

## Docker Compose

```sh
cp .env.example .env
docker compose up --build
```

Change the default admin password before running this on a server.

- App and debug UI: http://localhost:8080
- API health: http://localhost:8080/api/health
- Actuator health: http://localhost:8080/actuator/health

## Embeddings

OpenAI embeddings are used by default. To use SiliconFlow for embeddings while keeping OpenAI for chat extraction, set:

```env
APP_EMBEDDING_PROVIDER=siliconflow
APP_EMBEDDING_MODEL=Qwen/Qwen3-Embedding-8B
APP_EMBEDDING_DIMENSIONS=1536
SILICONFLOW_API_KEY=your-siliconflow-api-key
SILICONFLOW_BASE_URL=https://api.siliconflow.cn
SILICONFLOW_EMBEDDING_MODEL=Qwen/Qwen3-Embedding-8B
```
