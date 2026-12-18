<p align="center">
  <img src="docs/media/gameplay.gif" alt="The koi fights the Salmon boss and his swordfish bullets" width="720">
</p>

<h1 align="center">Koi-ller</h1>

<p align="center">
  A top-down shooter in Java Swing where you play a koi fish fighting off cops, with a Spring Boot + PostgreSQL backend for accounts and an online leaderboard.
</p>

<p align="center">
  <img alt="Java 25" src="https://img.shields.io/badge/Java-25-orange">
  <img alt="Spring Boot 4.2" src="https://img.shields.io/badge/Spring%20Boot-4.2-brightgreen">
  <img alt="PostgreSQL" src="https://img.shields.io/badge/PostgreSQL-blue">
  <img alt="Swing" src="https://img.shields.io/badge/UI-Swing-lightgrey">
</p>

## The game

You are a koi on a coral reef, and the cops want you gone. Pistol cops and shotgun cops swim in through
whirlpools and shoot lionfish and pufferfish at you. Clear the screen and the next wave brings one more cop.
Every fifth wave the screen goes dark, a spotlight comes on, and the Salmon makes his entrance like the
villain in a western. He has 25 hit points, a two-cop escort and swordfish bullets that take two of your
five hearts at once.

Every run is saved to the server when the game ends, and the game-over screen shows the top 10 players.

| | |
| --- | --- |
| ![Login screen](docs/media/login.jpg) | ![The Salmon's entrance](docs/media/salmon-entrance.jpg) |
| Log in or register inside the game window | Wave 5: the Salmon arrives under a spotlight |
| ![Boss fight](docs/media/boss-fight.jpg) | ![Game over and leaderboard](docs/media/leaderboard.jpg) |
| The boss fight | Game over: the run is saved and the top 10 load |

## What's inside

- **Game loop.** A Swing timer runs about 60 updates a second, with frame-time scaling so the game
  moves at the same speed on a slow frame.
- **Enemy decisions on a thread pool.** Every frame, each cop hands an immutable `Snapshot` (its position,
  its speed, the fish's position) to a fixed pool of 2 threads, which returns a `Move`. The game thread
  applies the move once the `Future` is done. The pool threads never touch shared game state, so the game
  needs no locks.
- **Data-driven tuning.** Every enemy and bullet number (health, speed, fire rate, spread, damage, score)
  lives in two enums, `EnemyType` and `BulletType`.
- **Backend.** A Spring Boot REST API with JPA entities, BCrypt-hashed passwords, token auth and a
  top-10 query. Saving a run and updating the player's best score happen in one transaction that locks
  the player's row, so two runs saved at the same moment can't overwrite each other.
- **No frozen window.** Saving the run and loading the leaderboard happen on the pool, off the Swing thread.
- **Music and sound.** A wave track and a boss track, with 0 to mute.

```mermaid
flowchart LR
    subgraph Game["Game (Java Swing)"]
        Loop["Game loop<br/>Swing timer, ~60 Hz"]
        Pool["Fixed thread pool<br/>2 threads"]
        Api["ApiClient<br/>java.net.http"]
        Loop -- "Snapshot" --> Pool
        Pool -- "Future&lt;Move&gt;" --> Loop
        Loop --> Api
    end
    subgraph Server["Backend (Spring Boot 4.2)"]
        Ctrl["REST controllers"]
        Svc["Services<br/>BCrypt, transactions"]
        Repo["Spring Data JPA"]
        Ctrl --> Svc --> Repo
    end
    DB[("PostgreSQL")]
    Api -- "JSON over HTTP<br/>X-Auth-Token" --> Ctrl
    Repo --> DB
```

## Why a thread pool, not one thread per enemy

The first idea was one thread per cop. I measured it before committing to it
([`bench/EnemyBench.java`](bench/EnemyBench.java), Java 25 on an 8-core Mac, each enemy deciding a move every 16 ms):

| Design | Enemies | JVM threads | Memory |
| --- | ---: | ---: | ---: |
| One thread per enemy | 1,000 | 1,006 | 155 MB |
| One thread per enemy | 5,000 | crashed at 4,069 | |
| Fixed pool of 8 threads | 5,000 | 14 | 62 MB |
| Fixed pool of 2 threads (the game's) | 5,000 | 8 | 56 MB |

macOS caps a process at 4,096 threads, so one thread per enemy can't scale. The pool kept every decision
on schedule at 5,000 enemies, with a flat thread count.

To rerun it: `javac -d /tmp/eb bench/EnemyBench.java && java -cp /tmp/eb EnemyBench pool 5000 2`
(modes: `thread`, `pool`, `virtual`).

## Controls

| Key | Action |
| --- | --- |
| Arrows or WASD | Move |
| Space or mouse button (hold) | Shoot |
| 0 | Music off and on |
| P | Save a screenshot to the Desktop |
| Esc | Quit |
| Enter | Play again after a game over |

## Repository layout

```
Project/            the game (Java Swing)
  src/main/         Main, LoginScreen, GamePanel (game loop), PlayerInputAndMovement, Enemy,
                    EnemyBrain + Snapshot + Move (the pool's work), Bullet, EnemyType and
                    BulletType (all the tuning numbers), SpawnEffect, Music, ApiClient, Leaderboard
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
scripts/            test-api.sh (end-to-end API check), seed-demo.sh and reset-demo.sh (demo data)
bench/              EnemyBench.java, the threading benchmark
docs/media/         README images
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

## Credits

Built by Simon Savine as the final project for Introduction to Java (CS-GY 6103) at NYU Tandon, fall 2026.

The characters were designed by my sister. The in-game sprites were generated from her designs with an
image model, and the music was generated for the game.

This repository started as a Python/pygame prototype in July 2026. That version lives on the
[`python-prototype`](../../tree/python-prototype) branch.
