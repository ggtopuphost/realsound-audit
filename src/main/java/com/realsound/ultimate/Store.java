package com.realsound.ultimate;

import com.google.gson.Gson;
import java.nio.file.Path;
import java.sql.*;
import java.util.*;

/** SQLite persistence: one JSON document per system, schema versioned with user_version. */
public final class Store implements AutoCloseable {
    private final Connection db;
    private final Gson gson = new Gson();
    public Store(Path file) throws SQLException {
        try { Class.forName("org.sqlite.JDBC"); } catch (ClassNotFoundException e) { throw new SQLException("SQLite driver missing", e); }
        db = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
        try (Statement s = db.createStatement()) {
            s.execute("CREATE TABLE IF NOT EXISTS systems(id TEXT PRIMARY KEY, data TEXT NOT NULL)");
            s.execute("PRAGMA user_version=1");
        }
    }
    public String json(SoundSystem s) { return gson.toJson(s); }
    public synchronized void save(String id, String json) throws SQLException {
        try (PreparedStatement p = db.prepareStatement("INSERT INTO systems(id,data) VALUES(?,?) ON CONFLICT(id) DO UPDATE SET data=excluded.data")) {
            p.setString(1, id); p.setString(2, json); p.executeUpdate();
        }
    }
    public synchronized void delete(String id) throws SQLException {
        try (PreparedStatement p = db.prepareStatement("DELETE FROM systems WHERE id=?")) { p.setString(1, id); p.executeUpdate(); }
    }
    /** Corrupt rows are skipped and reported, never deleted. */
    public synchronized List<SoundSystem> load(List<String> corrupt) throws SQLException {
        List<SoundSystem> out = new ArrayList<>();
        try (Statement st = db.createStatement(); ResultSet r = st.executeQuery("SELECT id,data FROM systems")) {
            while (r.next()) {
                try {
                    SoundSystem s = gson.fromJson(r.getString(2), SoundSystem.class);
                    if (s == null || s.id == null || s.world == null || s.owner == null) throw new IllegalStateException();
                    s.sanitize(); out.add(s);
                } catch (RuntimeException e) { corrupt.add(r.getString(1)); }
            }
        }
        return out;
    }
    @Override public synchronized void close() throws SQLException { db.close(); }
}
