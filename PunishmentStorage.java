package me.moonworld.moonbans;

import java.io.File;
import java.sql.*;
import java.util.Locale;

public class PunishmentStorage {
    private final Connection connection;

    public PunishmentStorage(File dbFile) throws SQLException {
        dbFile.getParentFile().mkdirs();
        this.connection = DriverManager.getConnection("jdbc:sqlite:" + dbFile.getAbsolutePath());
        initTables();
    }

    private void initTables() throws SQLException {
        try (Statement st = connection.createStatement()) {
            st.execute("""
                    CREATE TABLE IF NOT EXISTS punishments (
                        target_lower TEXT NOT NULL,
                        type TEXT NOT NULL,
                        target_display TEXT NOT NULL,
                        reason TEXT NOT NULL,
                        executor TEXT NOT NULL,
                        created_at INTEGER NOT NULL,
                        expires_at INTEGER NOT NULL,
                        PRIMARY KEY (target_lower, type)
                    )
                    """);
            st.execute("""
                    CREATE TABLE IF NOT EXISTS player_ips (
                        player_lower TEXT PRIMARY KEY,
                        ip TEXT NOT NULL,
                        updated_at INTEGER NOT NULL
                    )
                    """);
        }
    }

    public synchronized void recordIp(String playerName, String ip) throws SQLException {
        if (ip == null || ip.isBlank()) return;
        String sql = """
                INSERT INTO player_ips (player_lower, ip, updated_at)
                VALUES (?, ?, ?)
                ON CONFLICT(player_lower) DO UPDATE SET
                    ip = excluded.ip,
                    updated_at = excluded.updated_at
                """;
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, playerName.toLowerCase(Locale.ROOT));
            ps.setString(2, ip);
            ps.setLong(3, System.currentTimeMillis());
            ps.executeUpdate();
        }
    }

    public synchronized String getLastIp(String playerName) throws SQLException {
        String sql = "SELECT ip FROM player_ips WHERE player_lower = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, playerName.toLowerCase(Locale.ROOT));
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString("ip") : null;
            }
        }
    }

    public synchronized void upsert(PunishmentEntry entry) throws SQLException {
        String sql = """
                INSERT INTO punishments (target_lower, type, target_display, reason, executor, created_at, expires_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(target_lower, type) DO UPDATE SET
                    target_display = excluded.target_display,
                    reason = excluded.reason,
                    executor = excluded.executor,
                    created_at = excluded.created_at,
                    expires_at = excluded.expires_at
                """;
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, entry.playerName().toLowerCase(Locale.ROOT));
            ps.setString(2, entry.type().name());
            ps.setString(3, entry.playerName());
            ps.setString(4, entry.reason());
            ps.setString(5, entry.executor());
            ps.setLong(6, entry.createdAt());
            ps.setLong(7, entry.expiresAt());
            ps.executeUpdate();
        }
    }

    public synchronized boolean remove(String target, PunishmentType type) throws SQLException {
        String sql = "DELETE FROM punishments WHERE target_lower = ? AND type = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, target.toLowerCase(Locale.ROOT));
            ps.setString(2, type.name());
            return ps.executeUpdate() > 0;
        }
    }

    public synchronized PunishmentEntry getActive(String target, PunishmentType type) throws SQLException {
        if (target == null) return null;
        String sql = "SELECT target_display, reason, executor, created_at, expires_at FROM punishments WHERE target_lower = ? AND type = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, target.toLowerCase(Locale.ROOT));
            ps.setString(2, type.name());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                PunishmentEntry entry = new PunishmentEntry(
                        rs.getString("target_display"),
                        type,
                        rs.getString("reason"),
                        rs.getString("executor"),
                        rs.getLong("created_at"),
                        rs.getLong("expires_at")
                );
                if (entry.isExpired(System.currentTimeMillis())) {
                    remove(target, type);
                    return null;
                }
                return entry;
            }
        }
    }

    public synchronized void close() {
        try {
            if (connection != null && !connection.isClosed()) connection.close();
        } catch (SQLException ignored) {
        }
    }
}
