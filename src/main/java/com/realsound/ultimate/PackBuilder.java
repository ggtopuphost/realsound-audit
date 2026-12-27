package com.realsound.ultimate;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;

/** Builds a deterministic resource pack zip from bundled assets plus user OGG files. */
public final class PackBuilder {
    public static final int FORMAT = 84; // Minecraft 26.1 - 26.1.2
    public static final List<String> ITEMS = List.of("line_array", "subwoofer", "amplifier", "mixer", "dj_controller", "par_light");
    public static final Map<String, String> BUILTIN = Map.of("house", "Neon House (demo)", "breaks", "Night Breaks (demo)", "dub", "Deep Dub (demo)");

    public interface Assets { InputStream open(String path) throws IOException; }

    public static byte[] build(Assets assets, Map<String, byte[]> userOgg) throws IOException {
        TreeMap<String, byte[]> files = new TreeMap<>();
        JsonObject pack = new JsonObject();
        pack.addProperty("description", "REALSOUND Ultimate");
        pack.addProperty("min_format", FORMAT); pack.addProperty("max_format", FORMAT);
        JsonObject meta = new JsonObject(); meta.add("pack", pack);
        files.put("pack.mcmeta", utf(meta.toString()));
        String base = "assets/realsound/";
        for (String i : ITEMS) {
            files.put(base + "textures/block/" + i + ".png", read(assets, "pack/textures/" + i + ".png"));
            files.put(base + "models/item/" + i + ".json", read(assets, "pack/models/" + i + ".json"));
            files.put(base + "items/" + i + ".json", utf("{\"model\":{\"type\":\"minecraft:model\",\"model\":\"realsound:item/" + i + "\"}}"));
        }
        JsonObject sounds = new JsonObject();
        for (String t : BUILTIN.keySet()) for (String layer : List.of("main", "sub")) {
            files.put(base + "sounds/" + t + "_" + layer + ".ogg", read(assets, "pack/sounds/" + t + "_" + layer + ".ogg"));
            sound(sounds, "track." + t + "." + layer, t + "_" + layer, false);
        }
        for (var e : userOgg.entrySet()) {
            files.put(base + "sounds/user/" + e.getKey() + ".ogg", e.getValue());
            sound(sounds, "track." + e.getKey() + ".main", "user/" + e.getKey(), true);
        }
        files.put(base + "sounds.json", utf(sounds.toString()));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (var e : files.entrySet()) {
                ZipEntry z = new ZipEntry(e.getKey()); z.setTime(315532800000L);
                zip.putNextEntry(z); zip.write(e.getValue()); zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }
    private static void sound(JsonObject root, String key, String file, boolean stream) {
        JsonObject s = new JsonObject(); s.addProperty("name", "realsound:" + file); s.addProperty("stream", stream);
        JsonArray a = new JsonArray(); a.add(s); JsonObject o = new JsonObject(); o.add("sounds", a); root.add(key, o);
    }
    private static byte[] utf(String s) { return s.getBytes(StandardCharsets.UTF_8); }
    private static byte[] read(Assets a, String path) throws IOException {
        try (InputStream in = a.open(path)) { if (in == null) throw new IOException("Missing bundled asset " + path); return in.readAllBytes(); }
    }
    public static byte[] sha1(byte[] data) {
        try { return MessageDigest.getInstance("SHA-1").digest(data); } catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    /** Reads valid .ogg files from a folder, ignoring symlinks, oversized and non-Vorbis files. */
    public static Map<String, byte[]> scan(Path dir, long maxBytes, Map<String, Track> out) throws IOException {
        Map<String, byte[]> found = new TreeMap<>();
        if (!Files.isDirectory(dir)) return found;
        try (var list = Files.list(dir)) {
            for (Path p : list.sorted().toList()) {
                String n = p.getFileName().toString();
                if (!n.toLowerCase(Locale.ROOT).endsWith(".ogg") || !Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS) || Files.size(p) > maxBytes || found.size() >= 32) continue;
                byte[] d = Files.readAllBytes(p); double sec = Ogg.seconds(d);
                if (sec <= 0) continue;
                String title = n.substring(0, n.length() - 4);
                String id = "u_" + title.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
                found.put(id, d); out.put(id, new Track(id, title, sec, 1, false));
            }
        }
        return found;
    }
}
