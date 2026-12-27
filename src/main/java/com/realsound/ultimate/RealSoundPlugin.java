package com.realsound.ultimate;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockRedstoneEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

public final class RealSoundPlugin extends JavaPlugin implements Listener, TabExecutor {
    final Map<String, SoundSystem> systems = new LinkedHashMap<>();
    final Map<String, Track> tracks = new HashMap<>();
    Engine engine;
    private Store store;
    private PackServer server;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final MusicSearch search = new MusicSearch();
    private final RateLimiter limiter = new RateLimiter(5000);
    private final Set<UUID> packLoaded = new HashSet<>();
    private final Map<UUID, Double> volumes = new HashMap<>();
    private final UUID packId = UUID.nameUUIDFromBytes("realsound-ultimate".getBytes());
    private byte[] packHash; private String packUrl;
    private static final List<String> SUBS = List.of("help", "gui", "create", "remove", "rename", "list", "info", "power", "volume", "bass", "mixer", "dj", "music",
            "search", "playlist", "speaker", "amplifier", "lighting", "zone", "save", "load", "reload", "diagnostics", "redstone", "adddj", "removedj", "pack", "myvolume");

    @Override public void onEnable() {
        saveDefaultConfig();
        try {
            Files.createDirectories(getDataFolder().toPath().resolve("music"));
            store = new Store(getDataFolder().toPath().resolve("realsound.db"));
            List<String> corrupt = new ArrayList<>();
            for (SoundSystem s : store.load(corrupt)) systems.put(s.id, s);
            if (!corrupt.isEmpty()) getLogger().warning("Skipped unreadable system rows: " + corrupt);
            buildPack();
        } catch (Exception e) {
            getLogger().severe("Startup failed: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this); return;
        }
        engine = new Engine(this);
        getServer().getScheduler().runTaskTimer(this, engine, 20, 5);
        getServer().getScheduler().runTaskTimer(this, () -> systems.values().forEach(this::save), 1200, 1200);
        getServer().getPluginManager().registerEvents(this, this);
        Objects.requireNonNull(getCommand("realsound")).setExecutor(this);
        Objects.requireNonNull(getCommand("realsound")).setTabCompleter(this);
    }
    @Override public void onDisable() {
        if (engine != null) systems.values().forEach(s -> { engine.stop(s); save(s); });
        for (Player p : Bukkit.getOnlinePlayers()) if (p.getOpenInventory().getTopInventory().getHolder() instanceof Gui) p.closeInventory();
        io.shutdown();
        try { if (!io.awaitTermination(10, TimeUnit.SECONDS)) getLogger().warning("Some saves did not finish."); if (store != null) store.close(); }
        catch (Exception e) { getLogger().warning("Close failed: " + e.getMessage()); }
        if (server != null) server.close();
    }
    private void buildPack() throws IOException {
        tracks.clear();
        PackBuilder.BUILTIN.forEach((id, title) -> tracks.put(id, new Track(id, title, 4.0, 8, true)));
        var user = PackBuilder.scan(getDataFolder().toPath().resolve("music"), getConfig().getLong("music.max-file-mb", 10) * 1048576, tracks);
        byte[] zip = PackBuilder.build(this::getResource, user);
        packHash = PackBuilder.sha1(zip);
        String hex = HexFormat.of().formatHex(packHash);
        Files.write(getDataFolder().toPath().resolve("realsound-pack.zip"), zip);
        if (server != null) { server.close(); server = null; }
        String external = getConfig().getString("pack.external-url", "");
        String host = getConfig().getString("pack.public-host", "");
        packUrl = null;
        if (!external.isBlank()) packUrl = external;
        else if (!host.isBlank()) {
            int port = getConfig().getInt("pack.port", 8765);
            server = new PackServer(port, "/" + hex + ".zip", zip);
            packUrl = "http://" + host + ":" + port + "/" + hex + ".zip";
        } else getLogger().warning("Set pack.public-host or pack.external-url in config.yml, then /rs reload. Until then no player receives the pack or hears audio.");
    }
    private void sendPack(Player p) {
        if (packUrl != null) p.setResourcePack(packId, packUrl, packHash, Component.text("REALSOUND needs this pack for sound and models."), getConfig().getBoolean("pack.required", false));
    }
    boolean hasPack(Player p) { return packLoaded.contains(p.getUniqueId()); }
    double userVolume(Player p) { return volumes.getOrDefault(p.getUniqueId(), 1.0); }
    void save(SoundSystem s) {
        String id = s.id, json = store.json(s);
        if (io.isShutdown()) return;
        io.execute(() -> { try { store.save(id, json); } catch (Exception e) { getLogger().warning("Save failed for " + id + ": " + e.getMessage()); } });
    }
    boolean allowed(Player p, SoundSystem s, String role) {
        if (p.hasPermission("realsound.admin")) return true;
        return s.mayControl(p.getUniqueId().toString(), false) && (p.getUniqueId().toString().equals(s.owner) ? p.hasPermission("realsound.owner") || p.hasPermission("realsound." + role) : p.hasPermission("realsound." + role));
    }
    void setPower(SoundSystem s, boolean on) {
        if (on && s.temperature > AudioMath.RESET_C) { notifyOwner(s, "Amplifier is still cooling."); return; }
        s.ampOn = on; if (!on) engine.stop(s); else { s.deckA.nextAt = 0; s.deckB.nextAt = 0; }
    }
    void notifyOwner(SoundSystem s, String msg) { Player p = Bukkit.getPlayer(UUID.fromString(s.owner)); if (p != null) p.sendMessage(Component.text(msg, NamedTextColor.GOLD)); }

    @EventHandler public void onJoin(PlayerJoinEvent e) { sendPack(e.getPlayer()); }
    @EventHandler public void onPack(PlayerResourcePackStatusEvent e) {
        if (!e.getID().equals(packId)) return;
        switch (e.getStatus()) {
            case SUCCESSFULLY_LOADED -> packLoaded.add(e.getPlayer().getUniqueId());
            case DECLINED, FAILED_DOWNLOAD, FAILED_RELOAD, INVALID_URL, DISCARDED -> {
                packLoaded.remove(e.getPlayer().getUniqueId());
                e.getPlayer().sendMessage(Component.text("REALSOUND pack not loaded, so you will hear no system audio. Retry with /rs pack.", NamedTextColor.YELLOW));
            }
            default -> {}
        }
    }
    @EventHandler public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId(); packLoaded.remove(id); volumes.remove(id); limiter.forget(id); engine.forget(id);
    }
    @EventHandler public void onWorld(PlayerChangedWorldEvent e) { systems.values().forEach(s -> { if (s.world.equals(e.getFrom().getName())) engine.stop(s); }); }
    @EventHandler public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Gui g)) return;
        e.setCancelled(true);
        if (e.getClickedInventory() == e.getView().getTopInventory() && e.getWhoClicked() instanceof Player p) g.click(p, e.getSlot());
    }
    @EventHandler public void onDrag(InventoryDragEvent e) { if (e.getView().getTopInventory().getHolder() instanceof Gui) e.setCancelled(true); }
    @EventHandler public void onRedstone(BlockRedstoneEvent e) {
        if ((e.getOldCurrent() > 0) == (e.getNewCurrent() > 0)) return;
        Block b = e.getBlock();
        for (SoundSystem s : systems.values())
            if (s.redstoneX != null && s.world.equals(b.getWorld().getName()) && s.redstoneX == b.getX() && s.redstoneY == b.getY() && s.redstoneZ == b.getZ()) {
                setPower(s, e.getNewCurrent() > 0); s.lights = e.getNewCurrent() > 0; save(s);
            }
    }

    private static void say(CommandSender s, String m) { s.sendMessage(Component.text(m, NamedTextColor.GRAY)); }
    private SoundSystem find(String idOrName, Player p) {
        SoundSystem best = systems.get(idOrName);
        if (best != null) return best;
        if (idOrName != null) return systems.values().stream().filter(s -> s.name.equalsIgnoreCase(idOrName)).findFirst().orElse(null);
        double dist = 64 * 64;
        for (SoundSystem s : systems.values()) {
            if (!s.world.equals(p.getWorld().getName())) continue;
            double d = p.getLocation().toVector().distanceSquared(new org.bukkit.util.Vector(s.x, s.y, s.z));
            if (d < dist) { dist = d; best = s; }
        }
        return best;
    }
    private void remove(SoundSystem.Equipment e) { Entity ent = Bukkit.getEntity(UUID.fromString(e.entity)); if (ent != null) ent.remove(); }
    private static Double number(String s) { try { double d = Double.parseDouble(s); return Double.isFinite(d) ? d : null; } catch (NumberFormatException e) { return null; } }

    @Override public boolean onCommand(CommandSender sender, Command cmd, String label, String[] a) {
        if (!(sender instanceof Player p)) { say(sender, "Run this in game."); return true; }
        String sub = a.length == 0 ? "gui" : a[0].toLowerCase(Locale.ROOT);
        if (!p.hasPermission("realsound.user")) { say(p, "No permission."); return true; }
        boolean admin = p.hasPermission("realsound.admin");
        switch (sub) {
            case "help" -> say(p, "/rs create <name> | remove <name> | speaker add line|sub|amp|mixer|dj|light | speaker clear | gui | playlist add A|B <track> | search youtube|spotify <words> | myvolume <0-100>");
            case "create" -> {
                if (!admin && !p.hasPermission("realsound.owner")) { say(p, "No permission."); return true; }
                if (a.length != 2 || !a[1].matches("[A-Za-z0-9_-]{1,24}")) { say(p, "Usage: /rs create <name>  (letters, digits, _ -)"); return true; }
                if (find(a[1], p) != null) { say(p, "That name is taken."); return true; }
                long mine = systems.values().stream().filter(s -> s.owner.equals(p.getUniqueId().toString())).count();
                if (!admin && mine >= getConfig().getInt("limits.systems-per-player", 3)) { say(p, "System limit reached."); return true; }
                Location l = p.getLocation();
                SoundSystem s = new SoundSystem(UUID.randomUUID().toString().substring(0, 8), a[1], p.getUniqueId().toString(), p.getWorld().getName(), l.getX(), l.getY(), l.getZ());
                systems.put(s.id, s); save(s); say(p, "Created " + s.name + ". Now add speakers: /rs speaker add line");
            }
            case "list" -> systems.values().forEach(s -> say(p, s.name + " [" + s.id + "] " + s.world + " " + (int) s.x + " " + (int) s.y + " " + (int) s.z));
            case "pack" -> { if (packUrl == null) say(p, "The server has not configured pack hosting."); else sendPack(p); }
            case "myvolume" -> {
                Double v = a.length == 2 ? number(a[1]) : null;
                if (v == null) say(p, "Usage: /rs myvolume <0-100>"); else volumes.put(p.getUniqueId(), AudioMath.clamp(v / 100, 0, 1));
            }
            case "search" -> search(p, a);
            case "reload" -> {
                if (!admin) { say(p, "No permission."); return true; }
                reloadConfig();
                try { systems.values().forEach(engine::stop); buildPack(); packLoaded.clear(); Bukkit.getOnlinePlayers().forEach(this::sendPack); say(p, "Reloaded. Tracks: " + tracks.size()); }
                catch (IOException ex) { say(p, "Reload failed, see console."); getLogger().warning(ex.getMessage()); }
            }
            case "diagnostics" -> {
                if (!admin) { say(p, "No permission."); return true; }
                say(p, "Systems " + systems.size() + ", tracks " + tracks.size() + ", pack URL " + (packUrl == null ? "not set" : "set") + ", players with pack " + packLoaded.size());
            }
            default -> {
                if (!SUBS.contains(sub)) { say(p, "Unknown subcommand. /rs help"); return true; }
                // Subcommands below act on the nearest system, or the one named where noted.
                String named = (sub.equals("remove") || sub.equals("info") || sub.equals("gui") || sub.equals("zone") || sub.equals("load")) && a.length == 2 ? a[1] : null;
                SoundSystem s = find(named, p);
                if (s == null) { say(p, "No sound system found (nearest must be within 64 blocks)."); return true; }
                system(p, s, sub, a);
            }
        }
        return true;
    }
    private void system(Player p, SoundSystem s, String sub, String[] a) {
        String role = switch (sub) {
            case "lighting" -> "lighting"; case "speaker", "amplifier", "power", "redstone" -> "technician";
            case "music", "playlist" -> "music"; case "info", "zone", "gui" -> "user"; default -> "dj";
        };
        boolean ownerOnly = sub.equals("remove") || sub.equals("rename") || sub.equals("adddj") || sub.equals("removedj");
        boolean isOwner = p.getUniqueId().toString().equals(s.owner) || p.hasPermission("realsound.admin");
        if (ownerOnly ? !isOwner : !role.equals("user") && !allowed(p, s, role)) { say(p, "No permission for this system."); return; }
        switch (sub) {
            case "gui", "mixer", "amplifier", "dj", "music", "lighting" -> {
                if (!allowed(p, s, "dj") && !allowed(p, s, "technician") && !allowed(p, s, "lighting") && !allowed(p, s, "music")) { say(p, "No permission for this system."); return; }
                Gui.open(this, p, s, switch (sub) { case "mixer", "amplifier" -> Gui.Page.MIXER; case "dj" -> Gui.Page.DJ; case "music" -> Gui.Page.LIBRARY; case "lighting" -> Gui.Page.LIGHTS; default -> Gui.Page.MAIN; }, 0);
                return;
            }
            case "info", "zone" -> say(p, s.name + ": " + s.equipment.size() + " items, amp " + (s.ampOn ? "on" : "off") + ", master " + Math.round(s.master * 100) + "%");
            case "remove" -> {
                engine.stop(s); s.equipment.forEach(this::remove); systems.remove(s.id);
                String id = s.id; io.execute(() -> { try { store.delete(id); } catch (Exception e) { getLogger().warning(e.getMessage()); } });
                say(p, "Removed " + s.name + "."); return;
            }
            case "rename" -> { if (a.length == 2 && a[1].matches("[A-Za-z0-9_-]{1,24}") && find(a[1], p) == null) s.name = a[1]; else say(p, "Usage: /rs rename <free-name>"); }
            case "adddj", "removedj" -> {
                Player other = a.length == 2 ? Bukkit.getPlayerExact(a[1]) : null;
                if (other == null) { say(p, "Player must be online."); return; }
                if (sub.equals("adddj")) s.djs.add(other.getUniqueId().toString()); else s.djs.remove(other.getUniqueId().toString());
            }
            case "speaker" -> {
                if (a.length == 2 && a[1].equals("clear")) { engine.stop(s); s.equipment.forEach(this::remove); s.equipment.clear(); }
                else if (a.length == 3 && a[1].equals("add")) place(p, s, a[2]);
                else { say(p, "Usage: /rs speaker add line|sub|amp|mixer|dj|light  or  /rs speaker clear"); return; }
            }
            case "power" -> setPower(s, !s.ampOn);
            case "volume", "bass" -> {
                Double v = a.length == 2 ? number(a[1]) : null;
                if (v == null) { say(p, "Usage: /rs " + sub + " <0-100>" + (sub.equals("bass") ? "  (sub-layer level, not an EQ)" : "")); return; }
                if (sub.equals("volume")) s.master = v / 100; else s.sub = v / 100;
            }
            case "playlist" -> {
                if (a.length == 4 && a[1].equals("add") && a[2].matches("[ABab]") && tracks.containsKey(a[3])) {
                    if (!(a[2].equalsIgnoreCase("A") ? s.deckA : s.deckB).add(a[3])) say(p, "Queue is full.");
                } else { say(p, "Usage: /rs playlist add A|B <track>. Tracks: " + String.join(", ", new TreeSet<>(tracks.keySet()))); return; }
            }
            case "redstone" -> {
                Block b = p.getTargetBlockExact(6);
                if (b == null) { say(p, "Look at a redstone wire within 6 blocks."); return; }
                s.redstoneX = b.getX(); s.redstoneY = b.getY(); s.redstoneZ = b.getZ(); say(p, "Linked. Signal controls amplifier and lights.");
            }
            case "save" -> say(p, "Saved.");
            case "load" -> { say(p, "Systems load automatically at startup."); return; }
        }
        s.sanitize(); save(s);
    }
    private void place(Player p, SoundSystem s, String what) {
        int i = List.of("line", "sub", "amp", "mixer", "dj", "light").indexOf(what);
        if (i < 0) { say(p, "Types: line, sub, amp, mixer, dj, light"); return; }
        Location l = p.getLocation(); l.setPitch(0);
        if (!l.getWorld().getName().equals(s.world) || l.toVector().distanceSquared(new org.bukkit.util.Vector(s.x, s.y, s.z)) > 64 * 64) { say(p, "Place equipment within 64 blocks of the system."); return; }
        if (s.equipment.size() >= getConfig().getInt("limits.equipment-per-system", 64)) { say(p, "Equipment limit reached."); return; }
        l.add(0, 0.5, 0);
        ItemStack item = new ItemStack(Material.PAPER); ItemMeta meta = item.getItemMeta();
        meta.setItemModel(new NamespacedKey("realsound", PackBuilder.ITEMS.get(i))); item.setItemMeta(meta);
        ItemDisplay d = l.getWorld().spawn(l, ItemDisplay.class, e -> { e.setItemStack(item); e.setPersistent(true); });
        s.equipment.add(new SoundSystem.Equipment(SoundSystem.Kind.values()[i], l.getX(), l.getY(), l.getZ(), l.getYaw(), d.getUniqueId().toString()));
        say(p, "Placed " + what + ", facing the way you look.");
    }
    private void search(Player p, String[] a) {
        if (!p.hasPermission("realsound.music")) { say(p, "No permission."); return; }
        if (a.length < 3 || !(a[1].equals("youtube") || a[1].equals("spotify"))) { say(p, "Usage: /rs search youtube|spotify <words>"); return; }
        String q = String.join(" ", Arrays.copyOfRange(a, 2, a.length));
        if (q.length() > 100) { say(p, "Query too long."); return; }
        String key = getConfig().getString("music.youtube-api-key", ""), id = getConfig().getString("music.spotify-client-id", ""), secret = getConfig().getString("music.spotify-client-secret", "");
        boolean yt = a[1].equals("youtube");
        if (yt ? key.isBlank() : id.isBlank() || secret.isBlank()) { say(p, "Not configured: add credentials in config.yml."); return; }
        if (!limiter.tryAcquire(p.getUniqueId(), System.currentTimeMillis())) { say(p, "Wait a few seconds."); return; }
        UUID who = p.getUniqueId();
        (yt ? search.youtube(key, q) : search.spotify(id, secret, q)).whenComplete((list, err) -> {
            if (!isEnabled()) return;
            getServer().getScheduler().runTask(this, () -> {
                Player now = Bukkit.getPlayer(who); if (now == null) return;
                if (err != null) { say(now, "Search failed."); getLogger().warning("Search failed: " + err.getMessage()); return; }
                say(now, list.size() + " results (links open outside Minecraft):");
                list.forEach(r -> now.sendMessage(Component.text("▶ " + r.title() + " — " + r.by(), NamedTextColor.AQUA).clickEvent(ClickEvent.openUrl(r.url()))));
            });
        });
    }
    @Override public List<String> onTabComplete(CommandSender s, Command c, String label, String[] a) {
        List<String> opts = switch (a.length) {
            case 1 -> SUBS;
            case 2 -> switch (a[0]) { case "speaker" -> List.of("add", "clear"); case "search" -> List.of("youtube", "spotify"); case "playlist" -> List.of("add");
                case "remove", "gui", "info" -> systems.values().stream().map(x -> x.name).toList(); default -> List.of(); };
            case 3 -> a[0].equals("speaker") ? List.of("line", "sub", "amp", "mixer", "dj", "light") : a[0].equals("playlist") ? List.of("A", "B") : List.of();
            case 4 -> a[0].equals("playlist") ? tracks.keySet().stream().sorted().toList() : List.of();
            default -> List.of();
        };
        return opts.stream().filter(o -> o.startsWith(a[a.length - 1])).toList();
    }
}
