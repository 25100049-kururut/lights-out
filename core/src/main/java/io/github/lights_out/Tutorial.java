package io.github.lights_out;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Cursor;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.ScreenUtils;

/**
 * The help guide: a small "?" button at the top-right. After IDLE_TIME seconds without any input the button
 * lights up with a "Need help?" label. Clicking it opens slides (like a slideshow): each slide is a looping
 * video (a folder of frames in assets/tutorial/) with a note under it. The arrows (or the LEFT / RIGHT keys)
 * change the slide. If it is opened from inside a minigame, it opens straight on that minigame's slide.
 *
 * The videos are stored as small JPG frames (12 per second) because libGDX has no video player built in.
 * They have no sound.
 */
public class Tutorial {
    // slide numbers (so the game can open the right one)
    public static final int NAVIGATE = 0, INTERACT = 1, FLASHLIGHT = 2, WINDOWS = 3, LEAKS = 4, UNPLUG = 5,
        DOORS = 6, RAIN = 7, MATERIALS = 8, MEDKIT = 9, STORAGE = 10;

    private static final String[] DIRS = {
        "how_to_navigate", "how_to_interact", "task1_findtheflashlight", "task2_closethewindows",
        "task3_catchtheleaks", "task4_unplugdevices", "task5_lockmaindoors", "task6_stoptherainwater",
        "task7_findmaterials", "task7_storemedkit", "task8_gettothestorageroom"
    };
    private static final String[] TITLES = {
        "Moving Around", "Interacting", "Task 1: Find the Flashlight", "Task 2: Close the Windows",
        "Task 3: Stop the Leaks", "Task 4: Unplug the Devices", "Task 5: Lock the Doors",
        "Task 6: Stop the Rain Water", "Task 7: Find the Materials", "Task 7: Store the Medkit",
        "Task 8: Get to the Storage Room"
    };
    private static final String[] NOTES = {
        "Click a door or the left/right edge of the screen to move to the next room.",
        "Click drawers, cabinets and glowing spots to interact with them. Click an item to pick it up.",
        "Search the kitchen drawers for the flashlight. Drag items aside to look, and watch out for sharp edges.",
        "Click an open window, then press CLOSE (or SPACE) when the line is in the green.",
        "Grab a bucket from storage room 1, click a leak, then move the mouse to catch the drops.",
        "Click a device, then hold the plug and pull it out in one smooth motion. Not too fast, not too slow!",
        "Find the key in the drawers, then click a door. Press the right letter when the red line is in the white zone, and spam CLICK to push the bolt in.",
        "Find a cloth in the storage room, then hold the mouse and drag it along the gap under the door. Skip nothing!",
        "Search the drawers and rooms for the supplies the medkit needs.",
        "Bring the supplies to the medkit in the bedroom and drag each item into its own outline. A wrong outline is a mistake!",
        "Go to storage room 1 through the kitchen. When it goes dark, click the faces before they reach you!"
    };

    private static final float IDLE_TIME = 15f;   // seconds without input before the button lights up
    private static final int FPS = 12;            // frames per second of the videos
    private static final int FRAME_W = 640, FRAME_H = 360;

    // the button (top-right, small)
    private static final float BTN_R = 15f;
    private static final float BTN_X = Main.WORLD_WIDTH - 28f, BTN_Y = Main.WORLD_HEIGHT - 28f;
    // the pop-up with the slide (in the middle, the game stays visible around it)
    private static final float PANEL_X = 240f, PANEL_Y = 110f, PANEL_W = 800f, PANEL_H = 500f;
    private static final float VID_W = 576f, VID_H = 324f;
    private static final float VID_X = PANEL_X + (PANEL_W - VID_W) / 2f, VID_Y = 242f;
    private static final float ARROW_Y = VID_Y + VID_H / 2f, ARROW_R = 20f;
    private static final float ARROW_L_X = PANEL_X + 56f, ARROW_R_X = PANEL_X + PANEL_W - 56f;
    private static final float CLOSE_X = VID_X + VID_W + 30f, CLOSE_Y = VID_Y + VID_H + 30f, CLOSE_R = 12f;

    private final ShapeRenderer shapes = new ShapeRenderer();
    private final GlyphLayout layout = new GlyphLayout();

    private TextureRegion snap = null;   // a picture of the game, taken just before the button was clicked (the pop-up's background)
    private float snapAge = 0f;

    private boolean open = false;
    private int slide = 0;
    private float idle = 0f;

    // the video
    private Pixmap work = null;
    private Texture tex = null;
    private int frameCount = 0;
    private int shownFrame = -1;
    private float frameTime = 0f;

    public boolean isOpen() { return open; }

    // ---------------------------------------------------------------- the button

    /** Call every frame while the tutorial is closed. activity = the player clicked, pressed a key or moved room. */
    public void updateIdle(float delta, boolean activity) {
        if (activity) idle = 0f;
        else idle += delta;
    }

    public boolean buttonContains(float x, float y) {
        return Math.hypot(x - BTN_X, y - BTN_Y) <= BTN_R + 4f;
    }

    /** Keeps a picture of the game while the mouse is over the button, so the pop-up can show the game behind it. */
    public void captureIfHovering(float mx, float my, float delta, int sx, int sy, int sw, int sh) {
        snapAge += delta;
        if (!buttonContains(mx, my)) return;
        if (snap != null && snapAge < 0.4f) return;
        snapAge = 0f;
        freeSnap();
        try {
            snap = ScreenUtils.getFrameBufferTexture(sx, sy, sw, sh);
        } catch (Exception e) {
            snap = null;   // no picture: the pop-up gets a plain dark background
        }
    }

    private void freeSnap() {
        if (snap != null) snap.getTexture().dispose();
        snap = null;
    }

    /** The small "?" button. It lights up and shows "Need help?" after 15 seconds without input. */
    public void drawButton(Main game, Matrix4 proj, float mx, float my, float time) {
        boolean lit = idle >= IDLE_TIME;
        boolean hover = buttonContains(mx, my);
        float pulse = 0.5f + 0.5f * MathUtils.sin(time * 5f);

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(proj);

        float labelW = 0f, labelRight = BTN_X - BTN_R - 8f;
        if (lit) {
            game.font.getData().setScale(1.05f);
            layout.setText(game.font, "Need help?");
            labelW = layout.width + 20f;
        }

        blend();
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        if (lit) {   // a glow that breathes
            shapes.setColor(1f, 0.82f, 0.25f, 0.18f + 0.22f * pulse);
            shapes.circle(BTN_X, BTN_Y, BTN_R + 5f + 6f * pulse, 32);
        }
        if (lit) shapes.setColor(1f, 0.82f, 0.25f, 1f);
        else shapes.setColor(1f, 1f, 1f, hover ? 0.95f : 0.55f);
        shapes.circle(BTN_X, BTN_Y, BTN_R, 32);                        // the ring
        shapes.setColor(0.05f, 0.05f, 0.07f, 0.92f);
        shapes.circle(BTN_X, BTN_Y, BTN_R - 2f, 32);                   // the dark inside
        if (lit) {   // the label's background (left of the button)
            shapes.setColor(0.05f, 0.05f, 0.07f, 0.85f);
            shapes.rect(labelRight - labelW, BTN_Y - 12f, labelW, 24f);
            shapes.setColor(1f, 0.82f, 0.25f, 1f);
            shapes.rect(labelRight - 3f, BTN_Y - 12f, 3f, 24f);
        }
        shapes.end();

        game.batch.setProjectionMatrix(proj);
        game.batch.begin();
        game.font.getData().setScale(1.25f);
        if (lit) game.font.setColor(1f, 0.82f, 0.25f, 1f);
        else game.font.setColor(1f, 1f, 1f, hover ? 1f : 0.8f);
        layout.setText(game.font, "?");
        game.font.draw(game.batch, "?", BTN_X - layout.width / 2f, BTN_Y + layout.height / 2f);
        if (lit) {
            game.font.getData().setScale(1.05f);
            game.font.setColor(1f, 1f, 1f, 0.7f + 0.3f * pulse);
            layout.setText(game.font, "Need help?");
            game.font.draw(game.batch, "Need help?", labelRight - labelW + 10f, BTN_Y + layout.height / 2f);
        }
        game.batch.end();
        game.font.getData().setScale(1f);
        game.font.setColor(Color.WHITE);
    }

    // ---------------------------------------------------------------- the slides

    /** Opens the tutorial on a slide (a Tutorial.* number). */
    public void open(int startSlide) {
        open = true;
        idle = 0f;
        goTo(startSlide);
    }

    public void close() {
        open = false;
        freeSnap();
        idle = 0f;
        Gdx.graphics.setSystemCursor(Cursor.SystemCursor.Arrow);
    }

    private void goTo(int i) {
        slide = MathUtils.clamp(i, 0, DIRS.length - 1);
        frameCount = 0;
        while (Gdx.files.internal(framePath(slide, frameCount + 1)).exists()) frameCount++;
        frameTime = 0f;
        shownFrame = -1;
    }

    private static String framePath(int s, int n) {
        return String.format("tutorial/%s/f%03d.jpg", DIRS[s], n);
    }

    /** Plays the video (it loops). */
    public void update(float delta) {
        if (!open || frameCount == 0) return;
        frameTime += delta;
        int f = (int) (frameTime * FPS) % frameCount;
        if (f == shownFrame) return;
        shownFrame = f;
        try {
            if (work == null) {
                work = new Pixmap(FRAME_W, FRAME_H, Pixmap.Format.RGBA8888);
                work.setBlending(Pixmap.Blending.None);
            }
            Pixmap frame = new Pixmap(Gdx.files.internal(framePath(slide, f + 1)));
            work.drawPixmap(frame, 0, 0, frame.getWidth(), frame.getHeight(), 0, 0, FRAME_W, FRAME_H);
            frame.dispose();
            if (tex == null) {
                tex = new Texture(work);
                tex.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
            } else {
                tex.draw(work, 0, 0);
            }
        } catch (Exception e) {
            Gdx.app.error("Tutorial", "Could not load frame " + (f + 1) + " of " + DIRS[slide] + ": " + e);
        }
    }

    /** Clicks and keys while the tutorial is open. (ESC is handled by the game screen.) */
    public void handleInput(float mx, float my, boolean clicked) {
        if (Gdx.input.isKeyJustPressed(Input.Keys.LEFT) && slide > 0) goTo(slide - 1);
        if (Gdx.input.isKeyJustPressed(Input.Keys.RIGHT) && slide < DIRS.length - 1) goTo(slide + 1);
        if (!clicked) return;

        if (Math.hypot(mx - ARROW_L_X, my - ARROW_Y) <= ARROW_R && slide > 0) goTo(slide - 1);
        else if (Math.hypot(mx - ARROW_R_X, my - ARROW_Y) <= ARROW_R && slide < DIRS.length - 1) goTo(slide + 1);
        else if (Math.hypot(mx - CLOSE_X, my - CLOSE_Y) <= CLOSE_R + 6f) close();
        else if (mx < PANEL_X || mx > PANEL_X + PANEL_W || my < PANEL_Y || my > PANEL_Y + PANEL_H) close();   // outside the panel
    }

    /** (SpriteBatch.end() switches blending off, so it is switched on again before every shape.) */
    private void blend() {
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
    }

    private boolean overClickable(float mx, float my) {
        return (Math.hypot(mx - ARROW_L_X, my - ARROW_Y) <= ARROW_R && slide > 0)
            || (Math.hypot(mx - ARROW_R_X, my - ARROW_Y) <= ARROW_R && slide < DIRS.length - 1)
            || Math.hypot(mx - CLOSE_X, my - CLOSE_Y) <= CLOSE_R + 6f;
    }

    /** Draws the pop-up over a (dimmed) picture of the game. */
    public void render(Main game, Matrix4 proj, float mx, float my) {
        Gdx.graphics.setSystemCursor(overClickable(mx, my) ? Cursor.SystemCursor.Hand : Cursor.SystemCursor.Arrow);
        ScreenUtils.clear(0.02f, 0.02f, 0.03f, 1f);
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(proj);
        game.batch.setProjectionMatrix(proj);

        // the game behind (the picture taken a moment ago)
        if (snap != null) {
            game.batch.begin();
            game.batch.setColor(Color.WHITE);
            game.batch.draw(snap, 0, 0, Main.WORLD_WIDTH, Main.WORLD_HEIGHT);
            game.batch.end();
        }

        // dim the game (no box: the slide floats over the game)
        blend();
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.setColor(0f, 0f, 0f, 0.62f);
        shapes.rect(0, 0, Main.WORLD_WIDTH, Main.WORLD_HEIGHT);
        shapes.setColor(0f, 0f, 0f, 1f);
        shapes.rect(VID_X, VID_Y, VID_W, VID_H);
        shapes.end();

        // the video
        game.batch.begin();
        game.batch.setColor(Color.WHITE);
        if (tex != null && shownFrame >= 0) game.batch.draw(tex, VID_X, VID_Y, VID_W, VID_H);
        game.batch.end();

        // the arrows, the close button and the dots
        boolean canPrev = slide > 0, canNext = slide < DIRS.length - 1;
        boolean hoverL = canPrev && Math.hypot(mx - ARROW_L_X, my - ARROW_Y) <= ARROW_R;
        boolean hoverR = canNext && Math.hypot(mx - ARROW_R_X, my - ARROW_Y) <= ARROW_R;
        boolean hoverX = Math.hypot(mx - CLOSE_X, my - CLOSE_Y) <= CLOSE_R + 6f;
        float arrow = 12f;   // size of the "<" and ">"

        blend();
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        // "<" and ">" are just triangles (no circle behind them)
        float aL = canPrev ? (hoverL ? 1f : 0.7f) : 0.2f;
        shapes.setColor(1f, 1f, 1f, aL);
        shapes.triangle(ARROW_L_X + arrow * 0.6f, ARROW_Y + arrow, ARROW_L_X + arrow * 0.6f, ARROW_Y - arrow,
            ARROW_L_X - arrow, ARROW_Y);
        float aR = canNext ? (hoverR ? 1f : 0.7f) : 0.2f;
        shapes.setColor(1f, 1f, 1f, aR);
        shapes.triangle(ARROW_R_X - arrow * 0.6f, ARROW_Y + arrow, ARROW_R_X - arrow * 0.6f, ARROW_Y - arrow,
            ARROW_R_X + arrow, ARROW_Y);
        float dotsW = (DIRS.length - 1) * 16f;
        for (int i = 0; i < DIRS.length; i++) {
            float dx = 640f - dotsW / 2f + i * 16f;
            if (i == slide) {
                shapes.setColor(1f, 0.82f, 0.25f, 1f);
                shapes.circle(dx, 158f, 4.5f, 16);
            } else {
                shapes.setColor(1f, 1f, 1f, 0.35f);
                shapes.circle(dx, 158f, 3f, 16);
            }
        }
        shapes.end();

        blend();
        shapes.begin(ShapeRenderer.ShapeType.Line);
        shapes.setColor(1f, 1f, 1f, 0.35f);
        shapes.rect(VID_X, VID_Y, VID_W, VID_H);   // the video's border
        shapes.setColor(1f, 1f, 1f, hoverX ? 1f : 0.7f);   // the X (just two lines)
        shapes.line(CLOSE_X - 6f, CLOSE_Y - 6f, CLOSE_X + 6f, CLOSE_Y + 6f);
        shapes.line(CLOSE_X - 6f, CLOSE_Y + 6f, CLOSE_X + 6f, CLOSE_Y - 6f);
        shapes.end();

        // the texts (the y of a text is its top edge)
        game.batch.begin();
        game.font.getData().setScale(1.4f);
        game.font.setColor(1f, 1f, 1f, 1f);
        layout.setText(game.font, TITLES[slide]);
        game.font.draw(game.batch, TITLES[slide], 640f - layout.width / 2f, PANEL_Y + PANEL_H - 14f);

        game.font.getData().setScale(0.95f);
        game.font.setColor(0.6f, 0.6f, 0.65f, 1f);
        game.font.draw(game.batch, (slide + 1) + " / " + DIRS.length, PANEL_X + 16f, PANEL_Y + PANEL_H - 16f);
        game.font.draw(game.batch, "ESC = close", PANEL_X + PANEL_W - 90f, PANEL_Y + 22f);

        game.font.getData().setScale(1.1f);
        game.font.setColor(0.92f, 0.92f, 0.92f, 1f);
        game.font.draw(game.batch, NOTES[slide], VID_X, VID_Y - 10f, VID_W, Align.center, true);
        game.batch.end();

        game.font.getData().setScale(1f);
        game.font.setColor(Color.WHITE);
    }

    public void dispose() {
        shapes.dispose();
        freeSnap();
        if (tex != null) tex.dispose();
        if (work != null) work.dispose();
    }
}
