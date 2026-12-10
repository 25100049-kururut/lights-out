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
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;

/**
 * The final cutscene, after the last task: the storm has calmed down (the lights are still out).
 * It works like the opening scene: click (or SPACE) to go to the next line. After the last line comes the
 * "YOU SURVIVED THE NIGHT" card with the time, and a click goes back to the main menu.
 */
public class FinalScene implements Screen {

    private static class Line {
        final String speaker, text;
        final float storm;   // how loud the storm is during this line (it keeps getting quieter)
        Line(String speaker, String text, float storm) {
            this.speaker = speaker;
            this.text = text;
            this.storm = storm;
        }
    }

    private static final String PICTURE = "final_cutscene_1.png";

    private static final float MUSIC_VOLUME = 0.32f;     // the cutscene music (the same song as the opening scene)
    private static final float MUSIC_FADE_IN = 2.5f;     // seconds it takes to fade in
    private static final float MUSIC_FADE_OUT = 2.0f;    // seconds it takes to fade out when the "you survived" card appears
    private static final float WIND_VOLUME_MIN = 0.14f;  // the soft gusts of wind between the lines (very quiet)
    private static final float WIND_VOLUME_MAX = 0.24f;

    private final Line[] lines = {
        new Line("You", "...It's quiet.", 0.34f),
        new Line("", "The wind has stopped howling, and the rain is only a whisper on the roof.", 0.30f),
        new Line("You", "The storm is finally calming down.", 0.27f),
        new Line("", "The lights are still out and the night is not over, but the worst of the typhoon has passed.", 0.24f),
        new Line("You", "I closed the windows, stopped the leaks, locked the doors... I made it through.", 0.21f),
        new Line("You", "Next time, I'll be ready before the storm even starts.", 0.19f)
    };

    private final Main game;
    private final FitViewport viewport = new FitViewport(Main.WORLD_WIDTH, Main.WORLD_HEIGHT);
    private final ShapeRenderer shapes = new ShapeRenderer();
    private final GlyphLayout layout = new GlyphLayout();
    private final Texture picture;

    private static final float CHARS_PER_SECOND = 40f;
    private static final float CARD_FADE = 1.4f;       // seconds the "you survived" card takes to appear
    private static final float CARD_CLICK_DELAY = 1.5f; // seconds before a click leaves the card
    private static final float LEAVE_FADE = 0.7f;      // the fade to black when the card is clicked

    private int index = 0;
    private float charTimer = 0f;
    private boolean card = false;      // the last line is over: the "you survived" card is showing
    private float cardTimer = 0f;
    private boolean leaving = false;
    private float leaveTimer = 0f;
    private float windTimer = 2.5f;     // counts down to the next soft gust of wind

    public FinalScene(Main game) {
        this.game = game;
        picture = Preload.texture(PICTURE, true);   // (already loaded in the background)
        picture.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);

        // the storm is dying down: no more horror, a quieter rain
        game.audio.stopHorrorMusic();
        game.audio.setHorrorEvents(false);
        game.audio.setHeartbeat(0f);
        game.audio.setMusic(0f, 0f);
        game.audio.setMood(lines[0].storm, 0f, 0f);   // the rain and the wind of the storm, quiet
        game.audio.startOpeningMusic(MUSIC_VOLUME, MUSIC_FADE_IN);   // the cutscene music fades in with the picture
    }

    @Override
    public void render(float delta) {
        boolean clicked = Gdx.input.justTouched() || Gdx.input.isKeyJustPressed(Input.Keys.SPACE);

        // now and then a very soft gust of wind (the rain is already the storm sound in the background)
        if (!card && !leaving) {
            windTimer -= delta;
            if (windTimer <= 0f) {
                game.audio.play("sfx_gust", MathUtils.random(WIND_VOLUME_MIN, WIND_VOLUME_MAX), MathUtils.random(0.85f, 1.1f),
                    MathUtils.random(-0.6f, 0.6f));
                windTimer = MathUtils.random(6f, 12f);
            }
        }

        Line line = lines[index];
        charTimer += delta;
        int visible = Math.min(line.text.length(), (int) (charTimer * CHARS_PER_SECOND));
        boolean finishedTyping = visible >= line.text.length();

        if (clicked && !card && !leaving) {
            if (!finishedTyping) {
                charTimer = 9999f;   // show the whole line
            } else if (index < lines.length - 1) {
                index++;
                charTimer = 0f;
                game.audio.setMood(lines[index].storm, 0f, 0f);   // a little quieter every line
            } else {
                card = true;                       // the last line was clicked: the "you survived" card
                cardTimer = 0f;
                game.audio.setMood(0.12f, 0f, 0f);
                game.audio.fadeOutOpeningMusic(MUSIC_FADE_OUT);   // the cutscene music fades out...
                game.audio.startVictoryMusic();                   // ...and the victory music starts
            }
        } else if (clicked && card && !leaving && cardTimer > CARD_CLICK_DELAY) {
            leaving = true;
            leaveTimer = 0f;
        }

        ScreenUtils.clear(0, 0, 0, 1);
        viewport.apply();
        game.batch.setProjectionMatrix(viewport.getCamera().combined);
        shapes.setProjectionMatrix(viewport.getCamera().combined);

        // the picture (darker behind the card, so the text can be read)
        float cardAlpha = 0f;
        if (card) {
            cardTimer += delta;
            cardAlpha = MathUtils.clamp(cardTimer / CARD_FADE, 0f, 1f);
        }
        float shade = 1f - 0.7f * cardAlpha;
        game.batch.begin();
        game.batch.setColor(shade, shade, shade, 1f);
        game.batch.draw(picture, 0, 0, Main.WORLD_WIDTH, Main.WORLD_HEIGHT);
        game.batch.setColor(Color.WHITE);
        game.batch.end();

        BitmapFont font = game.font;
        if (!card) {
            // dialogue bar (the same as in the opening scene)
            Gdx.gl.glEnable(GL20.GL_BLEND);
            Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
            shapes.begin(ShapeRenderer.ShapeType.Filled);
            shapes.setColor(0, 0, 0, 0.75f);
            shapes.rect(140, 30, 1000, 150);
            shapes.end();

            game.batch.begin();
            if (!line.speaker.isEmpty()) {
                font.getData().setScale(1.5f);
                font.setColor(0.5f, 0.8f, 1f, 1f);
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
        } else {
            // the "you survived" card
            game.batch.begin();
            String title = "YOU SURVIVED THE NIGHT";
            font.getData().setScale(4f);
            font.setColor(0.55f, 0.95f, 0.6f, cardAlpha);
            layout.setText(font, title);
            font.draw(game.batch, title, (Main.WORLD_WIDTH - layout.width) / 2f, 430f);

            String text = "The storm has passed, and so has the worst of the night. You were ready.";
            font.getData().setScale(1.8f);
            font.setColor(1f, 1f, 1f, cardAlpha);
            layout.setText(font, text);
            font.draw(game.batch, text, (Main.WORLD_WIDTH - layout.width) / 2f, 350f);

            String time = "Time completed: " + GameScreen.formatTime(game.runTime);
            font.getData().setScale(1.7f);
            font.setColor(1f, 0.9f, 0.55f, cardAlpha);
            layout.setText(font, time);
            font.draw(game.batch, time, (Main.WORLD_WIDTH - layout.width) / 2f, 295f);

            if (cardTimer > CARD_CLICK_DELAY) {
                String back = "Click to return to the main menu";
                font.getData().setScale(1.5f);
                font.setColor(0.7f, 0.7f, 0.7f, 1f);
                layout.setText(font, back);
                font.draw(game.batch, back, (Main.WORLD_WIDTH - layout.width) / 2f, 225f);
            }
            font.getData().setScale(1f);
            font.setColor(Color.WHITE);
            game.batch.end();
        }

        // clicked on the card: fade to black, then the main menu (which fades in from black)
        if (leaving) {
            leaveTimer += delta;
            float k = Math.min(1f, leaveTimer / LEAVE_FADE);
            Gdx.gl.glEnable(GL20.GL_BLEND);
            Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
            shapes.begin(ShapeRenderer.ShapeType.Filled);
            shapes.setColor(0f, 0f, 0f, k);
            shapes.rect(0, 0, Main.WORLD_WIDTH, Main.WORLD_HEIGHT);
            shapes.end();
            if (leaveTimer >= LEAVE_FADE) {
                game.fadeFromBlack(1.2f);
                game.setScreen(new MainMenuScreen(game));
            }
        }
    }

    @Override public void resize(int width, int height) { viewport.update(width, height, true); }
    @Override public void show() { }
    @Override public void pause() { }
    @Override public void resume() { }

    @Override
    public void hide() {
        game.audio.stopVictoryMusic();            // the music fades out when you leave
        game.audio.fadeOutOpeningMusic(0.5f);     // (in case the cutscene music is still playing)
        dispose();
    }

    @Override
    public void dispose() {
        picture.dispose();
        shapes.dispose();
    }
}
