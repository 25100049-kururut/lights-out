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
 * (more will come back later). You have CLICK_TIME seconds for each face. A face that is not clicked in time
 * reaches you: that is the jumpscare, with the full picture (head_1.jpeg, head_2.jpeg, head_3.jpeg).
 * After SURVIVE_TIME seconds the faces are gone and you made it.
 *
 * - The background is pure black. The faces are the ones that glitch (colour split, sliced pieces, blocks, flicker).
 * - The faces are dark. After BLINK_AFTER seconds on screen a face starts to blink red.
 * - Some faces are smaller, as if they were far away (and harder to click).
 * - From RAMP_START seconds the faces slowly come faster and get bigger.
 * - From INTENSE_AFTER seconds it gets intense: they come even faster, shake and jolt rapidly, and glitch much more.
 */
public class HeadsMinigame {
    // Rules
    public static final float SURVIVE_TIME = 60f;      // how long you have to survive (seconds)
    private static final float RAMP_START = 15f;       // from here the faces slowly come faster and get bigger
    private static final float INTENSE_AFTER = 25f;    // from here it is intense: very fast, shaking, glitching
    private static final float CLICK_TIME = 3f;        // seconds you have to click a face
    private static final int MAX_HEADS = 3;            // never more than this many faces at once

    // When faces come
    private static final float FIRST_DELAY = 3.0f;     // quiet dark before the first face
    private static final float GAP_MIN = 1.6f, GAP_MAX = 2.8f;                    // seconds between waves at the start
    private static final float GAP_MIN_RAMP = 0.9f, GAP_MAX_RAMP = 1.5f;          // ... when the ramp has finished (at INTENSE_AFTER)
    private static final float GAP_MIN_INTENSE = 0.55f, GAP_MAX_INTENSE = 1.0f;    // ... in the intense part
    private static final float DOUBLE_CHANCE = 0.30f;  // chance that a wave brings two faces together (it grows with the ramp)
    private static final float TRIPLE_CHANCE = 0.08f;  // ... or three

    // Looks of the faces
    private static final float HEAD_H = 300f;          // height of a face when it appears (world units)
    private static final float GROW = 0.55f;           // how much bigger it gets by the end of its time (0.55 = 55%)
    private static final float RAMP_BIGGER = 0.28f;    // by INTENSE_AFTER the new faces are this much bigger (0.28 = 28%)
    private static final float INTENSE_BIGGER = 0.12f; // ... and this much more in the intense part
    private static final float FADE_IN = 0.25f;        // seconds a face takes to fade in
    private static final float END_FADE = 2.0f;        // seconds the darkness takes to lift when you made it
    private static final float DARK_TINT = 0.42f;      // how dark a face is (1 = the picture as it is, 0 = black)
    private static final float BLINK_AFTER = 2f;       // seconds after it appeared, then the face blinks red
    private static final float BLINK_HZ = 5f;          // red blinks per second
    private static final float FAR_CHANCE = 0.35f;     // chance that a face is small and far away
    private static final float FAR_MIN = 0.42f, FAR_MAX = 0.62f;   // the size of a far face (1 = normal)

    // Shaking and jolting
    private static final float RAMP_JITTER = 2.5f;     // how far a face shakes at the end of the ramp (it grows slowly)
    private static final float INTENSE_JITTER = 5f;    // how far a face shakes all the time in the intense part (world units)
    private static final float INTENSE_TILT = 3.5f;    // how many degrees it twitches
    private static final float JOLT_CHANCE = 0.16f;    // chance per frame of a sudden big jolt (intense part)
    private static final float JOLT = 13f;             // how big that jolt is

    // The glitch of the faces
    private static final float GLITCH_BASE = 0.10f;    // chance per frame that a face glitches (more when it is close, and later in the game)
    private static final int STRIPS = 14;              // a glitching face is cut into this many horizontal pieces

    private static final String[] CUT_FILES = {"head_cut_1.png", "head_cut_2.png", "head_cut_3.png"};
    private static final String[] SCARE_FILES = {"head_1.jpeg", "head_2.jpeg", "head_3.jpeg"};
    /** For the jumpscare: which part of each tall picture stays in the middle of the screen (0 = top, 1 = bottom). */
    public static final float[] SCARE_FOCUS = {0.42f, 0.55f, 0.57f};

    private enum Phase { PLAY, ENDING, LOST }

    private static class Head {
        int type;
        float x, y;          // center
        float rot;           // tilt in degrees
        float size = 1f;     // 1 = normal, smaller = far away
        float boost = 1f;    // bigger when it was born late in the game
        float age = 0f;      // seconds since it appeared
        float limit;         // seconds until it reaches you
        float dying = -1f;   // -1 = alive, 0 to 1 = going away (after a click)
        float seed;
    }

    private final Texture pixel;
    private final Texture[] cut = new Texture[CUT_FILES.length];
    private final Texture[] scare = new Texture[SCARE_FILES.length];   // the big pictures, loaded when the dark starts
    private final Array<Head> heads = new Array<>();
    private final float[] stripShift = new float[STRIPS];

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

    /** True in the intense part (from INTENSE_AFTER seconds). */
    public boolean isFast() { return elapsed >= INTENSE_AFTER; }

    /** 0 before RAMP_START, then slowly up to 1 at INTENSE_AFTER. */
    private float ramp() {
        return MathUtils.clamp((elapsed - RAMP_START) / (INTENSE_AFTER - RAMP_START), 0f, 1f);
    }

    public float getElapsed() { return elapsed; }

    /** How intense it is: 0 before the ramp, up to 0.4 when the intense part starts, then up to 1 at the end of the minute. */
    public float getIntensity() {
        if (elapsed < INTENSE_AFTER) return 0.4f * ramp();
        return 0.4f + 0.6f * MathUtils.clamp((elapsed - INTENSE_AFTER) / (SURVIVE_TIME - INTENSE_AFTER), 0f, 1f);
    }

    /** 0 until the intense part starts, then slowly up to 1 at the end of the minute. */
    public float getCrazy() {
        return MathUtils.clamp((elapsed - INTENSE_AFTER) / (SURVIVE_TIME - INTENSE_AFTER), 0f, 1f);
    }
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
        return (0.8f + GROW * p * p) * h.size * h.boost;   // far faces are smaller, late faces are bigger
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
        h.limit = CLICK_TIME;
        h.rot = MathUtils.random(-9f, 9f);
        h.seed = MathUtils.random(100f);
        h.size = MathUtils.random() < FAR_CHANCE ? MathUtils.random(FAR_MIN, FAR_MAX) : 1f;   // sometimes small, like far away
        h.boost = 1f + RAMP_BIGGER * ramp() + (isFast() ? INTENSE_BIGGER : 0f);              // bigger and bigger later in the game
        // a spot that is not on top of another face (bigger faces need more room)
        float room = 0.8f + 0.2f * h.boost;
        for (int tries = 0; tries < 14; tries++) {
            h.x = MathUtils.random(190f * room, Main.WORLD_WIDTH - 190f * room);
            h.y = MathUtils.random(200f * room, Main.WORLD_HEIGHT - 200f * room);
            boolean free = true;
            for (Head o : heads) {
                if (o.dying < 0f && Math.abs(o.x - h.x) < 230f * room && Math.abs(o.y - h.y) < 210f * room) free = false;
            }
            if (free) break;
        }
        heads.add(h);
        spawnsPending++;
    }

    private void spawnWave() {
        float ramp = ramp();
        float dbl = DOUBLE_CHANCE + 0.15f * ramp + (isFast() ? 0.10f : 0f);   // more and more double and triple waves
        float tri = TRIPLE_CHANCE + 0.07f * ramp + (isFast() ? 0.05f : 0f);
        float r = MathUtils.random();
        int count = r < tri ? 3 : (r < tri + dbl ? 2 : 1);
        for (int i = 0; i < count && aliveCount() < MAX_HEADS; i++) spawnOne();
    }

    /** Seconds until the next wave: slowly shorter from RAMP_START, much shorter from INTENSE_AFTER. */
    private float nextGap() {
        if (isFast()) return MathUtils.random(GAP_MIN_INTENSE, GAP_MAX_INTENSE);
        float ramp = ramp();
        float lo = MathUtils.lerp(GAP_MIN, GAP_MIN_RAMP, ramp);
        float hi = MathUtils.lerp(GAP_MAX, GAP_MAX_RAMP, ramp);
        return MathUtils.random(lo, hi);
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
                spawnTimer = nextGap();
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

        // pure black (it hides the room)
        batch.setColor(0f, 0f, 0f, darkAlpha);
        batch.draw(pixel, 0, 0, Main.WORLD_WIDTH, Main.WORLD_HEIGHT);

        // far faces first, then the near ones on top of them
        for (int pass = 0; pass < 2; pass++) {
            for (Head h : heads) {
                if ((h.size < 1f) == (pass == 0)) drawHead(batch, h);
            }
        }

        batch.setColor(Color.WHITE);
        batch.end();
    }

    /**
     * One face: dark, blinking red after a while, shaking when it is close, and glitching.
     * A glitch frame has a red and a cyan copy pushed apart, the face cut into pieces that slide sideways,
     * bright blocks on top, and now and then the face flickers away for a moment.
     */
    private void drawHead(SpriteBatch batch, Head h) {
        float p = MathUtils.clamp(h.age / h.limit, 0f, 1f);
        float urgency = MathUtils.clamp((p - 0.5f) / 0.5f, 0f, 1f);   // 0 for the first half of its time, 1 at the end
        float ramp = ramp();
        boolean intense = isFast();

        float w = widthOf(h), hh = heightOf(h);
        float alpha = MathUtils.clamp(h.age / FADE_IN, 0f, 1f);
        alpha *= 0.92f + 0.08f * MathUtils.sin(time * 31f + h.seed);   // a slight flicker
        float shrink = 1f;
        if (h.dying >= 0f) {
            alpha *= 1f - h.dying;
            shrink = 1f - 0.3f * h.dying;
        }
        alpha = MathUtils.clamp(alpha, 0f, 1f);

        // it shakes more and more as it gets close, and more from the ramp on. In the intense part it shakes and jolts all the time.
        float jitter = urgency * urgency * 9f + RAMP_JITTER * ramp;
        float rot = h.rot;
        if (intense) {
            jitter = Math.max(jitter, INTENSE_JITTER) + urgency * 5f;
            rot += MathUtils.random(-INTENSE_TILT, INTENSE_TILT);
            if (MathUtils.random() < JOLT_CHANCE) jitter += JOLT;   // a sudden jolt
        }
        jitter *= 0.6f + 0.4f * h.size;   // a far face moves a little less
        float x = h.x + MathUtils.random(-jitter, jitter);
        float y = h.y + MathUtils.random(-jitter, jitter);
        float fw = w * shrink, fh = hh * shrink;

        // the colour: dark, and red blinks once the face has been there for BLINK_AFTER seconds
        float dark = DARK_TINT * (h.size < 1f ? 0.8f : 1f);   // far faces are a bit darker
        float r = dark, g = dark * 0.92f, b = dark * 0.92f;
        if (h.dying < 0f && h.age >= BLINK_AFTER) {
            boolean on = ((int) ((h.age - BLINK_AFTER) * BLINK_HZ * 2f)) % 2 == 0;
            if (MathUtils.random() < 0.06f) on = !on;   // not perfectly regular, like a bad light bulb
            if (on) { r = 1f; g = 0.1f; b = 0.1f; }
        }

        Texture t = cut[h.type];

        // does the face glitch in this frame? It happens more when it is close, and more and more later in the game.
        float chance = GLITCH_BASE + 0.35f * urgency + 0.25f * ramp + (intense ? 0.30f : 0f);
        if (MathUtils.random() >= Math.min(0.95f, chance)) {
            batch.setColor(r, g, b, alpha);
            drawStrips(batch, t, x, y, fw, fh, rot, false);
            return;
        }

        float power = 1f + ramp + (intense ? 1f : 0f);   // 1 at the start, 2 at the end of the ramp, 3 in the intense part

        // 1. a red copy and a cyan copy, pushed apart
        float split = MathUtils.random(3f, 8f) * power;
        batch.setColor(1f, 0.1f, 0.1f, 0.55f * alpha);
        drawStrips(batch, t, x - split, y + MathUtils.random(-2f, 2f), fw, fh, rot, false);
        batch.setColor(0.1f, 1f, 1f, 0.55f * alpha);
        drawStrips(batch, t, x + split, y + MathUtils.random(-2f, 2f), fw, fh, rot, false);

        // 2. the face itself, cut into pieces: some of them slide sideways (it sometimes flickers away for a moment)
        if (MathUtils.random() >= 0.08f * power) {
            java.util.Arrays.fill(stripShift, 0f);
            int moved = MathUtils.random(1, 2 + (int) power);
            for (int i = 0; i < moved; i++) {
                int s = MathUtils.random(STRIPS - 1);
                stripShift[s] = MathUtils.random(-1f, 1f) * MathUtils.random(10f, 28f) * power * (fw / 220f);
            }
            batch.setColor(r, g, b, alpha);
            drawStrips(batch, t, x, y, fw, fh, rot, true);
        }

        // 3. bright blocks and lines on top of the face (the broken picture)
        int blocks = MathUtils.random(1, 2 + (int) power);
        for (int i = 0; i < blocks; i++) {
            int c = MathUtils.random(3);
            if (c == 0) batch.setColor(0.1f, 1f, 1f, MathUtils.random(0.5f, 0.9f) * alpha);
            else if (c == 1) batch.setColor(1f, 0.1f, 0.8f, MathUtils.random(0.5f, 0.9f) * alpha);
            else if (c == 2) batch.setColor(1f, 1f, 1f, MathUtils.random(0.4f, 0.8f) * alpha);
            else batch.setColor(1f, 0.05f, 0.05f, MathUtils.random(0.5f, 0.9f) * alpha);
            float bw = MathUtils.random(fw * 0.15f, fw * 0.6f);
            float bh = MathUtils.random(3f, 14f);
            batch.draw(pixel, x + MathUtils.random(-fw * 0.45f, fw * 0.45f) - bw / 2f,
                y + MathUtils.random(-fh * 0.45f, fh * 0.45f), bw, bh);
        }
        if (MathUtils.random() < 0.35f) {   // a thin bright line right through the face
            batch.setColor(1f, 1f, 1f, MathUtils.random(0.2f, 0.45f) * alpha);
            batch.draw(pixel, x - fw / 2f, y + MathUtils.random(-fh / 2f, fh / 2f), fw, MathUtils.random(1.5f, 3.5f));
        }
    }

    /**
     * Draws the face. cutUp = false: in one piece. cutUp = true: in STRIPS horizontal pieces, each one moved sideways
     * by stripShift[i] (all pieces turn together around the middle of the face, so the tilt stays right).
     */
    private void drawStrips(SpriteBatch batch, Texture t, float cx, float cy, float w, float h, float rot, boolean cutUp) {
        if (!cutUp) {
            batch.draw(t, cx - w / 2f, cy - h / 2f, w / 2f, h / 2f, w, h, 1f, 1f, rot,
                0, 0, t.getWidth(), t.getHeight(), false, false);
            return;
        }
        int srcH = t.getHeight() / STRIPS;
        float stripH = h / STRIPS;
        for (int i = 0; i < STRIPS; i++) {
            float sy = cy + h / 2f - (i + 1) * stripH;           // the bottom of this piece (piece 0 is the top of the face)
            float sx = cx - w / 2f + stripShift[i];
            int srcY = i * srcH;
            int thisH = (i == STRIPS - 1) ? t.getHeight() - srcY : srcH;   // the last piece takes the rest
            // the turning point is the middle of the whole face (relative to this piece)
            batch.draw(t, sx, sy, (cx - sx), (cy - sy), w, stripH + 1.2f, 1f, 1f, rot,
                0, srcY, t.getWidth(), thisH, false, false);
        }
    }

    public void dispose() {
        pixel.dispose();
        for (Texture t : cut) if (t != null) t.dispose();
        for (Texture t : scare) if (t != null) t.dispose();
    }
}
