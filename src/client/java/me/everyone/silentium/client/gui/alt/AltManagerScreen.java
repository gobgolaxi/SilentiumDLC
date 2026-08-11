package me.everyone.silentium.client.gui.alt;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.theme.Theme;
import me.everyone.silentium.client.gui.mainmenu.CustomButton;
import me.everyone.silentium.client.util.AnimationUtil;
import me.everyone.silentium.client.util.font.FontRenderer;
import me.everyone.silentium.client.util.font.Fonts;
import me.everyone.silentium.client.util.render.ColorUtil;
import me.everyone.silentium.client.util.render.RenderUtil;
import me.everyone.silentium.client.util.render.ScissorUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.texture.PlayerSkinProvider;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Uuids;
import com.mojang.authlib.GameProfile;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

public final class AltManagerScreen extends Screen {
    private static final float PANEL_W = 300.0F;
    private static final float ROW_H = 40.0F;
    private static final float ROW_GAP = 4.0F;
    private static final float ROW_ROUND = 8.0F;
    private static final float HEAD_SIZE = 26.0F;
    private static final float HEAD_ROUND = 6.0F;
    private static final float INPUT_H = 28.0F;
    private static final float INPUT_ROUND = 7.0F;
    private static final float BTN_H = 28.0F;
    private static final float BTN_GAP = 5.0F;
    private static final float BTN_ROUND = 7.0F;
    private static final float PAD = 14.0F;

    private final Screen parent;
    private String selectedAlt;
    private float scroll;
    private float scrollTarget;
    private float openAnim;
    private float time;
    private long lastFrameNanos;

    private float titleAppearAnim;
    private float subtitleAppearAnim;
    private float inputAppearAnim;

    private final Map<String, Float> rowYAnims = new HashMap<>();

    private final Map<String, Float> rowHoverAnims = new HashMap<>();

    private final Map<String, Float> pinHoverAnims = new HashMap<>();

    private StringBuilder inputText = new StringBuilder();
    private boolean inputFocused;
    private float cursorBlink;

    private CustomButton addBtn;
    private CustomButton useTypedBtn;
    private CustomButton useSelectedBtn;
    private CustomButton removeBtn;
    private CustomButton backBtn;

    public AltManagerScreen(Screen parent) {
        super(Text.literal("Alt Manager"));
        this.parent = parent;
        this.selectedAlt = SilentiumCore.getInstance().getAltManager().getSelectedAlt();
    }

    private void selectAlt(String name) {
        selectedAlt = name;
        SilentiumCore.getInstance().getAltManager().setSelectedAlt(name);
    }

    @Override
    protected void init() {
        lastFrameNanos = System.nanoTime();
        time = 0.0F;
        openAnim = 0.0F;
        titleAppearAnim = 0.0F;
        subtitleAppearAnim = 0.0F;
        inputAppearAnim = 0.0F;
        rowYAnims.clear();
        rowHoverAnims.clear();
        pinHoverAnims.clear();

        addBtn = new CustomButton("Add", () -> {
            String name = inputText.toString();
            if (SilentiumCore.getInstance().getAltManager().add(name)) {
                selectAlt(name.trim());
                inputText.setLength(0);
            }
        });

        useTypedBtn = new CustomButton("Use Typed", () -> {
            String name = inputText.toString();
            if (SilentiumCore.getInstance().getAltManager().switchTo(name)) {
                SilentiumCore.getInstance().getAltManager().add(name);
                selectAlt(name.trim());
                inputText.setLength(0);
            }
        });

        useSelectedBtn = new CustomButton("Use Selected", () -> {
            if (selectedAlt != null) {
                SilentiumCore.getInstance().getAltManager().switchTo(selectedAlt);
            }
        });

        removeBtn = new CustomButton("Remove", () -> {
            if (selectedAlt != null && SilentiumCore.getInstance().getAltManager().remove(selectedAlt)) {
                rowYAnims.remove(selectedAlt);
                rowHoverAnims.remove(selectedAlt);
                pinHoverAnims.remove(selectedAlt);
                selectAlt(null);
            }
        });

        backBtn = new CustomButton("Back", this::close);

        addBtn.setAppearDelay(0.25F);
        useTypedBtn.setAppearDelay(0.30F);
        useSelectedBtn.setAppearDelay(0.35F);
        removeBtn.setAppearDelay(0.40F);
        backBtn.setAppearDelay(0.45F);

        layoutButtons();
    }

    private void layoutButtons() {
        float panelX = (width - PANEL_W) * 0.5F;
        float btnW = (PANEL_W - PAD * 2 - BTN_GAP * 2) / 3.0F;
        float topBtnY = getInputY() + INPUT_H + 8.0F;

        addBtn.setPosition(panelX + PAD, topBtnY, btnW, BTN_H);
        useTypedBtn.setPosition(panelX + PAD + btnW + BTN_GAP, topBtnY, btnW, BTN_H);
        useSelectedBtn.setPosition(panelX + PAD + (btnW + BTN_GAP) * 2, topBtnY, btnW, BTN_H);

        float bottomY = height - PAD - BTN_H - 8.0F;
        float halfW = (PANEL_W - PAD * 2 - BTN_GAP) * 0.5F;
        removeBtn.setPosition(panelX + PAD, bottomY, halfW, BTN_H);
        backBtn.setPosition(panelX + PAD + halfW + BTN_GAP, bottomY, halfW, BTN_H);
    }

    private float getInputY() {
        return 60.0F;
    }

    private float getListTop() {
        return getInputY() + INPUT_H + 8.0F + BTN_H + 10.0F;
    }

    private float getListBottom() {
        return height - PAD - BTN_H - 18.0F;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float tickDelta) {
        long now = System.nanoTime();
        float dt = Math.min((now - lastFrameNanos) / 1_000_000_000.0F, 0.05F);
        lastFrameNanos = now;

        openAnim = AnimationUtil.fast(openAnim, 1.0F, dt, 6.0F);
        time += dt;
        cursorBlink += dt;
        float alpha = openAnim;

        titleAppearAnim = AnimationUtil.fast(titleAppearAnim, time >= 0.05F ? 1.0F : 0.0F, dt, 5.0F);
        subtitleAppearAnim = AnimationUtil.fast(subtitleAppearAnim, time >= 0.12F ? 1.0F : 0.0F, dt, 5.0F);
        inputAppearAnim = AnimationUtil.fast(inputAppearAnim, time >= 0.18F ? 1.0F : 0.0F, dt, 5.0F);

        Theme theme = SilentiumCore.getInstance().getThemeManager().getCurrentTheme();
        int acc = theme.accent();
        int accSec = theme.accentSecondary();
        int accHi = theme.accentHi();
        int frameBg = theme.frameBg();
        int frameBgHi = theme.frameBgHi();
        int cardBg = theme.cardBg();
        int cText = theme.clickGuiText();
        int cTextSub = theme.textSecondary();

        RenderUtil.drawMenuRaysBackground(width, height, time, acc, accSec);

        float panelX = (width - PANEL_W) * 0.5F;

        float titleSlide = (1.0F - titleAppearAnim) * -12.0F;
        float titleAlpha = alpha * titleAppearAnim;
        FontRenderer titleFont = Fonts.quicksand().bold(18);
        String titleText = "Alt Manager";
        float titleW = titleFont.getWidth(titleText);
        titleFont.drawHorizontalGradient(context, titleText,
                (width - titleW) * 0.5F, 18.0F + titleSlide,
                ColorUtil.withAlpha(acc, (int) (255 * titleAlpha)),
                ColorUtil.withAlpha(accHi, (int) (255 * titleAlpha)));

        float subSlide = (1.0F - subtitleAppearAnim) * -10.0F;
        float subAlpha = alpha * subtitleAppearAnim;
        FontRenderer subFont = Fonts.quicksand().regular(9);
        String currentUser = "Current: " + MinecraftClient.getInstance().getSession().getUsername();
        subFont.draw(context, currentUser,
                (width - subFont.getWidth(currentUser)) * 0.5F, 38.0F + subSlide,
                ColorUtil.withAlpha(cTextSub, (int) (180 * subAlpha)));

        float inputSlide = (1.0F - inputAppearAnim) * 14.0F;
        float inputAlpha = alpha * inputAppearAnim;
        float inputX = panelX + PAD;
        float inputW = PANEL_W - PAD * 2;
        float inputY = getInputY() + inputSlide;

        if (inputAlpha > 0.01F) {
            int inputBg = inputFocused ? frameBgHi : frameBg;
            RenderUtil.drawRound(context, inputX, inputY, inputW, INPUT_H, INPUT_ROUND,
                    ColorUtil.withAlpha(inputBg, (int) (((inputBg >>> 24) & 0xFF) * inputAlpha)));
            if (inputFocused) {
                RenderUtil.drawRoundOutline(context, inputX, inputY, inputW, INPUT_H, INPUT_ROUND,
                        0.5F, ColorUtil.withAlpha(acc, (int) (120 * inputAlpha)));
            }

            FontRenderer inputFont = Fonts.quicksand().medium(11);
            String displayText = inputText.length() > 0 ? inputText.toString() : "";
            if (displayText.isEmpty() && !inputFocused) {
                inputFont.draw(context, "Enter nickname...", inputX + 8.0F, inputY + (INPUT_H - 11.0F) * 0.5F,
                        ColorUtil.withAlpha(cTextSub, (int) (100 * inputAlpha)));
            } else {
                String trimmed = inputFont.trimToWidth(displayText, inputW - 18.0F);
                inputFont.draw(context, trimmed, inputX + 8.0F, inputY + (INPUT_H - 11.0F) * 0.5F,
                        ColorUtil.withAlpha(cText, (int) (220 * inputAlpha)));

                if (inputFocused && ((int) (cursorBlink * 2.0F)) % 2 == 0) {
                    float cursorX2 = inputX + 8.0F + inputFont.getWidth(trimmed);
                    RenderUtil.drawRound(context, cursorX2, inputY + 7.0F, 1.0F, INPUT_H - 14.0F, 0.5F,
                            ColorUtil.withAlpha(cText, (int) (200 * inputAlpha)));
                }
            }
        }

        addBtn.render(context, mouseX, mouseY, dt, frameBg, frameBgHi, cText, BTN_ROUND, alpha, time, acc);
        useTypedBtn.render(context, mouseX, mouseY, dt, frameBg, frameBgHi, cText, BTN_ROUND, alpha, time, acc);
        useSelectedBtn.render(context, mouseX, mouseY, dt, frameBg, frameBgHi, cText, BTN_ROUND, alpha, time, acc);

        float listTop = getListTop();
        float listBottom = getListBottom();
        float listH = listBottom - listTop;

        List<String> alts = SilentiumCore.getInstance().getAltManager().getAlts();
        float totalContentH = alts.size() * (ROW_H + ROW_GAP) - (alts.isEmpty() ? 0 : ROW_GAP);
        float maxScroll = Math.max(0, totalContentH - listH);
        scrollTarget = MathHelper.clamp(scrollTarget, 0.0F, maxScroll);
        scroll = AnimationUtil.fast(scroll, scrollTarget, dt, 12.0F);

        ScissorUtil.push(panelX, listTop, PANEL_W, listH);

        String currentName = MinecraftClient.getInstance().getSession().getUsername();
        PlayerSkinProvider skinProvider = MinecraftClient.getInstance().getSkinProvider();
        float listBaseDelay = 0.35F;

        for (int i = 0; i < alts.size(); i++) {
            String alt = alts.get(i);
            float targetY = i * (ROW_H + ROW_GAP);

            Float currentY = rowYAnims.get(alt);
            if (currentY == null) {

                rowYAnims.put(alt, targetY);
            } else {

                float newY = AnimationUtil.fast(currentY, targetY, dt, 8.0F);
                rowYAnims.put(alt, newY);
            }
        }

        for (int i = 0; i < alts.size(); i++) {
            String alt = alts.get(i);
            float animatedY = rowYAnims.getOrDefault(alt, i * (ROW_H + ROW_GAP));
            float drawY = listTop - scroll + animatedY;

            if (drawY + ROW_H < listTop || drawY > listBottom) continue;

            boolean selected = alt.equalsIgnoreCase(selectedAlt);
            boolean isCurrent = alt.equalsIgnoreCase(currentName);
            boolean pinned = SilentiumCore.getInstance().getAltManager().isPinned(alt);

            float rowDelay = listBaseDelay + i * 0.05F;
            float rowEntrance = time >= rowDelay ? Math.min((time - rowDelay) / 0.25F, 1.0F) : 0.0F;
            rowEntrance = 1.0F - (1.0F - rowEntrance) * (1.0F - rowEntrance) * (1.0F - rowEntrance);
            float rowSlide = (1.0F - rowEntrance) * 20.0F;
            float rowAlpha = alpha * rowEntrance;

            if (rowAlpha < 0.01F) continue;

            float rowY = drawY + rowSlide;
            float rowX = panelX + PAD;
            float rowW = PANEL_W - PAD * 2;

            boolean rowHovered = mouseX >= rowX && mouseX <= rowX + rowW
                    && mouseY >= Math.max(rowY, listTop) && mouseY <= Math.min(rowY + ROW_H, listBottom);
            float hoverVal = rowHoverAnims.getOrDefault(alt, 0.0F);
            hoverVal = AnimationUtil.fast(hoverVal, rowHovered ? 1.0F : 0.0F, dt, 8.0F);
            rowHoverAnims.put(alt, hoverVal);

            int rowBg;
            if (selected) {
                rowBg = ColorUtil.withAlpha(acc, (int) (60 * rowAlpha));
            } else {
                int baseBg = ColorUtil.withAlpha(cardBg, (int) (((cardBg >>> 24) & 0xFF) * rowAlpha * 0.7F));
                rowBg = lerpColor(baseBg,
                        ColorUtil.withAlpha(frameBgHi, (int) (((frameBgHi >>> 24) & 0xFF) * rowAlpha)),
                        hoverVal * 0.5F);
            }
            RenderUtil.drawRound(context, rowX, rowY, rowW, ROW_H, ROW_ROUND, rowBg);

            if (selected) {
                RenderUtil.drawRoundOutline(context, rowX, rowY, rowW, ROW_H, ROW_ROUND,
                        0.5F, ColorUtil.withAlpha(acc, (int) (100 * rowAlpha)));
            } else if (hoverVal > 0.05F) {
                RenderUtil.drawRoundOutline(context, rowX, rowY, rowW, ROW_H, ROW_ROUND,
                        0.5F, ColorUtil.withAlpha(acc, (int) (40 * hoverVal * rowAlpha)));
            }

            float headX = rowX + 7.0F;
            float headY = rowY + (ROW_H - HEAD_SIZE) * 0.5F;
            Identifier skinTexture = skinProvider.getSkinTextures(
                    new GameProfile(Uuids.getOfflinePlayerUuid(alt), alt)).texture();
            RenderUtil.drawRoundImage(context, skinTexture,
                    headX, headY, 8.0F, 8.0F,
                    HEAD_SIZE, HEAD_SIZE, HEAD_ROUND,
                    8.0F, 8.0F, 64.0F, 64.0F,
                    ColorUtil.withAlpha(0xFFFFFFFF, (int) (255 * rowAlpha)));
            RenderUtil.drawRoundImage(context, skinTexture,
                    headX, headY, 40.0F, 8.0F,
                    HEAD_SIZE, HEAD_SIZE, HEAD_ROUND,
                    8.0F, 8.0F, 64.0F, 64.0F,
                    ColorUtil.withAlpha(0xFFFFFFFF, (int) (255 * rowAlpha)));

            float pinSize = 12.0F;
            float pinX = rowX + rowW - pinSize - 8.0F;
            float pinY = rowY + (ROW_H - pinSize) * 0.5F;

            boolean pinHovered2 = mouseX >= pinX - 4 && mouseX <= pinX + pinSize + 4
                    && mouseY >= pinY - 4 && mouseY <= pinY + pinSize + 4;
            float pinHover = pinHoverAnims.getOrDefault(alt, 0.0F);
            pinHover = AnimationUtil.fast(pinHover, pinHovered2 ? 1.0F : 0.0F, dt, 10.0F);
            pinHoverAnims.put(alt, pinHover);

            if (pinned) {

                float pinScale = 1.0F + pinHover * 0.15F;
                float scaledSize = pinSize * pinScale;
                float pxOff = (scaledSize - pinSize) * 0.5F;
                RenderUtil.drawRound(context, pinX - pxOff, pinY - pxOff, scaledSize, scaledSize, 4.0F,
                        ColorUtil.withAlpha(acc, (int) (230 * rowAlpha)));

                float dotSize = 4.0F * pinScale;
                float dotOff = (scaledSize - dotSize) * 0.5F;
                RenderUtil.drawRound(context, pinX - pxOff + dotOff, pinY - pxOff + dotOff,
                        dotSize, dotSize, dotSize * 0.5F,
                        ColorUtil.withAlpha(0xFFFFFFFF, (int) (255 * rowAlpha)));
            } else {

                float vis = Math.max(hoverVal * 0.5F, pinHover);
                if (vis > 0.01F) {
                    float pinScale = 1.0F + pinHover * 0.1F;
                    float scaledSize = pinSize * pinScale;
                    float pxOff = (scaledSize - pinSize) * 0.5F;
                    RenderUtil.drawRoundOutline(context, pinX - pxOff, pinY - pxOff,
                            scaledSize, scaledSize, 4.0F, 0.5F,
                            ColorUtil.withAlpha(cTextSub, (int) (180 * vis * rowAlpha)));

                    float dotSize = 3.0F * pinScale;
                    float dotOff = (scaledSize - dotSize) * 0.5F;
                    RenderUtil.drawRound(context, pinX - pxOff + dotOff, pinY - pxOff + dotOff,
                            dotSize, dotSize, dotSize * 0.5F,
                            ColorUtil.withAlpha(cTextSub, (int) (80 * vis * rowAlpha)));
                }
            }

            float textX = headX + HEAD_SIZE + 8.0F;
            float nickMaxW = rowW - HEAD_SIZE - 52.0F;
            FontRenderer nickFont = Fonts.quicksand().semiBold(11);
            nickFont.draw(context, nickFont.trimToWidth(alt, nickMaxW),
                    textX, rowY + 8.0F,
                    ColorUtil.withAlpha(cText, (int) (230 * rowAlpha)));

            FontRenderer labelFont = Fonts.quicksand().regular(8);
            String label;
            if (isCurrent && pinned) label = "Cracked  •  using  •  pinned";
            else if (isCurrent) label = "Cracked  •  using";
            else if (pinned) label = "Cracked  •  pinned";
            else label = "Cracked";
            int labelColor = isCurrent
                    ? ColorUtil.withAlpha(acc, (int) (200 * rowAlpha))
                    : pinned
                    ? ColorUtil.withAlpha(acc, (int) (160 * rowAlpha))
                    : ColorUtil.withAlpha(cTextSub, (int) (130 * rowAlpha));
            labelFont.draw(context, label, textX, rowY + 22.0F, labelColor);
        }

        if (alts.isEmpty()) {
            float emptyEntrance = time >= listBaseDelay ? Math.min((time - listBaseDelay) / 0.3F, 1.0F) : 0.0F;
            float emptyAlpha = alpha * emptyEntrance;
            FontRenderer emptyFont = Fonts.quicksand().regular(10);
            String emptyText = "No accounts added";
            emptyFont.draw(context, emptyText,
                    panelX + (PANEL_W - emptyFont.getWidth(emptyText)) * 0.5F,
                    listTop + listH * 0.5F - 5.0F,
                    ColorUtil.withAlpha(cTextSub, (int) (80 * emptyAlpha)));
        }

        ScissorUtil.pop();

        removeBtn.render(context, mouseX, mouseY, dt, frameBg, frameBgHi, cText, BTN_ROUND, alpha, time, acc);
        backBtn.render(context, mouseX, mouseY, dt, frameBg, frameBgHi, cText, BTN_ROUND, alpha, time, acc);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0 && button != 1) return false;

        float panelX = (width - PANEL_W) * 0.5F;

        if (button == 0) {
            float inX = panelX + PAD;
            float inW = PANEL_W - PAD * 2;
            float inY = getInputY();
            inputFocused = mouseX >= inX && mouseX <= inX + inW
                    && mouseY >= inY && mouseY <= inY + INPUT_H;

            if (addBtn.mouseClicked(mouseX, mouseY, button)) return true;
            if (useTypedBtn.mouseClicked(mouseX, mouseY, button)) return true;
            if (useSelectedBtn.mouseClicked(mouseX, mouseY, button)) return true;
            if (removeBtn.mouseClicked(mouseX, mouseY, button)) return true;
            if (backBtn.mouseClicked(mouseX, mouseY, button)) return true;
        }

        float listTop = getListTop();
        float listBottom = getListBottom();
        float rowX = panelX + PAD;
        float rowW = PANEL_W - PAD * 2;

        if (mouseX >= rowX && mouseX <= rowX + rowW
                && mouseY >= listTop && mouseY <= listBottom) {
            List<String> alts = SilentiumCore.getInstance().getAltManager().getAlts();

            for (int i = 0; i < alts.size(); i++) {
                String alt = alts.get(i);
                float animatedY = rowYAnims.getOrDefault(alt, i * (ROW_H + ROW_GAP));
                float drawY = listTop - scroll + animatedY;

                if (mouseY >= drawY && mouseY <= drawY + ROW_H) {

                    float pinSize = 12.0F;
                    float pinX = rowX + rowW - pinSize - 8.0F;
                    boolean clickedPin = mouseX >= pinX - 4 && mouseX <= pinX + pinSize + 4;

                    if (button == 1 || clickedPin) {
                        SilentiumCore.getInstance().getAltManager().togglePin(alt);
                        return true;
                    }

                    selectAlt(alt);
                    SilentiumCore.getInstance().getAltManager().switchTo(selectedAlt);
                    return true;
                }
            }
        }

        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        scrollTarget -= (float) verticalAmount * 30.0F;
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (inputFocused) {
                inputFocused = false;
                return true;
            }
            close();
            return true;
        }

        if (inputFocused) {
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE && inputText.length() > 0) {
                inputText.deleteCharAt(inputText.length() - 1);
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ENTER) {
                String name = inputText.toString();
                if (SilentiumCore.getInstance().getAltManager().switchTo(name)) {
                    SilentiumCore.getInstance().getAltManager().add(name);
                    selectedAlt = name.trim();
                    inputText.setLength(0);
                }
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_V && (modifiers & GLFW.GLFW_MOD_CONTROL) != 0) {
                String clipboard = GLFW.glfwGetClipboardString(MinecraftClient.getInstance().getWindow().getHandle());
                if (clipboard != null) {
                    for (char c : clipboard.toCharArray()) {
                        if (inputText.length() < 16 && isValidChar(c)) {
                            inputText.append(c);
                        }
                    }
                }
                return true;
            }
        }

        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (inputFocused && inputText.length() < 16 && isValidChar(chr)) {
            inputText.append(chr);
            return true;
        }
        return super.charTyped(chr, modifiers);
    }

    private boolean isValidChar(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                || (c >= '0' && c <= '9') || c == '_';
    }

    @Override
    public void close() {
        if (client != null) {
            client.setScreen(parent);
        }
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    private static int lerpColor(int from, int to, float t) {
        if (t <= 0.0F) return from;
        if (t >= 1.0F) return to;
        int a = (int) (((from >>> 24) & 0xFF) + (((to >>> 24) & 0xFF) - ((from >>> 24) & 0xFF)) * t);
        int r = (int) (((from >> 16) & 0xFF) + (((to >> 16) & 0xFF) - ((from >> 16) & 0xFF)) * t);
        int g = (int) (((from >> 8) & 0xFF) + (((to >> 8) & 0xFF) - ((from >> 8) & 0xFF)) * t);
        int b = (int) ((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
