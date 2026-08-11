package me.everyone.silentium.client.gui.clickgui;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import me.everyone.silentium.client.SilentiumClient;
import dev.raiska.j2c.NativeAuthBridge;
import me.everyone.silentium.client.api.config.ConfigManager;
import me.everyone.silentium.client.api.drag.DragManager;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.setting.Setting;
import me.everyone.silentium.client.module.setting.impl.BindSetting;
import me.everyone.silentium.client.module.setting.impl.BooleanSetting;
import me.everyone.silentium.client.module.setting.impl.ColorSetting;
import me.everyone.silentium.client.module.setting.impl.ListSetting;
import me.everyone.silentium.client.module.setting.impl.ModeSetting;
import me.everyone.silentium.client.module.setting.impl.MultiSliderSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import me.everyone.silentium.client.module.setting.impl.StringSetting;
import me.everyone.silentium.client.module.setting.impl.ThemeSetting;
import me.everyone.silentium.client.gui.clickgui.setting.*;
import me.everyone.silentium.client.api.notification.NotificationType;
import me.everyone.silentium.client.api.theme.Theme;
import me.everyone.silentium.client.util.AnimationUtil;
import me.everyone.silentium.client.util.SoundUtil;
import me.everyone.silentium.client.util.SoundUtils;
import me.everyone.silentium.client.util.font.FontRenderer;
import me.everyone.silentium.client.util.font.Fonts;
import me.everyone.silentium.client.util.font.Icons;
import me.everyone.silentium.client.util.input.BindCodes;
import me.everyone.silentium.client.util.render.RenderUtil;
import me.everyone.silentium.client.util.render.ScissorUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

public final class ClickGuiScreen extends Screen {
    public ClickGuiScreen() {
        super(Text.literal("ClickGUI"));
    }

    private static final float GUI_OPEN_SPEED = 7.5F;
    private static final float GUI_SCROLL_SPEED = 8.5F;
    private static final float GUI_SIDEBAR_SPEED = 8.0F;
    private static final float GUI_CARD_HOVER_SPEED = 7.0F;
    private static final float GUI_TOGGLE_SPEED = 8.0F;
    private static final float GUI_SETTINGS_SPEED = 9.0F;
    private static final float GUI_CATEGORY_SPEED = 1.8F;

    private static final float SIDE_W = 150.0F;
    private static final float HEADER_H = 42.0F;
    private static final float FOOTER_H = 44.0F;

    private static final float ROW_H = 26.0F;
    private static final float ROW_GAP = 4.0F;
    private static final float GROUP_GAP = 12.0F;
    private static final float GROUP_TEXT_H = 15.0F;
    private static final float SIDE_START_Y = 46.0F;

    private static final float CARD_PAD = 10.0F;
    private static final float CARD_GAP = 5.0F;

    private static final float CARD_H = 28.0F;
    private static final int CARD_COLS = 2;
    private static final float LANG_SEG_W = 58.0F;
    private static final float LANG_SEG_H = 20.0F;

    private static final float SETTING_ROW_H = 28.0F;

    private static final float SETTING_SEP_H = 7.0F;
    private static final float SETTINGS_BOTTOM_PAD = 4.0F;

    private static final Identifier LOGO_TEXTURE = Identifier.of(SilentiumClient.MOD_ID, "logo.png");

    private static final int GROUP_LABEL = 0xFF736B80;
    private static final int LINE = 0x14FFFFFF;
    private static final int TOGGLE_OFF = 0xFF373C4E;

    private final Map<String, Float> anims = new HashMap<>();

    private final Map<String, Float> settingAppearAnims = new HashMap<>();

    private final Map<String, Boolean> settingVisiblePrev = new HashMap<>();

    private int acc, accHi, sideBg, contentBg, cardBg, cardFade, frameBg, frameBgHi, popupBg, cText, cTextSub, sideGrad;
    private float themeWindowBlur;
    private float themePopupBlur;
    private float themeWindowRound;
    private float themePopupRound;
    private float themeCardRound;
    private float themeControlRound;

    private long lastFrameNanos;
    private float time;
    private float openAnim;
    private boolean closing;
    private boolean closeSoundPlayed;

    private Category currentCat = visibleCategories().getFirst();
    private float sideAnimY = -1.0F;
    private float categoryAnim = 1.0F;
    private int categoryDirection = 1;

    private String searchQuery = "";
    private boolean searchFocused;
    private float searchFocusAnim;
    private String lastSearchQuery = "";
    private float searchListAnim = 1.0F;

    private final List<Card> cardsCache = new ArrayList<>();
    private List<Module> modulesCache = List.of();
    private Category modulesCacheCat;
    private String modulesCacheQuery = "";

    private boolean dragging;
    private float dragOffX;
    private float dragOffY;

    private DragManager.DragValue mainDrag;
    private DragManager.DragValue themeDrag;

    private DragManager.DragValue getMainDrag() {
        if (mainDrag == null) {
            MinecraftClient mc = MinecraftClient.getInstance();
            float dw = (mc.getWindow() != null ? mc.getWindow().getScaledWidth() : 800) - winW();
            float dh = (mc.getWindow() != null ? mc.getWindow().getScaledHeight() : 600) - winH();
            initDragsWithDefaults(dw * 0.5f, dh * 0.5f, 0, 0);
        }
        return mainDrag;
    }

    private DragManager.DragValue getThemeDrag() {
        if (themeDrag == null) {
            MinecraftClient mc = MinecraftClient.getInstance();
            float dw = (mc.getWindow() != null ? mc.getWindow().getScaledWidth() : 800) - THEME_W;
            float dh = (mc.getWindow() != null ? mc.getWindow().getScaledHeight() : 600) - THEME_H;
            initDragsWithDefaults(0, 0, dw * 0.5f, dh * 0.5f);
        }
        return themeDrag;
    }

    private void initDragsWithDefaults(float mainDefX, float mainDefY, float thDefX, float thDefY) {
        DragManager dm = SilentiumCore.getInstance().getDragManager();
        if (mainDrag == null) mainDrag = dm.get("clickgui_main", mainDefX, mainDefY, winW(), winH());
        if (themeDrag == null) themeDrag = dm.get("clickgui_theme", thDefX, thDefY, THEME_W, THEME_H);
    }

    private float scroll;
    private float scrollTarget;

    private int modeIdx;
    private int cfgIdx;

    private Module settingsModule;
    private Module settingsDisplay;
    private float settingsAnim;

    private Boolean hasLogoTexture;

    private boolean capturingModuleBind;

    private static String lastCategory;
    private static String lastSettingsModuleName;
    public static boolean lastThemeEditorOpen;

    private static float lastScroll;

    private static String pendingCategory;
    private static String pendingSettingsModule;
    private static Boolean pendingThemeEditorOpen;
    private static Float pendingScroll;

    private final BooleanSettingRenderer booleanRenderer = new BooleanSettingRenderer();
    private final NumberSettingRenderer numberRenderer = new NumberSettingRenderer();
    private final ModeSettingRenderer modeRenderer = new ModeSettingRenderer();
    private final BindSettingRenderer bindRenderer = new BindSettingRenderer();
    private final ColorSettingRenderer colorRenderer = new ColorSettingRenderer();
    private final StringSettingRenderer stringRenderer = new StringSettingRenderer();
    private final MultiSliderSettingRenderer multiSliderRenderer = new MultiSliderSettingRenderer();
    private final ListSettingRenderer listRenderer = new ListSettingRenderer();
    private final ThemeSettingRenderer themeRenderer = new ThemeSettingRenderer();
    private final ClickGuiPalette palette = new ClickGuiPalette();
public static void setPendingCategory(String cat) { pendingCategory = cat; }
    public static void setPendingSettingsModule(String mod) { pendingSettingsModule = mod; }
    public static void setPendingThemeEditorOpen(Boolean open) { pendingThemeEditorOpen = open; }
    public static void setPendingScroll(Float value) { pendingScroll = value; }

    public static String getLastCategory() { return lastCategory; }
    public static String getLastSettingsModuleName() { return lastSettingsModuleName; }
    public static boolean getLastThemeEditorOpen() { return lastThemeEditorOpen; }
    public static float getLastScroll() { return lastScroll; }

    public String getCurrentCategoryName() { return currentCat != null ? currentCat.name() : lastCategory; }
    public String getCurrentSettingsModuleName() { return settingsModule != null ? settingsModule.getName() : lastSettingsModuleName; }
    public boolean isThemeEditorOpen() { return themeEditorOpen; }
    public float getModuleScroll() { return scrollTarget; }

    private float winW() {
        return SilentiumCore.getInstance().getThemeManager().getMenuWidth();
    }

    private float winH() {
        return SilentiumCore.getInstance().getThemeManager().getMenuHeight();
    }

    private void toast(String msg, NotificationType type) {
        SilentiumCore.getInstance().getNotificationManager().publish("Config", msg, type);
    }

    @Override
    protected void init() {
        lastFrameNanos = System.nanoTime();

        initDragsWithDefaults((width - winW()) * 0.5F, (height - winH()) * 0.5F,
                              (width - THEME_W) * 0.5F, (height - THEME_H) * 0.5F);

        applyPendingGuiState();
        initConfigPanel();
    }

    private void applyPendingGuiState() {
        boolean restored = false;
        if (pendingCategory != null) {
            try {
                Category c = Category.valueOf(pendingCategory);
                for (Category vc : visibleCategories()) {
                    if (vc == c) {
                        currentCat = c;
                        break;
                    }
                }
            } catch (Exception ignored) {}
            lastCategory = pendingCategory;
            pendingCategory = null;
            restored = true;
        }

        if (pendingSettingsModule != null) {
            Module m = SilentiumCore.getInstance().getModuleManager().getByName(pendingSettingsModule).orElse(null);
            if (m != null) {
                settingsModule = m;
                settingsDisplay = m;
                seedSettingAppearAnims(m);
                if (m.getCategory() != currentCat) {
                    for (Category vc : visibleCategories()) {
                        if (vc == m.getCategory()) {
                            currentCat = vc;
                            lastCategory = vc.name();
                            break;
                        }
                    }
                }
            }
            lastSettingsModuleName = pendingSettingsModule;
            pendingSettingsModule = null;
            restored = true;
        }

        if (pendingThemeEditorOpen != null) {
            setThemeEditorOpen(pendingThemeEditorOpen);
            if (pendingThemeEditorOpen) openThemeEditor();
            lastThemeEditorOpen = pendingThemeEditorOpen;
            pendingThemeEditorOpen = null;
            restored = true;
        }

        if (pendingScroll != null) {
            float s = Math.max(0.0F, pendingScroll);
            scroll = s;
            scrollTarget = s;
            lastScroll = s;
            pendingScroll = null;
            restored = true;
        }

        if (!restored && lastCategory != null) {

            try {
                Category c = Category.valueOf(lastCategory);
                for (Category vc : visibleCategories()) {
                    if (vc == c) {
                        currentCat = c;
                        break;
                    }
                }
            } catch (Exception ignored) {}
        }

        if (settingsModule == null && lastSettingsModuleName != null) {
            Module m = SilentiumCore.getInstance().getModuleManager().getByName(lastSettingsModuleName).orElse(null);
            if (m != null) {

                if (m.getCategory() != currentCat) {
                    for (Category vc : visibleCategories()) {
                        if (vc == m.getCategory()) {
                            currentCat = vc;
                            lastCategory = vc.name();
                            break;
                        }
                    }
                }
                settingsModule = m;
                settingsDisplay = m;
                seedSettingAppearAnims(m);
            }
        }
    }

    private void seedSettingAppearAnims(Module module) {
        settingAppearAnims.clear();
        settingVisiblePrev.clear();
        // Start at 0 so rows cascade in; expand height uses full layout (not appear).
        for (Setting<?> setting : module.getSettings()) {
            String key = module.getName() + "\0" + setting.getName();
            settingAppearAnims.put(key, 0.0F);
            settingVisiblePrev.put(key, false);
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void close() {
        if (!closing) {
            closing = true;
            if (!closeSoundPlayed) {
                closeSoundPlayed = true;
                SoundUtils.playMenuClose();
            }
        }
    }

    private void refreshPalette() {
        Theme th = SilentiumCore.getInstance().getThemeManager().getCurrentTheme();
        acc = th.accent();
        accHi = th.accentHi();
        sideBg = th.sideBg();
        contentBg = th.contentBg();
        cardBg = th.cardBg();
        cardFade = th.cardFade();
        frameBg = th.frameBg();
        frameBgHi = th.frameBgHi();
        popupBg = withAlpha(contentBg, 0xC8);
        cText = th.clickGuiText();
        cTextSub = th.textSecondary();
        sideGrad = withAlpha(lighten(sideBg, 0.16F), 0x8C);
        themeWindowBlur = th.windowBlurAmount();
        themePopupBlur = th.popupBlurAmount();
        themeWindowRound = th.windowRoundAmount();
        themePopupRound = th.popupRoundAmount();
        themeCardRound = th.cardRoundAmount();
        themeControlRound = th.controlRoundAmount();

        palette.acc = acc;
        palette.accHi = accHi;
        palette.frameBg = frameBg;
        palette.frameBgHi = frameBgHi;
        palette.cText = cText;
        palette.cTextSub = cTextSub;
        palette.themeControlRound = themeControlRound;
        palette.themeCardRound = themeCardRound;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float tickDelta) {
        float dt = deltaTime();
        time += dt;
        refreshPalette();

        openAnim = AnimationUtil.fast(openAnim, closing ? 0.0F : 1.0F, dt, GUI_OPEN_SPEED);
        if (closing && openAnim < 0.02F) {
            super.close();
            return;
        }

        float a = AnimationUtil.easeOutQuad(openAnim);

        if (a < 0.02F) {
            return;
        }

        float prevSettingsAnim = settingsAnim;
        float settingsTarget = settingsModule != null ? 1.0F : 0.0F;
        settingsAnim = AnimationUtil.fast(settingsAnim, settingsTarget, dt, GUI_SETTINGS_SPEED);

        if (settingsModule != null && settingsAnim > 0.98F) {
            settingsAnim = 1.0F;
        } else if (settingsModule == null && settingsAnim < 0.02F) {
            settingsAnim = 0.0F;
        }
        if (settingsModule != null) {
            settingsDisplay = settingsModule;
        } else if (settingsAnim <= 0.0F) {
            settingsDisplay = null;
        }
        if (settingsAnim > 0.005F && settingsDisplay != null) {
            updateSettingAppearAnims(dt);
        }

        if (!searchQuery.equals(lastSearchQuery)) {
            lastSearchQuery = searchQuery;
            searchListAnim = 0.0F;
            scroll = 0.0F;
            scrollTarget = 0.0F;
            lastScroll = 0.0F;
        }
        searchListAnim = Math.min(1.0F, searchListAnim + dt * 3.2F);
        searchFocusAnim = AnimationUtil.fast(searchFocusAnim, searchFocused ? 1.0F : 0.0F, dt, 10.0F);

        float max = maxScroll();

        boolean openingExpand = settingsModule != null
            && settingsAnim > prevSettingsAnim + 0.0005F
            && settingsAnim < 0.999F;
        scrollTarget = MathHelper.clamp(scrollTarget, 0.0F, max);
        if (scroll > max) {
            scroll = max;
            scrollTarget = max;
        } else if (openingExpand) {
            // Soft pin only — hard scroll snaps made tall setting panels look un-animated.
            ensureExpandedModuleVisible();
            max = maxScroll();
            scrollTarget = MathHelper.clamp(scrollTarget, 0.0F, max);
            scroll = AnimationUtil.fast(scroll, scrollTarget, dt, GUI_SCROLL_SPEED * 1.15F);
            if (scroll > max) {
                scroll = max;
            }
        } else {
            scroll = AnimationUtil.fast(scroll, scrollTarget, dt, GUI_SCROLL_SPEED);
            if (scroll > max) {
                scroll = max;
            }
        }

        lastScroll = scrollTarget;

        float winW = winW() * (0.96F + 0.04F * a);
        float winH = winH() * (0.96F + 0.04F * a);
        float wx = getMainDrag().getX() + (winW() - winW) * 0.5F;
        float wy = getMainDrag().getY() + (winH() - winH) * 0.5F;

        RenderUtil.drawShadow(wx, wy, winW, winH, themeWindowRound, 22.0F, 2.0F, fade(0x70000000, a));
        RenderUtil.drawBlurRound(context, wx, wy, winW, winH, themeWindowRound, fade(0x60080A10, a), themeWindowBlur, true, true, true, true);
        RenderUtil.drawMaskedRound(context, wx + SIDE_W, wy, winW - SIDE_W, winH, themeWindowRound, fade(contentBg, a), false, true, true, false);

        drawSidebar(context, wx, wy, mouseX, mouseY, a, dt);
        drawHeader(context, wx, wy, mouseX, mouseY, a);
        drawModules(context, wx, wy, mouseX, mouseY, a, dt);

        drawConfig(context, mouseX, mouseY, a, dt);
        drawThemeEditorPopup(context, mouseX, mouseY, a, dt);
        drawBindHint(context, a);

        RenderUtil.invalidateGuiDrawState();
    }

    private void drawSidebar(DrawContext context, float wx, float wy, int mouseX, int mouseY, float a, float dt) {
        float bottom = wy + winH();
        RenderUtil.drawMaskedRound(context, wx, wy, SIDE_W, winH(), themeWindowRound, fade(sideBg, a), true, false, false, true);
        RenderUtil.drawMaskedGradientRound(context, wx, wy, SIDE_W, 90.0F, themeWindowRound,
            fade(sideGrad, a), fade(sideGrad & 0x00FFFFFF, a), fade(sideGrad & 0x00FFFFFF, a), fade(sideGrad, a),
            true, false, false, false);

        float brandY = wy + 14.0F;
        float brandA = MathHelper.clamp(a, 0.0F, 1.0F);
        float brandScale = 0.78F + 0.22F * easeOutBack(brandA);
        float logoSize = 26.0F * brandScale;
        float logoX = wx + 16.0F;
        float logoY = brandY + (28.0F - logoSize) * 0.5F;
        RenderUtil.drawRound(context, logoX - 2.0F, logoY - 2.0F, logoSize + 4.0F, logoSize + 4.0F, themeControlRound + 2.0F, fade(withAlpha(frameBgHi, 0xA0), a));
        if (hasLogoTexture()) {
            RenderUtil.drawRoundedImage(context, LOGO_TEXTURE, logoX, logoY, logoSize, logoSize, 7.0F);
        } else {
            RenderUtil.drawGradientRound(context, logoX, logoY, logoSize, logoSize, 7.0F, fade(acc, a), fade(acc, a), fade(accHi, a), fade(accHi, a));
            Fonts.quicksand().regular(12).draw(context, "S", logoX + (logoSize - Fonts.quicksand().regular(12).getWidth("S")) * 0.5F, logoY + (logoSize - 12.0F) * 0.5F, fade(0xFFFFFFFF, a));
        }
        RenderUtil.drawRoundOutline(context, logoX - 1.0F, logoY - 1.0F, logoSize + 2.0F, logoSize + 2.0F, themeControlRound + 1.0F, 1.0F, fade(withAlpha(acc, 0x80), a));
        FontRenderer brand = Fonts.quicksand().regular(14);
        brand.draw(context, "Silentium", wx + 50.0F, brandY + 4.0F, fade(cText, a));

        List<float[]> rows = sidebarRows();
        float targetY = 0.0F;
        int i = 0;
        for (Category cat : visibleCategories()) {
            if (cat == currentCat) {
                targetY = rows.get(i)[0];
            }
            i++;
        }
        if (sideAnimY < 0.0F) {
            sideAnimY = targetY;
        }
        sideAnimY = AnimationUtil.fast(sideAnimY, targetY, dt, GUI_SIDEBAR_SPEED);

        float hlY = wy + sideAnimY;
        RenderUtil.drawMaskedRound(context, wx + 3, hlY, SIDE_W - 6.0F, ROW_H, 8.0F, fade(withAlpha(acc, 0x26), a), true, true, true, true);

        FontRenderer label = Fonts.quicksand().regular(11);
        FontRenderer group = Fonts.quicksand().regular(9);
        FontRenderer icon = Fonts.icon(12);

        Category last = null;
        i = 0;
        for (Category cat : visibleCategories()) {
            float rowY = wy + rows.get(i)[0];
            String groupName = groupOf(cat);
            if (!groupName.equals(last == null ? null : groupOf(last))) {
                group.draw(context, groupName, wx + 18.0F, rowY - GROUP_TEXT_H + 2.0F, fade(GROUP_LABEL, a));
                last = cat;
            }

            boolean selected = cat == currentCat;
            boolean hovered = inside(mouseX, mouseY, wx, rowY, SIDE_W - 6.0F, ROW_H);
            if (hovered && !selected) {
                RenderUtil.drawMaskedRound(context, wx, rowY, SIDE_W - 6.0F, ROW_H, 8.0F, fade(0x0CFFFFFF, a), true, true, true, true);
            }

            int icoCol = selected ? fade(acc, a) : fade(0xC8A0A5B2, a);
            int txtCol = selected ? fade(cText, a) : fade(withAlpha(cText, 0xC8), a);
            icon.draw(context, iconOf(cat), wx + 16.0F, rowY + ROW_H * 0.5F - 5.0F, icoCol);
            label.draw(context, trCategory(cat), wx + 34.0F, rowY + ROW_H * 0.5F - 5.5F, txtCol);
            i++;
        }

        float fY = bottom - FOOTER_H;
        context.fill((int) wx, (int) fY, (int) (wx + SIDE_W), (int) (fY + 1), fade(LINE, a));
        float avR = 12.0F;
        float avCx = wx + 18.0F + avR;
        float avCy = fY + FOOTER_H * 0.5F;
        if (MinecraftClient.getInstance().player instanceof AbstractClientPlayerEntity player) {
            RenderUtil.drawRoundImage(context, player.getSkinTextures().texture(), avCx - avR, avCy - avR, 8.0F, 8.0F, avR * 2.0F, avR * 2.0F, avR, 8.0F, 8.0F, 64.0F, 64.0F, fade(0xFFFFFFFF, a));
            RenderUtil.drawRoundImage(context, player.getSkinTextures().texture(), avCx - avR, avCy - avR, 40.0F, 8.0F, avR * 2.0F, avR * 2.0F, avR, 8.0F, 8.0F, 64.0F, 64.0F, fade(0xFFFFFFFF, a));
            RenderUtil.drawRoundOutline(context, avCx - avR, avCy - avR, avR * 2.0F, avR * 2.0F, avR, 1.0F, fade(withAlpha(acc, 0xD0), a));
        } else {
            RenderUtil.drawGradientRound(context, avCx - avR, avCy - avR, avR * 2.0F, avR * 2.0F, avR,
                fade(acc, a), fade(acc, a), fade(accHi, a), fade(accHi, a));
            FontRenderer iconSmall = Fonts.icon(11);
            float uw = iconSmall.getWidth(Icons.USER);
            iconSmall.draw(context, Icons.USER, avCx - uw * 0.5F, avCy - 5.5F, fade(0xFFFFFFFF, a));
        }
        label.draw(context, NativeAuthBridge.getUsername(), avCx + avR + 10.0F, avCy - 12.0F, fade(cText, a));
        group.draw(context, NativeAuthBridge.getRole(), avCx + avR + 10.0F, avCy + 1.0F, fade(cTextSub, a));
    }

    private void drawHeader(DrawContext context, float wx, float wy, int mouseX, int mouseY, float a) {
        float cx = wx + SIDE_W;
        float right = wx + winW();
        context.fill((int) (cx + 14), (int) (wy + HEADER_H), (int) (right - 14), (int) (wy + HEADER_H + 1), fade(LINE, a));

        float[] lang = languageControlBounds(wx, wy);
        float[] search = searchFieldBounds(wx, wy);
        drawSearchField(context, search[0], search[1], search[2], search[3], mouseX, mouseY, a);
        drawLanguageSwitcher(context, lang[0], lang[1], mouseX, mouseY, a);
    }

    private float[] languageControlBounds(float wx, float wy) {
        float x = wx + winW() - 12.0F - LANG_SEG_W;
        float y = wy + (HEADER_H - LANG_SEG_H) * 0.5F;
        return new float[] { x, y, LANG_SEG_W, LANG_SEG_H };
    }

    private float[] searchFieldBounds(float wx, float wy) {
        float[] lang = languageControlBounds(wx, wy);
        float x = wx + SIDE_W + 14.0F;
        float y = wy + (HEADER_H - 22.0F) * 0.5F;
        float w = Math.max(80.0F, lang[0] - 10.0F - x);
        return new float[] { x, y, w, 22.0F };
    }

    private void drawSearchField(DrawContext context, float x, float y, float w, float h, int mouseX, int mouseY, float a) {
        boolean hov = inside(mouseX, mouseY, x, y, w, h);
        float focus = searchFocusAnim;
        int bg = lerpColor(frameBg, frameBgHi, Math.max(hov ? 0.35F : 0.0F, focus));
        RenderUtil.drawRound(context, x, y, w, h, themeControlRound, fade(bg, a));
        if (focus > 0.02F) {
            RenderUtil.drawRoundOutline(context, x, y, w, h, themeControlRound, 1.0F, fade(withAlpha(acc, (int) (0x40 + 0x90 * focus)), a));
        }

        FontRenderer font = Fonts.quicksand().regular(11);
        FontRenderer icon = Fonts.icon(12);

        float iconY = y + (h - 12.0F) * 0.5F - 1.0F;
        icon.draw(context, Icons.SEARCH, x + 9.0F, iconY,
            fade(withAlpha(cTextSub, (int) (0x90 + 0x50 * focus)), a));

        float textX = x + 26.0F;
        float textMax = w - 34.0F;

        float textY = y + (h - 11.0F) * 0.5F - 2.0F;
        boolean empty = searchQuery.isEmpty();
        String shown = empty
            ? (searchFocused ? "|" : tr("clickgui.search"))
            : searchQuery + (searchFocused && (time * 2.0F) % 1.0F < 0.5F ? "|" : "");
        int col = empty && !searchFocused ? fade(cTextSub, a * 0.85F) : fade(cText, a);
        if (empty && !searchFocused) {
            String hint = tr("clickgui.search") + "  ·  " + trCategory(currentCat);
            font.draw(context, font.trimToWidth(hint, textMax), textX+1, textY, col);
        } else {
            font.draw(context, font.trimToWidth(shown, textMax), textX+1, textY, col);
        }
    }

    private float[] brandDragBounds(float wx, float wy) {
        return new float[] { wx, wy, SIDE_W, SIDE_START_Y };
    }

    private void drawLanguageSwitcher(DrawContext context, float x, float y, int mouseX, int mouseY, float a) {
        var langManager = SilentiumCore.getInstance().getLanguageManager();
        me.everyone.silentium.client.api.lang.Language current = langManager.getLanguage();
        float half = LANG_SEG_W * 0.5F;
        RenderUtil.drawRound(context, x, y, LANG_SEG_W, LANG_SEG_H, themeControlRound, fade(frameBg, a));

        boolean ru = current == me.everyone.silentium.client.api.lang.Language.RU;
        float selX = ru ? x + half : x;
        RenderUtil.drawRound(context, selX + 1.0F, y + 1.0F, half - 2.0F, LANG_SEG_H - 2.0F, themeControlRound - 1.0F, fade(withAlpha(acc, 0x55), a));

        FontRenderer font = Fonts.quicksand().regular(10);
        String eu = langManager.tr("clickgui.lang_eu");
        String ruLabel = langManager.tr("clickgui.lang_ru");
        int euCol = fade(ru ? cTextSub : cText, a);
        int ruCol = fade(ru ? cText : cTextSub, a);
        font.draw(context, eu, x + (half - font.getWidth(eu)) * 0.5F, y + (LANG_SEG_H - 10.0F) * 0.5F, euCol);
        font.draw(context, ruLabel, x + half + (half - font.getWidth(ruLabel)) * 0.5F, y + (LANG_SEG_H - 10.0F) * 0.5F, ruCol);

        if (inside(mouseX, mouseY, x, y, LANG_SEG_W, LANG_SEG_H)) {
            RenderUtil.drawRoundOutline(context, x, y, LANG_SEG_W, LANG_SEG_H, themeControlRound, 1.0F, fade(0x28FFFFFF, a));
        }
    }

    private void drawCombo(DrawContext context, float x, float y, float w, float h, String value, int mouseX, int mouseY, float a) {
        boolean hov = inside(mouseX, mouseY, x, y, w, h);
        RenderUtil.drawRound(context, x, y, w, h, themeControlRound, fade(hov ? frameBgHi : frameBg, a));
        FontRenderer font = Fonts.quicksand().regular(11);
        font.draw(context, value, x + 9.0F, y + (h - 11.0F) * 0.5F, fade(cText, a));
        Fonts.quicksand().regular(11).draw(context, "v", x + w - 12.0F, y + (h - 11.0F) * 0.5F - 1.0F, fade(cTextSub, a));
    }

    private void drawModules(DrawContext context, float wx, float wy, int mouseX, int mouseY, float a, float dt) {
        float pageX = wx + SIDE_W;
        float pageY = wy + HEADER_H;
        float pageW = winW() - SIDE_W;
        float pageH = winH() - HEADER_H;

        categoryAnim = Math.min(categoryAnim + dt * GUI_CATEGORY_SPEED, 1.0F);
        boolean searching = !searchQuery.isBlank();

        float listAnim = searching ? searchListAnim : categoryAnim;

        ScissorUtil.push(pageX, pageY, pageW, pageH);
        FontRenderer titleFont = Fonts.quicksand().regular(12);

        List<Card> allCards = cards();
        float staggerSpan = allCards.size() <= 1 ? 0.0F : (searching ? 0.42F : 0.28F);
        float slot = searching ? 0.55F : 0.48F;
        for (int ci = 0; ci < allCards.size(); ci++) {
            Card card = allCards.get(ci);
            float delay = allCards.size() <= 1 ? 0.0F : staggerSpan * (ci / (float) (allCards.size() - 1));
            float localProgress = MathHelper.clamp((listAnim - delay) / slot, 0.0F, 1.0F);
            float eased = searching ? easeOutElastic(localProgress) : easeOutBack(localProgress);
            float fadeFactor = MathHelper.clamp(localProgress * (searching ? 1.35F : 1.8F), 0.0F, 1.0F);
            float cardAlpha = a * fadeFactor;

            float slideOffset = searching
                ? (1.0F - eased) * 28.0F
                : (1.0F - eased) * 22.0F * categoryDirection;
            float scale = searching ? (0.86F + 0.14F * eased) : 1.0F;
            float cyTop = card.y - scroll + slideOffset;

            if (cyTop + card.h < pageY || cyTop > pageY + pageH || cardAlpha < 0.01F) {
                continue;
            }

            float drawW = card.w * scale;
            float drawH = card.h * scale;
            float drawX = card.x + (card.w - drawW) * 0.5F;
            float drawY = cyTop + (card.h - drawH) * 0.02F * (1.0F - eased);

            boolean hovHeader = inside(mouseX, mouseY, drawX, drawY, drawW, Math.min(drawH, CARD_H * scale)) && fadeFactor > 0.85F;
            float hov = anim("card_" + card.module.getName(), hovHeader ? 1.0F : 0.0F, dt, GUI_CARD_HOVER_SPEED);
            boolean expanded = isSettingsOpenFor(card.module) && settingsAnim > 0.01F;
            int bg = lerpColor(cardBg, brightenAlpha(cardBg, 30), hov);
            if (expanded) {
                bg = lerpColor(bg, brightenAlpha(cardBg, 18), settingsAnim * 0.6F);
            }
            RenderUtil.drawRound(context, drawX, drawY, drawW, drawH, themeCardRound * scale, fade(bg, cardAlpha));
            if (hov > 0.01F || expanded) {
                float outlineA = Math.max(hov, expanded ? settingsAnim * 0.55F : 0.0F);
                RenderUtil.drawRoundOutline(context, drawX, drawY, drawW, drawH, themeCardRound * scale, 1.0F,
                    fade(expanded ? withAlpha(acc, 0x40) : 0x23FFFFFF, cardAlpha * outlineA));
            }

            float togX = drawX + drawW - CARD_PAD - toggleW() - 2.0F;
            float togY = drawY + (CARD_H * scale - toggleH()) * 0.5F;
            float textMaxW = togX - 10.0F - (drawX + 12.0F);
            titleFont.draw(context, titleFont.trimToWidth(card.module.getDisplayName(), textMaxW),
                drawX + 12.0F, drawY + (CARD_H * scale - 12.0F) * 0.5F, fade(cText, cardAlpha));
            drawToggle(context, "mtog_" + card.module.getName(), togX, togY, card.module.isEnabled(), cardAlpha, dt);

            if (expanded) {

                drawInlineSettings(context, card, cyTop, mouseX, mouseY, cardAlpha, dt);
            }
        }
        ScissorUtil.pop();
    }

    private void ensureExpandedModuleVisible() {
        if (settingsDisplay == null || settingsAnim < 0.01F) {
            return;
        }
        float pageY = getMainDrag().getY() + HEADER_H;
        float pageH = winH() - HEADER_H;
        float pad = 6.0F;
        float max = maxScroll();
        for (Card card : cards()) {
            if (card.module != settingsDisplay) {
                continue;
            }
            float top = card.y - scroll;
            float headerBottom = top + CARD_H;
            float pageBottom = pageY + pageH - pad;
            // Keep header in view. Only soft-pin tall panels once expand is underway
            // so the open animation is still visible.
            if (top < pageY + pad || headerBottom > pageBottom) {
                scrollTarget = MathHelper.clamp(card.y - pageY - pad, 0.0F, max);
            } else if (settingsAnim > 0.35F && card.h > pageH * 0.65F && top > pageY + pad + 8.0F) {
                scrollTarget = MathHelper.clamp(card.y - pageY - pad, 0.0F, max);
            }
            break;
        }
    }

    private boolean isSettingsOpenFor(Module module) {
        return settingsDisplay != null && settingsDisplay == module && settingsAnim > 0.01F;
    }

    private void drawModuleSeparator(DrawContext context, float listX, float listW, float y, float inset, int color) {
        float x = listX + inset;
        float w = listW - inset * 2.0F;
        if (w < 2.0F) {
            return;
        }

        RenderUtil.drawRound(context, x, y, w, 1.0F, 0.5F, color);
    }

    private void drawInlineSettings(DrawContext context, Card card, float cyTop, int mouseX, int mouseY, float a, float dt) {
        float expandEase = AnimationUtil.easeOutQuad(MathHelper.clamp(settingsAnim, 0.0F, 1.0F));
        float fullBlockH = settingsBlockHeight();
        float visibleH = fullBlockH * expandEase;
        if (visibleH < 0.5F) {
            return;
        }

        float blockTop = cyTop + CARD_H;
        float listX = card.x;
        float listW = card.w;

        float sepInset = Math.max(themeCardRound + 4.0F, 12.0F);

        ScissorUtil.push(listX, blockTop, listW, visibleH);

        drawModuleSeparator(context, listX, listW, blockTop + SETTING_SEP_H * 0.5F - 0.5F,
            sepInset, fade(LINE, a * expandEase));

        List<Row> rows = buildSettingRows();
        float listY = blockTop + SETTING_SEP_H;
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            float ry = listY + row.offsetY;
            float totalRowH = row.rowHeight;
            if (ry + totalRowH <= blockTop || ry >= blockTop + visibleH || row.appear < 0.02F || totalRowH < 0.5F) {
                continue;
            }

            if (i > 0) {
                float lineY = ry - SETTING_SEP_H * 0.5F - 0.5F;
                drawModuleSeparator(context, listX, listW, lineY, sepInset,
                    fade(LINE, a * expandEase * MathHelper.clamp(row.appear, 0.0F, 1.0F)));
            }

            float clipTop = Math.max(blockTop, ry);
            float clipBottom = Math.min(blockTop + visibleH, ry + totalRowH);
            float clipH = clipBottom - clipTop;
            if (clipH < 0.5F) {
                continue;
            }

            float ease = AnimationUtil.easeOutQuad(MathHelper.clamp(row.appear, 0.0F, 1.0F));
            ScissorUtil.push(listX, clipTop, listW, clipH);
            drawSettingRow(context, row, listX, ry, listW, mouseX, mouseY, a * ease * expandEase, dt);
            ScissorUtil.pop();
        }

        ScissorUtil.pop();
    }

    @SuppressWarnings("unchecked")
    private void drawSettingRow(DrawContext context, Row row, float px, float ry, float w, int mouseX, int mouseY, float a, float dt) {
        FontRenderer label = Fonts.quicksand().regular(10);
        if (inside(mouseX, mouseY, px, ry, w, SETTING_ROW_H)) {
            RenderUtil.drawRound(context, px + 6.0F, ry + 1.0F, w - 12.0F, SETTING_ROW_H - 2.0F, themeControlRound, fade(0x08FFFFFF, a));
        }
        float ctrlW = row.ctrlW;
        float ctrlX = px + w - ctrlW - 12.0F;

        boolean sliderRow = row.setting instanceof NumberSetting || row.setting instanceof MultiSliderSetting;
        float valueReserve = sliderRow ? 34.0F : 0.0F;
        float labelMax = Math.max(20.0F, ctrlX - valueReserve - (px + 12.0F) - 6.0F);
        String rowLabel = row.setting != null ? row.setting.getDisplayName() : row.label;
        label.drawScrolling(context, rowLabel, px + 12.0F, ry + (SETTING_ROW_H - 10.0F) * 0.5F,
            labelMax, fade(withAlpha(cText, 0xE6), a), time);
        float btnH = 18.0F;

        if (row.kind == RowKind.MODULE_BIND) {
            String txt = capturingModuleBind ? "[ press ]" : BindCodes.getName(settingsDisplay.getBind());
            drawButton(context, ctrlX, ry + (SETTING_ROW_H - btnH) * 0.5F, ctrlW, btnH, txt, mouseX, mouseY, a, frameBg, frameBgHi, cText, themeControlRound);
        } else if (row.setting instanceof ThemeSetting ts) {
            themeRenderer.render(context, ts, row.label, px, ry, w, ctrlW, ctrlX, mouseX, mouseY, a, dt, palette);
        } else if (row.setting instanceof MultiSliderSetting ms) {
            multiSliderRenderer.render(context, ms, row.label, px, ry, w, ctrlW, ctrlX, mouseX, mouseY, a, dt, palette);
        } else if (row.setting instanceof ListSetting list) {
            listRenderer.render(context, list, row.label, px, ry, w, ctrlW, ctrlX, mouseX, mouseY, a, dt, palette);
        } else if (row.setting instanceof BooleanSetting bool) {
            booleanRenderer.render(context, bool, row.label, px, ry, w, ctrlW, ctrlX, mouseX, mouseY, a, dt, palette);
        } else if (row.setting instanceof NumberSetting num) {
            numberRenderer.render(context, num, row.label, px, ry, w, ctrlW, ctrlX, mouseX, mouseY, a, dt, palette);
        } else if (row.setting instanceof ModeSetting mode) {
            modeRenderer.render(context, mode, row.label, px, ry, w, ctrlW, ctrlX, mouseX, mouseY, a, dt, palette);
        } else if (row.setting instanceof BindSetting bind) {
            bindRenderer.render(context, bind, row.label, px, ry, w, ctrlW, ctrlX, mouseX, mouseY, a, dt, palette);
        } else if (row.setting instanceof ColorSetting color) {
            colorRenderer.render(context, color, row.label, px, ry, w, ctrlW, ctrlX, mouseX, mouseY, a, dt, palette);
        } else if (row.setting instanceof StringSetting str) {
            stringRenderer.render(context, str, row.label, px, ry, w, ctrlW, ctrlX, mouseX, mouseY, a, dt, palette);
        }
    }

    private void drawToggle(DrawContext context, String id, float x, float y, boolean on, float a, float dt) {
        float h = toggleH();
        float w = toggleW()+3;
        float r = h * 0.5F;
        float t = anim("tg_" + id, on ? 1.0F : 0.0F, dt, GUI_TOGGLE_SPEED);
        int bg = lerpColor(TOGGLE_OFF, acc, t);
        RenderUtil.drawRound(context, x, y, w, h, r, fade(bg, a));
        float knobR = r - 2.0F;
        float cx = MathHelper.lerp(t, x + r, x + w - r-4);
        float knobW = knobR * 2.0F + 4.0F;
        float knobH = knobR * 2.0F;
        float moveT = on ? t : 1.0F - t;
        float stretch = MathHelper.sin(moveT * MathHelper.PI);
        float knobGrowW = 3.5F * stretch;
        float knobGrowH = 1.0F * stretch;
        RenderUtil.drawRound(
            context,
            cx - knobR - knobGrowW * 0.5F,
            y + r - knobR - knobGrowH * 0.5F,
            knobW + knobGrowW,
            knobH + knobGrowH,
            knobR + knobGrowH * 0.35F,
            fade(0xFFF5F5FA, a)
        );
    }

    private static float toggleH() {
        return 13.0F;
    }

    private static float toggleW() {
        return toggleH() * 1.85F;
    }

    private void drawBindHint(DrawContext context, float a) {
        if (!bindRenderer.isCapturing() && !capturingModuleBind) {
            return;
        }
        FontRenderer font = Fonts.quicksand().regular(11);
        String text = tr("clickgui.bind_hint");
        float bw = font.getWidth(text) + 22.0F;
        float x = 14.0F;
        float y = height - 28.0F;
        RenderUtil.drawRound(context, x, y, bw, 18.0F, 5.0F, fade(0xF01D212E, a));
        font.draw(context, text, x + 11.0F, y + (18.0F - 11.0F) * 0.5F, fade(cText, a));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (bindRenderer.isCapturing()) {
            if (bindRenderer.handleMouseCapture(button)) {
                return true;
            }
        }
        if (capturingModuleBind) {
            int code = BindCodes.fromMouseButton(button);
            if (code != Integer.MIN_VALUE) {
                settingsDisplay.setBind(code);
                capturingModuleBind = false;
                return true;
            }
        }

        if (themeEditorOpen && clickThemeEditor(mouseX, mouseY, button)) {
            return true;
        }

        if (clickConfig(mouseX, mouseY, button)) {
            return true;
        }

        float wx = getMainDrag().getX();
        float wy = getMainDrag().getY();

        float[] lang = languageControlBounds(wx, wy);
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && inside(mouseX, mouseY, lang[0], lang[1], lang[2], lang[3])) {
            searchFocused = false;
            float half = lang[2] * 0.5F;
            var langManager = SilentiumCore.getInstance().getLanguageManager();
            if (mouseX < lang[0] + half) {
                langManager.setLanguage(me.everyone.silentium.client.api.lang.Language.EU);
            } else {
                langManager.setLanguage(me.everyone.silentium.client.api.lang.Language.RU);
            }
            SoundUtil.playUiClick();
            return true;
        }

        float[] search = searchFieldBounds(wx, wy);
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && inside(mouseX, mouseY, search[0], search[1], search[2], search[3])) {
            searchFocused = true;
            setConfigFocused(false);
            SoundUtil.playUiClick();
            return true;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            searchFocused = false;
        }

        float[] brand = brandDragBounds(wx, wy);
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && inside(mouseX, mouseY, brand[0], brand[1], brand[2], brand[3])) {
            dragging = true;
            dragOffX = (float) mouseX - getMainDrag().getX();
            dragOffY = (float) mouseY - getMainDrag().getY();
            return true;
        }

        List<float[]> rows = sidebarRows();
        int i = 0;
        for (Category cat : visibleCategories()) {
            float rowY = wy + rows.get(i)[0];
            if (inside(mouseX, mouseY, wx, rowY, SIDE_W - 6.0F, ROW_H)) {
                if (cat != currentCat) {
                    categoryDirection = cat.ordinal() > currentCat.ordinal() ? 1 : -1;
                    currentCat = cat;
                    lastCategory = cat.name();
                    categoryAnim = 0.0F;
                    searchQuery = "";
                    lastSearchQuery = "";
                    searchListAnim = 1.0F;
                    searchFocused = false;
                    scroll = 0.0F;
                    scrollTarget = 0.0F;
                    lastScroll = 0.0F;

                    if (settingsModule != null) {
                        closeSettings();
                    }
                    SilentiumCore.getInstance().getConfigManager().requestAutoSave();
                }
                return true;
            }
            i++;
        }

        float footerY = wy + winH() - FOOTER_H;
        if (inside(mouseX, mouseY, wx + 18.0F, footerY + 10.0F, SIDE_W - 28.0F, 30.0F)) {
            openThemeEditor();
            SoundUtil.playUiClick();
            return true;
        }

        for (Card card : cards()) {
            float cyTop = card.y - scroll;
            if (!isCardInsideModuleViewport(card.x, cyTop, card.w, card.h)) {
                continue;
            }

            if (isSettingsOpenFor(card.module) && settingsAnim > 0.5F
                && inside(mouseX, mouseY, card.x, cyTop + CARD_H, card.w, card.h - CARD_H)) {
                if (clickInlineSettings(card, cyTop, mouseX, mouseY, button)) {
                    return true;
                }
            }

            float togX = card.x + card.w - CARD_PAD - toggleW() - 2.0F;
            float togY = cyTop + (CARD_H - toggleH()) * 0.5F;
            boolean onHeader = inside(mouseX, mouseY, card.x, cyTop, card.w, CARD_H);

            if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT && onHeader) {
                if (settingsModule == card.module) {
                    closeSettings();
                } else {
                    openSettings(card.module);
                }
                return true;
            }

            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && onHeader) {

                if (inside(mouseX, mouseY, togX - 4.0F, togY - 4.0F, toggleW() + 8.0F, toggleH() + 8.0F)
                    || inside(mouseX, mouseY, card.x, cyTop, togX - card.x - 4.0F, CARD_H)) {
                    card.module.toggle();
                    return true;
                }
            }
        }

        if (inside(mouseX, mouseY, wx, wy, winW(), winH())) {
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private boolean clickInlineSettings(Card card, float cyTop, double mouseX, double mouseY, int button) {
        if (settingsDisplay == null) {
            return false;
        }
        List<Row> rows = buildSettingRows();
        float listX = card.x;
        float listW = card.w;
        float listY = cyTop + CARD_H + SETTING_SEP_H;
        float listBottom = cyTop + card.h;
        float listTop = cyTop + CARD_H;

        for (Row row : rows) {
            if (row.appear < 0.85F) {
                continue;
            }
            float ry = listY + row.offsetY;
            float totalRowH = row.rowHeight;
            if (ry + totalRowH < listTop || ry > listBottom) {
                continue;
            }
            float ctrlW = row.ctrlW;
            float ctrlX = listX + listW - ctrlW - 12.0F;

            if (row.kind == RowKind.MODULE_BIND && inside(mouseX, mouseY, ctrlX, ry, ctrlW, SETTING_ROW_H)) {
                capturingModuleBind = true;
                bindRenderer.stopCapture();
                return true;
            }
            if (row.setting instanceof ThemeSetting ts && themeRenderer.mouseClicked(ts, mouseX, mouseY, button, ctrlX, ctrlW, ry, SETTING_ROW_H, palette)) {
                return true;
            }
            if (row.setting instanceof BooleanSetting bool && booleanRenderer.mouseClicked(bool, mouseX, mouseY, button, ctrlX, ctrlW, ry, SETTING_ROW_H, palette)) {
                return true;
            }
            if (row.setting instanceof ModeSetting mode && modeRenderer.mouseClicked(mode, mouseX, mouseY, button, ctrlX, ctrlW, ry, SETTING_ROW_H, palette)) {
                return true;
            }
            if (row.setting instanceof BindSetting bind && inside(mouseX, mouseY, ctrlX, ry, ctrlW, SETTING_ROW_H)) {
                bindRenderer.mouseClicked(bind, mouseX, mouseY, button, ctrlX, ctrlW, ry, SETTING_ROW_H, palette);
                capturingModuleBind = false;
                return true;
            }
            if (row.setting instanceof ListSetting list) {
                if (listRenderer.handleClick(list, mouseX, mouseY, listX, ctrlX, ctrlW, ry, listTop, listBottom)) {
                    return true;
                }
            }
            if (row.setting instanceof MultiSliderSetting ms && multiSliderRenderer.mouseClicked(ms, mouseX, mouseY, button, ctrlX, ctrlW, ry, SETTING_ROW_H, palette)) {
                return true;
            }
            if (row.setting instanceof NumberSetting num && numberRenderer.mouseClicked(num, mouseX, mouseY, button, ctrlX, ctrlW, ry, SETTING_ROW_H, palette)) {
                return true;
            }
        }
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (dragging && getMainDrag() != null) {
            float nx = MathHelper.clamp((float) mouseX - dragOffX, 0.0F, width - winW());
            float ny = MathHelper.clamp((float) mouseY - dragOffY, 0.0F, height - winH());
            getMainDrag().setPosition(nx, ny);
            return true;
        }
        if (themeMouseDragged(mouseX, mouseY)) {
            return true;
        }
        if (multiSliderRenderer.isDragging()) {
            multiSliderRenderer.mouseDragged(mouseX);
            return true;
        }
        if (numberRenderer.isDragging()) {
            numberRenderer.mouseDragged(mouseX);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        dragging = false;
        themeMouseReleased();
        numberRenderer.mouseReleased();
        multiSliderRenderer.mouseReleased();
        SilentiumCore.getInstance().getConfigManager().requestAutoSave();
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double hAmount, double vAmount) {
        if (configMouseScrolled(mouseX, mouseY, vAmount)) {
            return true;
        }
        if (themeMouseScrolled(mouseX, mouseY, vAmount)) {
            return true;
        }
        if (inside(mouseX, mouseY, getMainDrag().getX() + SIDE_W, getMainDrag().getY() + HEADER_H, winW() - SIDE_W, winH() - HEADER_H)) {
            scrollTarget = MathHelper.clamp(scrollTarget - (float) vAmount * 26.0F, 0.0F, maxScroll());
            lastScroll = scrollTarget;
            SilentiumCore.getInstance().getConfigManager().requestAutoSave();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, hAmount, vAmount);
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (searchFocused && chr >= ' ' && chr != 127 && searchQuery.length() < 40) {
            searchQuery += chr;
            return true;
        }
        if (configCharTyped(chr)) {
            return true;
        }
        return super.charTyped(chr, modifiers);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (searchFocused) {
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
                if (!searchQuery.isEmpty()) {
                    searchQuery = searchQuery.substring(0, searchQuery.length() - 1);
                }
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                if (!searchQuery.isEmpty()) {
                    searchQuery = "";
                    return true;
                }
                searchFocused = false;
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                searchFocused = false;
                return true;
            }

            return true;
        }

        if (configKeyPressed(keyCode)) {
            return true;
        }
        if (bindRenderer.isCapturing()) {
            return bindRenderer.handleKeyCapture(keyCode);
        }
        if (capturingModuleBind) {
            settingsDisplay.setBind(keyCode == GLFW.GLFW_KEY_ESCAPE ? GLFW.GLFW_KEY_UNKNOWN : keyCode);
            capturingModuleBind = false;
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {

            if (themeEditorOpen) {
                closeThemeEditor();
                return true;
            }
            if (!searchQuery.isEmpty()) {
                searchQuery = "";
                return true;
            }

            close();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private List<float[]> sidebarRows() {
        List<float[]> out = new ArrayList<>();
        float cursorY = SIDE_START_Y;
        String last = null;
        int i = 0;
        for (Category cat : visibleCategories()) {
            String group = groupOf(cat);
            if (!group.equals(last)) {
                if (i > 0) {
                    cursorY += GROUP_GAP;
                }
                cursorY += GROUP_TEXT_H;
                last = group;
            }
            out.add(new float[] { cursorY });
            cursorY += ROW_H + ROW_GAP;
            i++;
        }
        return out;
    }

    private List<Card> cards() {
        cardsCache.clear();
        float pageX = getMainDrag().getX() + SIDE_W;
        float pageY = getMainDrag().getY() + HEADER_H;
        float pageW = winW() - SIDE_W;
        float cardW = (pageW - CARD_PAD * 2.0F - CARD_GAP * (CARD_COLS - 1)) / CARD_COLS;
        List<Module> modules = modulesForCategory();
        float expandEase = AnimationUtil.easeOutQuad(MathHelper.clamp(settingsAnim, 0.0F, 1.0F));
        float blockH = settingsDisplay != null && settingsAnim > 0.001F ? settingsBlockHeight() * expandEase : 0.0F;

        float[] colY = new float[CARD_COLS];
        for (int c = 0; c < CARD_COLS; c++) {
            colY[c] = pageY + CARD_PAD;
        }
        for (int i = 0; i < modules.size(); i++) {
            Module module = modules.get(i);
            int col = i % CARD_COLS;
            float h = CARD_H;
            if (settingsDisplay == module && blockH > 0.0F) {
                h += blockH;
            }
            float x = pageX + CARD_PAD + col * (cardW + CARD_GAP);
            cardsCache.add(new Card(module, x, colY[col], cardW, h));
            colY[col] += h + CARD_GAP;
        }
        return cardsCache;
    }

    private List<Module> modulesForCategory() {
        String q = searchQuery == null ? "" : searchQuery.trim().toLowerCase();

        if (modulesCacheCat == currentCat && q.equals(modulesCacheQuery) && !modulesCache.isEmpty()) {
            return modulesCache;
        }
        modulesCacheCat = currentCat;
        modulesCacheQuery = q;
        Comparator<Module> order = Comparator
            .comparingInt(Module::getPriority)
            .thenComparing(Module::getName, String.CASE_INSENSITIVE_ORDER);
        if (q.isEmpty()) {
            modulesCache = SilentiumCore.getInstance().getModuleManager().getModules(currentCat).stream()
                .sorted(order)
                .toList();
            return modulesCache;
        }

        modulesCache = SilentiumCore.getInstance().getModuleManager().getModules().stream()
            .filter(module -> {
                String name = module.getName() == null ? "" : module.getName().toLowerCase();
                String display = module.getDisplayName() == null ? "" : module.getDisplayName().toLowerCase();
                return name.contains(q) || display.contains(q);
            })
            .sorted(order)
            .toList();
        return modulesCache;
    }

    private static List<Category> visibleCategories() {
        return java.util.Arrays.stream(Category.values())
            .filter(category -> category != Category.THEME)
            .toList();
    }

    private float maxScroll() {
        List<Module> modules = modulesForCategory();
        float expandEase = AnimationUtil.easeOutQuad(MathHelper.clamp(settingsAnim, 0.0F, 1.0F));
        float blockH = settingsDisplay != null && settingsAnim > 0.001F ? settingsBlockHeight() * expandEase : 0.0F;
        float[] colH = new float[CARD_COLS];
        for (int i = 0; i < modules.size(); i++) {
            float h = CARD_H;
            if (settingsDisplay == modules.get(i) && blockH > 0.0F) {
                h += blockH;
            }
            int col = i % CARD_COLS;
            colH[col] += h + CARD_GAP;
        }
        float tallest = 0.0F;
        for (float h : colH) {
            tallest = Math.max(tallest, Math.max(0.0F, h - CARD_GAP));
        }
        float content = CARD_PAD * 2.0F + tallest;
        float visible = winH() - HEADER_H;
        return Math.max(0.0F, content - visible);
    }

    private boolean isCardInsideModuleViewport(float x, float y, float w, float h) {
        float pageX = getMainDrag().getX() + SIDE_W;
        float pageY = getMainDrag().getY() + HEADER_H;
        float pageW = winW() - SIDE_W;
        float pageH = winH() - HEADER_H;
        return x + w > pageX && x < pageX + pageW && y + h > pageY && y < pageY + pageH;
    }

    private void updateSettingAppearAnims(float dt) {
        if (settingsDisplay == null) {
            return;
        }

        String moduleKey = settingsDisplay.getName();
        float stepDt = Math.max(dt, 0.001F);
        for (Setting<?> setting : settingsDisplay.getSettings()) {
            String animKey = moduleKey + "\0" + setting.getName();
            boolean visible = setting.isVisible();
            float target = visible ? 1.0F : 0.0F;
            float current = settingAppearAnims.getOrDefault(animKey, 0.0F);
            Boolean wasVisible = settingVisiblePrev.get(animKey);

            if (visible && (wasVisible == null || !wasVisible) && current < 0.05F) {
                current = 0.0F;
            }

            if (visible && wasVisible == null && settingAppearAnims.containsKey(animKey) && current >= 0.99F) {

            }

            float appear = AnimationUtil.fast(current, target, stepDt, 16.0F);

            if (Math.abs(appear - target) < 0.004F) {
                appear = target;
            }
            settingAppearAnims.put(animKey, appear);
            settingVisiblePrev.put(animKey, visible);
        }
    }

    private List<Row> buildSettingRows() {
        List<Row> out = new ArrayList<>();
        if (settingsDisplay == null) {
            return out;
        }

        float offset = 0.0F;

        out.add(new Row(RowKind.MODULE_BIND, null, tr("clickgui.keybind"), 86.0F, offset, 1.0F, SETTING_ROW_H));
        offset += SETTING_ROW_H;

        String moduleKey = settingsDisplay.getName();
        for (Setting<?> setting : settingsDisplay.getSettings()) {
            String animKey = moduleKey + "\0" + setting.getName();
            boolean visible = setting.isVisible();
            float appear = settingAppearAnims.getOrDefault(animKey, visible ? 1.0F : 0.0F);

            if (appear < 0.01F && !visible) {
                continue;
            }

            float ctrlW = setting instanceof ThemeSetting ? 88.0F
                : setting instanceof ListSetting ? 86.0F
                : setting instanceof MultiSliderSetting ? 78.0F
                : setting instanceof NumberSetting ? 72.0F
                : setting instanceof ModeSetting ? 74.0F
                : setting instanceof BindSetting ? 64.0F
                : setting instanceof StringSetting ? 70.0F
                : setting instanceof ColorSetting ? 22.0F
                : toggleW();

            offset += SETTING_SEP_H;

            float fullH = SETTING_ROW_H + rowExtra(setting);
            float eased = AnimationUtil.easeOutQuad(MathHelper.clamp(appear, 0.0F, 1.0F));
            float rowH = fullH * eased;
            out.add(new Row(RowKind.SETTING, setting, setting.getName(), ctrlW, offset, appear, rowH));
            offset += rowH;
        }
        return out;
    }

    private float rowExtra(Setting<?> setting) {
        if (setting == null) {
            return 0.0F;
        }
        if (setting instanceof ListSetting list) {
            return listRenderer.getExtraHeight(list);
        }
        return 0.0F;
    }

    private float settingsBlockHeight() {
        if (settingsDisplay == null) {
            return 0.0F;
        }
        // Full target height (ignore per-row appear) so expandEase animates the whole panel.
        float content = SETTING_ROW_H;
        for (Setting<?> setting : settingsDisplay.getSettings()) {
            String animKey = settingsDisplay.getName() + "\0" + setting.getName();
            boolean visible = setting.isVisible();
            float appear = settingAppearAnims.getOrDefault(animKey, visible ? 1.0F : 0.0F);
            if (!visible && appear < 0.01F) {
                continue;
            }
            float fullH = SETTING_ROW_H + rowExtra(setting);
            float h = visible ? fullH : fullH * AnimationUtil.easeOutQuad(MathHelper.clamp(appear, 0.0F, 1.0F));
            content += SETTING_SEP_H + h;
        }
        return SETTING_SEP_H + content + SETTINGS_BOTTOM_PAD;
    }

    private void openSettings(Module module) {
        settingsModule = module;
        settingsDisplay = module;
        lastSettingsModuleName = module.getName();
        listRenderer.setExpandedList(null);
        // Always replay expand when opening / switching modules.
        settingsAnim = 0.0F;
        seedSettingAppearAnims(module);
        SilentiumCore.getInstance().getConfigManager().requestAutoSave();
        SoundUtil.playUiClick();
    }

    private void closeSettings() {
        closeSettings(true);
    }

    private void closeSettings(boolean clearPersistence) {
        settingsModule = null;
        if (clearPersistence) {
            lastSettingsModuleName = null;
        }
        bindRenderer.stopCapture();
        capturingModuleBind = false;
        listRenderer.setExpandedList(null);
        SilentiumCore.getInstance().getConfigManager().requestAutoSave();
    }

    private float anim(String key, float target, float dt, float speed) {
        float current = anims.getOrDefault(key, target);
        float next = AnimationUtil.fast(current, target, dt, speed);
        anims.put(key, next);
        return next;
    }

    private float deltaTime() {
        long now = System.nanoTime();
        float delta = lastFrameNanos == 0L ? 1.0F / 60.0F : (now - lastFrameNanos) / 1_000_000_000.0F;
        lastFrameNanos = now;
        return MathHelper.clamp(delta, 0.001F, 0.05F);
    }

    private static String groupOf(Category cat) {
        return cat == Category.MISC ? "" : "";
    }

    private static String iconOf(Category cat) {
        return switch (cat) {
            case COMBAT -> Icons.CROSSHAIRS;
            case MOVEMENT -> Icons.RUN;
            case PLAYER -> Icons.USER;
            case VISUALS -> Icons.LAYERS;
            case THEME -> Icons.WAND;
            case MISC -> Icons.CUBE;
        };
    }

    private static String pretty(String enumName) {
        return enumName.charAt(0) + enumName.substring(1).toLowerCase();
    }

    private boolean hasLogoTexture() {
        if (hasLogoTexture == null) {
            hasLogoTexture = MinecraftClient.getInstance().getResourceManager().getResource(LOGO_TEXTURE).isPresent();
        }
        return hasLogoTexture;
    }



    // ===== inlined theme editor / config / helpers =====

    private static final float THEME_W = 420.0F;
    private static final float THEME_H = 292.0F;
    private static final float THEME_HEAD_H = 40.0F;
    private static final float THEME_LIST_W = 112.0F;
    private static final float THEME_PICKER_SIZE = 92.0F;
    private static final float THEME_PICKER_BAR_W = 8.0F;
    private static final float THEME_ROW_H = 20.0F;
    private static final float THEME_ACTION_W = 54.0F;
    private static final float THEME_ACTION_H = 18.0F;
    private static final float THEME_ACTION_GAP = 6.0F;
    private static final float THEME_STYLE_ROW_H = 12.0F;
    private static final float THEME_STYLE_GAP = 2.0F;

    private boolean themeEditorOpen;
    private float themeEditorAnim;
    private boolean themeDragging;
    private float themeOffX;
    private float themeOffY;
    private float themePresetScroll;
    private float themePresetScrollTarget;
    private float themeScroll;
    private float themeScrollTarget;
    private ThemeSlot selectedThemeSlot = ThemeSlot.ACCENT;
    private Theme workingTheme;
    private Theme themeResetTheme;
    private ThemeStyleSlot activeThemeStyle;
    private float themeHue;
    private float themeSaturation;
    private float themeBrightness;
    private float themeAlpha;
    private boolean draggingThemePicker;
    private boolean draggingThemeHue;
    private boolean draggingThemeAlpha;
    private float activeThemeStyleX;
    private float activeThemeStyleW;
private boolean themeEditorIsOpen() {
        return themeEditorOpen;
    }

    private void setThemeEditorOpen(boolean open) {
        themeEditorOpen = open;
    }

    private void openThemeEditor() {
        themeEditorOpen = true;
        lastThemeEditorOpen = true;
        themePresetScroll = 0.0F;
        themePresetScrollTarget = 0.0F;
        themeScroll = 0.0F;
        themeScrollTarget = 0.0F;
        SilentiumCore.getInstance().getConfigManager().requestAutoSave();
        activeThemeStyle = null;

        Theme base = SilentiumCore.getInstance().getThemeManager().getCurrentTheme();
        workingTheme = base;
        themeResetTheme = SilentiumCore.getInstance().getThemeManager().isEditableTheme(base.name()) ? base : null;
        selectedThemeSlot = ThemeSlot.ACCENT;
        syncThemePicker(selectedThemeSlot.get(workingTheme));
    }

    private void closeThemeEditor() {
        themeEditorOpen = false;
        lastThemeEditorOpen = false;
        themeDragging = false;
        draggingThemePicker = false;
        draggingThemeHue = false;
        SilentiumCore.getInstance().getConfigManager().requestAutoSave();
        draggingThemeAlpha = false;
        activeThemeStyle = null;
    }

    private void drawThemeEditorPopup(DrawContext context, int mouseX, int mouseY, float menuA, float dt) {
        themeEditorAnim = AnimationUtil.fast(themeEditorAnim, themeEditorOpen ? 1.0F : 0.0F, dt, GUI_SETTINGS_SPEED);
        if (themeEditorAnim < 0.005F || workingTheme == null) {
            return;
        }

        float a = themeEditorAnim * menuA;

        float scale = 0.92F + 0.08F * themeEditorAnim;
        float w = THEME_W * scale;
        float h = THEME_H * scale;
        float px = getThemeDrag().getX() + (THEME_W - w) * 0.5F;
        float py = getThemeDrag().getY() + (THEME_H - h) * 0.5F;

        RenderUtil.drawBlurRound(
                context,
                px, py, w, h,
                themePopupRound,
                fade(popupBg, a),
                themePopupBlur,
                true, true, true, true);

        Fonts.quicksand().regular(12).draw(context, tr("clickgui.theme"), px + 16.0F, py + 10.0F, fade(cText, a));
        Fonts.quicksand().regular(8).draw(context, tr("clickgui.theme_sub"), px + 16.0F, py + 21.0F, fade(cTextSub, a));
        float closeX = px + w - 30.0F;
        float closeY = py + 9.0F;
        FontRenderer icon = Fonts.icon(11);
        if (inside(mouseX, mouseY, closeX, closeY, 22.0F, 22.0F)) {
            RenderUtil.drawRound(context, closeX, closeY, 22.0F, 22.0F, themeControlRound, fade(0x28FF5A69, a));
        }
        float xw = icon.getWidth(Icons.XMARK);
        icon.draw(context, Icons.XMARK, closeX + (22.0F - xw) * 0.5F, closeY + 6.0F, fade(0xF0DCE1F0, a));
        context.fill((int) (px + 14), (int) (py + THEME_HEAD_H), (int) (px + w - 14), (int) (py + THEME_HEAD_H + 1), fade(LINE, a));

        float presetX = px + 14.0F;
        float listY = py + THEME_HEAD_H + 10.0F;
        float presetW = THEME_LIST_W;
        float slotX = presetX + presetW + 10.0F;
        float slotW = THEME_LIST_W;
        float listH = h - THEME_HEAD_H - 52.0F;

        themePresetScrollTarget = MathHelper.clamp(themePresetScrollTarget, 0.0F, maxThemePresetScroll());
        themePresetScroll = AnimationUtil.fast(themePresetScroll, themePresetScrollTarget, dt, GUI_SCROLL_SPEED);
        themeScrollTarget = MathHelper.clamp(themeScrollTarget, 0.0F, maxThemeScroll());
        themeScroll = AnimationUtil.fast(themeScroll, themeScrollTarget, dt, GUI_SCROLL_SPEED);

        FontRenderer slotFont = Fonts.quicksand().regular(10);
        Fonts.quicksand().regular(9).draw(context, tr("clickgui.themes"), presetX + 2.0F, listY - 11.0F, fade(cTextSub, a));
        List<String> themeNames = SilentiumCore.getInstance().getThemeManager().getThemes().stream().map(Theme::name).toList();
        ScissorUtil.push(presetX, listY, presetW, listH);
        for (int i = 0; i < themeNames.size(); i++) {
            String themeName = themeNames.get(i);
            float rowY = listY + i * (THEME_ROW_H + 4.0F) - themePresetScroll;
            if (rowY + THEME_ROW_H < listY || rowY > listY + listH) {
                continue;
            }
            boolean selected = themeName.equalsIgnoreCase(SilentiumCore.getInstance().getThemeManager().getCurrentTheme().name());
            boolean hovered = inside(mouseX, mouseY, presetX, rowY, presetW, THEME_ROW_H);
            int bg = selected ? 0x24FFFFFF : hovered ? 0x14FFFFFF : 0x0AFFFFFF;
            RenderUtil.drawRound(context, presetX, rowY, presetW, THEME_ROW_H, themeControlRound, fade(bg, a));
            Theme rowTheme = SilentiumCore.getInstance().getThemeManager().getTheme(themeName);
            RenderUtil.drawGradientRound(context, presetX + 6.0F, rowY + 4.0F, 18.0F, 14.0F, 4.0F, fade(rowTheme.accent(), a), fade(rowTheme.accent(), a), fade(rowTheme.accentSecondary(), a), fade(rowTheme.accentSecondary(), a));
            slotFont.draw(context, slotFont.trimToWidth(themeName, presetW - 32.0F), presetX + 30.0F, rowY + 6.0F, fade(selected ? cText : cTextSub, a));
        }
        ScissorUtil.pop();

        boolean editableTheme = SilentiumCore.getInstance().getThemeManager().isEditableTheme(SilentiumCore.getInstance().getThemeManager().getCurrentTheme().name());
        if (!editableTheme) {
            FontRenderer hint = Fonts.quicksand().regular(10);
            RenderUtil.drawRound(context, slotX, listY + 10.0F, w - (slotX - px) - 18.0F, 64.0F, themeCardRound, fade(0x12000000, a));
            hint.draw(context, "Create a custom theme", slotX + 12.0F, listY + 21.0F, fade(cText, a));
            hint.draw(context, "to edit or reset colors.", slotX + 12.0F, listY + 36.0F, fade(cTextSub, a));
            float btnY = py + h - 30.0F;
            drawButton(context, themeActionX(px, w, 0), btnY, THEME_ACTION_W, THEME_ACTION_H, tr("clickgui.new"),
                mouseX, mouseY, a, frameBg, frameBgHi, cText, themeControlRound);
            return;
        }

        Fonts.quicksand().regular(9).draw(context, tr("clickgui.colors"), slotX + 2.0F, listY - 11.0F, fade(cTextSub, a));
        ScissorUtil.push(slotX, listY, slotW, listH);
        for (int i = 0; i < ThemeSlot.values().length; i++) {
            ThemeSlot slot = ThemeSlot.values()[i];
            float rowY = listY + i * (THEME_ROW_H + 4.0F) - themeScroll;
            if (rowY + THEME_ROW_H < listY || rowY > listY + listH) {
                continue;
            }
            boolean selected = slot == selectedThemeSlot;
            boolean hovered = inside(mouseX, mouseY, slotX, rowY, slotW, THEME_ROW_H);
            int bg = selected ? 0x24FFFFFF : hovered ? 0x14FFFFFF : 0x0AFFFFFF;
            RenderUtil.drawRound(context, slotX, rowY, slotW, THEME_ROW_H, themeControlRound, fade(bg, a));
            int color = slot.get(workingTheme);
            RenderUtil.drawRound(context, slotX + 6.0F, rowY + 4.0F, 18.0F, 14.0F, 4.0F, fade(0xFF000000 | (color & 0xFFFFFF), a));
            slotFont.draw(context, slot.label, slotX + 30.0F, rowY + 6.0F, fade(selected ? cText : cTextSub, a));
        }
        ScissorUtil.pop();

        context.draw();

        float pickerX = slotX + slotW + 18.0F;
        float pickerY = themePickerY(listY);
        float hueX = pickerX + THEME_PICKER_SIZE + 10.0F;
        float alphaX = hueX + THEME_PICKER_BAR_W + 8.0F;
        drawThemeStyleEditor(context, pickerX, listY, alphaX + THEME_PICKER_BAR_W - pickerX, mouseX, mouseY, a);
        renderThemePicker(context, pickerX, pickerY, hueX, alphaX, a);

        float btnY = py + h - 30.0F;
        drawButton(context, themeActionX(px, w, 2), btnY, THEME_ACTION_W, THEME_ACTION_H, tr("clickgui.delete"),
            mouseX, mouseY, a, frameBg, frameBgHi, cText, themeControlRound);
        drawButton(context, themeActionX(px, w, 1), btnY, THEME_ACTION_W, THEME_ACTION_H, tr("clickgui.reset"),
            mouseX, mouseY, a, frameBg, frameBgHi, cText, themeControlRound);
        drawButton(context, themeActionX(px, w, 0), btnY, THEME_ACTION_W, THEME_ACTION_H, tr("clickgui.new"),
            mouseX, mouseY, a, frameBg, frameBgHi, cText, themeControlRound);
    }

    private void renderThemePicker(DrawContext context, float pickerX, float pickerY, float hueX, float alphaX, float a) {
        float pickerRadius = THEME_PICKER_SIZE * 0.5F;
        float pickerCenterX = pickerX + pickerRadius;
        float pickerCenterY = pickerY + pickerRadius;
        float edgeSoftness = 1.5F;

        float markerSize = 6.0F;
        float markerOutlineSize = 10.0F;
        float markerOutlineRadius = markerOutlineSize * 0.5F;
        float markerX = pickerX + themeSaturation * THEME_PICKER_SIZE;
        float markerY = pickerY + (1.0F - themeBrightness) * THEME_PICKER_SIZE;
        float markerDx = markerX - pickerCenterX;
        float markerDy = markerY - pickerCenterY;
        float markerDistSq = markerDx * markerDx + markerDy * markerDy;
        float markerMaxDist = Math.max(0.0F, pickerRadius - markerOutlineRadius - 1.0F);
        if (markerDistSq > markerMaxDist * markerMaxDist && markerDistSq > 0.0F) {
            float scale = markerMaxDist / (float) Math.sqrt(markerDistSq);
            markerX = pickerCenterX + markerDx * scale;
            markerY = pickerCenterY + markerDy * scale;
        }

        float hueMarkerY = MathHelper.clamp(pickerY + themeHue * THEME_PICKER_SIZE - 2.0F, pickerY, pickerY + THEME_PICKER_SIZE - 4.0F);
        float alphaMarkerY = MathHelper.clamp(pickerY + (1.0F - themeAlpha) * THEME_PICKER_SIZE - 2.0F, pickerY, pickerY + THEME_PICKER_SIZE - 4.0F);

        for (int ix = 0; ix < (int) THEME_PICKER_SIZE; ix++) {
            for (int iy = 0; iy < (int) THEME_PICKER_SIZE; iy++) {
                float sampleX = pickerX + ix + 0.5F;
                float sampleY = pickerY + iy + 0.5F;
                float dx = sampleX - pickerCenterX;
                float dy = sampleY - pickerCenterY;
                float dist = (float) Math.sqrt(dx * dx + dy * dy);
                if (dist > pickerRadius) {
                    continue;
                }
                float edgeAlpha = MathHelper.clamp((pickerRadius - dist) / edgeSoftness, 0.0F, 1.0F);
                float sat = ix / THEME_PICKER_SIZE;
                float bri = 1.0F - iy / THEME_PICKER_SIZE;
                int rgb = Color.HSBtoRGB(themeHue, sat, bri);
                int color = (Math.round(edgeAlpha * 255.0F) << 24) | (rgb & 0xFFFFFF);
                context.fill(
                    Math.round(pickerX + ix),
                    Math.round(pickerY + iy),
                    Math.round(pickerX + ix + 1.0F),
                    Math.round(pickerY + iy + 1.0F),
                    fade(color, a)
                );
            }
        }

        for (int iy = 0; iy < (int) THEME_PICKER_SIZE; iy += 2) {
            int rgb = Color.HSBtoRGB(iy / THEME_PICKER_SIZE, 1.0F, 1.0F);
            context.fill(Math.round(hueX), Math.round(pickerY + iy), Math.round(hueX + THEME_PICKER_BAR_W), Math.round(pickerY + iy + 2), 0xFF000000 | (rgb & 0xFFFFFF));
        }

        int baseRgb = Color.HSBtoRGB(themeHue, themeSaturation, themeBrightness) & 0xFFFFFF;
        for (int iy = 0; iy < (int) THEME_PICKER_SIZE; iy += 2) {
            float localAlpha = 1.0F - iy / THEME_PICKER_SIZE;
            int color = (Math.round(localAlpha * 255.0F) << 24) | baseRgb;
            context.fill(Math.round(alphaX), Math.round(pickerY + iy), Math.round(alphaX + THEME_PICKER_BAR_W), Math.round(pickerY + iy + 2), color);
        }

        context.draw();

        RenderUtil.drawRoundOutline(context, pickerX, pickerY, THEME_PICKER_SIZE, THEME_PICKER_SIZE, pickerRadius, 1.0F, fade(0x52FFFFFF, a));
        RenderUtil.drawRoundOutline(context, hueX, pickerY, THEME_PICKER_BAR_W, THEME_PICKER_SIZE, 4.0F, 1.0F, fade(0x52FFFFFF, a));
        drawThemeBarMarker(context, hueX, hueMarkerY, a);

        RenderUtil.drawRoundOutline(context, alphaX, pickerY, THEME_PICKER_BAR_W, THEME_PICKER_SIZE, 4.0F, 1.0F, fade(0x52FFFFFF, a));
        drawThemeBarMarker(context, alphaX, alphaMarkerY, a);

        drawThemePickerMarker(context, markerX, markerY, markerOutlineSize, markerSize, a);
    }

    private void drawThemeStyleEditor(DrawContext context, float x, float y, float w, int mouseX, int mouseY, float a) {
        Fonts.quicksand().regular(9).draw(context, tr("clickgui.style"), x, y - 11.0F, fade(cTextSub, a));
        FontRenderer label = Fonts.quicksand().regular(8);
        FontRenderer value = Fonts.quicksand().regular(8);

        for (int i = 0; i < ThemeStyleSlot.values().length; i++) {
            ThemeStyleSlot slot = ThemeStyleSlot.values()[i];
            float rowY = y + i * (THEME_STYLE_ROW_H + THEME_STYLE_GAP);
            float barX = x + 48.0F;
            float barW = Math.max(30.0F, w - 64.0F);
            float trackY = rowY + 5.0F;
            boolean hovered = inside(mouseX, mouseY, barX - 3.0F, rowY, barW + 6.0F, THEME_STYLE_ROW_H);
            float pct = slot.percent(workingTheme);
            float knobX = barX + barW * pct;

            label.draw(context, slot.label, x, rowY + 2.0F, fade(hovered || slot == activeThemeStyle ? cText : cTextSub, a));
            value.draw(context, Integer.toString(slot.get(workingTheme)), x + w - value.getWidth(Integer.toString(slot.get(workingTheme))), rowY + 2.0F, fade(cTextSub, a));
            RenderUtil.drawRound(context, barX, trackY, barW, 3.0F, 1.5F, fade(frameBg, a));
            RenderUtil.drawRound(context, barX, trackY, barW * pct, 3.0F, 1.5F, fade(acc, a));
            RenderUtil.drawRound(context, knobX - 3.5F, rowY + 2.5F, 7.0F, 7.0F, 3.5F, fade(0xFFFCFCFF, a));
            RenderUtil.drawRoundOutline(context, knobX - 4.5F, rowY + 1.5F, 9.0F, 9.0F, 4.5F, 1.0F, fade(withAlpha(acc, 0x8A), a));
        }
    }

    private boolean clickThemeEditor(double mouseX, double mouseY, int button) {
        float px = getThemeDrag().getX();
        float py = getThemeDrag().getY();
        if (!inside(mouseX, mouseY, px, py, THEME_W, THEME_H)) {
            return false;
        }

        if (inside(mouseX, mouseY, px + THEME_W - 30.0F, py + 9.0F, 22.0F, 22.0F)) {
            close();
            return true;
        }
        if (inside(mouseX, mouseY, px, py, THEME_W - 36.0F, THEME_HEAD_H)) {
            themeDragging = true;
            themeOffX = (float) mouseX - getThemeDrag().getX();
            themeOffY = (float) mouseY - getThemeDrag().getY();
            return true;
        }

        float presetX = px + 14.0F;
        float listY = py + THEME_HEAD_H + 10.0F;
        float presetW = THEME_LIST_W;
        float slotX = presetX + presetW + 10.0F;
        float slotW = THEME_LIST_W;
        float listH = THEME_H - THEME_HEAD_H - 52.0F;
        if (inside(mouseX, mouseY, presetX, listY, presetW, listH)) {
            List<String> themeNames = SilentiumCore.getInstance().getThemeManager().getThemes().stream().map(Theme::name).toList();
            for (int i = 0; i < themeNames.size(); i++) {
                float rowY = listY + i * (THEME_ROW_H + 4.0F) - themePresetScroll;
                if (inside(mouseX, mouseY, presetX, rowY, presetW, THEME_ROW_H)) {
                    String themeName = themeNames.get(i);
                    SilentiumCore.getInstance().getThemeManager().setCurrentTheme(themeName);
                    refreshPalette();
                    activeThemeStyle = null;
                    if (SilentiumCore.getInstance().getThemeManager().isEditableTheme(themeName)) {
                        workingTheme = SilentiumCore.getInstance().getThemeManager().getCurrentTheme();
                        themeResetTheme = workingTheme;
                        syncThemePicker(selectedThemeSlot.get(workingTheme));
                    } else {
                        workingTheme = SilentiumCore.getInstance().getThemeManager().getCurrentTheme();
                        themeResetTheme = null;
                    }
                    return true;
                }
            }
        }

        boolean editableTheme = SilentiumCore.getInstance().getThemeManager().isEditableTheme(SilentiumCore.getInstance().getThemeManager().getCurrentTheme().name());
        if (!editableTheme) {
            float btnY = py + THEME_H - 30.0F;
            if (inside(mouseX, mouseY, themeActionX(px, THEME_W, 0), btnY, THEME_ACTION_W, THEME_ACTION_H)) {
                activeThemeStyle = null;
                workingTheme = SilentiumCore.getInstance().getThemeManager().createCustomThemeFrom(SilentiumCore.getInstance().getThemeManager().getCurrentTheme());
                themeResetTheme = workingTheme;
                syncThemePicker(selectedThemeSlot.get(workingTheme));
                refreshPalette();
                return true;
            }
            return true;
        }

        if (inside(mouseX, mouseY, slotX, listY, slotW, listH)) {
            for (int i = 0; i < ThemeSlot.values().length; i++) {
                float rowY = listY + i * (THEME_ROW_H + 4.0F) - themeScroll;
                if (inside(mouseX, mouseY, slotX, rowY, slotW, THEME_ROW_H)) {
                    selectedThemeSlot = ThemeSlot.values()[i];
                    syncThemePicker(selectedThemeSlot.get(workingTheme));
                    return true;
                }
            }
        }

        float pickerX = slotX + slotW + 18.0F;
        float styleW = THEME_PICKER_SIZE + 10.0F + THEME_PICKER_BAR_W + 8.0F + THEME_PICKER_BAR_W;
        float pickerY = themePickerY(listY);
        float hueX = pickerX + THEME_PICKER_SIZE + 10.0F;
        float alphaX = hueX + THEME_PICKER_BAR_W + 8.0F;
        for (int i = 0; i < ThemeStyleSlot.values().length; i++) {
            float rowY = listY + i * (THEME_STYLE_ROW_H + THEME_STYLE_GAP);
            float barX = pickerX + 48.0F;
            float barW = Math.max(30.0F, styleW - 64.0F);
            if (inside(mouseX, mouseY, barX - 3.0F, rowY, barW + 6.0F, THEME_STYLE_ROW_H)) {
                activeThemeStyle = ThemeStyleSlot.values()[i];
                activeThemeStyleX = barX;
                activeThemeStyleW = barW;
                updateThemeStyle(mouseX);
                return true;
            }
        }
        if (insideCircle(mouseX, mouseY, pickerX, pickerY, THEME_PICKER_SIZE)) {
            draggingThemePicker = true;
            updateThemePicker(mouseX, mouseY, pickerX, pickerY);
            return true;
        }
        if (inside(mouseX, mouseY, hueX, pickerY, THEME_PICKER_BAR_W, THEME_PICKER_SIZE)) {
            draggingThemeHue = true;
            updateThemeHue(mouseY, pickerY);
            return true;
        }
        if (inside(mouseX, mouseY, alphaX, pickerY, THEME_PICKER_BAR_W, THEME_PICKER_SIZE)) {
            draggingThemeAlpha = true;
            updateThemeAlpha(mouseY, pickerY);
            return true;
        }

        float btnY = py + THEME_H - 30.0F;
        if (inside(mouseX, mouseY, themeActionX(px, THEME_W, 0), btnY, THEME_ACTION_W, THEME_ACTION_H)) {
            activeThemeStyle = null;
            workingTheme = SilentiumCore.getInstance().getThemeManager().createCustomThemeFrom(SilentiumCore.getInstance().getThemeManager().getCurrentTheme());
            themeResetTheme = workingTheme;
            syncThemePicker(selectedThemeSlot.get(workingTheme));
            refreshPalette();
            return true;
        }
        if (inside(mouseX, mouseY, themeActionX(px, THEME_W, 1), btnY, THEME_ACTION_W, THEME_ACTION_H)) {
            activeThemeStyle = null;
            resetWorkingTheme();
            return true;
        }
        if (inside(mouseX, mouseY, themeActionX(px, THEME_W, 2), btnY, THEME_ACTION_W, THEME_ACTION_H)) {
            activeThemeStyle = null;
            deleteWorkingTheme();
            return true;
        }
        return true;
    }

    private boolean themeMouseDragged(double mouseX, double mouseY) {
        if (themeDragging && getThemeDrag() != null) {
            float nx = MathHelper.clamp((float) mouseX - themeOffX, 0.0F, width - THEME_W);
            float ny = MathHelper.clamp((float) mouseY - themeOffY, 0.0F, height - THEME_H);
            getThemeDrag().setPosition(nx, ny);
            return true;
        }
        if (draggingThemePicker) {
            updateThemePicker(mouseX, mouseY, getThemeDrag().getX() + 14.0F + THEME_LIST_W + 10.0F + THEME_LIST_W + 18.0F, themePickerY(getThemeDrag().getY() + THEME_HEAD_H + 10.0F));
            return true;
        }
        if (draggingThemeHue) {
            updateThemeHue(mouseY, themePickerY(getThemeDrag().getY() + THEME_HEAD_H + 10.0F));
            return true;
        }
        if (draggingThemeAlpha) {
            updateThemeAlpha(mouseY, themePickerY(getThemeDrag().getY() + THEME_HEAD_H + 10.0F));
            return true;
        }
        if (activeThemeStyle != null) {
            updateThemeStyle(mouseX);
            return true;
        }
        return false;
    }

    private void themeMouseReleased() {
        themeDragging = false;
        draggingThemePicker = false;
        draggingThemeHue = false;
        draggingThemeAlpha = false;
        activeThemeStyle = null;
    }

    private boolean themeMouseScrolled(double mouseX, double mouseY, double vAmount) {
        if (!themeEditorOpen || !inside(mouseX, mouseY, getThemeDrag().getX(), getThemeDrag().getY(), THEME_W, THEME_H)) {
            return false;
        }
        float presetX = getThemeDrag().getX() + 14.0F;
        float listY = getThemeDrag().getY() + THEME_HEAD_H + 10.0F;
        float presetW = THEME_LIST_W;
        float slotX = presetX + presetW + 10.0F;
        float slotW = THEME_LIST_W;
        float listH = THEME_H - THEME_HEAD_H - 52.0F;
        if (inside(mouseX, mouseY, presetX, listY, presetW, listH)) {
            themePresetScrollTarget = MathHelper.clamp(themePresetScrollTarget - (float) vAmount * 24.0F, 0.0F, maxThemePresetScroll());
            return true;
        }
        if (SilentiumCore.getInstance().getThemeManager().isEditableTheme(SilentiumCore.getInstance().getThemeManager().getCurrentTheme().name())
            && inside(mouseX, mouseY, slotX, listY, slotW, listH)) {
            themeScrollTarget = MathHelper.clamp(themeScrollTarget - (float) vAmount * 24.0F, 0.0F, maxThemeScroll());
            return true;
        }
        return true;
    }

    private void resetWorkingTheme() {
        if (workingTheme == null || themeResetTheme == null) {
            return;
        }
        workingTheme = themeResetTheme;
        SilentiumCore.getInstance().getThemeManager().updateCustomTheme(workingTheme);
        syncThemePicker(selectedThemeSlot.get(workingTheme));
        refreshPalette();
        toast("Theme reset", NotificationType.SUCCESS);
    }

    private void deleteWorkingTheme() {
        if (workingTheme == null) {
            return;
        }
        String themeName = workingTheme.name();
        if (!SilentiumCore.getInstance().getThemeManager().deleteCustomTheme(themeName)) {
            toast("Can't delete built-in theme", NotificationType.ERROR);
            return;
        }

        Theme nextTheme = SilentiumCore.getInstance().getThemeManager().getCurrentTheme();
        workingTheme = nextTheme;
        themeResetTheme = nextTheme != null && SilentiumCore.getInstance().getThemeManager().isEditableTheme(nextTheme.name()) ? nextTheme : null;
        if (workingTheme != null) {
            syncThemePicker(selectedThemeSlot.get(workingTheme));
        }
        refreshPalette();
        toast("Deleted \"" + themeName + "\"", NotificationType.SUCCESS);
    }

    private void syncThemePicker(int color) {
        float[] hsb = Color.RGBtoHSB((color >> 16) & 0xFF, (color >> 8) & 0xFF, color & 0xFF, null);
        themeHue = hsb[0];
        themeSaturation = hsb[1];
        themeBrightness = hsb[2];
        themeAlpha = ((color >>> 24) & 0xFF) / 255.0F;
    }

    private void updateThemePicker(double mouseX, double mouseY, float x, float y) {
        themeSaturation = MathHelper.clamp((float) ((mouseX - x) / THEME_PICKER_SIZE), 0.0F, 1.0F);
        themeBrightness = 1.0F - MathHelper.clamp((float) ((mouseY - y) / THEME_PICKER_SIZE), 0.0F, 1.0F);
        applyThemeColor();
    }

    private void updateThemeHue(double mouseY, float y) {
        themeHue = MathHelper.clamp((float) ((mouseY - y) / THEME_PICKER_SIZE), 0.0F, 1.0F);
        applyThemeColor();
    }

    private void updateThemeAlpha(double mouseY, float y) {
        themeAlpha = 1.0F - MathHelper.clamp((float) ((mouseY - y) / THEME_PICKER_SIZE), 0.0F, 1.0F);
        applyThemeColor();
    }

    private void updateThemeStyle(double mouseX) {
        if (workingTheme == null || activeThemeStyle == null) {
            return;
        }
        float pct = MathHelper.clamp(((float) mouseX - activeThemeStyleX) / activeThemeStyleW, 0.0F, 1.0F);
        int value = activeThemeStyle.valueAt(pct);
        workingTheme = activeThemeStyle.with(workingTheme, value);
        SilentiumCore.getInstance().getThemeManager().updateCustomTheme(workingTheme);
        refreshPalette();
    }

    private void applyThemeColor() {
        if (workingTheme == null) {
            return;
        }
        int rgb = Color.HSBtoRGB(themeHue, themeSaturation, themeBrightness) & 0xFFFFFF;
        int color = (Math.round(themeAlpha * 255.0F) << 24) | rgb;
        workingTheme = selectedThemeSlot.with(workingTheme, color);
        SilentiumCore.getInstance().getThemeManager().updateCustomTheme(workingTheme);
        refreshPalette();
    }

    private float maxThemeScroll() {
        float content = ThemeSlot.values().length * (THEME_ROW_H + 4.0F);
        float visible = THEME_H - THEME_HEAD_H - 52.0F;
        return Math.max(0.0F, content - visible);
    }

    private float maxThemePresetScroll() {
        int count = SilentiumCore.getInstance().getThemeManager().getThemes().size();
        float content = count * (THEME_ROW_H + 4.0F);
        float visible = THEME_H - THEME_HEAD_H - 52.0F;
        return Math.max(0.0F, content - visible);
    }

    private static float themeActionX(float px, float width, int slotFromRight) {
        return px + width - 16.0F - THEME_ACTION_W - slotFromRight * (THEME_ACTION_W + THEME_ACTION_GAP);
    }

    private void drawThemePickerMarker(DrawContext context, float centerX, float centerY, float outerSize, float innerSize, float a) {
        float outerRadius = outerSize * 0.5F;
        float innerRadius = innerSize * 0.5F;
        RenderUtil.drawRound(context, centerX - outerRadius, centerY - outerRadius, outerSize, outerSize, outerRadius, fade(0xFF050505, a));
        RenderUtil.drawRound(context, centerX - innerRadius, centerY - innerRadius, innerSize, innerSize, innerRadius, fade(0xFFFFFFFF, a));
    }

    private void drawThemeBarMarker(DrawContext context, float x, float y, float a) {
        RenderUtil.drawRound(context, x - 2.0F, y - 1.0F, THEME_PICKER_BAR_W + 4.0F, 6.0F, 3.0F, fade(0xFF050505, a));
        RenderUtil.drawRound(context, x - 1.0F, y + 1.0F, THEME_PICKER_BAR_W + 2.0F, 2.0F, 1.0F, fade(0xFFFFFFFF, a));
    }

    private static float themePickerY(float listY) {
        return listY + ThemeStyleSlot.values().length * (THEME_STYLE_ROW_H + THEME_STYLE_GAP) + 10.0F;
    }


    private static final float CFG_HANDLE_W = 104.0F;
    private static final float CFG_HANDLE_H = 22.0F;
    private static final float CFG_PANEL_W = 212.0F;
    private static final float CFG_PANEL_H = 206.0F;
    private static final float CFG_ROW_H = 22.0F;
    private float configAnim;
    private boolean configFocused;
    private String configName = "";
    private String configSelected;
    private float configScroll;
    private float configScrollTarget;
private void initConfigPanel() {
        ConfigManager config = SilentiumCore.getInstance().getConfigManager();
        configName = config.getCurrentConfig();
        configSelected = config.getCurrentConfig();
    }

    private boolean isConfigFocused() {
        return configFocused;
    }

    private void setConfigFocused(boolean focused) {
        configFocused = focused;
    }

    private void drawConfig(DrawContext context, int mouseX, int mouseY, float menuA, float dt) {
        float[] hd = configHandle();
        float hx = hd[0];
        float hy = hd[1];
        float[] pn = configPanel();
        float px = pn[0];
        float ptopFull = pn[1];
        float pbottom = pn[2];

        boolean hovHandle = inside(mouseX, mouseY, hx, hy, CFG_HANDLE_W, CFG_HANDLE_H);
        boolean hovPanel = configAnim > 0.35F && inside(mouseX, mouseY, px, ptopFull, CFG_PANEL_W, pbottom - ptopFull);
        float target = (hovHandle || hovPanel || configFocused) ? 1.0F : 0.0F;
        configAnim = AnimationUtil.fast(configAnim, target, dt, GUI_SCROLL_SPEED);

        FontRenderer icon = Fonts.icon(11);
        FontRenderer label = Fonts.quicksand().regular(11);

        if (configAnim > 0.01F) {
            float spring = easeOutBack(configAnim);
            float drawTop = pbottom - CFG_PANEL_H * spring;
            float pa = Math.min(1.0F, configAnim) * menuA;

            RenderUtil.drawShadow(px, drawTop, CFG_PANEL_W, pbottom - drawTop, themePopupRound, 16.0F, 1.0F, fade(0x70000000, pa));
            RenderUtil.drawBlurRound(context, px, drawTop, CFG_PANEL_W, pbottom - drawTop, themePopupRound, fade(popupBg, pa), themePopupBlur, true, true, true, true);

            ScissorUtil.push(px, drawTop, CFG_PANEL_W, pbottom - drawTop);
            drawConfigContents(context, px, ptopFull, mouseX, mouseY, pa, dt);
            ScissorUtil.pop();
        }

        boolean open = configAnim > 0.5F;
        RenderUtil.drawRound(context, hx, hy, CFG_HANDLE_W, CFG_HANDLE_H, themeControlRound + 1.0F, fade(hovHandle || open ? frameBgHi : frameBg, menuA));
        float fw = icon.getWidth(Icons.FOLDER);
        icon.draw(context, Icons.FOLDER, hx + 12.0F, hy + (CFG_HANDLE_H - 11.0F) * 0.5F, fade(acc, menuA));
        label.draw(context, tr("clickgui.configs"), hx + 12.0F + fw + 6.0F, hy + (CFG_HANDLE_H - 11.0F) * 0.5F, fade(cText, menuA));
        FontRenderer chev = Fonts.icon(9);
        chev.draw(context, Icons.CHEVRON_UP, hx + CFG_HANDLE_W - 16.0F, hy + (CFG_HANDLE_H - 9.0F) * 0.5F, fade(cTextSub, menuA));
    }

    private void drawConfigContents(DrawContext context, float px, float ptop, int mouseX, int mouseY, float a, float dt) {
        ConfigManager config = SilentiumCore.getInstance().getConfigManager();
        FontRenderer title = Fonts.quicksand().regular(12);
        FontRenderer small = Fonts.quicksand().regular(9);
        FontRenderer field = Fonts.quicksand().regular(11);
        FontRenderer icon = Fonts.icon(11);

        title.draw(context, tr("clickgui.configs"), px + 14.0F, ptop + 10.0F, fade(cText, a));
        small.draw(context, tr("clickgui.active", config.getCurrentConfig()), px + 14.0F, ptop + 25.0F, fade(cTextSub, a));

        float fx = px + 12.0F;
        float fy = ptop + 38.0F;
        float fwid = CFG_PANEL_W - 24.0F;
        RenderUtil.drawRound(context, fx, fy, fwid, 22.0F, themeControlRound, fade(configFocused ? frameBgHi : frameBg, a));
        if (configFocused) {
            RenderUtil.drawRoundOutline(context, fx, fy, fwid, 22.0F, themeControlRound, 1.0F, fade(acc, a));
        }
        String shown = field.trimToWidth(configName, fwid - 16.0F);
        field.draw(context, shown, fx + 8.0F, fy + (22.0F - 11.0F) * 0.5F, fade(cText, a));
        if (configFocused && (time * 2.0F) % 1.0F < 0.5F) {
            float cxx = fx + 8.0F + field.getWidth(shown) + 1.0F;
            context.fill((int) cxx, (int) (fy + 5.0F), (int) (cxx + 1.0F), (int) (fy + 17.0F), fade(cText, a));
        }

        float by = ptop + 66.0F;
        float bw = (CFG_PANEL_W - 24.0F - 3.0F * 6.0F) / 4.0F;
        drawIconButton(context, px + 12.0F + 0 * (bw + 6.0F), by, bw, 24.0F, Icons.SAVE, tr("clickgui.save"), mouseX, mouseY, a);
        drawIconButton(context, px + 12.0F + 1 * (bw + 6.0F), by, bw, 24.0F, Icons.DOWNLOAD, tr("clickgui.load"), mouseX, mouseY, a);
        drawIconButton(context, px + 12.0F + 2 * (bw + 6.0F), by, bw, 24.0F, Icons.PLUS, tr("clickgui.create"), mouseX, mouseY, a);
        drawIconButton(context, px + 12.0F + 3 * (bw + 6.0F), by, bw, 24.0F, Icons.TRASH, tr("clickgui.del"), mouseX, mouseY, a);

        float listY = ptop + 98.0F;
        float listH = ptop + CFG_PANEL_H - listY - 10.0F;
        ScissorUtil.push(px + 10.0F, listY, CFG_PANEL_W - 20.0F, listH);
        List<String> list = config.list();
        float ry = listY - configScroll;
        for (String name : list) {
            if (ry + CFG_ROW_H >= listY && ry <= listY + listH) {
                boolean selected = name.equalsIgnoreCase(configSelected);
                boolean current = name.equalsIgnoreCase(config.getCurrentConfig());
                boolean hov = inside(mouseX, mouseY, px + 12.0F, ry, CFG_PANEL_W - 24.0F, CFG_ROW_H);
                if (selected) {
                    RenderUtil.drawRound(context, px + 12.0F, ry, CFG_PANEL_W - 24.0F, CFG_ROW_H - 2.0F, 4.0F, fade(withAlpha(acc, 0x33), a));
                } else if (hov) {
                    RenderUtil.drawRound(context, px + 12.0F, ry, CFG_PANEL_W - 24.0F, CFG_ROW_H - 2.0F, 4.0F, fade(0x10FFFFFF, a));
                }
                int col = current ? fade(acc, a) : fade(cText, a);
                small.draw(context, Fonts.quicksand().regular(11).trimToWidth(name, CFG_PANEL_W - 60.0F), px + 18.0F, ry + (CFG_ROW_H - 11.0F) * 0.5F, col);
                if (current) {
                    float cw = icon.getWidth(Icons.CHECK);
                    Fonts.icon(9).draw(context, Icons.CHECK, px + CFG_PANEL_W - 24.0F - cw, ry + (CFG_ROW_H - 9.0F) * 0.5F, fade(acc, a));
                }
            }
            ry += CFG_ROW_H;
        }
        ScissorUtil.pop();

        configScrollTarget = MathHelper.clamp(configScrollTarget, 0.0F, Math.max(0.0F, list.size() * CFG_ROW_H - listH));
        configScroll = AnimationUtil.fast(configScroll, configScrollTarget, dt, GUI_SCROLL_SPEED);
    }

    private void drawIconButton(DrawContext context, float x, float y, float w, float h, String glyph, String label, int mouseX, int mouseY, float a) {
        boolean hov = inside(mouseX, mouseY, x, y, w, h);
        RenderUtil.drawRound(context, x, y, w, h, themeControlRound, fade(hov ? frameBgHi : frameBg, a));
        FontRenderer icon = Fonts.icon(11);
        float gw = icon.getWidth(glyph);
        icon.draw(context, glyph, x + (w - gw) * 0.5F, y + 4.0F, fade(hov ? acc : withAlpha(cText, 0xCC), a));
        FontRenderer small = Fonts.quicksand().regular(8);
        small.draw(context, label, x + (w - small.getWidth(label)) * 0.5F, y + h - 9.0F, fade(cTextSub, a));
    }

    private boolean clickConfig(double mouseX, double mouseY, int button) {
        if (configAnim <= 0.4F) {
            float[] hd = configHandle();
            if (inside(mouseX, mouseY, hd[0], hd[1], CFG_HANDLE_W, CFG_HANDLE_H)) {
                return true;
            }
            return false;
        }

        float[] pn = configPanel();
        float px = pn[0];
        float ptop = pn[1];
        float pbottom = pn[2];
        if (!inside(mouseX, mouseY, px, ptop, CFG_PANEL_W, pbottom - ptop)) {
            configFocused = false;
            return false;
        }

        ConfigManager config = SilentiumCore.getInstance().getConfigManager();

        float fx = px + 12.0F;
        float fy = ptop + 38.0F;
        float fwid = CFG_PANEL_W - 24.0F;
        if (inside(mouseX, mouseY, fx, fy, fwid, 22.0F)) {
            configFocused = true;
            return true;
        }
        configFocused = false;

        float by = ptop + 66.0F;
        float bw = (CFG_PANEL_W - 24.0F - 3.0F * 6.0F) / 4.0F;
        if (inside(mouseX, mouseY, px + 12.0F + 0 * (bw + 6.0F), by, bw, 24.0F)) {
            if (!configName.isBlank()) {
                config.save(configName);
                configSelected = configName;
                toast("Saved \"" + configName + "\"", NotificationType.SUCCESS);
            }
            return true;
        }
        if (inside(mouseX, mouseY, px + 12.0F + 1 * (bw + 6.0F), by, bw, 24.0F)) {
            if (configSelected != null && config.load(configSelected)) {
                configName = configSelected;
                refreshPalette();
                toast("Loaded \"" + configSelected + "\"", NotificationType.INFO);
            }
            return true;
        }
        if (inside(mouseX, mouseY, px + 12.0F + 2 * (bw + 6.0F), by, bw, 24.0F)) {
            configName = "";
            configFocused = true;
            return true;
        }
        if (inside(mouseX, mouseY, px + 12.0F + 3 * (bw + 6.0F), by, bw, 24.0F)) {
            if (configSelected != null && config.delete(configSelected)) {
                toast("Deleted \"" + configSelected + "\"", NotificationType.INFO);
                configSelected = null;
            }
            return true;
        }

        float listY = ptop + 98.0F;
        float listH = ptop + CFG_PANEL_H - listY - 10.0F;
        if (inside(mouseX, mouseY, px + 10.0F, listY, CFG_PANEL_W - 20.0F, listH)) {
            float ry = listY - configScroll;
            for (String name : config.list()) {
                if (inside(mouseX, mouseY, px + 12.0F, ry, CFG_PANEL_W - 24.0F, CFG_ROW_H)) {
                    configSelected = name;
                    configName = name;
                    SoundUtil.playUiClick();
                    return true;
                }
                ry += CFG_ROW_H;
            }
        }
        return true;
    }

    private boolean configMouseScrolled(double mouseX, double mouseY, double vAmount) {
        if (configAnim <= 0.4F) {
            return false;
        }
        float[] pn = configPanel();
        if (inside(mouseX, mouseY, pn[0], pn[1], CFG_PANEL_W, pn[2] - pn[1])) {
            configScrollTarget = Math.max(0.0F, configScrollTarget - (float) vAmount * 20.0F);
            return true;
        }
        return false;
    }

    private boolean configCharTyped(char chr) {
        if (configFocused && chr >= ' ' && chr != 127 && configName.length() < 24) {
            configName += chr;
            return true;
        }
        return false;
    }

    private boolean configKeyPressed(int keyCode) {
        if (!configFocused) {
            return false;
        }
        if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
            if (!configName.isEmpty()) {
                configName = configName.substring(0, configName.length() - 1);
            }
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            if (!configName.isBlank()) {
                SilentiumCore.getInstance().getConfigManager().save(configName);
                configSelected = configName;
                toast("Saved \"" + configName + "\"", NotificationType.SUCCESS);
            }
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            configFocused = false;
            return true;
        }
        return true;
    }

    private float[] configHandle() {
        float hx = width - 12.0F - CFG_HANDLE_W;
        float hy = height - 10.0F - CFG_HANDLE_H;
        return new float[] { hx, hy };
    }

    private float[] configPanel() {
        float[] hd = configHandle();
        float px = width - 12.0F - CFG_PANEL_W;
        float pbottom = hd[1] - 6.0F;
        float ptop = pbottom - CFG_PANEL_H;
        return new float[] { px, ptop, pbottom };
    }


private static String tr(String key) {
        return SilentiumCore.getInstance().getLanguageManager().tr(key);
    }

    private static String tr(String key, Object... args) {
        return SilentiumCore.getInstance().getLanguageManager().tr(key, args);
    }

    private static String trCategory(Category category) {
        return tr("category." + category.name().toLowerCase());
    }

    private static boolean inside(double mouseX, double mouseY, float x, float y, float w, float h) {
        return mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
    }

    private static boolean insideCircle(double mouseX, double mouseY, float x, float y, float size) {
        float r = size * 0.5F;
        double dx = mouseX - (x + r);
        double dy = mouseY - (y + r);
        return dx * dx + dy * dy <= r * r;
    }

    private static int withAlpha(int color, int alpha) {
        return ((alpha & 0xFF) << 24) | (color & 0xFFFFFF);
    }

    private static int fade(int color, float a) {
        int alpha = (int) (((color >>> 24) & 0xFF) * MathHelper.clamp(a, 0.0F, 1.0F));
        return (alpha << 24) | (color & 0xFFFFFF);
    }

    private static int lighten(int color, float factor) {
        int a = color >>> 24 & 0xFF;
        int r = color >> 16 & 0xFF;
        int g = color >> 8 & 0xFF;
        int b = color & 0xFF;
        r = Math.min(255, (int) (r + (255 - r) * factor));
        g = Math.min(255, (int) (g + (255 - g) * factor));
        b = Math.min(255, (int) (b + (255 - b) * factor));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int darken(int color, float factor) {
        int a = color >>> 24 & 0xFF;
        int r = (int) ((color >> 16 & 0xFF) * (1.0F - factor));
        int g = (int) ((color >> 8 & 0xFF) * (1.0F - factor));
        int b = (int) ((color & 0xFF) * (1.0F - factor));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int brightenAlpha(int color, int add) {
        int alpha = Math.min(255, ((color >>> 24) & 0xFF) + add);
        return (alpha << 24) | (color & 0xFFFFFF);
    }

    private static int lerpColor(int a, int b, float t) {
        t = MathHelper.clamp(t, 0.0F, 1.0F);
        int aa = (a >>> 24) & 0xFF, ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int ba = (b >>> 24) & 0xFF, br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return ((int) (aa + (ba - aa) * t) << 24)
            | ((int) (ar + (br - ar) * t) << 16)
            | ((int) (ag + (bg - ag) * t) << 8)
            | (int) (ab + (bb - ab) * t);
    }

    private static float easeOutBack(float t) {
        t = MathHelper.clamp(t, 0.0F, 1.0F);
        float c1 = 1.70158F;
        float c3 = c1 + 1.0F;
        float x = t - 1.0F;
        return 1.0F + c3 * x * x * x + c1 * x * x;
    }

    private static float easeOutElastic(float t) {
        t = MathHelper.clamp(t, 0.0F, 1.0F);
        if (t <= 0.0F) return 0.0F;
        if (t >= 1.0F) return 1.0F;
        float p = 0.45F;
        return (float) (Math.pow(2.0, -10.0 * t) * Math.sin((t - p / 4.0) * (2.0 * Math.PI) / p) + 1.0);
    }

    private static void drawButton(DrawContext context, float x, float y, float w, float h, String text,
                                  int mouseX, int mouseY, float a, int frameBg, int frameBgHi, int cText, float round) {
        boolean hov = inside(mouseX, mouseY, x, y, w, h);
        RenderUtil.drawRound(context, x, y, w, h, round, fade(hov ? frameBgHi : frameBg, a));
        FontRenderer font = Fonts.quicksand().regular(h <= 20.0F ? 10 : 11);
        String shown = font.trimToWidth(text, w - 10.0F);
        float textH = h <= 20.0F ? 10.0F : 11.0F;
        font.draw(context, shown, x + (w - font.getWidth(shown)) * 0.5F, y + (h - textH) * 0.5F, fade(cText, a));
    }

    private static String trimWithEllipsis(FontRenderer font, String text, float maxWidth) {
        if (text == null || text.isEmpty()) return "";
        if (font.getWidth(text) <= maxWidth) return text;
        String ellipsis = "...";
        float ew = font.getWidth(ellipsis);
        if (ew >= maxWidth) return font.trimToWidth(text, maxWidth);
        return font.trimToWidth(text, maxWidth - ew) + ellipsis;
    }


private static Theme rebuildTheme(Theme theme,
                                      int panelTopLeft, int panelBottomLeft, int panelBottomRight, int panelTopRight,
                                      int panelOutline, int shadowColor, int textPrimary, int textSecondary, int hudText, int clickGuiText,
                                      int accent, int accentSecondary, int accentHi,
                                      int sideBg, int contentBg, int cardBg, int frameBg,
                                      int windowBlur, int popupBlur, int windowRound, int popupRound, int cardRound, int controlRound) {
        return new Theme(
            theme.name(),
            panelTopLeft, panelBottomLeft, panelBottomRight, panelTopRight,
            panelOutline, shadowColor, textPrimary, textSecondary, hudText, clickGuiText,
            accent, accentSecondary, accentHi, sideBg, contentBg, cardBg, frameBg,
            windowBlur, popupBlur, windowRound, popupRound, cardRound, controlRound
        );
    }


    private enum ThemeSlot {
        ACCENT("Accent") {
            @Override public int get(Theme theme) { return theme.accent(); }
            @Override public Theme with(Theme theme, int color) {
                return rebuild(theme, color, theme.accentSecondary(), theme.accentHi(),
                    theme.panelBottomLeft(), theme.panelBottomRight(), theme.shadowColor(),
                    theme.textSecondary(), theme.hudText(), theme.clickGuiText(),
                    theme.sideBg(), theme.contentBg(), theme.cardBg(), theme.frameBg());
            }
        },
        ACCENT_SECONDARY("Accent 2") {
            @Override public int get(Theme theme) { return theme.accentSecondary(); }
            @Override public Theme with(Theme theme, int color) {
                return rebuild(theme, theme.accent(), color, theme.accentHi(),
                    theme.panelBottomLeft(), theme.panelBottomRight(), theme.shadowColor(),
                    theme.textSecondary(), theme.hudText(), theme.clickGuiText(),
                    theme.sideBg(), theme.contentBg(), theme.cardBg(), theme.frameBg());
            }
        },
        ACCENT_HI("Accent Hi") {
            @Override public int get(Theme theme) { return theme.accentHi(); }
            @Override public Theme with(Theme theme, int color) {
                return rebuild(theme, theme.accent(), theme.accentSecondary(), color,
                    theme.panelBottomLeft(), theme.panelBottomRight(), theme.shadowColor(),
                    theme.textSecondary(), theme.hudText(), theme.clickGuiText(),
                    theme.sideBg(), theme.contentBg(), theme.cardBg(), theme.frameBg());
            }
        },
        PANEL_BL("Panel BL") {
            @Override public int get(Theme theme) { return theme.panelBottomLeft(); }
            @Override public Theme with(Theme theme, int color) {
                return rebuild(theme, theme.accent(), theme.accentSecondary(), theme.accentHi(),
                    color, theme.panelBottomRight(), theme.shadowColor(),
                    theme.textSecondary(), theme.hudText(), theme.clickGuiText(),
                    theme.sideBg(), theme.contentBg(), theme.cardBg(), theme.frameBg());
            }
        },
        PANEL_BR("Panel BR") {
            @Override public int get(Theme theme) { return theme.panelBottomRight(); }
            @Override public Theme with(Theme theme, int color) {
                return rebuild(theme, theme.accent(), theme.accentSecondary(), theme.accentHi(),
                    theme.panelBottomLeft(), color, theme.shadowColor(),
                    theme.textSecondary(), theme.hudText(), theme.clickGuiText(),
                    theme.sideBg(), theme.contentBg(), theme.cardBg(), theme.frameBg());
            }
        },
        SHADOW("Shadow") {
            @Override public int get(Theme theme) { return theme.shadowColor(); }
            @Override public Theme with(Theme theme, int color) {
                return rebuild(theme, theme.accent(), theme.accentSecondary(), theme.accentHi(),
                    theme.panelBottomLeft(), theme.panelBottomRight(), color,
                    theme.textSecondary(), theme.hudText(), theme.clickGuiText(),
                    theme.sideBg(), theme.contentBg(), theme.cardBg(), theme.frameBg());
            }
        },
        TEXT_SECONDARY("SubText") {
            @Override public int get(Theme theme) { return theme.textSecondary(); }
            @Override public Theme with(Theme theme, int color) {
                return rebuild(theme, theme.accent(), theme.accentSecondary(), theme.accentHi(),
                    theme.panelBottomLeft(), theme.panelBottomRight(), theme.shadowColor(),
                    color, theme.hudText(), theme.clickGuiText(),
                    theme.sideBg(), theme.contentBg(), theme.cardBg(), theme.frameBg());
            }
        },
        HUD_TEXT("HUD Text") {
            @Override public int get(Theme theme) { return theme.hudText(); }
            @Override public Theme with(Theme theme, int color) {
                return rebuild(theme, theme.accent(), theme.accentSecondary(), theme.accentHi(),
                    theme.panelBottomLeft(), theme.panelBottomRight(), theme.shadowColor(),
                    theme.textSecondary(), color, theme.clickGuiText(),
                    theme.sideBg(), theme.contentBg(), theme.cardBg(), theme.frameBg());
            }
        },
        CLICKGUI_TEXT("ClickGui Text") {
            @Override public int get(Theme theme) { return theme.clickGuiText(); }
            @Override public Theme with(Theme theme, int color) {
                return rebuild(theme, theme.accent(), theme.accentSecondary(), theme.accentHi(),
                    theme.panelBottomLeft(), theme.panelBottomRight(), theme.shadowColor(),
                    theme.textSecondary(), theme.hudText(), color,
                    theme.sideBg(), theme.contentBg(), theme.cardBg(), theme.frameBg());
            }
        },
        SIDE_BG("SideBg") {
            @Override public int get(Theme theme) { return theme.sideBg(); }
            @Override public Theme with(Theme theme, int color) {
                return rebuild(theme, theme.accent(), theme.accentSecondary(), theme.accentHi(),
                    theme.panelBottomLeft(), theme.panelBottomRight(), theme.shadowColor(),
                    theme.textSecondary(), theme.hudText(), theme.clickGuiText(),
                    color, theme.contentBg(), theme.cardBg(), theme.frameBg());
            }
        },
        CONTENT_BG("Content") {
            @Override public int get(Theme theme) { return theme.contentBg(); }
            @Override public Theme with(Theme theme, int color) {
                return rebuild(theme, theme.accent(), theme.accentSecondary(), theme.accentHi(),
                    theme.panelBottomLeft(), theme.panelBottomRight(), theme.shadowColor(),
                    theme.textSecondary(), theme.hudText(), theme.clickGuiText(),
                    theme.sideBg(), color, theme.cardBg(), theme.frameBg());
            }
        },
        CARD_BG("Card") {
            @Override public int get(Theme theme) { return theme.cardBg(); }
            @Override public Theme with(Theme theme, int color) {
                return rebuild(theme, theme.accent(), theme.accentSecondary(), theme.accentHi(),
                    theme.panelBottomLeft(), theme.panelBottomRight(), theme.shadowColor(),
                    theme.textSecondary(), theme.hudText(), theme.clickGuiText(),
                    theme.sideBg(), theme.contentBg(), color, theme.frameBg());
            }
        },
        FRAME_BG("Frame") {
            @Override public int get(Theme theme) { return theme.frameBg(); }
            @Override public Theme with(Theme theme, int color) {
                return rebuild(theme, theme.accent(), theme.accentSecondary(), theme.accentHi(),
                    theme.panelBottomLeft(), theme.panelBottomRight(), theme.shadowColor(),
                    theme.textSecondary(), theme.hudText(), theme.clickGuiText(),
                    theme.sideBg(), theme.contentBg(), theme.cardBg(), color);
            }
        };

        public final String label;

        ThemeSlot(String label) {
            this.label = label;
        }

        public abstract int get(Theme theme);
        public abstract Theme with(Theme theme, int color);

        /** Only mutates slots that affect rendering; unused theme fields stay as-is. */
        static Theme rebuild(Theme theme, int accent, int accentSecondary, int accentHi,
                             int panelBottomLeft, int panelBottomRight, int shadowColor,
                             int textSecondary, int hudText, int clickGuiText,
                             int sideBg, int contentBg, int cardBg, int frameBg) {
            return rebuildTheme(
                theme,
                theme.panelTopLeft(), panelBottomLeft, panelBottomRight, theme.panelTopRight(),
                theme.panelOutline(), shadowColor, theme.textPrimary(), textSecondary, hudText, clickGuiText,
                accent, accentSecondary, accentHi, sideBg, contentBg, cardBg, frameBg,
                theme.windowBlur(), theme.popupBlur(), theme.windowRound(), theme.popupRound(), theme.cardRound(), theme.controlRound()
            );
        }
    }

    private enum ThemeStyleSlot {
        WINDOW_BLUR("Win Blur", 0, 18) {
            @Override public int get(Theme theme) { return theme.windowBlur(); }
            @Override public Theme with(Theme theme, int value) { return rebuild(theme, value, theme.popupBlur(), theme.windowRound(), theme.popupRound(), theme.cardRound(), theme.controlRound()); }
        },
        POPUP_BLUR("Pop Blur", 0, 18) {
            @Override public int get(Theme theme) { return theme.popupBlur(); }
            @Override public Theme with(Theme theme, int value) { return rebuild(theme, theme.windowBlur(), value, theme.windowRound(), theme.popupRound(), theme.cardRound(), theme.controlRound()); }
        },
        WINDOW_ROUND("Win Round", 6, 18) {
            @Override public int get(Theme theme) { return theme.windowRound(); }
            @Override public Theme with(Theme theme, int value) { return rebuild(theme, theme.windowBlur(), theme.popupBlur(), value, theme.popupRound(), theme.cardRound(), theme.controlRound()); }
        },
        POPUP_ROUND("Pop Round", 5, 18) {
            @Override public int get(Theme theme) { return theme.popupRound(); }
            @Override public Theme with(Theme theme, int value) { return rebuild(theme, theme.windowBlur(), theme.popupBlur(), theme.windowRound(), value, theme.cardRound(), theme.controlRound()); }
        },
        CARD_ROUND("Cards", 4, 14) {
            @Override public int get(Theme theme) { return theme.cardRound(); }
            @Override public Theme with(Theme theme, int value) { return rebuild(theme, theme.windowBlur(), theme.popupBlur(), theme.windowRound(), theme.popupRound(), value, theme.controlRound()); }
        },
        CONTROL_ROUND("Controls", 3, 10) {
            @Override public int get(Theme theme) { return theme.controlRound(); }
            @Override public Theme with(Theme theme, int value) { return rebuild(theme, theme.windowBlur(), theme.popupBlur(), theme.windowRound(), theme.popupRound(), theme.cardRound(), value); }
        },
        MENU_WIDTH("Menu W", me.everyone.silentium.client.api.theme.ThemeManager.MIN_MENU_WIDTH, me.everyone.silentium.client.api.theme.ThemeManager.MAX_MENU_WIDTH) {
            @Override public int get(Theme theme) {
                return SilentiumCore.getInstance().getThemeManager().getMenuWidth();
            }
            @Override public Theme with(Theme theme, int value) {
                SilentiumCore.getInstance().getThemeManager().setMenuWidth(value);
                return theme;
            }
        },
        MENU_HEIGHT("Menu H", me.everyone.silentium.client.api.theme.ThemeManager.MIN_MENU_HEIGHT, me.everyone.silentium.client.api.theme.ThemeManager.MAX_MENU_HEIGHT) {
            @Override public int get(Theme theme) {
                return SilentiumCore.getInstance().getThemeManager().getMenuHeight();
            }
            @Override public Theme with(Theme theme, int value) {
                SilentiumCore.getInstance().getThemeManager().setMenuHeight(value);
                return theme;
            }
        };

        public final String label;
        private final int min;
        private final int max;

        ThemeStyleSlot(String label, int min, int max) {
            this.label = label;
            this.min = min;
            this.max = max;
        }

        public abstract int get(Theme theme);
        public abstract Theme with(Theme theme, int value);

        public float percent(Theme theme) {
            if (theme == null) return 0.0F;
            return (get(theme) - min) / (float) (max - min);
        }

        public int valueAt(float percent) {
            return Math.round(min + (max - min) * MathHelper.clamp(percent, 0.0F, 1.0F));
        }

        static Theme rebuild(Theme theme, int windowBlur, int popupBlur, int windowRound, int popupRound, int cardRound, int controlRound) {
            return rebuildTheme(
                theme,
                theme.panelTopLeft(), theme.panelBottomLeft(), theme.panelBottomRight(), theme.panelTopRight(),
                theme.panelOutline(), theme.shadowColor(), theme.textPrimary(), theme.textSecondary(), theme.hudText(), theme.clickGuiText(),
                theme.accent(), theme.accentSecondary(), theme.accentHi(),
                theme.sideBg(), theme.contentBg(), theme.cardBg(), theme.frameBg(),
                windowBlur, popupBlur, windowRound, popupRound, cardRound, controlRound
            );
        }
    }

    private enum RowKind {
        MODULE_BIND,
        SETTING
    }

    private record Card(Module module, float x, float y, float w, float h) {
    }

    private record Row(RowKind kind, Setting<?> setting, String label, float ctrlW, float offsetY, float appear, float rowHeight) {
    }

}
