package io.github.lights_out;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.Preferences;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Cursor;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;

public class MainMenuScreen implements Screen {
    // Buttons
    private static final float BUTTON_SCALE = 0.42f;
    private static final float BUTTON_X = 90f;
    private static final float[] BUTTON_Y = {266f, 181f, 96f}; // Play, Settings, Quit (from the bottom)

    // Title (x, y from bottom, width). Height follows the picture's shape.
    private static final float TITLE_X = 166f;
    private static final float TITLE_Y = 415f;
    private static final float TITLE_WIDTH = 433f;

    // Flashlight glow (world position of the lens, size, strength)
    private static final float GLOW_X = 840f;
    private static final float GLOW_Y = 78f;
    private static final float GLOW_SIZE = 200f;     // bigger = wider glow
    private static final float GLOW_STRENGTH = 0.35f; // 0 to 1, higher = brighter

    // Lightning
    private static final float DARK_LEVEL = 0.35f;
    private static final float MIN_WAIT = 4f;
    private static final float MAX_WAIT = 9f;

    // What happens after the player clicks PLAY (seconds since the click)
    private static final float FLASH_STRENGTH = 0.35f;    // how strong the white flash is (0 = none, 1 = fully white): "faint"
    private static final float START_FADE_BEGIN = 0.5f;   // the screen starts to go black
    private static final float START_FADE_END = 1.9f;     // it is fully black
    private static final float START_SWITCH = 2.3f;       // the next screen starts (after a short moment of black)
    private static final float START_FADE_IN = 1.8f;      // how long the next screen takes to fade in from black

    private final Main game;
    private final FitViewport viewport = new FitViewport(Main.WORLD_WIDTH, Main.WORLD_HEIGHT);
    private final Preferences prefs = Gdx.app.getPreferences("lightsout");

    private final Texture background = new Texture("menu_bg.png");
    private final Texture title = new Texture("title_text.png");
    private final Texture glow;
    private final String[] names = {"play", "settings", "quit"};
    private final Texture[] normal = new Texture[3];
    private final Texture[] selectedTex = new Texture[3];
    private final Rectangle[] areas = new Rectangle[3];

    private int selected = 0;
    private float messageTimer = 0f;
    private float time = 0f;

    // Buttons grow when the mouse is on them, and pop out even more when they are clicked
    private static final float HOVER_SCALE = 1.12f;   // size of the button under the mouse (1 = normal)
    private static final float PRESS_SCALE = 1.25f;   // size right after it was clicked
    private static final float PRESS_TIME = 0.3f;     // how long the click "pop" lasts
    private final float[] grow = {1f, 1f, 1f};        // the size each button has right now (it changes smoothly)
    private int pressedIndex = -1;
    private boolean keyboardActive = false;           // true after the player used the UP / DOWN keys
    private float pressTimer = 0f;

    private final ShapeRenderer shapes = new ShapeRenderer();
    private boolean starting = false;        // PLAY was clicked: the lightning and the fade to black are happening
    private float startTime = 0f;
    private boolean startThunderDone = false;

    private final Lightning lightning;   // random flashes (with their crack and thunder sounds)

    private final PauseMenu settingsMenu;   // the settings: the volume slider and ???
    private static final float SCARE_SIZE = 1.3f;   // how tall the head picture is, in screen heights (0.9 = the whole head fits, 1.3 = closer; bigger = even closer)
    private Jumpscare scare = null;         // the jumpscare of the ??? button (created when it is first used)
    private Texture scareFace = null;

    public MainMenuScreen(Main game) {
        this.game = game;
        settingsMenu = new PauseMenu(game, true);
        lightning = new Lightning(game.audio, 2.5f, MIN_WAIT, MAX_WAIT);

        // menu sound: steady rain, a little wind, a soft drone, creepy music box. No creepy noises or heartbeat here.
        // menu sound: just the storm recording. No other background noises or heartbeat here.
        game.audio.setMood(0.72f, 0f, 0f);
        game.audio.setMusic(0.6f, 0f);
        game.audio.setHorrorEvents(false);
        game.audio.setHeartbeat(0f);
        background.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        title.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        glow = makeGlowTexture(256);
        for (int i = 0; i < 3; i++) {
            normal[i] = new Texture(names[i] + "_normal.png");
            selectedTex[i] = new Texture(names[i] + "_selected.png");
            normal[i].setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
            selectedTex[i].setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
            areas[i] = new Rectangle(BUTTON_X, BUTTON_Y[i],
                selectedTex[i].getWidth() * BUTTON_SCALE,
                selectedTex[i].getHeight() * BUTTON_SCALE);
        }
    }

    /** Makes a soft round glow (bright in the middle, fading to nothing at the edge). */
    private Texture makeGlowTexture(int size) {
        Pixmap pm = new Pixmap(size, size, Pixmap.Format.RGBA8888);
        float c = size / 2f;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                float d = Math.min(1f, (float) Math.sqrt((x - c) * (x - c) + (y - c) * (y - c)) / c);
                float a = (1f - d) * (1f - d);
                pm.drawPixel(x, y, Color.rgba8888(1f, 0.95f, 0.8f, a));
            }
        }
        Texture t = new Texture(pm);
        t.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        pm.dispose();
        return t;
    }

    @Override
    public void render(float delta) {
        time += delta;
        if (messageTimer > 0) messageTimer -= delta;

        // the ??? jumpscare takes over the whole screen
        if (scare != null && scare.isActive()) {
            viewport.apply();
            Gdx.graphics.setSystemCursor(Cursor.SystemCursor.Arrow);
            scare.update(delta);
            ScreenUtils.clear(0, 0, 0, 1);
            game.batch.setProjectionMatrix(viewport.getCamera().combined);
            scare.render(game.batch);
            return;
        }

        // lightning timing (the Lightning class also plays the crack and the thunder)
        lightning.update(delta);

        viewport.apply();
        Vector2 mouse = viewport.unproject(new Vector2(Gdx.input.getX(), Gdx.input.getY()));

        // the settings menu (while it is open, the buttons of the landing page do nothing)
        boolean menuOpen = settingsMenu.isOpen();
        if (menuOpen) {
            PauseMenu.Action act = settingsMenu.update(delta, mouse.x, mouse.y, Gdx.input.justTouched(), Gdx.input.isTouched());
            if (act == PauseMenu.Action.BACK || Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) settingsMenu.close();
            if (act == PauseMenu.Action.SCARE) startScare();
        }

        boolean overButton = false;
        for (int i = 0; i < 3; i++) {
            if (!menuOpen && areas[i].contains(mouse)) {
                selected = i;
                overButton = true;
            }
        }
        if (!menuOpen) Gdx.graphics.setSystemCursor(overButton
            ? Cursor.SystemCursor.Hand
            : Cursor.SystemCursor.Arrow);

        if (overButton) keyboardActive = false;   // the mouse takes over
        if (!menuOpen && Gdx.input.isKeyJustPressed(Input.Keys.DOWN)) { selected = (selected + 1) % 3; keyboardActive = true; }
        if (!menuOpen && Gdx.input.isKeyJustPressed(Input.Keys.UP)) { selected = (selected + 2) % 3; keyboardActive = true; }

        boolean clicked = !menuOpen && Gdx.input.justTouched() && overButton;
        boolean enter = !menuOpen && (Gdx.input.isKeyJustPressed(Input.Keys.ENTER)
            || Gdx.input.isKeyJustPressed(Input.Keys.SPACE));
        if (pressTimer > 0f) pressTimer -= delta;
        if (!starting && (clicked || enter)) {   // (nothing can be clicked while the lightning and the fade happen)
            pressedIndex = selected;
            pressTimer = PRESS_TIME;
            if (choose(selected)) return;
        }

        // background brightness: dark, lifted by the lightning
        float flash = lightning.getFlash();
        float b = DARK_LEVEL + (1.15f - DARK_LEVEL) * flash;
        float r = Math.min(1f, b * 0.92f);
        float g = Math.min(1f, b * 0.97f);
        float bl = Math.min(1f, b);

        ScreenUtils.clear(0, 0, 0, 1);
        game.batch.setProjectionMatrix(viewport.getCamera().combined);
        game.batch.begin();

        // 1. background
        game.batch.setColor(r, g, bl, 1f);
        game.batch.draw(background, 0, 0, Main.WORLD_WIDTH, Main.WORLD_HEIGHT);

        // 2. flashlight glow (added on top, so it stays bright even when the room is dark)
        game.batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
        float flicker = 1f + 0.04f * MathUtils.sin(time * 3f);
        float strength = Math.min(1f, GLOW_STRENGTH * flicker);
        game.batch.setColor(1f, 1f, 1f, strength);
        float big = GLOW_SIZE * flicker;
        game.batch.draw(glow, GLOW_X - big / 2f, GLOW_Y - big / 2f, big, big);
        game.batch.setColor(1f, 1f, 1f, strength * 0.6f);
        float small = GLOW_SIZE * 0.4f;
        game.batch.draw(glow, GLOW_X - small / 2f, GLOW_Y - small / 2f, small, small);
        game.batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);

        // 3. title (slightly dimmer between flashes)
        float tb = 0.8f + 0.2f * flash;
        game.batch.setColor(tb, tb, tb, 1f);
        float titleHeight = TITLE_WIDTH * title.getHeight() / title.getWidth();
        game.batch.draw(title, TITLE_X, TITLE_Y, TITLE_WIDTH, titleHeight);
        game.batch.setColor(Color.WHITE);

        // 4. buttons
        for (int i = 0; i < 3; i++) {
            // a button only glows and grows while the mouse is on it (or after the UP / DOWN keys, or when it was just clicked)
            boolean lit = !menuOpen && (i == selected && (overButton || keyboardActive))
                || (i == pressedIndex && pressTimer > 0f)
                || (starting && i == 0);

            Texture t = lit ? selectedTex[i] : normal[i];
            float w = t.getWidth() * BUTTON_SCALE;
            float h = t.getHeight() * BUTTON_SCALE;

            // the button grows smoothly: bigger under the mouse, biggest right after it is clicked
            float target = lit ? HOVER_SCALE : 1f;
            if ((i == pressedIndex && pressTimer > 0f) || (starting && i == 0)) target = PRESS_SCALE;
            grow[i] += (target - grow[i]) * Math.min(1f, delta * 14f);

            float dw = w * grow[i];
            float dh = h * grow[i];
            game.batch.draw(t, BUTTON_X - (dw - w) / 2f, BUTTON_Y[i] - (dh - h) / 2f, dw, dh);   // grows from its centre
        }

        game.batch.end();

        // the settings menu on top (it dims the landing page, which keeps flashing behind it)
        if (settingsMenu.isOpen()) settingsMenu.render(viewport.getCamera().combined, mouse.x, mouse.y, false);

        if (starting) updateStart(delta);
    }

    /**
     * PLAY was clicked: a loud lightning crack with a bright white flash, then the screen fades to black,
     * and only then the next screen starts (it fades in from black).
     */
    private void updateStart(float delta) {
        startTime += delta;

        // the black cover (fades in slowly)
        float black = 0f;
        if (startTime >= START_FADE_END) {
            black = 1f;
        } else if (startTime > START_FADE_BEGIN) {
            float k = (startTime - START_FADE_BEGIN) / (START_FADE_END - START_FADE_BEGIN);
            black = k * k * (3f - 2f * k);   // smooth
        }

        // a faint white flash right after the click: a quick rise, then it dies away
        float white = 0f;
        if (startTime < 0.06f) white = FLASH_STRENGTH * (startTime / 0.06f);
        else if (startTime < 0.45f) white = FLASH_STRENGTH * (1f - (startTime - 0.06f) / 0.39f);

        if (black > 0f || white > 0f) {
            viewport.apply();
            shapes.setProjectionMatrix(viewport.getCamera().combined);
            Gdx.gl.glEnable(GL20.GL_BLEND);
            Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
            shapes.begin(ShapeRenderer.ShapeType.Filled);
            if (black > 0f) {
                shapes.setColor(0f, 0f, 0f, black);
                shapes.rect(0, 0, Main.WORLD_WIDTH, Main.WORLD_HEIGHT);
            }
            if (white > 0f) {
                shapes.setColor(0.93f, 0.96f, 1f, white);
                shapes.rect(0, 0, Main.WORLD_WIDTH, Main.WORLD_HEIGHT);
            }
            shapes.end();
        }

        if (startTime >= START_SWITCH) {
            int done = prefs.getInteger("tasksDone", 0);
            game.fadeFromBlack(START_FADE_IN);   // the next screen starts black and fades in
            if (done > 0) game.setScreen(new GameScreen(game, done));
            else game.setScreen(new OpeningScene(game));
        }
    }

    /** The ??? button: the jumpscare (nothing is lost, the landing page comes back afterwards). */
    private void startScare() {
        settingsMenu.close();
        if (scare == null) {
            scare = new Jumpscare();
            if (Gdx.files.internal("menu_scare_face.jpg").exists()) {
                scareFace = new Texture(Gdx.files.internal("menu_scare_face.jpg"), true);
                scareFace.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);
            }
        }
        scare.setVolume(game.audio.getMaster());
        if (scareFace != null) scare.start(scareFace, 0.5f, SCARE_SIZE);
        else scare.start();
    }

    /** Returns true if this screen was left right away (so render() must stop). */
    private boolean choose(int index) {
        game.audio.play("sfx_click");
        if (index == 0) {
            // not an instant change: first the lightning and the fade to black (see updateStart)
            starting = true;
            startTime = 0f;
            startThunderDone = false;
            lightning.setEnabled(false);   // no random flash in between
            game.audio.lightning(1f);      // the loud lightning crack
            game.audio.play("sfx_play_thunder", 1f);   // the close thunder (boom)
            return false;
        } else if (index == 1) {
            settingsMenu.open(null);   // the settings: the volume slider and ???
            return false;
        } else {
            Gdx.app.exit();
            return true;
        }
    }

    @Override public void resize(int width, int height) { viewport.update(width, height, true); }
    @Override public void show() { }
    @Override public void pause() { }
    @Override public void resume() { }

    @Override
    public void hide() {
        Gdx.graphics.setSystemCursor(Cursor.SystemCursor.Arrow);
        dispose();
    }

    @Override
    public void dispose() {
        shapes.dispose();
        settingsMenu.dispose();
        if (scare != null) scare.dispose();
        if (scareFace != null) scareFace.dispose();
        background.dispose();
        title.dispose();
        glow.dispose();
        for (int i = 0; i < 3; i++) {
            normal[i].dispose();
            selectedTex[i].dispose();
        }
    }
}
