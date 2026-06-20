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

- App and debug UI: http://localhost:8080
- API health: http://localhost:8080/api/health
- Actuator health: http://localhost:8080/actuator/health
