package me.everyone.silentium.client.api.nameprotect;

import java.util.ArrayList;
import java.util.List;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.module.impl.misc.NameProtectModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.MutableText;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;

public final class NameProtectUtil {
    public static final String PROTECTED_NAME = "Silentium";

    private NameProtectUtil() {
    }

    public static boolean isEnabled() {
        return SilentiumCore.getInstance().getModuleManager()
            .getByClass(NameProtectModule.class)
            .map(NameProtectModule::isEnabled)
            .orElse(false);
    }

    public static String protectString(String input) {
        if (!isEnabled() || input == null || input.isEmpty()) {
            return input;
        }

        String actual = getActualName();
        if (actual == null || actual.isEmpty() || actual.equals(PROTECTED_NAME) || !input.contains(actual)) {
            return input;
        }

        return input.replace(actual, PROTECTED_NAME);
    }

    public static Text protectText(Text text) {
        if (text == null || !isEnabled()) {
            return text;
        }

        return orderedTextToText(protectOrderedText(text.asOrderedText()));
    }

    public static OrderedText protectOrderedText(OrderedText orderedText) {
        if (orderedText == null || !isEnabled()) {
            return orderedText;
        }

        List<OrderedRun> runs = new ArrayList<>();
        StringBuilder builder = new StringBuilder();
        Style[] currentStyle = {null};

        orderedText.accept((index, style, codePoint) -> {
            if (currentStyle[0] == null) {
                currentStyle[0] = style;
            } else if (!currentStyle[0].equals(style)) {
                runs.add(new OrderedRun(builder.toString(), currentStyle[0]));
                builder.setLength(0);
                currentStyle[0] = style;
            }

            builder.appendCodePoint(codePoint);
            return true;
        });

        if (currentStyle[0] != null) {
            runs.add(new OrderedRun(builder.toString(), currentStyle[0]));
        }

        List<OrderedText> protectedRuns = new ArrayList<>(runs.size());
        for (OrderedRun run : runs) {
            protectedRuns.add(OrderedText.styledForwardsVisitedString(protectString(run.text()), run.style()));
        }
        return OrderedText.concat(protectedRuns);
    }

    private static Text orderedTextToText(OrderedText orderedText) {
        MutableText result = Text.empty();
        StringBuilder builder = new StringBuilder();
        Style[] currentStyle = {null};

        orderedText.accept((index, style, codePoint) -> {
            if (currentStyle[0] == null) {
                currentStyle[0] = style;
            } else if (!currentStyle[0].equals(style)) {
                result.append(Text.literal(builder.toString()).setStyle(currentStyle[0]));
                builder.setLength(0);
                currentStyle[0] = style;
            }

            builder.appendCodePoint(codePoint);
            return true;
        });

        if (currentStyle[0] != null) {
            result.append(Text.literal(builder.toString()).setStyle(currentStyle[0]));
        }

        return result;
    }

    private static String getActualName() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) {
            return client.player.getGameProfile().getName();
        }

        return client.getSession() != null ? client.getSession().getUsername() : null;
    }

    private record OrderedRun(String text, Style style) {
    }
}
