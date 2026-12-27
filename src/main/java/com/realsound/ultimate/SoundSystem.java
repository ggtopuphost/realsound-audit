package com.realsound.ultimate;

import java.util.*;

/** Persisted state of one sound system. Serialized as JSON. */
public final class SoundSystem {
    public enum Kind { LINE_ARRAY, SUBWOOFER, AMPLIFIER, MIXER, DJ_CONTROLLER, PAR_LIGHT }
    public static final class Equipment {
        public Kind kind; public double x, y, z; public float yaw; public String entity;
        public Equipment(Kind kind, double x, double y, double z, float yaw, String entity) { this.kind = kind; this.x = x; this.y = y; this.z = z; this.yaw = yaw; this.entity = entity; }
    }
    public String id, name, owner, world;
    public double x, y, z;
    public boolean ampOn = true, lights = false, muted = false;
    public double master = 0.8, gain = 1.0, sub = 0.6, crossfader = 0.0, temperature = 25;
    public int bpm = 120, color = 0x2288FF, pattern = 0;
    public Integer redstoneX, redstoneY, redstoneZ;
    public Set<String> djs = new HashSet<>();
    public List<Equipment> equipment = new ArrayList<>();
    public Deck deckA = new Deck(), deckB = new Deck();

    public SoundSystem() {}
    public SoundSystem(String id, String name, String owner, String world, double x, double y, double z) {
        this.id = id; this.name = name; this.owner = owner; this.world = world; this.x = x; this.y = y; this.z = z;
    }
    public long count(Kind k) { return equipment.stream().filter(e -> e.kind == k).count(); }
    public boolean mayControl(String uuid, boolean admin) { return admin || uuid.equals(owner) || djs.contains(uuid); }
    public void sanitize() {
        master = AudioMath.clamp(master, 0, 1); gain = AudioMath.clamp(gain, 0, 1.5); sub = AudioMath.clamp(sub, 0, 1);
        crossfader = AudioMath.clamp(crossfader, 0, 1); temperature = AudioMath.clamp(temperature, 25, 130);
        bpm = (int) AudioMath.clamp(bpm, 40, 220);
        if (equipment == null) equipment = new ArrayList<>(); if (djs == null) djs = new HashSet<>();
        if (deckA == null) deckA = new Deck(); if (deckB == null) deckB = new Deck();
    }
}
