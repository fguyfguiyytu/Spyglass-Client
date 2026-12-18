package com.spyglass.client.config;

import net.minecraft.client.Minecraft;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommand;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.BlockPos;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * Client-side command interface for configuration presets:
 * {@code /spyglassconfig <list|current|save|create|read|switch|delete|refresh>}.
 * All file operations are executed asynchronously by {@link ConfigManager}.
 */
public final class ConfigCommand implements ICommand {
    private static final String PREFIX = EnumChatFormatting.AQUA + "[Spyglass Config] " + EnumChatFormatting.RESET;
    private static final List<String> SUBCOMMANDS = Collections.unmodifiableList(Arrays.asList(
            "list", "current", "save", "create", "read", "switch", "delete", "refresh", "help"));

    private final ConfigManager configManager;

    public ConfigCommand(ConfigManager configManager) {
        this.configManager = Objects.requireNonNull(configManager, "Config manager must not be null");
    }

    @Override
    public String getCommandName() {
        return "spyglassconfig";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/spyglassconfig <list|current|save|create <name>|read <name>|switch <name>|delete <name>|refresh|help>";
    }

    @Override
    public List<String> getCommandAliases() {
        return Arrays.asList("sgconfig", "sgc");
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) throws CommandException {
        if (args == null || args.length == 0 || "help".equalsIgnoreCase(args[0])) {
            send(sender, getCommandUsage(sender));
            send(sender, "Presets are also saved asynchronously when ClickGUI or HUD Editor closes.");
            return;
        }
        String action = args[0].toLowerCase(Locale.ROOT);
        if ("list".equals(action)) {
            sendPresetList(sender);
        } else if ("current".equals(action)) {
            ConfigPresetInfo active = configManager.getActivePreset();
            if (active == null) {
                send(sender, configManager.isReady() ? "No active preset." : "Configuration is still loading...");
            } else {
                send(sender, "Active preset: " + active.getDisplayName() + " (" + active.getId() + ")");
            }
        } else if ("save".equals(action)) {
            sendAsyncResult(sender, configManager.saveActiveAsync());
        } else if ("refresh".equals(action)) {
            sendAsyncResult(sender, configManager.refreshPresetsAsync());
        } else if ("create".equals(action)) {
            String name = joinArgs(args, 1);
            if (name == null) {
                send(sender, "Usage: /spyglassconfig create <preset name>");
                return;
            }
            sendAsyncResult(sender, configManager.createPresetAsync(name));
        } else if ("read".equals(action)) {
            String name = joinArgs(args, 1);
            if (name == null) {
                send(sender, "Usage: /spyglassconfig read <preset id or name>");
                return;
            }
            attachSummary(sender, configManager.readPresetAsync(name));
        } else if ("switch".equals(action) || "load".equals(action)) {
            String name = joinArgs(args, 1);
            if (name == null) {
                send(sender, "Usage: /spyglassconfig switch <preset id or name>");
                return;
            }
            sendAsyncResult(sender, configManager.switchPresetAsync(name));
        } else if ("delete".equals(action) || "remove".equals(action)) {
            String name = joinArgs(args, 1);
            if (name == null) {
                send(sender, "Usage: /spyglassconfig delete <preset id or name>");
                return;
            }
            sendAsyncResult(sender, configManager.deletePresetAsync(name));
        } else {
            send(sender, "Unknown action '" + action + "'. " + getCommandUsage(sender));
        }
    }

    private void sendPresetList(ICommandSender sender) {
        List<ConfigPresetInfo> presets = configManager.getPresets();
        if (presets.isEmpty()) {
            send(sender, configManager.isReady() ? "No saved presets." : "Configuration is still loading...");
            return;
        }
        String activeId = configManager.getActivePresetId();
        StringBuilder builder = new StringBuilder("Presets (" + presets.size() + "): ");
        for (int index = 0; index < presets.size(); index++) {
            ConfigPresetInfo info = presets.get(index);
            if (index > 0) {
                builder.append(", ");
            }
            if (info.getId().equals(activeId)) {
                builder.append("*");
            }
            builder.append(info.getDisplayName()).append(" [").append(info.getId()).append("]");
        }
        send(sender, builder.toString());
    }

    private void sendAsyncResult(ICommandSender sender, CompletableFuture<? extends ConfigResult<?>> future) {
        future.whenComplete((result, error) -> {
            String message;
            if (error != null) {
                message = "Configuration operation failed: " + safeMessage(error);
            } else if (result == null) {
                message = "Configuration operation returned no result";
            } else if (!result.isSuccess()) {
                message = "Failed: " + result.getMessage();
            } else {
                message = result.getMessage();
                if (!result.getWarnings().isEmpty()) {
                    message += " (" + result.getWarnings().size() + " warning(s), see log)";
                }
            }
            deliver(sender, message);
        });
    }

    private void attachSummary(ICommandSender sender, CompletableFuture<ConfigResult<ConfigSnapshot>> future) {
        future.whenComplete((result, error) -> {
            if (error != null) {
                deliver(sender, "Could not read preset: " + safeMessage(error));
            } else if (result == null || !result.isSuccess()) {
                deliver(sender, "Failed: " + (result == null ? "no result" : result.getMessage()));
            } else {
                ConfigSnapshot snapshot = result.getValue();
                int modules = snapshot.getModules().size();
                int enabledModules = 0;
                for (ConfigSnapshot.ModuleValues values : snapshot.getModules().values()) {
                    if (values.getEnabled() != null && values.getEnabled().booleanValue()) {
                        enabledModules++;
                    }
                }
                int huds = snapshot.getHuds().size();
                deliver(sender, result.getMessage() + ": " + modules + " module(s), "
                        + enabledModules + " enabled, " + huds + " HUD component(s)");
            }
        });
    }

    private static void deliver(ICommandSender sender, String message) {
        final String formatted = PREFIX + message;
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft != null) {
            minecraft.addScheduledTask(new Runnable() {
                @Override
                public void run() {
                    send(sender, formatted);
                }
            });
        } else {
            sendRaw(sender, formatted);
        }
    }

    private static void send(ICommandSender sender, String message) {
        sendRaw(sender, PREFIX + message);
    }

    private static void sendRaw(ICommandSender sender, String message) {
        if (sender != null) {
            sender.addChatMessage(new ChatComponentText(message));
        }
    }

    private static String joinArgs(String[] args, int start) {
        if (args.length <= start) {
            return null;
        }
        StringBuilder joined = new StringBuilder();
        for (int index = start; index < args.length; index++) {
            if (args[index] == null || args[index].trim().isEmpty()) {
                continue;
            }
            if (joined.length() > 0) {
                joined.append(' ');
            }
            joined.append(args[index].trim());
        }
        return joined.length() == 0 ? null : joined.toString();
    }

    private static String safeMessage(Throwable error) {
        String message = error.getMessage();
        return message == null || message.isEmpty() ? error.getClass().getSimpleName() : message;
    }

    @Override
    public boolean canCommandSenderUseCommand(ICommandSender sender) {
        return true;
    }

    @Override
    public List<String> addTabCompletionOptions(ICommandSender sender, String[] args, BlockPos pos) {
        if (args == null || args.length == 0) {
            return Collections.emptyList();
        }
        if (args.length == 1) {
            return matching(SUBCOMMANDS, args[0]);
        }
        if (args.length == 2) {
            String action = args[0].toLowerCase(Locale.ROOT);
            if ("switch".equals(action) || "load".equals(action) || "read".equals(action)
                    || "delete".equals(action) || "remove".equals(action)) {
                List<String> candidates = new ArrayList<String>();
                for (ConfigPresetInfo info : configManager.getPresets()) {
                    candidates.add(info.getId());
                }
                return matching(candidates, args[1]);
            }
        }
        return Collections.emptyList();
    }

    private static List<String> matching(List<String> candidates, String prefix) {
        String wanted = prefix == null ? "" : prefix.toLowerCase(Locale.ROOT);
        List<String> result = new ArrayList<String>();
        for (String candidate : candidates) {
            if (candidate.toLowerCase(Locale.ROOT).startsWith(wanted)) {
                result.add(candidate);
            }
        }
        return result;
    }

    @Override
    public boolean isUsernameIndex(String[] args, int index) {
        return false;
    }

    @Override
    public int compareTo(ICommand other) {
        return getCommandName().compareTo(other == null ? "" : other.getCommandName());
    }
}
