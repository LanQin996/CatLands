package org.bukkit.craftbukkit.v1_12_R1.command;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.logging.Level;

import org.bukkit.command.CommandMap;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.craftbukkit.v1_12_R1.CraftServer;

import net.minecraft.server.dedicated.DedicatedServer;
import org.jline.reader.Candidate;
import org.jline.reader.Completer;
import org.jline.reader.LineReader;
import org.jline.reader.ParsedLine;
import org.bukkit.event.server.TabCompleteEvent;

public class ConsoleCommandCompleter implements Completer {
    private final DedicatedServer server;

    public ConsoleCommandCompleter(DedicatedServer server) {
        this.server = server;
    }

    @Override
    public void complete(LineReader reader, ParsedLine line, List<Candidate> candidates) {
        final String buffer = line.line();
        final boolean prefix = buffer.startsWith("/") && !buffer.contains(" ");
        // The console thread starts before CraftServer and the plugin manager are ready.
        CraftServer craft = server.server;
        if (craft == null || server.isServerStopped()) return;

        try {
            List<String> offers = server.callFromMainThread(() -> complete(craft.getConsoleSender(), buffer,
                    craft.getCommandMap(), craft.getCraftCommandMap())).get();
            for (String completion : offers) {
                if (completion.isEmpty()) {
                    continue;
                }

                candidates.add(new Candidate(prefix && !completion.startsWith("/") ? "/" + completion : completion));
            }
        } catch (ExecutionException e) {
            craft.getLogger().log(Level.WARNING, "Unhandled exception when tab completing", e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    static List<String> complete(ConsoleCommandSender sender, String buffer, CommandMap... maps) {
        String input = buffer.startsWith("/") ? buffer.substring(1) : buffer;
        Set<String> offers = new LinkedHashSet<>();
        for (CommandMap map : maps) {
            List<String> completions = map.tabComplete(sender, input);
            if (completions != null) offers.addAll(completions);
        }

        TabCompleteEvent event = new TabCompleteEvent(sender, buffer, new ArrayList<>(offers));
        sender.getServer().getPluginManager().callEvent(event);
        return event.isCancelled() ? Collections.emptyList() : event.getCompletions();
    }
}
