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
 * - The faces are dark. After BLINK_AFTER seconds on screen a face starts to blink red.
 * - Some faces are smaller, as if they were far away (and harder to click).
 * - From FAST_AFTER seconds the faces come faster and they shake and jolt rapidly.
 * - The background is black with VHS white noise. The faces are drawn on top of it (with a dark halo), so they stay clear.
 */
public class HeadsMinigame {
    // Rules
    public static final float SURVIVE_TIME = 60f;      // how long you have to survive (seconds)
    private static final float FAST_AFTER = 25f;       // from here the faces come faster and shake rapidly
    private static final float CLICK_TIME = 3f;        // seconds you have to click a face (until FAST_AFTER)
    private static final float CLICK_TIME_FAST = 3f;   // ... and after FAST_AFTER (make it smaller to be even harder)
    private static final int MAX_HEADS = 3;            // never more than this many faces at once

    // When faces come
    private static final float FIRST_DELAY = 4.5f;     // quiet dark before the first face
    private static final float GAP_MIN = 2.4f, GAP_MAX = 4.0f;            // seconds between waves
    private static final float GAP_MIN_FAST = 1.1f, GAP_MAX_FAST = 2.0f;  // ... after FAST_AFTER
    private static final float DOUBLE_CHANCE = 0.30f;  // chance that a wave brings two faces together
    private static final float TRIPLE_CHANCE = 0.08f;  // ... or three

    // Looks of the faces
    private static final float HEAD_H = 300f;          // height of a face when it appears (world units)
    private static final float GROW = 0.55f;           // how much bigger it gets by the end of its time (0.55 = 55%)
    private static final float FADE_IN = 0.45f;        // seconds a face takes to fade in
    private static final float END_FADE = 2.0f;        // seconds the darkness takes to lift when you made it
    private static final float DARK_TINT = 0.42f;      // how dark a face is (1 = the picture as it is, 0 = black)
    private static final float BLINK_AFTER = 2f;       // seconds after it appeared, then the face blinks red
    private static final float BLINK_HZ = 5f;          // red blinks per second
    private static final float FAR_CHANCE = 0.35f;     // chance that a face is small and far away
    private static final float FAR_MIN = 0.42f, FAR_MAX = 0.62f;   // the size of a far face (1 = normal)

    // Shaking and jolting (from FAST_AFTER)
    private static final float FAST_JITTER = 5f;       // how far a face shakes all the time (world units)
    private static final float FAST_TILT = 3.5f;       // how many degrees it twitches
    private static final float JOLT_CHANCE = 0.16f;    // chance per frame of a sudden big jolt
    private static final float JOLT = 13f;             // how big that jolt is

    // The VHS noise in the background
    private static final int NOISE_FRAMES = 8;         // different noise pictures, shown in random order
    private static final int NOISE_W = 160, NOISE_H = 90;
    private static final float NOISE_ALPHA = 0.20f;    // how strong the white noise is (0 to 1)
    private static final float BAND_H = 80f;           // height of the bright "tracking" band that rolls down the screen
    private static final float BAND_SPEED = 70f;       // how fast it rolls (world units per second)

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
        float age = 0f;      // seconds since it appeared
        float limit;         // seconds until it reaches you
        float dying = -1f;   // -1 = alive, 0 to 1 = going away (after a click)
        float seed;
    }

    private final Texture pixel;
    private final Texture halo;       // a soft black glow behind every face (it keeps the noise away from the face)
    private final Texture scanlines;  // faint horizontal VHS lines
    private final Texture[] noise = new Texture[NOISE_FRAMES];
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

        // the soft black glow
        int hs = 128;
        Pixmap hp = new Pixmap(hs, hs, Pixmap.Format.RGBA8888);
        float c = hs / 2f;
        for (int y = 0; y < hs; y++) {
            for (int x = 0; x < hs; x++) {
                float d = Math.min(1f, (float) Math.sqrt((x - c) * (x - c) + (y - c) * (y - c)) / c);
                hp.setColor(0f, 0f, 0f, (float) Math.pow(1f - d, 1.2));
                hp.drawPixel(x, y);
            }
        }
        halo = new Texture(hp);
        halo.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        hp.dispose();

        // the faint lines: one white line in every 4
        Pixmap sp = new Pixmap(1, 4, Pixmap.Format.RGBA8888);
        sp.setColor(1f, 1f, 1f, 0.07f);
        sp.drawPixel(0, 0);
        scanlines = new Texture(sp);
        scanlines.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        scanlines.setWrap(Texture.TextureWrap.Repeat, Texture.TextureWrap.Repeat);
        sp.dispose();

        // the white noise: small pictures full of random grey dots, stretched over the screen (so the dots are big and blocky)
        for (int i = 0; i < NOISE_FRAMES; i++) {
            Pixmap np = new Pixmap(NOISE_W, NOISE_H, Pixmap.Format.RGBA8888);
            for (int y = 0; y < NOISE_H; y++) {
                for (int x = 0; x < NOISE_W; x++) {
                    float g = MathUtils.random();
                    np.setColor(g, g, g, 1f);
                    np.drawPixel(x, y);
                }
            }
            noise[i] = new Texture(np);
            noise[i].setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
            np.dispose();
        }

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
        return (0.8f + GROW * p * p) * h.size;   // a far face (size below 1) is smaller all the time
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
        h.size = MathUtils.random() < FAR_CHANCE ? MathUtils.random(FAR_MIN, FAR_MAX) : 1f;   // sometimes small, like far away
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

        // the VHS noise (the faces are drawn after it, so they stay clear)
        drawVhsNoise(batch);

        // far faces first, then the near ones on top of them
        for (int pass = 0; pass < 2; pass++) {
            for (Head h : heads) {
                if ((h.size < 1f) == (pass == 0)) drawHead(batch, h);
            }
        }

        batch.setColor(Color.WHITE);
        batch.end();
    }

    /** White noise like an old video tape: static, a bright band that rolls down, thin glitch lines, faint scan lines. */
    private void drawVhsNoise(SpriteBatch batch) {
        float W = Main.WORLD_WIDTH, H = Main.WORLD_HEIGHT;
        float strength = NOISE_ALPHA * darkAlpha;

        // 1. static: a random noise picture over the whole screen (flipped at random, so it never repeats)
        Texture n = noise[MathUtils.random(NOISE_FRAMES - 1)];
        batch.setColor(1f, 1f, 1f, strength * MathUtils.random(0.8f, 1.2f));
        batch.draw(n, 0, 0, W, H, 0, 0, n.getWidth(), n.getHeight(), MathUtils.randomBoolean(), MathUtils.randomBoolean());

        // 2. the tracking band: a stronger strip of noise that rolls down the screen again and again
        float bandY = H - ((time * BAND_SPEED) % (H + BAND_H));
        Texture n2 = noise[MathUtils.random(NOISE_FRAMES - 1)];
        int srcH = Math.max(2, (int) (n2.getHeight() * BAND_H / H * 2f));
        int srcY = MathUtils.random(n2.getHeight() - srcH);
        batch.setColor(1f, 1f, 1f, Math.min(1f, strength * 2.2f));
        batch.draw(n2, 0, bandY, W, BAND_H, 0, srcY, n2.getWidth(), srcH, false, false);
        batch.setColor(1f, 1f, 1f, 0.14f * darkAlpha);
        batch.draw(pixel, 0, bandY, W, 2f);

        // 3. now and then a thin bright glitch line
        if (MathUtils.random() < 0.07f) {
            batch.setColor(1f, 1f, 1f, MathUtils.random(0.08f, 0.2f) * darkAlpha);
            batch.draw(pixel, 0, MathUtils.random(H), W, MathUtils.random(2f, 5f));
        }

        // 4. faint horizontal scan lines
        batch.setColor(1f, 1f, 1f, darkAlpha);
        batch.draw(scanlines, 0, 0, W, H, 0, 0, 1, (int) H, false, false);
    }

    /** One face: its dark glow, then the face itself (dark, blinking red after a while, shaking when it is close or fast). */
    private void drawHead(SpriteBatch batch, Head h) {
        float p = MathUtils.clamp(h.age / h.limit, 0f, 1f);
        float urgency = MathUtils.clamp((p - 0.5f) / 0.5f, 0f, 1f);   // 0 for the first half of its time, 1 at the end

        float w = widthOf(h), hh = heightOf(h);
        float alpha = MathUtils.clamp(h.age / FADE_IN, 0f, 1f);
        alpha *= 0.92f + 0.08f * MathUtils.sin(time * 31f + h.seed);   // a slight flicker
        float shrink = 1f;
        if (h.dying >= 0f) {
            alpha *= 1f - h.dying;
            shrink = 1f - 0.3f * h.dying;
        }
        alpha = MathUtils.clamp(alpha, 0f, 1f);

        // it shakes more and more as it gets close. From FAST_AFTER it always shakes and jolts, fast.
        float jitter = urgency * urgency * 9f;
        float rot = h.rot;
        if (isFast()) {
            jitter = Math.max(jitter, FAST_JITTER) + urgency * 5f;
            rot += MathUtils.random(-FAST_TILT, FAST_TILT);
            if (MathUtils.random() < JOLT_CHANCE) jitter += JOLT;   // a sudden jolt
        }
        jitter *= 0.6f + 0.4f * h.size;   // a far face moves a little less
        float x = h.x + MathUtils.random(-jitter, jitter);
        float y = h.y + MathUtils.random(-jitter, jitter);

        // the dark glow behind the face: it pushes the noise away, so the face stays clear
        batch.setColor(1f, 1f, 1f, 0.85f * alpha);
        batch.draw(halo, x - w * shrink * 0.95f, y - hh * shrink * 0.8f, w * shrink * 1.9f, hh * shrink * 1.6f);

        // the colour: dark, and red blinks once the face has been there for BLINK_AFTER seconds
        float dark = DARK_TINT * (h.size < 1f ? 0.8f : 1f);   // far faces are a bit darker
        float r = dark, g = dark * 0.92f, b = dark * 0.92f;
        if (h.dying < 0f && h.age >= BLINK_AFTER) {
            boolean on = ((int) ((h.age - BLINK_AFTER) * BLINK_HZ * 2f)) % 2 == 0;
            if (MathUtils.random() < 0.06f) on = !on;   // not perfectly regular, like a bad light bulb
            if (on) { r = 1f; g = 0.1f; b = 0.1f; }
        }

        batch.setColor(r, g, b, alpha);
        Texture t = cut[h.type];
        batch.draw(t, x - w * shrink / 2f, y - hh * shrink / 2f, w * shrink / 2f, hh * shrink / 2f,
            w * shrink, hh * shrink, 1f, 1f, rot, 0, 0, t.getWidth(), t.getHeight(), false, false);
    }

    public void dispose() {
        pixel.dispose();
        halo.dispose();
        scanlines.dispose();
        for (Texture t : noise) if (t != null) t.dispose();
        for (Texture t : cut) if (t != null) t.dispose();
        for (Texture t : scare) if (t != null) t.dispose();
    }
}
