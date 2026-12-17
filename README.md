# Koi-ller

A top-down Java Swing shooter: you play a koi fish fighting off cops. Pistol and shotgun cops
appear through whirlpools, and every fifth wave the Salmon enters under a spotlight, like in a western. The fish
has five hearts: a cop's bullet or touch takes one, the Salmon's bullets take two. Runs are saved to a
Spring Boot + PostgreSQL backend, which handles player accounts and an online leaderboard.

Java final project, CS6103.

## Repository layout

```
Project/            the game (Java Swing)
  src/main/         game source: Main, LoginScreen, GamePanel, PlayerInputAndMovement, Enemy, Bullet,
                    EnemyType and BulletType (all the tuning numbers), SpawnEffect, Music
  src/resources/    sprites, backgrounds and music, loaded from the classpath
backend/            the server (Spring Boot 4.2, Java 25, PostgreSQL)
  src/main/java/com/koiller/backend/
    entity/         JPA entities: Player, Run
    repository/     Spring Data repositories, including the top-10 query
    service/        business logic: accounts, saving runs
    controller/     REST endpoints
    dto/            request and response records
    config/         BCrypt password encoder
    exception/      turns errors into JSON responses
scripts/            test-api.sh (end-to-end API check), seed-demo.sh (demo data)
```

## Requirements

- Java 25 (JDK)
- PostgreSQL running locally on port 5432
- curl and jq, for the scripts only

Maven is not needed: the backend ships with the Maven wrapper (`./mvnw`).

## Running it

### 1. Database (once)

```bash
createdb koiller
```

The backend connects to `jdbc:postgresql://localhost:5432/koiller` as the current OS user
(see `backend/src/main/resources/application.properties`; if your PostgreSQL user has another
name or needs a password, set `spring.datasource.username` and `spring.datasource.password`
there). Tables are created automatically on first start.

### 2. Backend

```bash
cd backend
./mvnw spring-boot:run
```

It listens on http://localhost:8081.

### 3. Game

From the repository root:

```bash
javac -d out Project/src/main/*.java
java -cp out:Project/src main.Main
```

`Project/src` is on the classpath so the game can load its images and music from `/resources/`.

To start at a later wave, add its number: `java -cp out:Project/src main.Main 5` goes straight to
the Salmon.

The game opens on a login screen: log in or register there and the first wave starts. The backend has to
be running.

Controls: arrows or WASD to move, hold Space or the mouse button to shoot, M to turn the music
off and on, P to save a screenshot to the Desktop, Esc to quit. After a game over, click Play again or press Enter.

## API

All bodies are JSON. Errors come back as JSON too, with a `status`, a `detail` message and,
for invalid input, an `errors` map naming each bad field.

| Method | Path | Auth | Body | Success |
| --- | --- | --- | --- | --- |
| POST | `/api/auth/register` | none | `{"username", "password"}` | 201, `{"token", "username"}` |
| POST | `/api/auth/login` | none | `{"username", "password"}` | 200, `{"token", "username"}` |
| POST | `/api/runs` | `X-Auth-Token` header | `{"score", "waveReached", "durationSeconds"}` | 201 |
| GET | `/api/leaderboard` | none | | 200, top 10 `[{"username", "bestScore"}]` |

Rules: usernames are 3 to 20 characters, without quotes or backslashes, and unique (409 if
taken); passwords are at least 6 characters, at most 72 bytes (BCrypt's limit), and stored only as BCrypt hashes; a wrong username or password gives the same
401; run numbers cannot be negative (400). Saving a run and updating the player's best
score happen in one transaction, which locks the player's row so two runs saved at once can't
overwrite each other.

## Testing

With the backend running:

```bash
scripts/test-api.sh     # registers a fresh user and checks every endpoint and error case
scripts/seed-demo.sh    # adds 8 demo players with runs, then prints the leaderboard
scripts/reset-demo.sh   # deletes the tester... accounts test-api.sh made, then re-seeds
```

The demo players all use the password `demo-pass`.

Backend unit tests (need PostgreSQL running): `cd backend && ./mvnw test`.
