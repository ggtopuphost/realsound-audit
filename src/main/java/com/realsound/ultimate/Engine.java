package com.realsound.ultimate;

import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/** Once-per-5-ticks playback, amplifier simulation and lighting. Main thread only. */
final class Engine implements Runnable {
    private final RealSoundPlugin plugin;
    private final Random random = new Random();
    /** player -> system -> sound keys currently started */
    private final Map<UUID, Map<String, Set<String>>> playing = new HashMap<>();
    private long tick;
    Engine(RealSoundPlugin plugin) { this.plugin = plugin; }

    @Override public void run() {
        tick += 5;
        for (SoundSystem s : plugin.systems.values()) {
            World w = Bukkit.getWorld(s.world);
            if (w == null || !w.isChunkLoaded((int) Math.floor(s.x) >> 4, (int) Math.floor(s.z) >> 4)) continue;
            deck(s, s.deckA, 0, w); deck(s, s.deckB, 1, w);
            if (tick % 20 == 0) heat(s);
            if (s.lights && s.count(SoundSystem.Kind.PAR_LIGHT) > 0) lights(s, w);
        }
    }
    private void heat(SoundSystem s) {
        boolean active = s.ampOn && (s.deckA.state == Deck.State.PLAYING || s.deckB.state == Deck.State.PLAYING);
        double load = active ? s.master * s.gain * (1 + 0.3 * s.sub) / 1.3 : 0;
        s.temperature = AudioMath.temperature(s.temperature, load);
        if (s.ampOn && s.temperature >= AudioMath.TRIP_C) { s.ampOn = false; stop(s); plugin.notifyOwner(s, "Amplifier thermal protection tripped. Lower gain and let it cool."); }
    }
    private void deck(SoundSystem s, Deck d, int n, World w) {
        if (d.state != Deck.State.PLAYING || !s.ampOn || System.currentTimeMillis() < d.nextAt) return;
        Track t = plugin.tracks.get(d.current());
        if (t == null || s.count(SoundSystem.Kind.LINE_ARRAY) == 0) { d.stop(); return; }
        if (d.nextAt != 0 && ++d.loopsDone >= t.loops()) {
            if (!d.skip(1, random)) return;
            t = plugin.tracks.get(d.current()); if (t == null) { d.stop(); return; }
        }
        d.nextAt = System.currentTimeMillis() + (long) (t.seconds() * 1000 / d.pitch);
        if (s.muted) return;
        double deckGain = AudioMath.crossfade(s.crossfader)[n];
        for (Player p : w.getPlayers()) {
            play(p, s, t, "main", SoundSystem.Kind.LINE_ARRAY, deckGain, (float) d.pitch);
            if (t.hasSub()) play(p, s, t, "sub", SoundSystem.Kind.SUBWOOFER, deckGain * s.sub, (float) d.pitch);
        }
    }
    private void play(Player p, SoundSystem s, Track t, String layer, SoundSystem.Kind kind, double level, float pitch) {
        if (!plugin.hasPack(p)) return;
        double range = AudioMath.range(plugin.getConfig().getDouble("audio.range", 40), (int) s.count(kind));
        double best = 0; Vector toward = null; Vector eye = p.getEyeLocation().toVector();
        for (SoundSystem.Equipment e : s.equipment) {
            if (e.kind != kind) continue;
            Vector from = eye.clone().subtract(new Vector(e.x, e.y, e.z));
            double dist = from.length(), rad = Math.toRadians(e.yaw);
            double dot = dist < 0.01 ? 1 : (-Math.sin(rad) * from.getX() + Math.cos(rad) * from.getZ()) / dist;
            double g = AudioMath.attenuation(dist, range) * (kind == SoundSystem.Kind.SUBWOOFER ? 1 : AudioMath.directivity(dot));
            if (g > best) { best = g; toward = from.multiply(-1); }
        }
        float volume = (float) AudioMath.clamp(best * level * s.master * s.gain * plugin.userVolume(p), 0, 1);
        if (toward == null || volume < 0.02f) return;
        if (toward.lengthSquared() > 4) toward.normalize().multiply(2);
        String key = "realsound:track." + t.id() + "." + layer;
        p.playSound(p.getEyeLocation().add(toward), key, SoundCategory.RECORDS, volume, pitch);
        playing.computeIfAbsent(p.getUniqueId(), k -> new HashMap<>()).computeIfAbsent(s.id, k -> new HashSet<>()).add(key);
    }
    /** Stops what this system started. Two systems playing the same track near one player share a sound key. */
    void stop(SoundSystem s) {
        playing.forEach((id, map) -> {
            Set<String> keys = map.remove(s.id); Player p = Bukkit.getPlayer(id);
            if (keys != null && p != null) keys.forEach(k -> p.stopSound(k, SoundCategory.RECORDS));
        });
    }
    void forget(UUID id) { playing.remove(id); }

    private void lights(SoundSystem s, World w) {
        int period = Math.max(5, (int) (Math.round(1200.0 / s.bpm / 5) * 5));
        if (tick % period != 0) return;
        long beat = tick / period; int i = 0, budget = 32;
        for (SoundSystem.Equipment e : s.equipment) {
            if (e.kind != SoundSystem.Kind.PAR_LIGHT || budget-- <= 0) continue;
            int idx = i++;
            if (s.pattern == 1 && idx % 2 != beat % 2) continue;          // alternate
            Color c = s.pattern == 2 ? Color.fromRGB(java.awt.Color.HSBtoRGB(((beat + idx) % 12) / 12f, 1f, 1f) & 0xFFFFFF) : Color.fromRGB(s.color);
            Particle.DustOptions dust = new Particle.DustOptions(c, 1.6f);
            for (double h = 0.6; h < 4; h += 0.5) w.spawnParticle(Particle.DUST, e.x, e.y + h, e.z, 1, 0.05, 0, 0.05, 0, dust);
        }
    }
}
