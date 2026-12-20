package me.moonworld.moonbans;

import io.papermc.paper.event.player.AsyncChatEvent;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

import java.sql.SQLException;
import java.util.List;
import java.util.Locale;

public class PunishmentListener implements Listener {
    private final MoonBansPlugin plugin;

    public PunishmentListener(MoonBansPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        String name = event.getName();
        String ip = event.getAddress() != null ? event.getAddress().getHostAddress() : null;
        try {
            plugin.storage().recordIp(name, ip);

            PunishmentEntry ban = plugin.storage().getActive(name, PunishmentType.BAN);
            if (ban == null && ip != null) {
                ban = plugin.storage().getActive(ip, PunishmentType.BAN_IP);
            }
            if (ban != null) {
                event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_BANNED, plugin.formatBanScreen(ban));
            }
        } catch (SQLException e) {
            plugin.getLogger().warning("Ошибка проверки бана для " + name + ": " + e.getMessage());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        PunishmentEntry mute = findActiveMute(player);
        if (mute != null) {
            event.setCancelled(true);
            player.sendMessage(plugin.formatMuteNotify(mute));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        String msg = event.getMessage().toLowerCase(Locale.ROOT);
        List<String> blocked = plugin.getConfig().getStringList("muted-commands");
        boolean isBlocked = blocked.stream().anyMatch(cmd -> {
            String c = cmd.toLowerCase(Locale.ROOT);
            return msg.equals(c) || msg.startsWith(c + " ");
        });
        if (!isBlocked) return;

        Player player = event.getPlayer();
        PunishmentEntry mute = findActiveMute(player);
        if (mute != null) {
            event.setCancelled(true);
            player.sendMessage(plugin.formatMuteNotify(mute));
        }
    }

    private PunishmentEntry findActiveMute(Player player) {
        try {
            PunishmentEntry mute = plugin.storage().getActive(player.getName(), PunishmentType.MUTE);
            if (mute != null) return mute;
            if (player.getAddress() != null && player.getAddress().getAddress() != null) {
                String ip = player.getAddress().getAddress().getHostAddress();
                return plugin.storage().getActive(ip, PunishmentType.MUTE_IP);
            }
        } catch (SQLException e) {
            plugin.getLogger().warning("Ошибка проверки мута для " + player.getName() + ": " + e.getMessage());
        }
        return null;
    }
}
