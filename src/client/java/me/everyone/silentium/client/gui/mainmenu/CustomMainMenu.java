package me.everyone.silentium.client.gui.mainmenu;

import java.util.ArrayList;
import java.util.List;

import me.everyone.silentium.client.SilentiumClient;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.theme.Theme;
import me.everyone.silentium.client.gui.alt.AltManagerScreen;
import me.everyone.silentium.client.util.AnimationUtil;
import me.everyone.silentium.client.util.font.FontRenderer;
import me.everyone.silentium.client.util.font.Fonts;
import me.everyone.silentium.client.util.render.ColorUtil;
import me.everyone.silentium.client.util.render.RenderUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

public final class CustomMainMenu extends Screen {
    private static final float BTN_W = 118.0F;
    private static final float BTN_H = 72.0F;
    private static final float BTN_GAP_X = 12.0F;
    private static final float BTN_GAP_Y = 12.0F;
    private static final float BTN_ROUND = 10.0F;
    private static final int COLS = 2;
    /** Vertical anchor of the button grid (lower = higher on screen). */
    private static final float GRID_Y_FACTOR = 0.40F;

    private static final Identifier TEX_SINGLEPLAYER = Identifier.of(SilentiumClient.MOD_ID, "images/mainmenu/singleplayer.png");
    private static final Identifier TEX_MULTIPLAYER = Identifier.of(SilentiumClient.MOD_ID, "images/mainmenu/multiplayer.png");
    private static final Identifier TEX_ALTS = Identifier.of(SilentiumClient.MOD_ID, "images/mainmenu/alts.png");
    private static final Identifier TEX_SETTINGS = Identifier.of(SilentiumClient.MOD_ID, "images/mainmenu/settings.png");

    private final List<MainMenuButton> buttons = new ArrayList<>();
    private float openAnim;
    private float titleAppearAnim;
    private float time;
    private long lastFrameNanos;

    public CustomMainMenu() {
        super(Text.literal("Main Menu"));
    }

    @Override
    protected void init() {
        buttons.clear();
        openAnim = 0.0F;
        titleAppearAnim = 0.0F;
        time = 0.0F;

        buttons.add(new MainMenuButton("Singleplayer", TEX_SINGLEPLAYER, () ->
            client.setScreen(new SelectWorldScreen(this))));
        buttons.add(new MainMenuButton("Multiplayer", TEX_MULTIPLAYER, () ->
            client.setScreen(new MultiplayerScreen(this))));
        buttons.add(new MainMenuButton("Alts", TEX_ALTS, () ->
            client.setScreen(new AltManagerScreen(this))));
        buttons.add(new MainMenuButton("Settings", TEX_SETTINGS, () ->
            client.setScreen(new OptionsScreen(this, client.options))));

        for (int i = 0; i < buttons.size(); i++) {
            buttons.get(i).setAppearDelay(0.12F + i * 0.06F);
        }

        lastFrameNanos = System.nanoTime();
        layoutButtons();
    }

    private void layoutButtons() {
        int count = buttons.size();
        int rows = (count + COLS - 1) / COLS;
        float gridW = COLS * BTN_W + (COLS - 1) * BTN_GAP_X;
        float gridH = rows * BTN_H + (rows - 1) * BTN_GAP_Y;
        float startX = (width - gridW) * 0.5F;
        float startY = height * GRID_Y_FACTOR - gridH * 0.15F;

        for (int i = 0; i < count; i++) {
            int col = i % COLS;
            int row = i / COLS;
            float bx = startX + col * (BTN_W + BTN_GAP_X);
            float by = startY + row * (BTN_H + BTN_GAP_Y);
            buttons.get(i).setPosition(bx, by, BTN_W, BTN_H);
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float tickDelta) {
        long now = System.nanoTime();
        float dt = Math.min((now - lastFrameNanos) / 1_000_000_000.0F, 0.05F);
        lastFrameNanos = now;

        openAnim = AnimationUtil.fast(openAnim, 1.0F, dt, 6.0F);
        time += dt;

        float titleTarget = time >= 0.05F ? 1.0F : 0.0F;
        titleAppearAnim = AnimationUtil.fast(titleAppearAnim, titleTarget, dt, 5.0F);
        float alpha = openAnim;

        Theme theme = SilentiumCore.getInstance().getThemeManager().getCurrentTheme();
        int acc = theme.accent();
        int accSec = theme.accentSecondary();
        int accHi = theme.accentHi();
        int cText = theme.clickGuiText();
        int panel = theme.frameBg();

        RenderUtil.drawMenuRaysBackground(width, height, time, acc, accSec);

        FontRenderer titleFont = Fonts.quicksand().regular(22);
        String titleText = "Silentium";
        float titleW = titleFont.getWidth(titleText);
        float titleX = (width - titleW) * 0.5F;
        float gridH = 2 * BTN_H + BTN_GAP_Y;
        float startY = height * GRID_Y_FACTOR - gridH * 0.15F;
        float baseTitleY = startY - 40.0F;
        float titleSlide = (1.0F - titleAppearAnim) * -12.0F;
        float titleAlpha = alpha * titleAppearAnim;
        titleFont.drawHorizontalGradient(
            context, titleText, titleX, baseTitleY + titleSlide,
            ColorUtil.withAlpha(acc, (int) (255 * titleAlpha)),
            ColorUtil.withAlpha(accHi, (int) (255 * titleAlpha))
        );

        for (MainMenuButton button : buttons) {
            button.render(context, mouseX, mouseY, dt, cText, BTN_ROUND, alpha, time, acc, panel);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        for (MainMenuButton btn : buttons) {
            if (btn.mouseClicked(mouseX, mouseY, button)) {
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public void resize(MinecraftClient client, int width, int height) {
        super.resize(client, width, height);
        layoutButtons();
    }
}
