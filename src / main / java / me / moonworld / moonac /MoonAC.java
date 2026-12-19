package me.moonworld.moonac;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class MoonAC extends JavaPlugin implements Listener {
    private final Map<UUID, Integer> clicks = new HashMap<>();
    private final Map<UUID, Integer> vl = new HashMap<>();

    @Override
    public void onEnable() {
        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                int cps = clicks.getOrDefault(p.getUniqueId(), 0);
                if (cps >= 22) {
                    int nextVl = vl.merge(p.getUniqueId(), 1, Integer::sum);
                    alert(p, "CPS=" + cps + " (VL " + nextVl + ")");
                }
            }
            clicks.clear();
        }, 20L, 20L);
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() == Action.LEFT_CLICK_AIR || e.getAction() == Action.LEFT_CLICK_BLOCK) {
            clicks.merge(e.getPlayer().getUniqueId(), 1, Integer::sum);
        }
    }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (p.getGameMode() != GameMode.SURVIVAL || p.isGliding() || p.isInsideVehicle()) return;
        if (e.getTo() == null) return;
        double dy = e.getTo().getY() - e.getFrom().getY();
        if (dy > 1.35 && !p.isSwimming()) {
            int nextVl = vl.merge(p.getUniqueId(), 1, Integer::sum);
            alert(p, "Jump/Y=" + String.format("%.2f", dy) + " (VL " + nextVl + ")");
        }
    }

    private void alert(Player target, String reason) {
        String msg = "§8[§cMoonAC§8] §e" + target.getName() + " §7" + reason;
        Bukkit.getConsoleSender().sendMessage(msg);
        for (Player staff : Bukkit.getOnlinePlayers()) {
            if (staff.hasPermission("moonac.alerts")) {
                staff.sendMessage(msg);
            }
        }
    }
}
