package me.everyone.silentium.client.util;

import java.util.Collection;
import java.util.OptionalDouble;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.scoreboard.ReadableScoreboardScore;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardDisplaySlot;
import net.minecraft.scoreboard.ScoreboardEntry;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.scoreboard.ScoreHolder;
import net.minecraft.scoreboard.Team;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * Reads a player's HP from the server-side scoreboard on Really World
 * (mc.reallyworld.ru) — the server pushes {@code Nick: §619} style lines
 * that override the vanilla {@code entity.getHealth()} value (which stays
 * at max for other players in default MC).
 *
 * Sources tried, in order:
 *   1. {@link ScoreboardDisplaySlot#BELOW_NAME} objective — score is the HP
 *   2. Team suffix — trailing number after stripping formatting
 *   3. Sidebar objective entries — line whose display text contains the nick
 *      followed by ": <number>"
 */
public final class ServerHpUtil {

    /** Substring match against the currently-connected server address. */
    private static final String[] MATCHING_HOSTS = {
        "reallyworld"
    };

    /** {@code Nick: <optional colour codes><digits>}. Handles §/& colour codes. */
    private static final Pattern NICK_HP_PATTERN =
        Pattern.compile("(?i)([A-Za-z0-9_]{2,16})\\s*[:\\-]\\s*(?:[§&][0-9a-fk-orA-FK-OR])*\\s*(\\d+(?:\\.\\d+)?)");

    /** Bare trailing number, used for team-suffix parsing. */
    private static final Pattern TRAILING_NUMBER =
        Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(?:[hхHХ][pпPП])?\\s*$");

    private ServerHpUtil() {
    }

    /** True when the connected server address matches one of the known hosts. */
    public static boolean isSupportedServer() {
        MinecraftClient client = MinecraftClient.getInstance();
        ServerInfo info = client.getCurrentServerEntry();
        if (info == null || info.address == null) {
            return false;
        }
        String host = info.address.toLowerCase(java.util.Locale.ROOT);
        for (String needle : MATCHING_HOSTS) {
            if (host.contains(needle)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Returns the scoreboard-reported HP for {@code playerName}, or an empty
     * optional if nothing usable is found. Only checks when {@link #isSupportedServer()}.
     */
    public static OptionalDouble getServerHp(String playerName) {
        if (playerName == null || playerName.isEmpty() || !isSupportedServer()) {
            return OptionalDouble.empty();
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null) {
            return OptionalDouble.empty();
        }
        Scoreboard scoreboard = client.world.getScoreboard();
        if (scoreboard == null) {
            return OptionalDouble.empty();
        }

        // 1) BELOW_NAME objective — first the numeric score, then the entry
        // display text (some servers set score=0 but write "§619" as display).
        ScoreboardObjective belowName = scoreboard.getObjectiveForSlot(ScoreboardDisplaySlot.BELOW_NAME);
        if (belowName != null) {
            ReadableScoreboardScore rawScore = scoreboard.getScore(ScoreHolder.fromName(playerName), belowName);
            if (rawScore != null && rawScore.getScore() != 0) {
                return OptionalDouble.of(rawScore.getScore());
            }
            // display text parse — this is what vanilla renders under the nametag.
            OptionalDouble textHp = numberFromEntries(scoreboard.getScoreboardEntries(belowName), playerName);
            if (textHp.isPresent()) {
                return textHp;
            }
        }

        // 2) Team suffix / prefix — some servers push HP into the suffix.
        Team team = scoreboard.getScoreHolderTeam(playerName);
        if (team != null) {
            OptionalDouble fromTeam = numberFromText(team.getSuffix());
            if (fromTeam.isPresent()) return fromTeam;
            fromTeam = numberFromText(team.getPrefix());
            if (fromTeam.isPresent()) return fromTeam;
        }

        // 3) Sidebar entries — scan for a "Nick: <hp>" line.
        ScoreboardObjective sidebar = scoreboard.getObjectiveForSlot(ScoreboardDisplaySlot.SIDEBAR);
        if (sidebar != null) {
            OptionalDouble fromSidebar = matchInEntries(scoreboard.getScoreboardEntries(sidebar), playerName);
            if (fromSidebar.isPresent()) return fromSidebar;
        }

        // 4) Fallback — walk all objectives (some servers use a non-sidebar list).
        for (ScoreboardObjective obj : scoreboard.getObjectives()) {
            if (obj == sidebar) continue;
            OptionalDouble hit = matchInEntries(scoreboard.getScoreboardEntries(obj), playerName);
            if (hit.isPresent()) return hit;
        }

        return OptionalDouble.empty();
    }

    private static OptionalDouble scoreForSlot(Scoreboard scoreboard, ScoreboardDisplaySlot slot, String playerName) {
        ScoreboardObjective obj = scoreboard.getObjectiveForSlot(slot);
        if (obj == null) return OptionalDouble.empty();
        ReadableScoreboardScore score = scoreboard.getScore(ScoreHolder.fromName(playerName), obj);
        if (score == null) return OptionalDouble.empty();
        return OptionalDouble.of(score.getScore());
    }

    private static OptionalDouble matchInEntries(Collection<ScoreboardEntry> entries, String playerName) {
        if (entries == null) return OptionalDouble.empty();
        String needle = playerName.toLowerCase(java.util.Locale.ROOT);
        for (ScoreboardEntry entry : entries) {
            String rawName = entry.owner();
            Text display = entry.display();
            String displayStr = display != null ? Formatting.strip(display.getString()) : "";
            String plain = Formatting.strip(rawName != null ? rawName : "");
            String combined = (plain + " " + displayStr).toLowerCase(java.util.Locale.ROOT);
            if (!combined.contains(needle)) continue;

            // First try the pattern "Nick: number" in the combined text.
            Matcher m = NICK_HP_PATTERN.matcher(plain + " " + displayStr);
            while (m.find()) {
                if (m.group(1).equalsIgnoreCase(playerName)) {
                    try {
                        return OptionalDouble.of(Double.parseDouble(m.group(2)));
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
            // Otherwise fall back to the entry's integer score.
            return OptionalDouble.of(entry.value());
        }
        return OptionalDouble.empty();
    }

    /**
     * For entries whose owner matches the player, read the display text and
     * extract any trailing / bare number — this is what the vanilla nametag
     * shows below the name when a BELOW_NAME objective is set.
     */
    private static OptionalDouble numberFromEntries(Collection<ScoreboardEntry> entries, String playerName) {
        if (entries == null) return OptionalDouble.empty();
        for (ScoreboardEntry entry : entries) {
            String owner = entry.owner();
            if (owner == null || !owner.equalsIgnoreCase(playerName)) continue;
            Text display = entry.display();
            OptionalDouble n = numberFromText(display);
            if (n.isPresent()) return n;
            // fall back to the entry's own score value in case display text is blank.
            if (entry.value() != 0) return OptionalDouble.of(entry.value());
        }
        return OptionalDouble.empty();
    }

    private static OptionalDouble numberFromText(Text text) {
        if (text == null) return OptionalDouble.empty();
        String stripped = Formatting.strip(text.getString());
        if (stripped == null || stripped.isEmpty()) return OptionalDouble.empty();
        Matcher m = TRAILING_NUMBER.matcher(stripped.trim());
        if (m.find()) {
            try {
                return OptionalDouble.of(Double.parseDouble(m.group(1)));
            } catch (NumberFormatException ignored) {
            }
        }
        return OptionalDouble.empty();
    }
}
