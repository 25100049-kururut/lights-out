package io.github.lights_out;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.Array;

/**
 * Task 8: survive in the pitch black storage room.
 *
 * Faces fade in out of the dark, sometimes two or three at the same time. Click a face to make it go away
 * (more will come back later). A face that is not clicked in time reaches you: that is the jumpscare, with the
 * full picture (head_1.jpeg, head_2.jpeg, head_3.jpeg). After SURVIVE_TIME seconds the faces are gone and you made it.
 *
 * A face gets bigger and shakes more the closer it gets to its time limit.
 */
public class HeadsMinigame {
    // Rules
    public static final float SURVIVE_TIME = 60f;      // how long you have to survive (seconds)
    private static final float FAST_AFTER = 45f;       // from here the faces come faster and wait less
    private static final float CLICK_TIME = 5f;        // seconds you have to click a face (until FAST_AFTER)
    private static final float CLICK_TIME_FAST = 3f;   // ... and after FAST_AFTER
    private static final int MAX_HEADS = 3;            // never more than this many faces at once

    // When faces come
    private static final float FIRST_DELAY = 4.5f;     // quiet dark before the first face
    private static final float GAP_MIN = 2.4f, GAP_MAX = 4.0f;            // seconds between waves
    private static final float GAP_MIN_FAST = 1.3f, GAP_MAX_FAST = 2.4f;  // ... after FAST_AFTER
    private static final float DOUBLE_CHANCE = 0.30f;  // chance that a wave brings two faces together
    private static final float TRIPLE_CHANCE = 0.08f;  // ... or three

    // Looks
    private static final float HEAD_H = 300f;          // height of a face when it appears (world units)
    private static final float GROW = 0.55f;           // how much bigger it gets by the end of its time (0.55 = 55%)
    private static final float FADE_IN = 0.45f;        // seconds a face takes to fade in
    private static final float END_FADE = 2.0f;        // seconds the darkness takes to lift when you made it

    private static final String[] CUT_FILES = {"head_cut_1.png", "head_cut_2.png", "head_cut_3.png"};
    private static final String[] SCARE_FILES = {"head_1.jpeg", "head_2.jpeg", "head_3.jpeg"};
    /** For the jumpscare: which part of each tall picture stays in the middle of the screen (0 = top, 1 = bottom). */
    public static final float[] SCARE_FOCUS = {0.50f, 0.55f, 0.45f};

    private enum Phase { PLAY, ENDING, LOST }

    private static class Head {
        int type;
        float x, y;          // center
        float rot;           // tilt in degrees
        float age = 0f;      // seconds since it appeared
        float limit;         // seconds until it reaches you
        float dying = -1f;   // -1 = alive, 0 to 1 = going away (after a click)
        float seed;
    }

    private final Texture pixel;
    private final Texture[] cut = new Texture[CUT_FILES.length];
    private final Texture[] scare = new Texture[SCARE_FILES.length];   // the big pictures, loaded when the dark starts
    private final Array<Head> heads = new Array<>();

    private boolean active = false;
    private Phase phase = Phase.PLAY;
    private float elapsed = 0f;
    private float spawnTimer = 0f;
    private float darkAlpha = 1f;
    private float endT = 0f;
    private float time = 0f;

    private int spawnsPending = 0;
    private int banishedPending = 0;
    private int scareType = -1;
    private boolean finishedEvent = false;

    public HeadsMinigame() {
        Pixmap pm = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        pm.setColor(Color.WHITE);
        pm.fill();
        pixel = new Texture(pm);
        pm.dispose();

        for (int i = 0; i < cut.length; i++) {
            cut[i] = new Texture(Gdx.files.internal(CUT_FILES[i]), true);
            cut[i].setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);
        }
    }

    /** The lights are gone: the dark starts. */
    public void start() {
        for (int i = 0; i < scare.length; i++) {
            if (scare[i] == null) {   // (done now, while the screen is black, so nothing freezes later)
                scare[i] = new Texture(Gdx.files.internal(SCARE_FILES[i]));
                scare[i].setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
            }
        }
        heads.clear();
        active = true;
        phase = Phase.PLAY;
        elapsed = 0f;
        spawnTimer = FIRST_DELAY;
        darkAlpha = 1f;
        endT = 0f;
        spawnsPending = 0;
        banishedPending = 0;
        scareType = -1;
        finishedEvent = false;
    }

    /** Stops the dark (the pictures stay loaded: the jumpscare may still need them). */
    public void stop() {
        active = false;
        heads.clear();
    }

    public boolean isActive() { return active; }
    public boolean isFast() { return elapsed >= FAST_AFTER; }
    public float getElapsed() { return elapsed; }
    public Texture getScareTexture(int type) { return scare[type]; }

    /** Faces that appeared since the last time this was asked (for the sound). */
    public int takeSpawns() {
        int n = spawnsPending;
        spawnsPending = 0;
        return n;
    }

    /** Faces the player clicked away since the last time this was asked (for the sound). */
    public int takeBanished() {
        int n = banishedPending;
        banishedPending = 0;
        return n;
    }

    /** The type (0 to 2) of the face that reached you, or -1. True once: this is the jumpscare. */
    public int takeScare() {
        int t = scareType;
        scareType = -1;
        return t;
    }

    /** True once, when the time is over and you survived. */
    public boolean takeFinished() {
        boolean f = finishedEvent;
        finishedEvent = false;
        return f;
    }

    // ---- faces ----

    private float scaleOf(Head h) {
        float p = MathUtils.clamp(h.age / h.limit, 0f, 1f);
        return 0.8f + GROW * p * p;
    }

    private float heightOf(Head h) { return HEAD_H * scaleOf(h); }

    private float widthOf(Head h) {
        Texture t = cut[h.type];
        return heightOf(h) * t.getWidth() / (float) t.getHeight();
    }

    private boolean overHead(Head h, float mx, float my) {
        if (h.dying >= 0f) return false;
        float rx = widthOf(h) * 0.5f * 1.05f, ry = heightOf(h) * 0.5f * 1.05f;
        float dx = (mx - h.x) / rx, dy = (my - h.y) / ry;
        return dx * dx + dy * dy <= 1f;
    }

    /** The face on top (the one that came last) under the mouse. */
    private Head headAt(float mx, float my) {
        for (int i = heads.size - 1; i >= 0; i--) {
            if (overHead(heads.get(i), mx, my)) return heads.get(i);
        }
        return null;
    }

    public boolean isOverHead(float mx, float my) {
        return active && phase == Phase.PLAY && headAt(mx, my) != null;
    }

    private int aliveCount() {
        int n = 0;
        for (Head h : heads) if (h.dying < 0f) n++;
        return n;
    }

    private void spawnOne() {
        // a picture that is not on screen yet, if there is one
        int type = MathUtils.random(cut.length - 1);
        for (int tries = 0; tries < 6; tries++) {
            boolean used = false;
            for (Head h : heads) if (h.dying < 0f && h.type == type) used = true;
            if (!used) break;
            type = MathUtils.random(cut.length - 1);
        }

        Head h = new Head();
        h.type = type;
        h.limit = isFast() ? CLICK_TIME_FAST : CLICK_TIME;
        h.rot = MathUtils.random(-9f, 9f);
        h.seed = MathUtils.random(100f);
        // a spot that is not on top of another face
        for (int tries = 0; tries < 14; tries++) {
            h.x = MathUtils.random(190f, Main.WORLD_WIDTH - 190f);
            h.y = MathUtils.random(200f, Main.WORLD_HEIGHT - 200f);
            boolean free = true;
            for (Head o : heads) {
                if (o.dying < 0f && Math.abs(o.x - h.x) < 230f && Math.abs(o.y - h.y) < 210f) free = false;
            }
            if (free) break;
        }
        heads.add(h);
        spawnsPending++;
    }

    private void spawnWave() {
        float r = MathUtils.random();
        int count = r < TRIPLE_CHANCE ? 3 : (r < TRIPLE_CHANCE + DOUBLE_CHANCE ? 2 : 1);
        for (int i = 0; i < count && aliveCount() < MAX_HEADS; i++) spawnOne();
    }

    public void update(float delta, float mx, float my, boolean clicked) {
        if (!active) return;
        time += delta;

        if (phase == Phase.PLAY) {
            elapsed += delta;

            // a click on a face: it goes away
            if (clicked) {
                Head hit = headAt(mx, my);
                if (hit != null) {
                    hit.dying = 0f;
                    banishedPending++;
                }
            }

            // the faces get closer; one that is not clicked in time reaches you
            for (Head h : heads) {
                if (h.dying >= 0f) continue;
                h.age += delta;
                if (h.age >= h.limit) {
                    scareType = h.type;
                    phase = Phase.LOST;
                    return;
                }
            }

            // new faces
            spawnTimer -= delta;
            if (spawnTimer <= 0f) {
                spawnWave();
                spawnTimer = isFast() ? MathUtils.random(GAP_MIN_FAST, GAP_MAX_FAST) : MathUtils.random(GAP_MIN, GAP_MAX);
            }

            // you survived
            if (elapsed >= SURVIVE_TIME) {
                phase = Phase.ENDING;
                endT = 0f;
                for (Head h : heads) if (h.dying < 0f) h.dying = 0f;
                finishedEvent = true;
            }
        } else if (phase == Phase.ENDING) {
            endT += delta;
            darkAlpha = 1f - MathUtils.clamp(endT / END_FADE, 0f, 1f);
            if (endT >= END_FADE) {
                active = false;
                heads.clear();
                return;
            }
        }

        // faces that were clicked fade away and are removed
        for (int i = heads.size - 1; i >= 0; i--) {
            Head h = heads.get(i);
            if (h.dying >= 0f) {
                h.dying += delta * 4f;
                if (h.dying >= 1f) heads.removeIndex(i);
            }
        }
    }

    public void render(SpriteBatch batch) {
        if (!active) return;
        batch.begin();

        // pitch black (it hides the room)
        batch.setColor(0f, 0f, 0f, darkAlpha);
        batch.draw(pixel, 0, 0, Main.WORLD_WIDTH, Main.WORLD_HEIGHT);

        for (Head h : heads) {
            float p = MathUtils.clamp(h.age / h.limit, 0f, 1f);
            float urgency = MathUtils.clamp((p - 0.5f) / 0.5f, 0f, 1f);   // 0 for the first half of its time, 1 at the end

            float w = widthOf(h), hh = heightOf(h);
            float alpha = MathUtils.clamp(h.age / FADE_IN, 0f, 1f);
            alpha *= 0.9f + 0.1f * MathUtils.sin(time * 31f + h.seed);   // a slight flicker
            float shrink = 1f;
            if (h.dying >= 0f) {
                alpha *= 1f - h.dying;
                shrink = 1f - 0.3f * h.dying;
            }

            // it shakes more and more as it gets close
            float jitter = urgency * urgency * 9f;
            float x = h.x + MathUtils.random(-jitter, jitter);
            float y = h.y + MathUtils.random(-jitter, jitter);

            batch.setColor(1f, 1f - 0.3f * urgency, 1f - 0.3f * urgency, MathUtils.clamp(alpha, 0f, 1f));
            Texture t = cut[h.type];
            batch.draw(t, x - w * shrink / 2f, y - hh * shrink / 2f, w * shrink / 2f, hh * shrink / 2f,
                w * shrink, hh * shrink, 1f, 1f, h.rot, 0, 0, t.getWidth(), t.getHeight(), false, false);
        }

        batch.setColor(Color.WHITE);
        batch.end();
    }

    public void dispose() {
        pixel.dispose();
        for (Texture t : cut) if (t != null) t.dispose();
        for (Texture t : scare) if (t != null) t.dispose();
    }
}
