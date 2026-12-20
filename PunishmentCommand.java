package me.moonworld.moonbans;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.sql.SQLException;
import java.util.Arrays;

public class PunishmentCommand implements CommandExecutor {
    private final MoonBansPlugin plugin;

    public PunishmentCommand(MoonBansPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String cmd = command.getName().toLowerCase();

        if (cmd.equals("moonbans")) {
            if (!sender.hasPermission("moonbans.admin")) {
                sender.sendMessage(TextUtil.color(plugin.msg("no-permission")));
                return true;
            }
            if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
                plugin.reloadConfig();
                sender.sendMessage(TextUtil.color(plugin.msg("reloaded")));
                return true;
            }
            sender.sendMessage(TextUtil.color("&6MoonBans &7— используйте &6/moonbans reload"));
            return true;
        }

        if (args.length < 1) {
            sender.sendMessage(TextUtil.color("&cИспользование: &7/" + cmd + " <ник/ip> [время] [причина]"));
            return true;
        }

        String executor = sender.getName();
        String defaultReason = plugin.getConfig().getString("default-reason", "Причина не указана");

        try {
            switch (cmd) {
                case "ban" -> punishPlayer(sender, executor, args, PunishmentType.BAN, false, defaultReason);
                case "tempban" -> punishPlayer(sender, executor, args, PunishmentType.BAN, true, defaultReason);
                case "banip" -> punishIp(sender, executor, args, PunishmentType.BAN_IP, false, defaultReason);
                case "tempbanip" -> punishIp(sender, executor, args, PunishmentType.BAN_IP, true, defaultReason);
                case "mute" -> punishPlayer(sender, executor, args, PunishmentType.MUTE, false, defaultReason);
                case "tempmute" -> punishPlayer(sender, executor, args, PunishmentType.MUTE, true, defaultReason);
                case "muteip" -> punishIp(sender, executor, args, PunishmentType.MUTE_IP, false, defaultReason);
                case "tempmuteip" -> punishIp(sender, executor, args, PunishmentType.MUTE_IP, true, defaultReason);
                case "unban" -> {
                    String target = args[0];
                    boolean r1 = plugin.storage().remove(target, PunishmentType.BAN);
                    boolean r2 = plugin.storage().remove(target, PunishmentType.BAN_IP);
                    String lastIp = plugin.storage().getLastIp(target);
                    boolean r3 = lastIp != null && plugin.storage().remove(lastIp, PunishmentType.BAN_IP);
                    if (!r1 && !r2 && !r3) {
                        sender.sendMessage(TextUtil.color("&cБан для &6" + target + " &cне найден."));
                        return true;
                    }
                    broadcast("broadcast-unban", target, executor, "-", "-");
                }
                case "unmute" -> {
                    String target = args[0];
                    boolean r1 = plugin.storage().remove(target, PunishmentType.MUTE);
                    boolean r2 = plugin.storage().remove(target, PunishmentType.MUTE_IP);
                    String lastIp = plugin.storage().getLastIp(target);
                    boolean r3 = lastIp != null && plugin.storage().remove(lastIp, PunishmentType.MUTE_IP);
                    if (!r1 && !r2 && !r3) {
                        sender.sendMessage(TextUtil.color("&cМут для &6" + target + " &cне найден."));
                        return true;
                    }
                    broadcast("broadcast-unmute", target, executor, "-", "-");
                }
            }
        } catch (SQLException e) {
            sender.sendMessage(TextUtil.color("&cОшибка БД при выполнении команды."));
            plugin.getLogger().severe("SQL error: " + e.getMessage());
        }
        return true;
    }

    private void punishPlayer(CommandSender sender, String executor, String[] args,
                              PunishmentType type, boolean requireDuration, String defaultReason) throws SQLException {
        String target = args[0];
        long durationMs = -1;
        int reasonStart = 1;

        if (requireDuration) {
            if (args.length < 2) {
                sender.sendMessage(TextUtil.color("&cУкажите время (например: 10m, 2h, 7d)."));
                return;
            }
            long parsed = DurationParser.parseMillis(args[1]);
            if (parsed <= 0) {
                sender.sendMessage(TextUtil.color("&cНеверный формат времени."));
                return;
            }
            durationMs = parsed;
            reasonStart = 2;
        }

        String reason = args.length > reasonStart
                ? String.join(" ", Arrays.copyOfRange(args, reasonStart, args.length))
                : defaultReason;

        long now = System.currentTimeMillis();
        long expiresAt = durationMs > 0 ? now + durationMs : -1;
        PunishmentEntry entry = new PunishmentEntry(target, type, reason, executor, now, expiresAt);
        plugin.storage().upsert(entry);

        if (type.isBan()) {
            Player online = Bukkit.getPlayerExact(target);
            if (online != null) online.kick(plugin.formatBanScreen(entry));
            broadcast("broadcast-ban", target, executor, reason, entry.formattedRemaining(now));
        } else {
            broadcast("broadcast-mute", target, executor, reason, entry.formattedRemaining(now));
        }
    }

    private void punishIp(CommandSender sender, String executor, String[] args,
                            PunishmentType type, boolean requireDuration, String defaultReason) throws SQLException {
        String rawTarget = args[0];
        String ip = looksLikeIp(rawTarget) ? rawTarget : plugin.storage().getLastIp(rawTarget);
        if (ip == null) {
            sender.sendMessage(TextUtil.color("&cНе найден IP для &6" + rawTarget + "&c."));
            return;
        }

        long durationMs = -1;
        int reasonStart = 1;

        if (requireDuration) {
            if (args.length < 2) {
                sender.sendMessage(TextUtil.color("&cУкажите время (например: 10m, 2h, 7d)."));
                return;
            }
            long parsed = DurationParser.parseMillis(args[1]);
            if (parsed <= 0) {
                sender.sendMessage(TextUtil.color("&cНеверный формат времени."));
                return;
            }
            durationMs = parsed;
            reasonStart = 2;
        }

        String reason = args.length > reasonStart
                ? String.join(" ", Arrays.copyOfRange(args, reasonStart, args.length))
                : defaultReason;

        long now = System.currentTimeMillis();
        long expiresAt = durationMs > 0 ? now + durationMs : -1;
        PunishmentEntry entry = new PunishmentEntry(ip, type, reason, executor, now, expiresAt);
        plugin.storage().upsert(entry);

        if (type.isBan()) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getAddress() != null && p.getAddress().getAddress() != null
                        && ip.equals(p.getAddress().getAddress().getHostAddress())) {
                    p.kick(plugin.formatBanScreen(entry));
                }
            }
            broadcast("broadcast-ban", rawTarget + " (" + ip + ")", executor, reason, entry.formattedRemaining(now));
        } else {
            broadcast("broadcast-mute", rawTarget + " (" + ip + ")", executor, reason, entry.formattedRemaining(now));
        }
    }

    private boolean looksLikeIp(String s) {
        return s.matches("\\d{1,3}(\\.\\d{1,3}){3}") || s.contains(":");
    }

    private void broadcast(String key, String target, String executor, String reason, String duration) {
        String text = plugin.msg(key)
                .replace("%target%", target)
                .replace("%executor%", executor)
                .replace("%reason%", reason)
                .replace("%duration%", duration)
                .replace("%server%", plugin.getConfig().getString("server-name", "MoonWorld"));
        Bukkit.broadcast(TextUtil.color(text));
    }
}
