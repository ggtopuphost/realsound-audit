package com.realsound.ultimate;

import java.util.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;

final class Gui implements InventoryHolder {
    enum Page { MAIN, MIXER, DJ, LIBRARY, LIGHTS }
    private final RealSoundPlugin plugin;
    final String systemId; final Page page; final int offset;
    private Inventory inv;
    private final Map<Integer, Runnable> actions = new HashMap<>();
    private final Map<Integer, String> needs = new HashMap<>();
    private Gui(RealSoundPlugin plugin, String id, Page page, int offset) { this.plugin = plugin; this.systemId = id; this.page = page; this.offset = offset; }
    @Override public Inventory getInventory() { return inv; }

    static void open(RealSoundPlugin plugin, Player p, SoundSystem s, Page page, int offset) {
        Gui g = new Gui(plugin, s.id, page, offset);
        g.inv = Bukkit.createInventory(g, 54, Component.text("REALSOUND · " + s.name + " · " + page, NamedTextColor.DARK_AQUA));
        g.render(p, s); p.openInventory(g.inv);
    }
    void click(Player p, int slot) {
        SoundSystem s = plugin.systems.get(systemId);
        Runnable a = actions.get(slot);
        if (s == null) { p.closeInventory(); return; }
        if (a == null) return;
        String perm = needs.get(slot);
        if (perm != null && !plugin.allowed(p, s, perm)) { p.sendMessage(Component.text("No permission.", NamedTextColor.RED)); return; }
        a.run(); s.sanitize(); plugin.save(s);
        if (p.getOpenInventory().getTopInventory().getHolder() == this) { actions.clear(); needs.clear(); inv.clear(); render(p, s); }
    }
    private void button(int slot, Material m, String name, String perm, Runnable action, String... lore) {
        ItemStack item = new ItemStack(m); ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(name, NamedTextColor.AQUA).decoration(TextDecoration.ITALIC, false));
        meta.lore(Arrays.stream(lore).map(l -> (Component) Component.text(l, NamedTextColor.GRAY)).toList());
        item.setItemMeta(meta); inv.setItem(slot, item);
        if (action != null) actions.put(slot, action);
        if (perm != null) needs.put(slot, perm);
    }
    private void go(Player p, SoundSystem s, Page to, int off) { Bukkit.getScheduler().runTask(plugin, () -> open(plugin, p, s, to, off)); }
    private void level(int slot, Material m, String name, String perm, double value, java.util.function.DoubleConsumer set) {
        button(slot - 9, Material.LIME_DYE, name + " +", perm, () -> set.accept(value + 0.1));
        button(slot, m, name + ": " + Math.round(value * 100) + "%", null, null);
        button(slot + 9, Material.RED_DYE, name + " −", perm, () -> set.accept(value - 0.1));
    }
    private void render(Player p, SoundSystem s) {
        if (page != Page.MAIN) button(45, Material.ARROW, "Back", null, () -> go(p, s, Page.MAIN, 0));
        switch (page) {
            case MAIN -> {
                button(4, Material.BEACON, s.name, null, null, "Line arrays: " + s.count(SoundSystem.Kind.LINE_ARRAY), "Subwoofers: " + s.count(SoundSystem.Kind.SUBWOOFER),
                        "Lights: " + s.count(SoundSystem.Kind.PAR_LIGHT), "Deck A: " + title(s.deckA), "Deck B: " + title(s.deckB));
                button(20, s.ampOn ? Material.LIME_CONCRETE : Material.RED_CONCRETE, "Power: " + (s.ampOn ? "ON" : "OFF"), "technician", () -> plugin.setPower(s, !s.ampOn),
                        String.format("Simulated temperature: %.0f C", s.temperature));
                button(22, Material.COMPARATOR, "Mixer & Amplifier", null, () -> go(p, s, Page.MIXER, 0));
                button(24, Material.JUKEBOX, "DJ Decks", null, () -> go(p, s, Page.DJ, 0));
                button(30, Material.MUSIC_DISC_13, "Music Library", null, () -> go(p, s, Page.LIBRARY, 0));
                button(32, Material.GLOWSTONE, "Lighting", null, () -> go(p, s, Page.LIGHTS, 0));
            }
            case MIXER -> {
                level(19, Material.NOTE_BLOCK, "Master", "dj", s.master, v -> { s.master = v; });
                level(21, Material.REPEATER, "Amp gain", "technician", s.gain, v -> { s.gain = v; });
                level(23, Material.BLACK_CONCRETE, "Sub level", "dj", s.sub, v -> { s.sub = v; });
                level(25, Material.LEVER, "Crossfader A→B", "dj", s.crossfader, v -> { s.crossfader = v; });
                button(40, s.muted ? Material.BARRIER : Material.BELL, s.muted ? "Muted" : "Mute", "dj", () -> { s.muted = !s.muted; if (s.muted) plugin.engine.stop(s); },
                        "Level changes apply at the next loop (4 s).");
            }
            case DJ -> {
                deck(10, "A", s, s.deckA); deck(28, "B", s, s.deckB);
            }
            case LIBRARY -> {
                List<Track> all = plugin.tracks.values().stream().sorted(Comparator.comparing(Track::title)).toList();
                for (int i = offset; i < Math.min(all.size(), offset + 36); i++) {
                    Track t = all.get(i); int slot = i - offset;
                    button(slot, Material.MUSIC_DISC_CAT, t.title(), "music", () -> { if (s.deckA.add(t.id())) p.sendMessage(Component.text("Queued on deck A: " + t.title())); });
                }
                button(48, Material.PAPER, "Previous page", null, () -> go(p, s, page, Math.max(0, offset - 36)));
                button(50, Material.PAPER, "Next page", null, () -> go(p, s, page, offset + 36 < all.size() ? offset + 36 : offset));
                button(53, Material.BOOK, "Deck B", null, null, "Use /rs playlist add B <track>");
            }
            case LIGHTS -> {
                button(20, s.lights ? Material.GLOWSTONE : Material.GRAY_CONCRETE, "Lights: " + (s.lights ? "ON" : "OFF"), "lighting", () -> s.lights = !s.lights);
                String[] names = {"Solid", "Alternate", "Rainbow"};
                button(22, Material.FIREWORK_STAR, "Pattern: " + names[Math.floorMod(s.pattern, 3)], "lighting", () -> s.pattern = Math.floorMod(s.pattern + 1, 3));
                button(24, Material.CLOCK, "BPM: " + s.bpm, "lighting", () -> s.bpm = s.bpm >= 180 ? 60 : s.bpm + 10, "BPM is set by hand, not detected.");
                int[] colors = {0x2288FF, 0xFF2244, 0x22FF66, 0xFFAA00, 0xCC33FF, 0xFFFFFF};
                Material[] dyes = {Material.BLUE_DYE, Material.RED_DYE, Material.GREEN_DYE, Material.ORANGE_DYE, Material.PURPLE_DYE, Material.WHITE_DYE};
                for (int i = 0; i < colors.length; i++) { int c = colors[i]; button(37 + i, dyes[i], String.format("Colour #%06X", c), "lighting", () -> s.color = c); }
            }
        }
    }
    private String title(Deck d) { Track t = plugin.tracks.get(d.current()); return t == null ? "empty" : t.title() + " [" + d.state + "]"; }
    private void deck(int row, String label, SoundSystem s, Deck d) {
        button(row, Material.JUKEBOX, "Deck " + label, null, null, title(d), "Queue: " + d.queue.size(), "Pause resumes from the current 4 s loop.");
        button(row + 1, Material.LIME_CONCRETE, "Play", "dj", d::play);
        button(row + 2, Material.YELLOW_CONCRETE, "Pause", "dj", () -> { d.pause(); d.nextAt = 0; restop(s); });
        button(row + 3, Material.RED_CONCRETE, "Stop", "dj", () -> { d.stop(); restop(s); });
        button(row + 4, Material.ARROW, "Previous", "dj", () -> { d.skip(-1, new Random()); restop(s); });
        button(row + 5, Material.SPECTRAL_ARROW, "Next", "dj", () -> { d.skip(1, new Random()); restop(s); });
        button(row + 6, Material.HOPPER, "Repeat queue: " + d.repeat, "dj", () -> d.repeat = !d.repeat);
        button(row + 9, Material.ENDER_EYE, "Shuffle: " + d.shuffle, "dj", () -> d.shuffle = !d.shuffle);
        button(row + 10, Material.FEATHER, String.format("Pitch/speed: %.2f", d.pitch), "dj", () -> d.pitch = d.pitch >= 1.2 ? 0.8 : d.pitch + 0.05, "Changes speed and pitch together.");
        button(row + 11, Material.LAVA_BUCKET, "Clear queue", "dj", () -> { d.clear(); restop(s); });
    }
    /** Stop audible sound; decks still playing restart their loop on the next engine pass. */
    private void restop(SoundSystem s) { plugin.engine.stop(s); if (s.deckA.state == Deck.State.PLAYING) s.deckA.nextAt = 0; if (s.deckB.state == Deck.State.PLAYING) s.deckB.nextAt = 0; }
}
