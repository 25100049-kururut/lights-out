package io.github.lights_out;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;

public class OpeningScene implements Screen {

    // mode: 0 = lights on, 1 = pitch black (brownout), 2 = dark room
    private static class Line {
        final String speaker, text;
        final int mode;
        final String voice;   // a sound that is spoken when the line starts (null = none)
        String cutscene;      // a cutscene picture shown instead of the room (null = normal room picture)
        Line(String speaker, String text, int mode) {
            this(speaker, text, mode, null);
        }
        Line(String speaker, String text, int mode, String voice) {
            this.speaker = speaker;
            this.text = text;
            this.mode = mode;
            this.voice = voice;
        }

        Line cut(String file) {
            this.cutscene = file;
            return this;
        }
    }

    private final Main game;
    private final FitViewport viewport = new FitViewport(Main.WORLD_WIDTH, Main.WORLD_HEIGHT);
    // colored bedroom: the lights are still on
    private final Texture bedroom = new Texture("bedroom.png");
    // gray bedroom: after the black screen (the same picture and brightness the game starts with)
    private final Texture bedroomDark = new Texture("bedroom_cw_with_firstaid.png");
    private static final float DARK_ROOM_BRIGHTNESS = 0.55f;   // same as the bedroom in GameScreen
    private final ShapeRenderer shapes = new ShapeRenderer();
    private final GlyphLayout layout = new GlyphLayout();

    private static final String CUT_1 = "starting_cutscene_1.png";   // shown at the start of the game
    private static final String CUT_2 = "starting_cutscene_2.png";   // shown after the black screen, until "Was that a brownout?"
    private static final String CUT_3 = "starting_cutscene_3.png";   // shown on the last opening line (the flashlight)

    private final Line[] lines = {
        new Line("Radio", "...Typhoon signal number 3 has been raised over Central Visayas...", 0, "sfx_typhoon_signal").cut(CUT_1),
        new Line("You", "Just one more match, then I'll eat.", 0).cut(CUT_1),
        new Line("Radio", "...prepare emergency kits and keep a flashlight within reach...", 0, "sfx_emergency_kits").cut(CUT_1),
        new Line("You", "Ugh, it's raining again.", 0).cut(CUT_1),
        new Line("You", "Last enemy. I'm so close to winning...", 0).cut(CUT_1),
        new Line("", "The lights go out.", 1),
        new Line("You", "No, no, no! I was about to win!", 2).cut(CUT_2),
        new Line("You", "Was that a brownout? The radio said something about a typhoon...", 2).cut(CUT_2),
        new Line("You", "It's so dark. I need to find the flashlight... maybe in the kitchen.", 2).cut(CUT_3)
    };

    // the cutscene pictures, loaded once (file name -> texture)
    private final java.util.Map<String, Texture> cutscenes = new java.util.HashMap<>();

    private Texture cutsceneTexture(String file) {
        Texture t = cutscenes.get(file);
        if (t == null) {
            t = new Texture(Gdx.files.internal(file), true);
            t.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);
            cutscenes.put(file, t);
        }
        return t;
    }

    private final Lightning lightning;   // flashes (with their sound) while the storm rages

    // the music of the scene (opening_music.ogg)
    private static final float MUSIC_FAINT = 0.18f;      // how loud it is at the start: faint
    private static final float MUSIC_LOUDER = 0.42f;     // how loud it is after the lights go out: a bit louder
    private static final float MUSIC_FADE_IN = 2.0f;     // seconds it takes to fade in at the very start
    private static final float MUSIC_LOUDER_TIME = 1.5f; // seconds it takes to get louder when the lights go out
    private static final float MUSIC_FADE_OUT = 2.5f;    // seconds it takes to fade out (slowly) when the screen goes black

    // the quick fade to black after the last line, and the fade in of the bedroom
    private static final float LEAVE_FADE = 0.7f;        // seconds the screen takes to fade to black
    private static final float GAME_FADE_IN = 0.9f;      // seconds the bedroom takes to fade in
    private boolean leaving = false;                     // the last line was clicked: the fade to black is happening
    private float leaveTimer = 0f;

    private int index = 0;

    // A one-time lightning strike when the player continues after the brownout/typhoon line.
    private float openingFlashTimer = -1f;      // -1 = no scripted flash
    private float openingThunderTimer = -1f;    // delayed rumble after the lightning crack
    private static final float OPENING_FLASH_DURATION = 0.48f;

    private boolean firstVoicePlayed = false;   // the voice of the very first line starts a moment after the scene fades in
    private float firstVoiceDelay = 0f;     // no delay: the voice starts together with the text
    private float charTimer = 0f;
    private final float charsPerSecond = 40f;

    public OpeningScene(Main game) {
        this.game = game;
        game.runTime = 0f;   // a new run: the timer of the "you survived" screen starts now
        bedroomDark.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        lightning = new Lightning(game.audio, 3f, 6f, 14f);

        // lights still on: just the storm outside, no horror yet
        // lights still on: just the storm outside, no horror yet
        game.audio.setMood(0.72f, 0f, 0f);
        game.audio.setMusic(0.3f, 0f);          // soft, wrong-sounding music box
        game.audio.setHorrorEvents(false);
        game.audio.setHeartbeat(0f);
        game.audio.startOpeningMusic(MUSIC_FAINT, MUSIC_FADE_IN);   // the music starts faint
    }


    private void startOpeningLightning() {
        openingFlashTimer = 0f;
        openingThunderTimer = 0.16f;
        game.audio.lightning(1f);   // sharp lightning crack at the exact moment the screen flashes
    }

    private void updateOpeningLightning(float delta) {
        if (openingFlashTimer >= 0f) {
            openingFlashTimer += delta;
            if (openingFlashTimer >= OPENING_FLASH_DURATION) openingFlashTimer = -1f;
        }
        if (openingThunderTimer >= 0f) {
            openingThunderTimer -= delta;
            if (openingThunderTimer <= 0f) {
                openingThunderTimer = -1f;
                game.audio.thunder(0.62f);
            }
        }
    }

    private void drawOpeningLightningFlash() {
        if (openingFlashTimer < 0f) return;

        float t = openingFlashTimer;
        float alpha;
        if (t < 0.055f) alpha = 0.96f;
        else if (t < 0.12f) alpha = 0.12f;
        else if (t < 0.20f) alpha = 0.88f;
        else alpha = 0.88f * (1f - (t - 0.20f) / (OPENING_FLASH_DURATION - 0.20f));

        alpha = Math.max(0f, Math.min(1f, alpha));
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.setColor(0.92f, 0.97f, 1f, alpha);
        shapes.rect(0, 0, Main.WORLD_WIDTH, Main.WORLD_HEIGHT);
        shapes.end();
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);

        // A brief branching bolt is visible during the two brightest pulses.
        if (t < 0.22f) {
            float boltAlpha = t < 0.055f ? 0.95f : (t < 0.12f ? 0.35f : 0.9f);
            shapes.begin(ShapeRenderer.ShapeType.Line);
            shapes.setColor(0.78f, 0.9f, 1f, boltAlpha);
            shapes.line(760f, 720f, 690f, 565f);
            shapes.line(690f, 565f, 735f, 520f);
            shapes.line(735f, 520f, 610f, 365f);
            shapes.line(610f, 365f, 665f, 325f);
            shapes.line(665f, 325f, 535f, 155f);
            shapes.line(690f, 565f, 565f, 590f);
            shapes.line(610f, 365f, 485f, 395f);
            shapes.end();
        }
    }

    private void onLineChanged() {
        int mode = lines[index].mode;
        game.audio.stopVoice();                // clicking "continue" cuts off a voice that is still talking
        firstVoicePlayed = true;               // (the first line is already over)
        if (lines[index].voice != null) game.audio.playVoice(lines[index].voice, 1f);   // the radio talks
        if (mode == 1) {                       // the brownout
            game.audio.stopVoice();            // the radio cuts out with the power
            game.audio.play("sfx_power_down");
            game.audio.thunder(0.9f);
            game.audio.setMood(0.72f, 0f, 0f);
            game.audio.setMusic(0f, 0f);        // the music dies with the lights
            game.audio.setOpeningMusicVolume(MUSIC_LOUDER, MUSIC_LOUDER_TIME);   // ...but the opening music gets a bit louder
        } else if (mode == 2) {                // dark room: the storm gets a little louder
            game.audio.setMood(0.8f, 0f, 0f);
            game.audio.setMusic(0f, 0.45f);     // tense horror music creeps in
        }
    }

    @Override
    public void render(float delta) {
        game.runTime += delta;   // (the opening scene counts too: the time starts when PLAY is clicked)
        updateOpeningLightning(delta);
        // the radio voice of the first line starts a moment after the scene fades in
        if (!firstVoicePlayed) {
            firstVoiceDelay -= delta;
            if (firstVoiceDelay <= 0f) {
                firstVoicePlayed = true;
                if (lines[0].voice != null) game.audio.playVoice(lines[0].voice, 1f);
            }
        }

        Line line = lines[index];
        charTimer += delta;
        int visible = Math.min(line.text.length(), (int) (charTimer * charsPerSecond));
        boolean finishedTyping = visible >= line.text.length();

        // click or SPACE: finish the line, or go to the next one
        if (!leaving && (Gdx.input.justTouched() || Gdx.input.isKeyJustPressed(Input.Keys.SPACE))) {
            if (!finishedTyping) {
                charTimer = 9999f;
            } else if (index < lines.length - 1) {
                int previousIndex = index;
                index++;
                charTimer = 0f;
                onLineChanged();
                // The player has just clicked Continue after: "Was that a brownout? ... typhoon..."
                if (previousIndex == 7) startOpeningLightning();
                return;
            } else {
                // the last line: not an instant cut. The screen fades to black, and the music fades out slowly.
                leaving = true;
                leaveTimer = 0f;
                game.audio.stopVoice();
                game.audio.fadeOutOpeningMusic(MUSIC_FADE_OUT);
            }
        }

        ScreenUtils.clear(0, 0, 0, 1);
        viewport.apply();
        game.batch.setProjectionMatrix(viewport.getCamera().combined);
        shapes.setProjectionMatrix(viewport.getCamera().combined);

        // background brightness depends on the mode (lower = darker)
        // lights on: colored picture. After the black screen: the gray picture, already dark like in the game.
        float b = line.mode == 0 ? 1f : (line.mode == 1 ? 0f : DARK_ROOM_BRIGHTNESS);
        Texture background = line.mode == 2 ? bedroomDark : bedroom;
        if (line.cutscene != null) {           // a cutscene picture replaces the room (already drawn dark, so full brightness)
            background = cutsceneTexture(line.cutscene);
            b = 1f;
        }
        game.batch.begin();
        game.batch.setColor(b, b, b, 1f);
        game.batch.draw(background, 0, 0, Main.WORLD_WIDTH, Main.WORLD_HEIGHT);
        game.batch.setColor(Color.WHITE);
        game.batch.end();

        // lightning flashes (with their sound), but not during the brownout itself
        lightning.setEnabled(!leaving && line.mode != 1 && line.cutscene == null);   // the cutscene pictures have their own lighting
        lightning.update(delta);
        lightning.draw(shapes, 0.45f);
        drawOpeningLightningFlash();   // one strong white lightning flash after the brownout dialogue

        // dialogue bar
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.setColor(0, 0, 0, 0.75f);
        shapes.rect(140, 30, 1000, 150);
        shapes.end();

        // text
        BitmapFont font = game.font;
        game.batch.begin();

        if (!line.speaker.isEmpty()) {
            font.getData().setScale(1.5f);
            if (line.speaker.equals("Radio")) font.setColor(1f, 0.6f, 0.2f, 1f);
            else font.setColor(0.5f, 0.8f, 1f, 1f);
            font.draw(game.batch, line.speaker.toUpperCase(), 170, 160);
        }

        font.getData().setScale(2f);
        font.setColor(Color.WHITE);
        layout.setText(font, line.text.substring(0, visible), Color.WHITE, 940, Align.left, true);
        font.draw(game.batch, layout, 170, 130);

        if (finishedTyping) {
            font.getData().setScale(1.2f);
            font.setColor(0.7f, 0.7f, 0.7f, 1f);
            font.draw(game.batch, "Click to continue", 980, 55);
        }

        font.getData().setScale(1f);
        font.setColor(Color.WHITE);
        game.batch.end();

        // the quick fade to black (over everything). When it is black, the game starts and the bedroom fades in.
        if (leaving) {
            leaveTimer += delta;
            float k = Math.min(1f, leaveTimer / LEAVE_FADE);
            float black = k * k * (3f - 2f * k);   // smooth start and end
            Gdx.gl.glEnable(GL20.GL_BLEND);
            Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
            shapes.begin(ShapeRenderer.ShapeType.Filled);
            shapes.setColor(0f, 0f, 0f, black);
            shapes.rect(0, 0, Main.WORLD_WIDTH, Main.WORLD_HEIGHT);
            shapes.end();
            if (leaveTimer >= LEAVE_FADE) {
                game.fadeFromBlack(GAME_FADE_IN);
                game.setScreen(new GameScreen(game, 0));
            }
        }
    }

    @Override public void resize(int width, int height) { viewport.update(width, height, true); }
    @Override public void show() { }
    @Override public void pause() { }
    @Override public void resume() { }

    @Override
    public void hide() {
        game.audio.stopVoice();   // the radio never talks on into the game
        dispose();
    }

    @Override
    public void dispose() {
        bedroom.dispose();
        bedroomDark.dispose();
        for (Texture t : cutscenes.values()) t.dispose();
        cutscenes.clear();
        shapes.dispose();
    }
}
