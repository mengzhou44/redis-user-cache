# redis-user-cache

A demo project for learning Redis cache-aside pattern with Spring Boot and PostgreSQL.
Simulates 1000 requests/second (80% reads, 20% writes) against 100 seeded users to demonstrate cache hit/miss behaviour and performance gains.

## Architecture

```
UserSimulator (1000 req/s)
        │
        ├── 80% reads ──▶ UserService.getUser()
        │                       │
        │                  check Redis
        │                  hit? ──▶ return from cache
        │                  miss? ──▶ fetch Postgres ──▶ write to cache (TTL 3s) ──▶ return
        │
        └── 20% writes ▶ UserService.updateUser()
                                │
                           update Postgres
                                │
                           delete from cache (invalidate)
```

## Infrastructure (docker-compose.yml)

| Service    | Image        | Port | Notes                        |
|------------|--------------|------|------------------------------|
| postgres   | postgres:15  | 5432 | Stores users table           |
| redis      | redis:7      | 6379 | Cache layer, TTL 3s per key  |

## Spring Boot app

- **Port:** 8080
- **Java:** 17, Spring Boot 3.2.0
- **Build:** `mvn spring-boot:run`

## Package structure

| Class | Purpose |
|---|---|
| `User` | JPA entity — `id`, `name`, `email`, `age`, `createdAt` |
| `UserRepository` | JPA repo (Postgres) |
| `UserService` | CRUD + cache-aside logic using `RedisTemplate`; tracks hit/miss counters |
| `UserController` | REST API (see endpoints below) |
| `UserSimulator` | Seeds 100 users on startup; fires 1000 req/s (80% read, 20% write) |
| `RedisConfig` | Configures `RedisTemplate` with Jackson JSON serializer + JavaTimeModule |

## Cache-aside pattern

**Read:**
1. Check Redis with key `user:{id}`
2. Hit → return cached `User` (no DB call)
3. Miss → fetch from Postgres → write to Redis with TTL 3s → return

**Write (update/delete):**
1. Update/delete in Postgres
2. Delete key `user:{id}` from Redis (invalidate)
3. Next read repopulates cache from DB

**Why delete on write (not update)?**
Deleting is safer — if the DB write succeeds but the cache update fails, deleting ensures the next read gets fresh data rather than stale data.

## REST endpoints

| Method   | Path                  | Description                          |
|----------|-----------------------|--------------------------------------|
| `POST`   | `/api/users`          | Create a user                        |
| `GET`    | `/api/users/{id}`     | Fetch user — hits cache or Postgres  |
| `PUT`    | `/api/users/{id}`     | Update user — invalidates cache      |
| `DELETE` | `/api/users/{id}`     | Delete user — removes from cache     |
| `GET`    | `/api/users/cache/stats` | Cache hit/miss counts and hit rate |

## Cache stats endpoint

```bash
curl http://localhost:8080/api/users/cache/stats
# {"hits":8234,"misses":412,"total":8646,"hitRate":0.952}
```

A high hit rate (~0.9+) means Redis is absorbing most reads. Every cache miss is a Postgres round trip.

## Schema management (Flyway)

| File | Change |
|---|---|
| `V1__create_users_table.sql` | Creates `users` table with `id`, `name`, `email`, `age`, `created_at` |

## Running locally

### 1. Start infrastructure

```bash
docker-compose up -d
```

### 2. Start the app

```bash
mvn spring-boot:run
```

Flyway migrates the schema, then `UserSimulator` seeds 100 users and begins firing 1000 req/s automatically.

### 3. Watch cache stats

```bash
watch -n 1 curl -s http://localhost:8080/api/users/cache/stats
```

### 4. Inspect Redis directly

```bash
docker exec -it <redis-container> redis-cli
keys user:*        # list cached user keys
ttl user:<id>      # check remaining TTL (0-3 seconds)
get user:<id>      # see the cached JSON
```

## Configuration

`src/main/resources/application.yml`:

```yaml
server.port: 8080
spring.datasource.url: jdbc:postgresql://localhost:5432/users_db
spring.data.redis.host: localhost
spring.data.redis.port: 6379
cache.ttl-seconds: 3
simulator.requests-per-second: 1000
simulator.read-ratio: 0.8
simulator.seed-users: 100
```

## Key learning points

- `RedisTemplate` vs `@Cacheable` — manual control shows exactly what happens at each step
- `Keyword` TTL — 3s is short enough to observe expiry bursts in DB hit rate
- `GenericJackson2JsonRedisSerializer` — stores type metadata in JSON so Redis can deserialize back to `User`
- `activateDefaultTyping` — required so Jackson knows to deserialize the cached JSON as `User`, not `LinkedHashMap`
