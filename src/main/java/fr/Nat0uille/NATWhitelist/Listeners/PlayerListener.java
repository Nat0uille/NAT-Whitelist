package fr.Nat0uille.NATWhitelist.Listeners;

import fr.Nat0uille.NATWhitelist.Main;
import fr.Nat0uille.NATWhitelist.WhitelistHandler;
import fr.Nat0uille.NATWhitelist.WhitelistManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.event.Listener;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerLoginEvent;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class PlayerListener implements Listener {

    private final Main main;
    private final WhitelistManager whitelistManager;
    private final WhitelistHandler whitelistHandler;

    MiniMessage mm = MiniMessage.miniMessage();
    private Component prefix;
    private Component kickMessage;
    private Component adminKickMessage;
    private final Map<UUID, Boolean> whitelistedOnLogin = new ConcurrentHashMap<>();

    public PlayerListener(Main main, WhitelistManager whitelistManager, WhitelistHandler whitelistHandler) {
        this.main = main;
        this.whitelistManager = whitelistManager;
        this.whitelistHandler = whitelistHandler;

        // Component messages
        this.prefix = mm.deserialize(main.getLangMessage("prefix"));
        this.kickMessage = mm.deserialize(main.getLangMessage("kick-message"));
        this.adminKickMessage = mm.deserialize(main.getLangMessage("admin-kick-message"));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onAsyncPreLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return;
        }

        UUID playerUUID = event.getUniqueId();
        String currentName = event.getName();

        String storedName = whitelistManager.getPlayerNameByUUID(playerUUID);
        if (storedName != null && !storedName.equalsIgnoreCase(currentName)) {
            whitelistManager.updatePlayerName(playerUUID, currentName);
        }
        whitelistedOnLogin.put(playerUUID, storedName != null);
    }

    @EventHandler
    public void onPlayerLogin(PlayerLoginEvent event) {
        UUID playerUUID = event.getPlayer().getUniqueId();
        boolean whitelisted = Boolean.TRUE.equals(whitelistedOnLogin.remove(playerUUID));

        new BukkitRunnable() {
            @Override
            public void run() {
                if (event.getPlayer().hasPermission("natwhitelist.admin")) {
                    if (main.getCheckVersion().outdated()) {
                        event.getPlayer().sendMessage(prefix.append(mm.deserialize(main.getLangMessage("outdated")
                                .replace("{latest}", main.getCheckVersion().getRemoteVersion())
                                .replace("{local}", main.getCheckVersion().getLocalVersion()))));
                    }
                }
            }
        }.runTaskLater(main, 10);

        if (event.getPlayer().hasPermission("natwhitelist.bypass")) {
            return;
        }

        if (whitelistHandler.isAdminWhitelistEnabled()) {
            if (!event.getPlayer().hasPermission("natwhitelist.admin")) {
                event.disallow(PlayerLoginEvent.Result.KICK_WHITELIST, prefix.append(adminKickMessage));
            }
            return;
        }

        if (whitelistHandler.isEnabled() && !whitelisted) {
            String playerName = event.getPlayer().getName();
            Component message = prefix.append(kickMessage);
            if (main.getDiscordBot() != null && main.getConfig().getBoolean("discord-bot.link-verification")) {
                String code = main.getLinkCodeManager().createCode(playerUUID, playerName);
                message = prefix.append(mm.deserialize(main.getLangMessage("link-kick-message").replace("{code}", code)));
            }
            event.disallow(PlayerLoginEvent.Result.KICK_WHITELIST, message);

            whitelistHandler.log(main.getLangMessage("not-whitelisted.title"),
                    main.getLangMessage("not-whitelisted.description").replace("{player}", playerName));
        }
    }
}