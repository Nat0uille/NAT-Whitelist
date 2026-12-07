package fr.Nat0uille.NATWhitelist.Discord;

import fr.Nat0uille.NATWhitelist.DatabaseManager;
import fr.Nat0uille.NATWhitelist.Main;
import fr.Nat0uille.NATWhitelist.WhitelistHandler;
import fr.Nat0uille.NATWhitelist.WhitelistManager;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Activity;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.session.ReadyEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.interactions.commands.DefaultMemberPermissions;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;
import net.dv8tion.jda.api.requests.GatewayIntent;
import org.bukkit.Bukkit;
import org.bukkit.scheduler.BukkitTask;

import java.awt.Color;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public class DiscordBot extends ListenerAdapter {

    private final Main plugin;
    private final DatabaseManager dbManager;
    private final WhitelistManager whitelistManager;
    private final WhitelistHandler whitelistHandler;
    private final LinkCodeManager linkCodeManager;
    private volatile JDA jda;
    private BukkitTask statusTask;
    private String lastStatus;

    public DiscordBot(Main plugin, DatabaseManager dbManager, WhitelistManager whitelistManager,
                      WhitelistHandler whitelistHandler, LinkCodeManager linkCodeManager) {
        this.plugin = plugin;
        this.dbManager = dbManager;
        this.whitelistManager = whitelistManager;
        this.whitelistHandler = whitelistHandler;
        this.linkCodeManager = linkCodeManager;
    }

    public boolean connect(String token) {
        try {
            JDABuilder builder = JDABuilder.createDefault(token)
                    .addEventListeners(this, new SlashCommandListener(plugin, this, dbManager, whitelistManager, whitelistHandler, linkCodeManager));
            if (plugin.getConfig().getBoolean("discord-bot.unlink-on-leave")) {
                builder.enableIntents(GatewayIntent.GUILD_MEMBERS);
            }
            jda = builder.build();
            statusTask = Bukkit.getScheduler().runTaskTimer(plugin, this::updateStatus, 0L, 600L);
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    private void updateStatus() {
        String status = plugin.getConfig().getString("discord-bot.status", "")
                .replace("{online}", String.valueOf(Bukkit.getOnlinePlayers().size()))
                .replace("{max}", String.valueOf(Bukkit.getMaxPlayers()));
        if (jda == null || status.equals(lastStatus)) {
            return;
        }
        lastStatus = status;
        jda.getPresence().setActivity(status.isBlank() ? null : Activity.playing(status));
    }

    @Override
    public void onReady(ReadyEvent event) {
        boolean verification = plugin.getConfig().getBoolean("discord-bot.link-verification");

        List<CommandData> commands = new ArrayList<>();
        commands.add(Commands.slash("link", plugin.getLangMessage("discord-bot.command.link.description"))
                .addOption(OptionType.STRING,
                        verification ? "code" : "minecraft_username",
                        plugin.getLangMessage(verification ? "discord-bot.command.link.option-code" : "discord-bot.command.link.option-pseudo"),
                        true));
        commands.add(Commands.slash("admin_unlink", plugin.getLangMessage("discord-bot.command.admin-unlink.description"))
                .addOption(OptionType.USER, "user", plugin.getLangMessage("discord-bot.command.admin-unlink.option-user"), true));
        commands.add(Commands.slash("admin_add_to_whitelist", plugin.getLangMessage("discord-bot.command.admin-add-to-whitelist.description")));

        if (plugin.getConfig().getBoolean("discord-bot.self-unlink", true)) {
            commands.add(Commands.slash("unlink", plugin.getLangMessage("discord-bot.command.unlink.description")));
        }

        if (plugin.getConfig().getBoolean("discord-bot.admin-commands", true)) {
            String playerOption = plugin.getLangMessage("discord-bot.command.whitelist.option-player");
            commands.add(Commands.slash("whitelist", plugin.getLangMessage("discord-bot.command.whitelist.description"))
                    .addSubcommands(
                            new SubcommandData("add", plugin.getLangMessage("discord-bot.command.whitelist.add-description"))
                                    .addOption(OptionType.STRING, "player", playerOption, true),
                            new SubcommandData("remove", plugin.getLangMessage("discord-bot.command.whitelist.remove-description"))
                                    .addOption(OptionType.STRING, "player", playerOption, true),
                            new SubcommandData("list", plugin.getLangMessage("discord-bot.command.whitelist.list-description")))
                    .setDefaultPermissions(DefaultMemberPermissions.enabledFor(Permission.ADMINISTRATOR)));
        }

        event.getJDA().updateCommands().addCommands(commands).queue();
    }

    public void sendLog(String title, String description) {
        String channelId = plugin.getConfig().getString("discord-bot.log-channel-id", "");
        if (jda == null || channelId == null || channelId.isBlank()) {
            return;
        }

        TextChannel channel = jda.getTextChannelById(channelId);
        if (channel == null) {
            return;
        }

        EmbedBuilder embed = new EmbedBuilder()
                .setTitle(title)
                .setDescription(description)
                .setColor(new Color(0xC80000))
                .setFooter("NAT-Whitelist", "https://i.imgur.com/qxAdLlM.jpeg")
                .setTimestamp(Instant.now());
        channel.sendMessageEmbeds(embed.build()).queue();
    }

    public void disconnect() {
        if (statusTask != null) {
            statusTask.cancel();
            statusTask = null;
        }
        if (jda != null) {
            jda.shutdown();
            jda = null;
        }
    }
}
