package main;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/** Talks to the server over HTTP, with JSON. Every call waits for the answer, so never call it on the Swing thread. */
public class ApiClient {
    static final String BASE = "http://localhost:8081";
    final HttpClient http = HttpClient.newHttpClient();
    String token = null; // who is logged in; null until login or register works
    String username = null; // the same player's name, to find their row on the leaderboard

    /** Sends JSON to the server and returns its answer. Adds the login token once we have one. */
    HttpResponse<String> post(String path, String json) throws IOException, InterruptedException {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(BASE + path))
                .timeout(Duration.ofSeconds(5))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json));

        if (token != null) { builder.header("X-Auth-Token", token); }

        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    /** Asks the server for something without sending any data. */
    HttpResponse<String> get(String path) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(BASE + path))
                .timeout(Duration.ofSeconds(5))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    /** Logs in and keeps the token. Returns false if the username or password is wrong. */
    boolean login(String username, String password) throws IOException, InterruptedException {
        return authenticate("/api/auth/login", 200, username, password);
    }

    /** Creates an account and keeps its token. Returns false if the server refuses, e.g. name taken. */
    boolean register(String username, String password) throws IOException, InterruptedException {
        return authenticate("/api/auth/register", 201, username, password);
    }

    /** Sends a username and password, and keeps the token if the server answers with the success code. */
    private boolean authenticate(String path, int success, String username, String password)
            throws IOException, InterruptedException {
        String json = "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
        HttpResponse<String> answer = post(path, json);
        if (answer.statusCode() != success) { return false; }

        String[] pieces = answer.body().split("\""); // {"token":"abc"...} cut at each quote: piece 3 is the token
        if (pieces.length < 4) { throw new IOException("Not a Koi-ller server: no token in its answer"); }
        token = pieces[3];
        this.username = username;
        return true;
    }

    /** Saves a finished run for the logged-in player. Returns false if the server refuses it. */
    boolean submitRun(int score, int wave, int seconds) throws IOException, InterruptedException {
        String json = "{\"score\":" + score + ",\"waveReached\":" + wave + ",\"durationSeconds\":" + seconds + "}";
        HttpResponse<String> answer = post("/api/runs", json);
        return answer.statusCode() == 201;
    }
}
