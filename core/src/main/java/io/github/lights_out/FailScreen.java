package io.github.lights_out;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Cursor;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;

/**
 * The screen after the "IT FOUND YOU" screen: a picture of how you died, a real-life storm safety tip at the top-left
 * and a spinning loading symbol at the bottom. After a few seconds it goes back to the main menu.
 * Tasks without a picture yet (3, 5, 6, 7, 8) show a temporary black screen.
 */
public class FailScreen implements Screen {
    // index = task you failed (0 = task 1 ... 7 = task 8). null = no picture yet (black screen)
    private static final String[] PICTURES = {
        "task_1_fail.png", "task_2_fail.png", null, "task_4_fail.png", null, null, null, null
    };
    // a real-life tip for each picture (null = no tip yet)
    private static final String[] TIPS = {
        "Be careful of sharp things during a blackout. Use a flashlight and open drawers slowly.",
        "Close the windows before the storm hits. Flying debris can shatter glass and the wind can blow rain and objects inside.",
        null,
        "Unplug appliances before a storm. A power surge can overheat an outlet and start a fire. Never touch a wet plug.",
        null, null, null, null
    };

    private static final float FADE_IN = 0.8f;    // seconds the picture takes to appear
    private static final float TOTAL_TIME = 5.5f; // seconds until the main menu
    private static final float FADE_OUT = 0.7f;   // the screen goes black at the end

    private static final float TIP_X = 40f;
    private static final float TIP_WIDTH = 560f;
    private static final float TIP_TOP = Main.WORLD_HEIGHT - 40f;

    private static final int DOTS = 12;           // the dots of the loading symbol
    private static final float SPIN_X = Main.WORLD_WIDTH / 2f;
    private static final float SPIN_Y = 70f;
    private static final float SPIN_RADIUS = 24f;
    private static final float SPIN_SPEED = 1.1f; // turns per second

    private final Main game;
    private final FitViewport viewport = new FitViewport(Main.WORLD_WIDTH, Main.WORLD_HEIGHT);
    private final ShapeRenderer shapes = new ShapeRenderer();
    private final GlyphLayout layout = new GlyphLayout();
    private final Texture picture;   // null = black screen
    private final String tip;        // null = no tip

    private float time = 0f;
    private boolean leaving = false;

    public FailScreen(Main game, int failedTask) {
        this.game = game;
        int i = MathUtils.clamp(failedTask, 0, PICTURES.length - 1);
        String file = PICTURES[i];
        if (file != null && !Gdx.files.internal(file).exists()) {
            // also accept the names the pictures were exported with, e.g. task_2_fail_1.png
            String alt = file.replace(".png", "_1.png");
            if (Gdx.files.internal(alt).exists()) file = alt;
        }
        if (file != null && Gdx.files.internal(file).exists()) {
            picture = new Texture(Gdx.files.internal(file), true);
            picture.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);
        } else {
            picture = null;
        }
        tip = picture != null ? TIPS[i] : null;
    }

    @Override
    public void show() {
        Gdx.graphics.setSystemCursor(Cursor.SystemCursor.Arrow);
    }

    @Override
    public void render(float delta) {
        time += delta;
        viewport.apply();
        ScreenUtils.clear(0, 0, 0, 1);
        game.batch.setProjectionMatrix(viewport.getCamera().combined);
        shapes.setProjectionMatrix(viewport.getCamera().combined);

        float appear = MathUtils.clamp(time / FADE_IN, 0f, 1f);
        float fadeOut = MathUtils.clamp((time - (TOTAL_TIME - FADE_OUT)) / FADE_OUT, 0f, 1f);
        float alpha = appear * (1f - fadeOut);

        // the picture
        if (picture != null) {
            game.batch.begin();
            game.batch.setColor(1f, 1f, 1f, alpha);
            game.batch.draw(picture, 0, 0, Main.WORLD_WIDTH, Main.WORLD_HEIGHT);
            game.batch.setColor(Color.WHITE);
            game.batch.end();
        }

        // the tip (top-left)
        if (tip != null) drawTip(alpha);

        // the loading symbol (bottom, middle)
        drawSpinner(alpha);

        // time is up: back to the main menu (it fades in from black)
        if (!leaving && time >= TOTAL_TIME) {
            leaving = true;
            game.fadeFromBlack(1.2f);
            game.setScreen(new MainMenuScreen(game));
        }
    }

    private void drawTip(float alpha) {
        game.font.getData().setScale(1.7f);
        layout.setText(game.font, tip, Color.WHITE, TIP_WIDTH, Align.left, true);

        game.font.getData().setScale(1.2f);
        GlyphLayout head = new GlyphLayout(game.font, "SAFETY TIP");
        float headH = head.height;

        float pad = 18f;
        float boxW = TIP_WIDTH + pad * 2f;
        float boxH = pad * 2f + headH + 14f + layout.height;
        float boxX = TIP_X - pad;
        float boxY = TIP_TOP + pad - boxH;

        // a soft dark box behind the text so it can be read on any picture
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.setColor(0f, 0f, 0f, 0.55f * alpha);
        shapes.rect(boxX, boxY, boxW, boxH);
        shapes.setColor(0.85f, 0.1f, 0.1f, alpha);
        shapes.rect(boxX, boxY, 4f, boxH);   // a red line on the left side
        shapes.end();

        game.batch.begin();
        game.font.getData().setScale(1.2f);
        game.font.setColor(0.9f, 0.25f, 0.25f, alpha);
        game.font.draw(game.batch, "SAFETY TIP", TIP_X, TIP_TOP);

        game.font.getData().setScale(1.7f);
        game.font.setColor(1f, 1f, 1f, alpha);
        game.font.draw(game.batch, tip, TIP_X, TIP_TOP - headH - 14f, TIP_WIDTH, Align.left, true);
        game.batch.end();

        game.font.getData().setScale(1f);
        game.font.setColor(Color.WHITE);
    }

    /** A ring of dots that turns: the dot at the front is the brightest, the ones behind it fade out. */
    private void drawSpinner(float alpha) {
        float head = (time * SPIN_SPEED) % 1f;   // 0..1 = where the bright dot is on the ring

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        for (int i = 0; i < DOTS; i++) {
            float pos = (float) i / DOTS;
            float behind = (head - pos + 1f) % 1f;          // 0 = the head, close to 1 = just in front of the head
            float strength = 1f - behind;                    // the tail fades out
            float angle = MathUtils.PI / 2f - pos * MathUtils.PI2;   // starts at the top, turns clockwise
            float x = SPIN_X + MathUtils.cos(angle) * SPIN_RADIUS;
            float y = SPIN_Y + MathUtils.sin(angle) * SPIN_RADIUS;
            shapes.setColor(1f, 1f, 1f, (0.12f + 0.88f * strength * strength) * alpha);
            shapes.circle(x, y, 2.5f + 3.5f * strength, 16);
        }
        shapes.end();
    }

    @Override public void resize(int width, int height) { viewport.update(width, height, true); }
    @Override public void pause() { }
    @Override public void resume() { }

    @Override
    public void hide() {
        dispose();
    }

    @Override
    public void dispose() {
        if (picture != null) picture.dispose();
        shapes.dispose();
    }
}
