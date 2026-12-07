# NAT-Whitelist
![GitHub Actions](https://img.shields.io/github/actions/workflow/status/Nat0uille/NAT-Whitelist/main.yml?style=for-the-badge)
![License](https://img.shields.io/github/license/Nat0uille/NAT-Whitelist?style=for-the-badge)
![Modrinth Downloads](https://img.shields.io/modrinth/dt/nat-whitelist?style=for-the-badge&label=MODRINTH%20DOWNLOADS)
![Modrinth Game Versions](https://img.shields.io/modrinth/game-versions/nat-whitelist?style=for-the-badge)

![NAT WHITELIST BANNER](https://cdn.modrinth.com/data/cached_images/3668fef1486fe33343bcbdc792bddd742bec2787_0.webp)
## What is
NAT-Whitelist is a powerful and flexible whitelist management plugin for Minecraft servers. It allows server administrators to easily control who can join the server, with support for H2, MySQL and MariaDB databases.

## Features

- Add or remove players from the whitelist using commands
- Supports H2, MySQL and MariaDB for storing whitelist data
- Automatically fetches correct usernames from Mojang API
- Option to kick non-whitelisted players automatically
- Option to remove offline players from the whitelist
- Customizable messages using MiniMessage format
- Easy integration with Bukkit/Spigot servers
- All database and Mojang API calls run off the main thread: no more lag when adding or removing players
- Built-in Discord bot (replaces the old NAT-Whitelist-DiscordAddon): link Discord accounts, automatic whitelisting, logs, admin commands

## Commands

| Command                | Description                                 |
|------------------------|---------------------------------------------|
| `/whitelist add <name> <another name>`    | Adds a player to the whitelist            |
| `/whitelist remove <name> <another name>` | Removes a player from the whitelist        |
| `/whitelist list`          | Lists all whitelisted players              |
| `/whitelist reload`        | Reloads the plugin configuration           |
| `/whitelist enable`        | Enables the whitelist                      |
| `/whitelist disable`       | Disables the whitelist                     |
| `/whitelist admin <on\|off>` | Restricts the server to admins only (`natwhitelist.admin`/`natwhitelist.bypass`), overriding the normal whitelist |
| `/whitelist removeoffline` | Remove offlines players                    |

## Permissions

| Permission                   | Description                                      |
|------------------------------|--------------------------------------------------|
| `natwhitelist.reload`        | Allows you to reload the configuration           |
| `natwhitelist.add`           | Allows you to add a player to the whitelist      | 
| `natwhitelist.remove`        | Allows you to remove a player from the whitelist | 
| `natwhitelist.on`            | Enables the whitelist                            | 
| `natwhitelist.off`           | Allows you to disable the whitelist              | 
| `natwhitelist.removeoffline` | Allows offline players to be removed             | 
| `natwhitelist.bypass`        | Allows joining even without being whitelisted    |
| `natwhitelist.list`          | Allows you to list whitelisted players           |
| `natwhitelist.adminwhitelist` | Allows you to toggle the admin-only whitelist mode (`/whitelist admin on\|off`) |
| `natwhitelist.admin`         | Grants all NAT-Whitelist rights (inherits all of the above permissions), and is also the permission checked to let admins join while admin-only mode is active |
| `natwhitelist.*`             | Same as natwhitelist.admin                       |

## Discord bot

The Discord bot is built into the plugin: the separate NAT-Whitelist-DiscordAddon plugin is no longer needed. Existing links made with the addon are kept, as long as the plugin uses the same database.

### Setup

1. Create a bot on the [Discord developer portal](https://discord.com/developers/applications) and invite it to your server with the `bot` and `applications.commands` scopes.
2. In `config.yml`, set `discord-bot.enabled` to `true` and paste the bot token in `discord-bot.token`.
3. Restart the server, or run `/whitelist reload` (the bot is restarted with the new configuration).

### Discord commands

| Command | Who | Description |
|---------|-----|-------------|
| `/link <username>` or `/link <code>` | Everyone | Links your Discord account to your Minecraft account and adds you to the whitelist |
| `/unlink` | Everyone | Unlinks your own account (if `self-unlink` is enabled) |
| `/admin_unlink <user>` | Administrators | Unlinks a Discord member |
| `/admin_add_to_whitelist` | Administrators | Adds every linked account to the whitelist |
| `/whitelist add <player>` | Administrators | Adds a premium player to the whitelist (if `admin-commands` is enabled) |
| `/whitelist remove <player>` | Administrators | Removes a player from the whitelist (if `admin-commands` is enabled) |
| `/whitelist list` | Administrators | Lists the whitelisted players (if `admin-commands` is enabled) |

### Link verification

By default, `/link <username>` trusts the username given by the member. With `link-verification: true`, the member has to prove they own the Minecraft account:

1. The player tries to join the server and is kicked with a 6-digit code (valid for 10 minutes).
2. The player runs `/link <code>` on Discord.
3. Their accounts are linked and they are added to the whitelist.

Players already on the whitelist (for example added with `/whitelist add`) can still join without linking.

### Logs

Every whitelist event is sent by the bot as an embed in the `log-channel-id` channel: player added or removed, whitelist enabled or disabled, admin-only mode enabled or disabled, and non-whitelisted player refused. The old `discord-webhook-url` option has been removed.
