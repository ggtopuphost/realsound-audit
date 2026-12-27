package com.realsound.ultimate;

import com.google.gson.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/** Metadata search through the official APIs. Nothing is played or downloaded. */
public final class MusicSearch {
    public record Result(String title, String by, String url) {}
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NEVER).build();
    private final String youtubeBase, spotifyAuth, spotifyApi;
    private final Duration timeout;
    public MusicSearch() { this("https://www.googleapis.com", "https://accounts.spotify.com", "https://api.spotify.com", Duration.ofSeconds(8)); }
    MusicSearch(String yt, String auth, String api, Duration timeout) { youtubeBase = yt; spotifyAuth = auth; spotifyApi = api; this.timeout = timeout; }

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }
    private CompletableFuture<JsonObject> send(HttpRequest.Builder b) {
        return http.sendAsync(b.timeout(timeout).build(), HttpResponse.BodyHandlers.ofString()).thenApply(r -> {
            // The body and URL can hold credentials, so only the status is reported.
            if (r.statusCode() != 200) throw new IllegalStateException("HTTP " + r.statusCode());
            return JsonParser.parseString(r.body()).getAsJsonObject();
        });
    }
    public CompletableFuture<List<Result>> youtube(String key, String query) {
        URI u = URI.create(youtubeBase + "/youtube/v3/search?part=snippet&type=video&maxResults=5&q=" + enc(query));
        return send(HttpRequest.newBuilder(u).header("X-Goog-Api-Key", key)).thenApply(j -> {
            List<Result> out = new ArrayList<>();
            for (JsonElement e : j.getAsJsonArray("items")) {
                JsonObject o = e.getAsJsonObject(), s = o.getAsJsonObject("snippet");
                out.add(new Result(s.get("title").getAsString(), s.get("channelTitle").getAsString(),
                        "https://www.youtube.com/watch?v=" + enc(o.getAsJsonObject("id").get("videoId").getAsString())));
            }
            return out;
        });
    }
    public CompletableFuture<List<Result>> spotify(String id, String secret, String query) {
        String basic = Base64.getEncoder().encodeToString((id + ":" + secret).getBytes(StandardCharsets.UTF_8));
        var auth = HttpRequest.newBuilder(URI.create(spotifyAuth + "/api/token")).header("Authorization", "Basic " + basic)
                .header("Content-Type", "application/x-www-form-urlencoded").POST(HttpRequest.BodyPublishers.ofString("grant_type=client_credentials"));
        return send(auth).thenCompose(t -> send(HttpRequest.newBuilder(URI.create(spotifyApi + "/v1/search?type=track&limit=5&q=" + enc(query)))
                .header("Authorization", "Bearer " + t.get("access_token").getAsString()))).thenApply(j -> {
            List<Result> out = new ArrayList<>();
            for (JsonElement e : j.getAsJsonObject("tracks").getAsJsonArray("items")) {
                JsonObject o = e.getAsJsonObject();
                out.add(new Result(o.get("name").getAsString(), o.getAsJsonArray("artists").get(0).getAsJsonObject().get("name").getAsString(),
                        o.getAsJsonObject("external_urls").get("spotify").getAsString()));
            }
            return out;
        });
    }
}
