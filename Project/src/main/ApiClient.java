package main;

import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.io.IOException;

public class ApiClient {
    static final String BASE = "http://localhost:8081";
    HttpClient http = HttpClient.newHttpClient();
    String token = null;

    /** Sends JSON to the server and returns its answer. Adds the login token once we have one. */
    HttpResponse<String> post(String path, String json) throws IOException, InterruptedException {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(BASE + path))
                .timeout(Duration.ofSeconds(5))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json));

        if (token != null) { builder.header("X-AUTH-TOKEN", token); }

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
        String json = "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
        HttpResponse<String> answer = post("/api/auth/login", json);
        if (answer.statusCode() != 200) { return false; }
        token = answer.body().split("\"")[3]; // {"token":"abc"...} cut at each quote: piece 3 is the token
        return true;
    }

    /** Creates an account and keeps its token. Returns false if the server refuses, e.g. name taken. */
    boolean register(String username, String password) throws IOException, InterruptedException {
        String json = "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
        HttpResponse<String> answer = post("/api/auth/register", json);
        if (answer.statusCode() != 201) { return false; }
        token = answer.body().split("\"")[3];
        return true;
    }

    /** Saves a finished run for the logged-in player. Returns false if the server refuses it. */
    boolean submitRun(int score, int wave, int seconds) throws IOException, InterruptedException {
        String json = "{\"score\":" + score + ",\"waveReached\":" + wave + ",\"durationSeconds\":" + seconds + "}";
        HttpResponse<String> answer = post("/api/runs", json);
        return answer.statusCode() == 201;
    }
}
