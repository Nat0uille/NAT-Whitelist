package fr.Nat0uille.NATWhitelist;

import fr.Nat0uille.NATWhitelist.Discord.DiscordBot;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class WhitelistHandler {

    private final Main main;
    private final WhitelistManager whitelistManager;
    private final MiniMessage mm = MiniMessage.miniMessage();
    private Component prefix;
    private Component noPermission;

    public WhitelistHandler(Main main, WhitelistManager whitelistManager) {
        this.main = main;
        this.whitelistManager = whitelistManager;

        // Component messages
        this.prefix = mm.deserialize(main.getLangMessage("prefix"));
        this.noPermission = mm.deserialize(main.getLangMessage("no-permission"));
    }

    private void async(Runnable task) {
        Bukkit.getScheduler().runTaskAsynchronously(main, task);
    }

    private void sync(Runnable task) {
        Bukkit.getScheduler().runTask(main, task);
    }

    public void log(String title, String description) {
        DiscordBot discordBot = main.getDiscordBot();
        if (discordBot != null) {
            discordBot.sendLog(title, description);
        }
    }

    private void reply(CommandSender sender, String message) {
        Component component = prefix.append(mm.deserialize(message));
        sync(() -> sender.sendMessage(component));
    }

    public void addPlayerInWhitelist(CommandSender sender, String playerName) {

        // 1. Vérifier si le joueur est connecté
        Player onlinePlayer = Bukkit.getPlayer(playerName);
        UUID onlineUuid = onlinePlayer != null ? onlinePlayer.getUniqueId() : null;
        String onlineName = onlinePlayer != null ? onlinePlayer.getName() : null;

        async(() -> {
            UUID uuid = onlineUuid;
            String finalName = onlineName != null ? onlineName : playerName;

            if (uuid == null) {
                // 2. Joueur non connecté - vérifier si premium via Mojang API
                String correctNameFromMojang = MojangAPIManager.getCorrectUsernameFromMojang(playerName);

                if (correctNameFromMojang != null) {
                    // Joueur premium non connecté
                    finalName = correctNameFromMojang;
                    uuid = MojangAPIManager.getUUIDFromUsername(finalName);
                }
            }

            // Si l'UUID est toujours null, le joueur n'existe pas
            if (uuid == null) {
                reply(sender, main.getLangMessage("player-never-joined").replace("{player}", playerName));
                return;
            }

            // Vérifier si le joueur est déjà whitelisté
            if (whitelistManager.isWhitelisted(uuid)) {
                reply(sender, main.getLangMessage("already-on-whitelist").replace("{player}", finalName));
                return;
            }

            // Ajouter le joueur à la whitelist
            boolean success = whitelistManager.add(uuid, finalName);

            if (success) {
                reply(sender, main.getLangMessage("add-success").replace("{player}", finalName));

                // Send Discord log
                String logTitle = main.getLangMessage("add.title");
                String logDescription = main.getLangMessage("add.description").replace("{player}", finalName);
                log(logTitle, logDescription);
            } else {
                reply(sender, main.getLangMessage("add-error").replace("{player}", finalName));
            }
        });
    }

    public void removePlayerInWhitelist(CommandSender sender, String playerName) {

        // 1. Vérifier si le joueur est connecté
        Player onlinePlayer = Bukkit.getPlayer(playerName);
        UUID onlineUuid = onlinePlayer != null ? onlinePlayer.getUniqueId() : null;
        String onlineName = onlinePlayer != null ? onlinePlayer.getName() : null;

        async(() -> {
            UUID uuid = onlineUuid;
            String finalName = onlineName != null ? onlineName : playerName;

            if (uuid == null) {
                // 2. Joueur non connecté - vérifier si premium via Mojang API
                String correctNameFromMojang = MojangAPIManager.getCorrectUsernameFromMojang(playerName);

                if (correctNameFromMojang != null) {
                    // Joueur premium non connecté
                    finalName = correctNameFromMojang;
                    uuid = MojangAPIManager.getUUIDFromUsername(finalName);
                }
                // Sinon, le joueur n'existe pas (ni en ligne, ni premium)
            }

            // Si l'UUID est toujours null, le joueur n'existe pas
            if (uuid == null) {
                reply(sender, main.getLangMessage("player-never-joined").replace("{player}", playerName));
                return;
            }

            whitelistManager.remove(uuid);

            if (main.getConfig().getBoolean("kick-not-whitelisted-players")) {
                kickNoWhitelistedPlayers();
            }

            reply(sender, main.getLangMessage("remove-success").replace("{player}", finalName));

            // Send Discord log
            String logTitle = main.getLangMessage("remove.title");
            String logDescription = main.getLangMessage("remove.description").replace("{player}", finalName);
            log(logTitle, logDescription);
        });
    }

    public void listWhitelistedPlayersFormatted(CommandSender sender) {
        async(() -> {
            String formattedList = whitelistManager.getFormattedList();

            if (formattedList.isEmpty()) {
                reply(sender, main.getLangMessage("list") + main.getLangMessage("list-empty"));
            } else {
                reply(sender, main.getLangMessage("list") + formattedList);
            }
        });
    }

    public void removeOfflinePlayerInWhitelist(CommandSender sender) {
        Set<UUID> onlineUuids = new HashSet<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            onlineUuids.add(player.getUniqueId());
        }

        async(() -> {
            try {
                Map<UUID, String> whitelistedPlayers = whitelistManager.listWithNames();
                List<String> removedPlayers = new ArrayList<>();

                for (Map.Entry<UUID, String> entry : whitelistedPlayers.entrySet()) {
                    UUID uuid = entry.getKey();
                    String playerName = entry.getValue();

                    // Si le joueur n'est pas en ligne, le retirer
                    if (!onlineUuids.contains(uuid)) {

                        whitelistManager.remove(uuid);
                        removedPlayers.add(playerName);
                    }
                }

                // Envoyer le message de résultat
                if (removedPlayers.isEmpty()) {
                    reply(sender, main.getLangMessage("removeoffline-empty"));
                } else {
                    String removedList = String.join(", ", removedPlayers);
                    reply(sender, main.getLangMessage("removeoffline-success").replace("{players}", removedList));
                }
            } catch (Exception e) {
                reply(sender, main.getLangMessage("error"));
                e.printStackTrace();
            }
        });
    }

    public void setWhitelist(boolean enabled, CommandSender sender) {
        boolean ancientEnabled = main.getConfig().getBoolean("enabled");

        if (ancientEnabled == enabled) {
            if (enabled) {
                sender.sendMessage(prefix.append(mm.deserialize(main.getLangMessage("already-enabled"))));
            }
            else {
                sender.sendMessage(prefix.append(mm.deserialize(main.getLangMessage("already-disabled"))));
            }
        }
        else {
            if (enabled) {
                if (main.getConfig().getBoolean("kick-not-whitelisted-players")) {
                    kickNoWhitelistedPlayers();
                }
                sender.sendMessage(prefix.append(mm.deserialize(main.getLangMessage("enabled"))));

                // Send Discord log for enable
                String logTitle = main.getLangMessage("enable.title");
                String logDescription = main.getLangMessage("enable.description");
                log(logTitle, logDescription);
            }
            else {
                sender.sendMessage(prefix.append(mm.deserialize(main.getLangMessage("disabled"))));

                // Send Discord log for disable
                String logTitle = main.getLangMessage("disable.title");
                String logDescription = main.getLangMessage("disable.description");
                log(logTitle, logDescription);
            }

            main.getConfig().set("enabled", enabled);
            main.saveConfig();

        }
    }

    public void setAdminWhitelist(boolean enabled, CommandSender sender) {
        boolean ancientEnabled = main.getConfig().getBoolean("admin-whitelist-enabled");

        if (ancientEnabled == enabled) {
            if (enabled) {
                sender.sendMessage(prefix.append(mm.deserialize(main.getLangMessage("admin-whitelist-already-enabled"))));
            } else {
                sender.sendMessage(prefix.append(mm.deserialize(main.getLangMessage("admin-whitelist-already-disabled"))));
            }
            return;
        }

        if (enabled) {
            kickNonAdminPlayers();
            sender.sendMessage(prefix.append(mm.deserialize(main.getLangMessage("admin-whitelist-enabled"))));

            String logTitle = main.getLangMessage("admin-whitelist-enable.title");
            String logDescription = main.getLangMessage("admin-whitelist-enable.description");
            log(logTitle, logDescription);
        } else {
            sender.sendMessage(prefix.append(mm.deserialize(main.getLangMessage("admin-whitelist-disabled"))));

            String logTitle = main.getLangMessage("admin-whitelist-disable.title");
            String logDescription = main.getLangMessage("admin-whitelist-disable.description");
            log(logTitle, logDescription);
        }

        main.getConfig().set("admin-whitelist-enabled", enabled);
        main.saveConfig();
    }

    public boolean isAdminWhitelistEnabled() {
        return main.getConfig().getBoolean("admin-whitelist-enabled");
    }

    private void kickNonAdminPlayers() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            try {
                if (!player.hasPermission("natwhitelist.admin") && !player.hasPermission("natwhitelist.bypass")) {
                    player.kick(prefix.append(mm.deserialize(main.getLangMessage("admin-kick-message"))));
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    public void kickNoWhitelistedPlayers() {
        async(() -> {
            Set<UUID> whitelisted = new HashSet<>(whitelistManager.list());
            sync(() -> {
                for (Player player : Bukkit.getOnlinePlayers()) {
                    try {
                        if (!whitelisted.contains(player.getUniqueId()) && !player.hasPermission("natwhitelist.bypass")) {
                            player.kick(prefix.append(mm.deserialize(main.getLangMessage("kick-message"))));
                        }
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }
            });
        });
    }

    public void reloadConfig(CommandSender sender) {
        main.reloadConfig();
        main.loadLang();
        main.restartDiscordBot();
        prefix = mm.deserialize(main.getLangMessage("prefix"));
        noPermission = mm.deserialize(main.getLangMessage("no-permission"));
        sender.sendMessage(prefix.append(mm.deserialize(main.getLangMessage("reload"))));
    }

    public void showHelp(CommandSender sender) {
        sender.sendMessage(prefix.append(mm.deserialize(main.getLangMessage("help"))));
    }

    public Component getPrefix() {
        return prefix;
    }

    public Component getNoPermission() {
        return noPermission;
    }

    public boolean isEnabled() {
        return main.getConfig().getBoolean("enabled");
    }

    public boolean isWhitelisted(UUID uuid) {
        return whitelistManager.isWhitelisted(uuid);
    }

    public void addAllOnlinePlayersToWhitelist(CommandSender sender) {
        Map<UUID, String> onlinePlayers = new HashMap<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            onlinePlayers.put(player.getUniqueId(), player.getName());
        }

        async(() -> {
            for (Map.Entry<UUID, String> entry : onlinePlayers.entrySet()) {
                whitelistManager.add(entry.getKey(), entry.getValue());
                reply(sender, main.getLangMessage("add-success").replace("{player}", entry.getValue()));
            }
        });
    }
}
