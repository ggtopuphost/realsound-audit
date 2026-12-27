package com.realsound.ultimate;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.zip.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

class CoreTest {
    static PackBuilder.Assets assets = p -> CoreTest.class.getClassLoader().getResourceAsStream(p);
    static Map<String, byte[]> unzip(byte[] z) throws IOException {
        Map<String, byte[]> m = new HashMap<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(z))) { for (ZipEntry e; (e = in.getNextEntry()) != null; ) m.put(e.getName(), in.readAllBytes()); }
        return m;
    }
    @Test void attenuationAndCrossfade() {
        assertEquals(1, AudioMath.attenuation(0, 40)); assertEquals(0.5, AudioMath.attenuation(20, 40)); assertEquals(0, AudioMath.attenuation(99, 40));
        assertEquals(1, AudioMath.directivity(1)); assertEquals(0.35, AudioMath.directivity(-1), 1e-9);
        double[] c = AudioMath.crossfade(0.5); assertEquals(1, c[0] * c[0] + c[1] * c[1], 1e-9);
        assertEquals(0, AudioMath.range(40, 0)); assertTrue(AudioMath.range(40, 4) > AudioMath.range(40, 1));
        assertEquals(0, AudioMath.clamp(Double.NaN, 0, 1));
    }
    @Test void amplifierHeatsAndCools() {
        double hot = 25; for (int i = 0; i < 600; i++) hot = AudioMath.temperature(hot, 1.5);
        assertTrue(hot >= AudioMath.TRIP_C);
        double moderate = 25; for (int i = 0; i < 600; i++) moderate = AudioMath.temperature(moderate, 0.7);
        assertTrue(moderate < AudioMath.TRIP_C);
        for (int i = 0; i < 600; i++) hot = AudioMath.temperature(hot, 0);
        assertTrue(hot < AudioMath.RESET_C);
    }
    @Test void deckQueue() {
        Deck d = new Deck(); d.play(); assertEquals(Deck.State.STOPPED, d.state);
        d.add("a"); d.add("b"); d.play(); assertTrue(d.skip(1, new Random())); assertEquals("b", d.current());
        assertFalse(d.skip(1, new Random())); assertEquals(Deck.State.STOPPED, d.state);
        d.repeat = true; assertTrue(d.skip(-1, new Random())); assertEquals("b", d.current());
        d.shuffle = true; assertTrue(d.skip(1, new Random())); assertEquals("a", d.current());
        d.clear(); for (int i = 0; i < Deck.MAX_QUEUE; i++) assertTrue(d.add("x")); assertFalse(d.add("x"));
    }
    @Test void permissionsAndIsolation() {
        SoundSystem a = new SoundSystem("1", "a", "owner", "w", 0, 0, 0), b = new SoundSystem("2", "b", "other", "w", 0, 0, 0);
        assertTrue(a.mayControl("owner", false)); assertFalse(a.mayControl("x", false)); assertTrue(a.mayControl("x", true));
        a.djs.add("x"); a.deckA.add("house");
        assertFalse(b.mayControl("x", false)); assertTrue(b.deckA.queue.isEmpty());
        a.equipment.add(new SoundSystem.Equipment(SoundSystem.Kind.SUBWOOFER, 0, 0, 0, 0, "e"));
        assertEquals(1, a.count(SoundSystem.Kind.SUBWOOFER)); assertEquals(0, b.count(SoundSystem.Kind.SUBWOOFER));
    }
    @Test void databaseRoundTripAndCorruptRow(@TempDir Path dir) throws Exception {
        Path db = dir.resolve("t.db");
        try (Store s = new Store(db)) {
            SoundSystem x = new SoundSystem("1", "club", "o", "world", 1, 2, 3); x.master = 0.3; x.deckA.add("dub"); x.deckA.play();
            s.save(x.id, s.json(x)); s.save("bad", "{not json");
        }
        try (Store s = new Store(db)) {
            List<String> corrupt = new ArrayList<>(); var all = s.load(corrupt);
            assertEquals(1, all.size()); assertEquals(List.of("bad"), corrupt);
            assertEquals(0.3, all.get(0).master); assertEquals("dub", all.get(0).deckA.current()); assertEquals(Deck.State.STOPPED, all.get(0).deckA.state);
            s.delete("1"); assertTrue(s.load(new ArrayList<>()).isEmpty());
        }
    }
    @Test void packIsCompleteAndDeterministic() throws Exception {
        byte[] z = PackBuilder.build(assets, Map.of());
        assertArrayEquals(z, PackBuilder.build(assets, Map.of()));
        var f = unzip(z);
        assertEquals(84, JsonParser.parseString(new String(f.get("pack.mcmeta"))).getAsJsonObject().getAsJsonObject("pack").get("min_format").getAsInt());
        var sounds = JsonParser.parseString(new String(f.get("assets/realsound/sounds.json"))).getAsJsonObject();
        assertEquals(6, sounds.size());
        for (String key : sounds.keySet()) {
            String name = sounds.getAsJsonObject(key).getAsJsonArray("sounds").get(0).getAsJsonObject().get("name").getAsString().substring("realsound:".length());
            assertTrue(Ogg.seconds(f.get("assets/realsound/sounds/" + name + ".ogg")) > 3.9, name);
        }
        for (String i : PackBuilder.ITEMS) {
            assertNotNull(f.get("assets/realsound/items/" + i + ".json"));
            var model = JsonParser.parseString(new String(f.get("assets/realsound/models/item/" + i + ".json"))).getAsJsonObject();
            String tex = model.getAsJsonObject("textures").get("t").getAsString().substring("realsound:".length());
            assertNotNull(f.get("assets/realsound/textures/" + tex + ".png"), tex);
        }
    }
    @Test void userLibraryRejectsInvalidFiles(@TempDir Path dir) throws Exception {
        try (InputStream in = assets.open("pack/sounds/dub_main.ogg")) { Files.write(dir.resolve("My Song.ogg"), in.readAllBytes()); }
        Files.writeString(dir.resolve("fake.ogg"), "not audio"); Files.writeString(dir.resolve("x.mp3"), "no");
        Map<String, Track> tracks = new HashMap<>();
        var found = PackBuilder.scan(dir, 1 << 20, tracks);
        assertEquals(Set.of("u_my_song"), found.keySet()); assertEquals(4.0, tracks.get("u_my_song").seconds(), 0.1);
        assertTrue(PackBuilder.scan(dir, 10, new HashMap<>()).isEmpty());
    }
    @Test void packServerServesOnlyThePack() throws Exception {
        byte[] data = {1, 2, 3};
        try (PackServer s = new PackServer(0, "/p.zip", data)) {
            HttpClient c = HttpClient.newHttpClient(); String base = "http://127.0.0.1:" + s.port();
            assertArrayEquals(data, c.send(HttpRequest.newBuilder(URI.create(base + "/p.zip")).build(), HttpResponse.BodyHandlers.ofByteArray()).body());
            assertEquals(404, c.send(HttpRequest.newBuilder(URI.create(base + "/config.yml")).build(), HttpResponse.BodyHandlers.discarding()).statusCode());
        }
    }
    @Test void rateLimit() {
        RateLimiter r = new RateLimiter(100); UUID u = UUID.randomUUID();
        assertTrue(r.tryAcquire(u, 0)); assertFalse(r.tryAcquire(u, 50)); assertTrue(r.tryAcquire(u, 100));
        r.forget(u); assertTrue(r.tryAcquire(u, 101));
    }
    static HttpServer mock(int status, String body, long delay) throws IOException {
        HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        s.createContext("/", x -> {
            try { Thread.sleep(delay); } catch (InterruptedException e) { return; }
            byte[] b = body.getBytes(); x.sendResponseHeaders(status, b.length); x.getResponseBody().write(b); x.close();
        });
        s.start(); return s;
    }
    static MusicSearch at(HttpServer s, long timeoutMs) {
        String u = "http://127.0.0.1:" + s.getAddress().getPort(); return new MusicSearch(u, u, u, Duration.ofMillis(timeoutMs));
    }
    @Test void youtubeParsingErrorsAndTimeout() throws Exception {
        HttpServer ok = mock(200, "{\"items\":[{\"id\":{\"videoId\":\"abc\"},\"snippet\":{\"title\":\"T\",\"channelTitle\":\"C\"}}]}", 0);
        assertEquals("https://www.youtube.com/watch?v=abc", at(ok, 2000).youtube("k", "q").join().get(0).url()); ok.stop(0);
        HttpServer denied = mock(403, "secret", 0);
        var e = assertThrows(Exception.class, () -> at(denied, 2000).youtube("KEY", "q").join());
        assertTrue(e.getMessage().contains("HTTP 403")); assertFalse(e.getMessage().contains("KEY")); denied.stop(0);
        HttpServer slow = mock(200, "{}", 1500);
        assertThrows(Exception.class, () -> at(slow, 200).youtube("k", "q").join()); slow.stop(0);
    }
    @Test void spotifyParsing() throws Exception {
        HttpServer s = mock(200, "{\"access_token\":\"t\",\"tracks\":{\"items\":[{\"name\":\"N\",\"artists\":[{\"name\":\"A\"}],\"external_urls\":{\"spotify\":\"https://open.spotify.com/track/1\"}}]}}", 0);
        assertEquals("A", at(s, 2000).spotify("i", "s", "q").join().get(0).by()); s.stop(0);
    }
}
