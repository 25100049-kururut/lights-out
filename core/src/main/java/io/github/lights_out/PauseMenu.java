package io.github.lights_out;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Cursor;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.Viewport;

/**
 * One menu class for two menus:
 *  - the PAUSE menu (ESC in the game): Continue, Main Menu, Restart, ??? and a volume slider.
 *  - the SETTINGS menu (landing page): the volume slider, ??? and Back.
 * The menu does not change screens itself: update() tells the screen which button was clicked (an Action).
 * The volume is saved, so it is the same the next time the game starts.
 */
public class PauseMenu {
    public enum Action { NONE, CONTINUE, MAIN_MENU, RESTART, SCARE, BACK }

    private static final float BTN_W = 340f;        // the width of the tape buttons
    private static final float BTN_GAP = 10f;       // space between buttons
    private static final float HOVER_SCALE = 1.08f; // a button grows a little under the mouse

    private static final float SLIDER_W = 340f;
    private static final float KNOB_R = 11f;

    private final Main game;
    private final boolean settings;
    private final ShapeRenderer shapes = new ShapeRenderer();
    private final GlyphLayout layout = new GlyphLayout();

    private final Action[] actions;
    private final Texture[] normal;
    private final Texture[] lit;
    private final Rectangle[] areas;
    private final float[] grow;
    private final Rectangle backArea = new Rectangle();   // the "< Back" text (settings menu only)
    private final Rectangle sliderHit = new Rectangle();

    private final float titleY, sliderY, backY, hintY;
    private final float sliderX = Main.WORLD_WIDTH / 2f - SLIDER_W / 2f;

    private TextureRegion snap = null;   // a picture of the game behind the menu (null = the screen behind is drawn by the caller)
    private boolean open = false;
    private boolean dragging = false;
    private boolean hoverSlider = false;
    private boolean hoverBack = false;

    public PauseMenu(Main game, boolean settingsOnly) {
        this.game = game;
        this.settings = settingsOnly;
        String[] names;
        if (settingsOnly) {
            actions = new Action[] {Action.SCARE};
            names = new String[] {"scare"};
        } else {
            actions = new Action[] {Action.CONTINUE, Action.MAIN_MENU, Action.RESTART, Action.SCARE};
            names = new String[] {"continue", "mainmenu", "restart", "scare"};
        }
        int n = names.length;
        normal = new Texture[n];
        lit = new Texture[n];
        areas = new Rectangle[n];
        grow = new float[n];
        for (int i = 0; i < n; i++) {
            normal[i] = load("menu_" + names[i] + "_normal.png");
            lit[i] = load("menu_" + names[i] + "_lit.png");
            grow[i] = 1f;
        }
        float btnH = BTN_W * normal[0].getHeight() / normal[0].getWidth();

        // the vertical layout (y goes up). Pause: title, 4 buttons, slider. Settings: title, slider, ???, back.
        if (settingsOnly) {
            titleY = 600f;
            sliderY = 470f;
            float firstY = 340f;
            for (int i = 0; i < n; i++) areas[i] = new Rectangle(640f - BTN_W / 2f, firstY - i * (btnH + BTN_GAP), BTN_W, btnH);
            backY = 250f;
            hintY = 70f;
        } else {
            titleY = 680f;
            float firstY = 500f;
            for (int i = 0; i < n; i++) areas[i] = new Rectangle(640f - BTN_W / 2f, firstY - i * (btnH + BTN_GAP), BTN_W, btnH);
            sliderY = 130f;
            backY = 0f;
            hintY = 70f;
        }
        sliderHit.set(sliderX - 16f, sliderY - 20f, SLIDER_W + 32f, 40f);
        if (settingsOnly) {
            game.font.getData().setScale(1.8f);
            layout.setText(game.font, "< Back");
            backArea.set(640f - layout.width / 2f - 16f, backY - layout.height - 14f, layout.width + 32f, layout.height + 28f);
            game.font.getData().setScale(1f);
        }
    }

    private static Texture load(String file) {
        Texture t = new Texture(Gdx.files.internal(file), true);
        t.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);
        return t;
    }

    // ---------------------------------------------------------------- open / close

    public boolean isOpen() { return open; }

    /** A picture of what is on the screen right now (for the background of the menu). null = no picture. */
    public static TextureRegion capture(Viewport viewport) {
        try {
            return ScreenUtils.getFrameBufferTexture(viewport.getScreenX(), viewport.getScreenY(),
                viewport.getScreenWidth(), viewport.getScreenHeight());
        } catch (Exception e) {
            return null;
        }
    }

    public void open(TextureRegion background) {
        freeSnap();
        snap = background;
        open = true;
        dragging = false;
        for (int i = 0; i < grow.length; i++) grow[i] = 1f;
        Gdx.graphics.setSystemCursor(Cursor.SystemCursor.Arrow);
    }

    /** (The picture stays until the next open(), so the menu can still be drawn once in the frame where it closed.) */
    public void close() {
        open = false;
        dragging = false;
        Gdx.graphics.setSystemCursor(Cursor.SystemCursor.Arrow);
    }

    private void freeSnap() {
        if (snap != null) snap.getTexture().dispose();
        snap = null;
    }

    // ---------------------------------------------------------------- input

    /** Call every frame while the menu is open. Returns the button that was clicked (or NONE). */
    public Action update(float delta, float mx, float my, boolean justTouched, boolean touched) {
        if (!open) return Action.NONE;

        // the volume slider: press on it and drag
        hoverSlider = sliderHit.contains(mx, my);
        if (justTouched && hoverSlider) dragging = true;
        if (dragging) {
            if (touched) {
                game.audio.setVolume(Math.round(MathUtils.clamp((mx - sliderX) / SLIDER_W, 0f, 1f) * 100f) / 100f);
            } else {
                dragging = false;
                finishDrag();
            }
            Gdx.graphics.setSystemCursor(Cursor.SystemCursor.Hand);
            return Action.NONE;
        }

        // the buttons
        Action result = Action.NONE;
        boolean overAny = hoverSlider;
        for (int i = 0; i < areas.length; i++) {
            boolean hover = areas[i].contains(mx, my);
            overAny |= hover;
            grow[i] += ((hover ? HOVER_SCALE : 1f) - grow[i]) * Math.min(1f, delta * 14f);
            if (hover && justTouched) {
                game.audio.play("sfx_click");
                result = actions[i];
            }
        }
        hoverBack = settings && backArea.contains(mx, my);
        overAny |= hoverBack;
        if (hoverBack && justTouched) {
            game.audio.play("sfx_click");
            result = Action.BACK;
        }
        Gdx.graphics.setSystemCursor(overAny ? Cursor.SystemCursor.Hand : Cursor.SystemCursor.Arrow);
        return result;
    }

    /** The slider was let go: remember the volume and play a click, so you can hear how loud it is. */
    private void finishDrag() {
        com.badlogic.gdx.Preferences prefs = Gdx.app.getPreferences("lightsout");
        prefs.putFloat("volume", game.audio.getVolume());
        prefs.flush();
        game.audio.play("sfx_click", 0.8f);
    }

    // ---------------------------------------------------------------- drawing

    /** (SpriteBatch.end() switches blending off, so it is switched on again before every shape.) */
    private void blend() {
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
    }

    /**
     * Draws the menu. clearFirst = true: the menu draws the whole screen (the picture of the game, dimmed).
     * clearFirst = false: the screen behind was already drawn by the caller, the menu only dims it.
     */
    public void render(Matrix4 proj, float mx, float my, boolean clearFirst) {
        if (clearFirst) ScreenUtils.clear(0.02f, 0.02f, 0.03f, 1f);
        shapes.setProjectionMatrix(proj);
        game.batch.setProjectionMatrix(proj);

        if (clearFirst && snap != null) {
            game.batch.begin();
            game.batch.setColor(Color.WHITE);
            game.batch.draw(snap, 0, 0, Main.WORLD_WIDTH, Main.WORLD_HEIGHT);
            game.batch.end();
        }

        // dim the game
        blend();
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.setColor(0f, 0f, 0f, 0.7f);
        shapes.rect(0, 0, Main.WORLD_WIDTH, Main.WORLD_HEIGHT);
        shapes.end();

        // title, buttons and texts
        game.batch.begin();
        game.font.getData().setScale(2.6f);
        game.font.setColor(0.93f, 0.93f, 0.93f, 1f);
        String title = settings ? "Settings" : "Paused";
        layout.setText(game.font, title);
        game.font.draw(game.batch, title, 640f - layout.width / 2f, titleY);

        for (int i = 0; i < areas.length; i++) {
            boolean hover = areas[i].contains(mx, my);
            Texture t = hover ? lit[i] : normal[i];
            float w = areas[i].width * grow[i];
            float h = areas[i].height * grow[i];
            float cx = areas[i].x + areas[i].width / 2f;
            float cy = areas[i].y + areas[i].height / 2f;
            game.batch.setColor(Color.WHITE);
            game.batch.draw(t, cx - w / 2f, cy - h / 2f, w, h);
        }

        // the slider's texts
        game.font.getData().setScale(1.5f);
        game.font.setColor(0.85f, 0.85f, 0.85f, 1f);
        layout.setText(game.font, "Volume");
        game.font.draw(game.batch, "Volume", 640f - layout.width / 2f, sliderY + 46f);
        game.font.getData().setScale(1.4f);
        String pct = game.audio.isMuted() ? "MUTED" : Math.round(game.audio.getVolume() * 100f) + "%";
        game.font.draw(game.batch, pct, sliderX + SLIDER_W + 22f, sliderY + 8f);

        if (settings) {
            game.font.getData().setScale(1.8f);
            boolean hb = backArea.contains(mx, my);
            game.font.setColor(1f, 1f, 1f, hb ? 1f : 0.6f);
            layout.setText(game.font, "< Back");
            game.font.draw(game.batch, "< Back", 640f - layout.width / 2f, backY);
        }

        game.font.getData().setScale(1.1f);
        game.font.setColor(0.55f, 0.55f, 0.6f, 1f);
        String hint = settings ? "ESC = back" : "ESC = continue";
        layout.setText(game.font, hint);
        game.font.draw(game.batch, hint, 640f - layout.width / 2f, hintY);
        game.batch.end();
        game.font.getData().setScale(1f);
        game.font.setColor(Color.WHITE);

        // the slider
        float vol = game.audio.getVolume();
        blend();
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.setColor(1f, 1f, 1f, 0.22f);
        shapes.rect(sliderX, sliderY - 3f, SLIDER_W, 6f);                  // the empty track
        shapes.setColor(0.82f, 0.82f, 0.82f, game.audio.isMuted() ? 0.3f : 1f);
        shapes.rect(sliderX, sliderY - 3f, SLIDER_W * vol, 6f);            // the filled part
        float kr = KNOB_R + ((dragging || hoverSlider) ? 2f : 0f);
        shapes.setColor(0.35f, 0.35f, 0.38f, 1f);
        shapes.circle(sliderX + SLIDER_W * vol, sliderY, kr + 2f, 24);     // the knob (with a darker rim)
        shapes.setColor(0.95f, 0.95f, 0.95f, 1f);
        shapes.circle(sliderX + SLIDER_W * vol, sliderY, kr, 24);
        shapes.end();
    }

    public void dispose() {
        shapes.dispose();
        for (Texture t : normal) t.dispose();
        for (Texture t : lit) t.dispose();
        freeSnap();
    }
}
