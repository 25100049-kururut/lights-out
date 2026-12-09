package io.github.lights_out;

import com.badlogic.gdx.Game;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Matrix4;

public class Main extends Game {
    public static final float WORLD_WIDTH = 1280;
    public static final float WORLD_HEIGHT = 720;

    public SpriteBatch batch;
    public BitmapFont font;
    public SoundManager audio;   // shared by every screen, so the storm never restarts
    public float runTime = 0f;   // seconds played since PLAY was clicked (shown on the "you survived" screen)
    public boolean muteKeyEnabled = true;   // false while a minigame needs the M key as a letter (the door lock minigame)

    private ShapeRenderer fadeShapes;   // draws the black cover for the fade-in
    private float fadeLeft = 0f;        // seconds of fade-in left
    private float fadeTotal = 1f;

    @Override
    public void create() {
        batch = new SpriteBatch();
        font = new BitmapFont();
        audio = new SoundManager();
        audio.setVolume(Gdx.app.getPreferences("lightsout").getFloat("volume", 1f));   // the volume the player chose last time
        audio.startAmbience();
        Preload.queueGameAssets();   // the big room pictures load in the background, so the game does not freeze later
        setScreen(new MainMenuScreen(this));
    }

    @Override
    public void render() {
        super.render();   // draws the current screen
        drawFadeIn();     // the black cover that slowly disappears after a screen change
        Preload.update(); // sends one background-loaded picture to the graphics card (never more than one per frame)
        if (muteKeyEnabled && Gdx.input.isKeyJustPressed(Input.Keys.M)) audio.toggleMute();   // M = mute / unmute
        audio.update(Gdx.graphics.getDeltaTime());
    }

    /**
     * Call this right before changing to a new screen: the new screen starts completely black
     * and slowly fades in. (Works with every screen, the screens do not need to know about it.)
     */
    public void fadeFromBlack(float seconds) {
        fadeTotal = Math.max(0.01f, seconds);
        fadeLeft = fadeTotal;
    }

    private void drawFadeIn() {
        if (fadeLeft <= 0f) return;
        // (a slow frame, like a screen that is loading, must not use up the fade: so each frame counts at most 1/30 s)
        fadeLeft -= Math.min(Gdx.graphics.getDeltaTime(), 1f / 30f);
        float a = Math.max(0f, fadeLeft / fadeTotal);
        a = a * a * (3f - 2f * a);   // smooth start and end

        if (fadeShapes == null) fadeShapes = new ShapeRenderer();
        Gdx.gl.glViewport(0, 0, Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
        fadeShapes.setProjectionMatrix(new Matrix4().setToOrtho2D(0, 0, 1, 1));   // 0..1 covers the whole window
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        fadeShapes.begin(ShapeRenderer.ShapeType.Filled);
        fadeShapes.setColor(0f, 0f, 0f, a);
        fadeShapes.rect(0, 0, 1, 1);
        fadeShapes.end();
    }

    @Override
    public void dispose() {
        super.dispose();
        if (fadeShapes != null) fadeShapes.dispose();
        audio.dispose();
        batch.dispose();
        font.dispose();
    }
}
