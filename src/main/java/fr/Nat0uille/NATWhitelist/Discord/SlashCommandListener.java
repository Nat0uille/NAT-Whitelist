package fr.Nat0uille.NATWhitelist.Discord;

import fr.Nat0uille.NATWhitelist.DatabaseManager;
import fr.Nat0uille.NATWhitelist.Main;
import fr.Nat0uille.NATWhitelist.MojangAPIManager;
import fr.Nat0uille.NATWhitelist.WhitelistHandler;
import fr.Nat0uille.NATWhitelist.WhitelistManager;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.entities.UserSnowflake;
import net.dv8tion.jda.api.events.guild.member.GuildMemberRemoveEvent;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;

import java.awt.Color;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class SlashCommandListener extends ListenerAdapter {

    private static final String TABLE = "nat_whitelist_discordaddon";

    private final Main plugin;
    private final DiscordBot discordBot;
    private final DatabaseManager dbManager;
    private final WhitelistManager whitelistManager;
    private final WhitelistHandler whitelistHandler;
    private final LinkCodeManager linkCodeManager;

    public SlashCommandListener(Main plugin, DiscordBot discordBot, DatabaseManager dbManager, WhitelistManager whitelistManager,
                                WhitelistHandler whitelistHandler, LinkCodeManager linkCodeManager) {
        this.plugin = plugin;
        this.discordBot = discordBot;
        this.dbManager = dbManager;
        this.whitelistManager = whitelistManager;
        this.whitelistHandler = whitelistHandler;
        this.linkCodeManager = linkCodeManager;
    }

    private String lang(String key) {
        return plugin.getLangMessage("discord-bot." + key);
    }

    private void reply(SlashCommandInteractionEvent event, String title, String description, Color color) {
        EmbedBuilder embed = new EmbedBuilder()
                .setTitle(title)
                .setDescription(description)
                .setColor(color);
        event.getHook().sendMessageEmbeds(embed.build()).queue();
    }

    private void replyError(SlashCommandInteractionEvent event, String description) {
        reply(event, lang("error.title"), description, Color.RED);
    }

    private void replySaveFailed(SlashCommandInteractionEvent event) {
        reply(event, lang("error.save-failed-title"), lang("error.save-failed-description"), Color.RED);
    }

    private boolean isAdmin(SlashCommandInteractionEvent event) {
        return event.getMember() != null && event.getMember().hasPermission(Permission.ADMINISTRATOR);
    }

    private boolean addToWhitelist(UUID uuid, String playerName) {
        if (whitelistManager.isWhitelisted(uuid)) {
            whitelistManager.updatePlayerName(uuid, playerName);
            return false;
        }
        return whitelistManager.add(uuid, playerName);
    }

    private void removeFromWhitelist(UUID uuid, String playerName) {
        if (!whitelistManager.remove(uuid)) {
            return;
        }
        if (plugin.getConfig().getBoolean("kick-not-whitelisted-players")) {
            whitelistHandler.kickNoWhitelistedPlayers();
        }
        discordBot.sendLog(plugin.getLangMessage("remove.title"),
                plugin.getLangMessage("remove.description").replace("{player}", playerName));
    }

    private Role getLinkedRole(Guild guild) {
        String roleId = plugin.getConfig().getString("discord-bot.linked-role-id", "");
        if (guild == null || roleId == null || roleId.isBlank()) {
            return null;
        }
        return guild.getRoleById(roleId);
    }

    private Map<String, Object> getLink(long discordId) {
        List<Map<String, Object>> rows = dbManager.select(TABLE, "id_discord = ?", discordId);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    private boolean unlink(long discordId, Map<String, Object> link, Guild guild) {
        if (dbManager.delete(TABLE, "id_discord = ?", discordId) <= 0) {
            return false;
        }

        Object uuid = link.get("minecraft_uuid");
        if (plugin.getConfig().getBoolean("discord-bot.unlink-removes-from-whitelist", true) && uuid != null) {
            removeFromWhitelist(UUID.fromString(uuid.toString()), String.valueOf(link.get("minecraft_name")));
        }

        Role role = getLinkedRole(guild);
        if (role != null) {
            guild.removeRoleFromMember(UserSnowflake.fromId(discordId), role).queue(null,
                    error -> plugin.getLogger().warning("Unable to remove the linked role: " + error.getMessage()));
        }
        return true;
    }

    @Override
    public void onSlashCommandInteraction(SlashCommandInteractionEvent event) {
        event.deferReply(!event.getName().equals("link")).queue();

        try {
            switch (event.getName()) {
                case "link" -> handleLinkCommand(event);
                case "unlink" -> handleUnlinkCommand(event);
                case "admin_unlink" -> handleAdminUnlinkCommand(event);
                case "admin_add_to_whitelist" -> handleAdminAddToWhitelistCommand(event);
                case "whitelist" -> handleWhitelistCommand(event);
            }
        } catch (Exception e) {
            e.printStackTrace();
            replySaveFailed(event);
        }
    }

    @Override
    public void onGuildMemberRemove(GuildMemberRemoveEvent event) {
        if (!plugin.getConfig().getBoolean("discord-bot.unlink-on-leave")) {
            return;
        }

        try {
            long discordId = event.getUser().getIdLong();
            Map<String, Object> link = getLink(discordId);
            if (link != null) {
                unlink(discordId, link, null);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void handleLinkCommand(SlashCommandInteractionEvent event) {
        Guild guild = event.getGuild();
        Member member = event.getMember();
        if (guild == null || member == null) {
            replyError(event, lang("error.guild-only"));
            return;
        }

        if (plugin.getConfig().getBoolean("discord-bot.role-required", false)) {
            String roleIdStr = plugin.getConfig().getString("discord-bot.role-id", "");
            if (!roleIdStr.isEmpty()) {
                Role role = guild.getRoleById(roleIdStr);
                if (role != null && !member.getRoles().contains(role)) {
                    replyError(event, lang("error.role-missing").replace("{role}", role.getAsMention()));
                    return;
                }
            }
        }

        long discordId = event.getUser().getIdLong();
        Map<String, Object> existingLink = getLink(discordId);

        if (existingLink != null && existingLink.get("minecraft_name") != null) {
            reply(event, lang("link.already-linked-title"),
                    lang("link.already-linked-description").replace("{minecraft}", existingLink.get("minecraft_name").toString()), Color.ORANGE);
            return;
        }

        boolean verification = plugin.getConfig().getBoolean("discord-bot.link-verification");
        OptionMapping option = event.getOption(verification ? "code" : "minecraft_username");
        if (option == null) {
            replyError(event, lang("error.provide-minecraft"));
            return;
        }

        UUID minecraftUuid;
        String minecraftName;
        if (verification) {
            LinkCodeManager.PendingLink pending = linkCodeManager.consume(option.getAsString());
            if (pending == null) {
                replyError(event, lang("error.invalid-code"));
                return;
            }
            minecraftUuid = pending.uuid();
            minecraftName = pending.playerName();
        } else {
            String pseudo = option.getAsString();
            minecraftUuid = MojangAPIManager.getUUIDFromUsername(pseudo);
            if (minecraftUuid == null) {
                replyError(event, lang("error.minecraft-not-found"));
                return;
            }
            String correctName = MojangAPIManager.getCorrectUsernameFromMojang(pseudo);
            minecraftName = correctName != null ? correctName : pseudo;
        }

        if (!dbManager.select(TABLE, "minecraft_uuid = ?", minecraftUuid.toString()).isEmpty()) {
            reply(event, lang("error.title"),
                    lang("error.minecraft-already-used").replace("{minecraft}", minecraftName), Color.ORANGE);
            return;
        }

        boolean success;
        if (existingLink == null) {
            Map<String, Object> data = new HashMap<>();
            data.put("id_discord", discordId);
            data.put("minecraft_name", minecraftName);
            data.put("minecraft_uuid", minecraftUuid.toString());
            success = dbManager.insert(TABLE, data);
        } else {
            Map<String, Object> updateData = new HashMap<>();
            updateData.put("minecraft_name", minecraftName);
            updateData.put("minecraft_uuid", minecraftUuid.toString());
            success = dbManager.update(TABLE, updateData, "id_discord = ?", discordId) > 0;
        }

        if (!success) {
            replySaveFailed(event);
            return;
        }

        if (addToWhitelist(minecraftUuid, minecraftName)) {
            discordBot.sendLog(plugin.getLangMessage("add.title"),
                    plugin.getLangMessage("add.description").replace("{player}", minecraftName));
        }

        Role linkedRole = getLinkedRole(guild);
        if (linkedRole != null) {
            guild.addRoleToMember(member, linkedRole).queue(null,
                    error -> plugin.getLogger().warning("Unable to give the linked role: " + error.getMessage()));
        }

        String desc = lang("link.success-description")
                .replace("{discordName}", event.getUser().getName())
                .replace("{discordId}", String.valueOf(discordId))
                .replace("{minecraft}", minecraftName)
                .replace("{uuid}", minecraftUuid.toString());
        EmbedBuilder embed = new EmbedBuilder()
                .setTitle(lang("link.success-title"))
                .setDescription(desc)
                .setColor(Color.GREEN)
                .setThumbnail("https://vzge.me/bust/256/" + minecraftUuid.toString().replace("-", ""));
        event.getHook().sendMessageEmbeds(embed.build()).queue();
    }

    private void handleUnlinkCommand(SlashCommandInteractionEvent event) {
        long discordId = event.getUser().getIdLong();
        Map<String, Object> link = getLink(discordId);
        if (link == null) {
            replyError(event, lang("unlink.not-linked"));
            return;
        }

        if (unlink(discordId, link, event.getGuild())) {
            reply(event, lang("unlink.success-title"),
                    lang("unlink.success-description").replace("{minecraft}", String.valueOf(link.get("minecraft_name"))), Color.GREEN);
        } else {
            replySaveFailed(event);
        }
    }

    private void handleAdminUnlinkCommand(SlashCommandInteractionEvent event) {
        if (!isAdmin(event)) {
            replyError(event, lang("admin-unlink.permission"));
            return;
        }

        OptionMapping userOption = event.getOption("user");
        if (userOption == null) {
            replyError(event, lang("error.provide-user"));
            return;
        }

        User targetUser = userOption.getAsUser();
        Map<String, Object> link = getLink(targetUser.getIdLong());
        if (link == null) {
            replyError(event, lang("admin-unlink.not-found").replace("{userName}", targetUser.getName()));
            return;
        }

        if (unlink(targetUser.getIdLong(), link, event.getGuild())) {
            reply(event, lang("admin-unlink.success-title"),
                    lang("admin-unlink.success-description").replace("{userName}", targetUser.getName()), Color.GREEN);
        } else {
            replySaveFailed(event);
        }
    }

    private void handleAdminAddToWhitelistCommand(SlashCommandInteractionEvent event) {
        if (!isAdmin(event)) {
            replyError(event, lang("admin-add-to-whitelist.permission"));
            return;
        }

        List<Map<String, Object>> results = dbManager.select(TABLE, null);
        if (results.isEmpty()) {
            replyError(event, lang("admin-add-to-whitelist.no-users"));
            return;
        }

        for (Map<String, Object> row : results) {
            Object minecraftName = row.get("minecraft_name");
            Object minecraftUuid = row.get("minecraft_uuid");

            if (minecraftName == null || minecraftUuid == null) {
                continue;
            }

            addToWhitelist(UUID.fromString(minecraftUuid.toString()), minecraftName.toString());
        }

        reply(event, lang("admin-add-to-whitelist.success-title"),
                lang("admin-add-to-whitelist.success-description"), Color.GREEN);
    }

    private void handleWhitelistCommand(SlashCommandInteractionEvent event) {
        if (!isAdmin(event)) {
            replyError(event, lang("whitelist.permission"));
            return;
        }

        String subcommand = event.getSubcommandName();
        if ("list".equals(subcommand)) {
            List<String> players = whitelistManager.getWhitelistedPlayers();
            String list = players.isEmpty() ? lang("whitelist.list-empty") : String.join(", ", players);
            if (list.length() > 4000) {
                list = list.substring(0, 4000) + "…";
            }
            reply(event, lang("whitelist.list-title"), list, Color.GREEN);
            return;
        }

        OptionMapping playerOption = event.getOption("player");
        if (playerOption == null) {
            replyError(event, lang("error.provide-minecraft"));
            return;
        }
        String playerName = playerOption.getAsString();

        if ("add".equals(subcommand)) {
            UUID uuid = MojangAPIManager.getUUIDFromUsername(playerName);
            if (uuid == null) {
                replyError(event, lang("whitelist.player-not-found").replace("{player}", playerName));
                return;
            }
            String correctName = MojangAPIManager.getCorrectUsernameFromMojang(playerName);
            String finalName = correctName != null ? correctName : playerName;

            if (whitelistManager.isWhitelisted(uuid)) {
                replyError(event, lang("whitelist.already-whitelisted").replace("{player}", finalName));
                return;
            }
            if (!whitelistManager.add(uuid, finalName)) {
                replySaveFailed(event);
                return;
            }

            discordBot.sendLog(plugin.getLangMessage("add.title"),
                    plugin.getLangMessage("add.description").replace("{player}", finalName));
            reply(event, lang("whitelist.success-title"), lang("whitelist.add-success").replace("{player}", finalName), Color.GREEN);
            return;
        }

        if ("remove".equals(subcommand)) {
            Map.Entry<UUID, String> target = null;
            for (Map.Entry<UUID, String> entry : whitelistManager.listWithNames().entrySet()) {
                if (entry.getValue().equalsIgnoreCase(playerName)) {
                    target = entry;
                    break;
                }
            }

            if (target == null) {
                replyError(event, lang("whitelist.not-whitelisted").replace("{player}", playerName));
                return;
            }

            removeFromWhitelist(target.getKey(), target.getValue());
            reply(event, lang("whitelist.success-title"), lang("whitelist.remove-success").replace("{player}", target.getValue()), Color.GREEN);
        }
    }
}
