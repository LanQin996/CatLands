/*
 * Minecraft Forge
 * Copyright (c) 2016-2020.
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation version 2.1
 * of the License.
 *
 * This library is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with this library; if not, write to the Free Software
 * Foundation, Inc., 51 Franklin Street, Fifth Floor, Boston, MA  02110-1301  USA
 */

package net.minecraftforge.server.terminalconsole;

import javax.annotation.Nullable;

import org.apache.logging.log4j.Level;
import org.catlands.bootstrap.ConsoleStyle;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.config.plugins.Plugin;
import org.apache.logging.log4j.core.layout.PatternLayout;
import org.apache.logging.log4j.core.pattern.ConverterKeys;
import org.apache.logging.log4j.core.pattern.HighlightConverter;
import org.apache.logging.log4j.core.pattern.LogEventPatternConverter;
import org.apache.logging.log4j.core.pattern.PatternConverter;
import org.apache.logging.log4j.core.pattern.PatternFormatter;
import org.apache.logging.log4j.core.pattern.PatternParser;
import org.apache.logging.log4j.util.PerformanceSensitive;

import java.util.List;

/**
 * A simplified version of {@link HighlightConverter} that uses
 * {@link TerminalConsoleAppender} to detect if Ansi escape codes can be used
 * to highlight errors and warnings in the console.
 *
 * <p>If configured, it will mark all logged errors with a red color and all
 * warnings with a yellow color. It can be only used together with
 * {@link TerminalConsoleAppender}.</p>
 *
 * <p>{@link TerminalConsoleAppender#ANSI_OVERRIDE_PROPERTY} may be used
 * to force the use of ANSI colors even in unsupported environments.</p>
 *
 * <p>The server console layout also uses this converter for individual fields, so
 * log files and the GUI always receive the unmodified messages.</p>
 *
 * <p><b>Example usage:</b> {@code %highlightError{%level: %message}}</p>
 */
@Plugin(name = "highlightError", category = PatternConverter.CATEGORY)
@ConverterKeys({ "highlightError", "catlands" })
@PerformanceSensitive("allocation")
public class HighlightErrorConverter extends LogEventPatternConverter
{
    private enum Field { CONTEXT, LEVEL, SOURCE, MESSAGE }

    private final List<PatternFormatter> formatters;
    private final Field field;

    protected HighlightErrorConverter(List<PatternFormatter> formatters)
    {
        this(formatters, Field.MESSAGE);
    }

    private HighlightErrorConverter(List<PatternFormatter> formatters, Field field)
    {
        super("highlightError", null);
        this.formatters = formatters;
        this.field = field;
    }

    private String style(LogEvent event)
    {
        if (field == Field.CONTEXT) return ConsoleStyle.MUTED;
        if (field == Field.SOURCE) {
            String logger = event.getLoggerName();
            if ("CatLands".equals(logger)) return ConsoleStyle.BRAND;
            if (logger == null || logger.isEmpty() || logger.startsWith("net.minecraft.") || logger.startsWith("com.mojang."))
                return ConsoleStyle.MUTED;
            if (logger.startsWith("FML") || logger.equals("Foundation")) return ConsoleStyle.BLUE;
            return ConsoleStyle.PURPLE;
        }
        Level level = event.getLevel();
        if (level.isMoreSpecificThan(Level.ERROR)) return ConsoleStyle.RED;
        if (level.isMoreSpecificThan(Level.WARN)) return ConsoleStyle.GOLD;
        if (field == Field.LEVEL) return level == Level.INFO ? ConsoleStyle.CYAN : ConsoleStyle.MUTED;
        if (event.getMarker() == null || !"CatLands".equals(event.getLoggerName())) return null;
        return switch (event.getMarker().getName()) {
            case "CATLANDS_READY" -> ConsoleStyle.GREEN;
            case "CATLANDS_EULA" -> ConsoleStyle.GOLD;
            case "CATLANDS_PLUGINS" -> ConsoleStyle.PURPLE;
            case "CATLANDS_MODS" -> ConsoleStyle.BLUE;
            case "CATLANDS_WORLDS", "CATLANDS_COMMANDS" -> ConsoleStyle.CYAN;
            default -> null;
        };
    }

    @Override
    public void format(LogEvent event, StringBuilder toAppendTo)
    {
        String color = TerminalConsoleAppender.isAnsiSupported() ? style(event) : null;
        int start = toAppendTo.length();
        if (color != null) toAppendTo.append(color);
        int end = toAppendTo.length();
        for (int i = 0, size = formatters.size(); i < size; i++) {
            formatters.get(i).format(event, toAppendTo);
        }
        if (color != null) {
            if (toAppendTo.length() == end) toAppendTo.setLength(start);
            else toAppendTo.append(ConsoleStyle.RESET);
        }
    }

    @Override
    public boolean handlesThrowable()
    {
        for (final PatternFormatter formatter : formatters)
        {
            if (formatter.handlesThrowable())
            {
                return true;
            }
        }
        return false;
    }

    /**
     * Gets a new instance of the {@link HighlightErrorConverter} with the
     * specified options.
     *
     * @param config The current configuration
     * @param options The pattern options
     * @return The new instance
     */
    @Nullable
    public static HighlightErrorConverter newInstance(Configuration config, String[] options)
    {
        if (options.length < 1 || options.length > 2)
        {
            LOGGER.error("Incorrect number of options on highlightError. Expected 1 or 2 received " + options.length);
            return null;
        }
        if (options[0] == null)
        {
            LOGGER.error("No pattern supplied on highlightError");
            return null;
        }

        PatternParser parser = PatternLayout.createPatternParser(config);
        List<PatternFormatter> formatters = parser.parse(options[0]);
        if (options.length == 1) return new HighlightErrorConverter(formatters);
        try {
            return new HighlightErrorConverter(formatters, Field.valueOf(options[1]));
        } catch (IllegalArgumentException invalid) {
            LOGGER.error("Unknown CatLands console field: {}", options[1]);
            return null;
        }
    }

}
