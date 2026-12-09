package io.github.lights_out;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.Array;

/** The "move the bucket and catch the water drops" minigame for stopping a leak. */
public class LeakMinigame {
    public static final int CATCHES_NEEDED = 10;   // drops to catch for one puddle

    // The whole screen is the play area: drops fall from the top edge (the roof) at random places,
    // the bucket can go anywhere, and a drop only counts as a mistake when it falls out of the bottom of the screen.
    private static final float SIDE_MARGIN = 50f;  // drops never start closer than this to the left and right edges
    private static final float[] DROP_HEIGHT = {64f, 60f, 52f, 48f, 40f, 36f, 34f, 30f}; // size of water_drop_1 ... 8

    // Bucket
    private static final float BUCKET_H = 190f;
    private static final float MOUTH_FROM_TOP = 0.43f; // how far down the picture the opening is
    private static final float MOUTH_HALF = 0.40f;     // half width of the catching area (share of bucket width)
    private static final float BODY_HALF = 0.46f;      // half width of the whole bucket

    // Difficulty
    private static final float BASE_SPEED = 280f;      // how fast the first drops fall
    private static final float SPEED_PER_CATCH = 14f;  // drops fall this much faster after every catch
    private static final float MAX_SPEED = 600f;       // no drop is faster than this
    private static final float FAST_CHANCE = 0.30f;    // share of the drops that are FAST ones...
    private static final float FAST_CHANCE_PER_CATCH = 0.02f;   // ... it grows after every catch
    private static final float FAST_CHANCE_MAX = 0.5f;
    private static final float FAST_MIN = 1.4f, FAST_MAX = 1.8f;   // a fast drop is this many times faster than a normal one
    private static final float START_SPAWN = 1.1f;     // seconds between drops at the start
    private static final float MIN_SPAWN = 0.65f;      // fastest rate of new drops
    private static final float SPAWN_FASTER = 0.04f;   // new drops come this much sooner after every catch

    private static final float FLASH_TIME = 0.4f;      // red flash after a miss
    private static final float FINISH_DELAY = 1.3f;    // pause after the last catch

    private static class Drop {
        Texture tex;
        float x, y, w, h, speed;   // y = the bottom of the drop
        boolean passed;
        boolean fast;
    }

    private static class Splash {
        float x, y, vx, vy, life;
    }

    private final Texture pixel;
    private final Texture bucket;
    private final Texture puddle;
    private final Texture glow;   // a soft light around the drops, so they can be seen against the dark room
    private final Texture whiteGlow;   // a big faint white light behind the whole game
    private final Texture[] drops = new Texture[8];
    private final GlyphLayout layout = new GlyphLayout();
    private final Array<Drop> falling = new Array<>();
    private final Array<Splash> splashes = new Array<>();

    private Leak target;
    private boolean active = false;
    private float glowShown = 0f;   // how much of the white glow and shade is showing (0 to 1): it fades in and out slowly
    private static final float GLOW_FADE_IN = 0.9f;    // seconds the glow takes to appear
    private static final float GLOW_FADE_OUT = 1.2f;   // seconds the glow takes to disappear
    private boolean finishing = false;
    private float finishTimer = 0f;

    private int caught = 0;
    private float spawnTimer = 0f;
    private float bucketX = Main.WORLD_WIDTH / 2f;
    private float bucketY = 200f;          // the bottom of the bucket picture
    private float prevBucketX = bucketX;
    private boolean snapBucket = true;     // the bucket starts right under the mouse
    private float tilt = 0f;
    private float flash = 0f;
    private float time = 0f;
    private int missesPending = 0;
    private int catchesPending = 0;   // drops that landed in the bucket (for the plink sound)
    private int spawnsPending = 0;    // drops that just started falling (for the drip sound)
    private boolean finishedEvent = false;

    public LeakMinigame() {
        Pixmap pm = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        pm.setColor(Color.WHITE);
        pm.fill();
        pixel = new Texture(pm);
        pm.dispose();

        bucket = Preload.texture("leak_bucket.png", true);
        bucket.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);
        glow = makeGlow();
        whiteGlow = makeGlow(1f, 1f, 1f);
        puddle = Preload.texture("water_puddle.png", true);
        puddle.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);
        for (int i = 0; i < drops.length; i++) {
            drops[i] = Preload.texture("water_drop_" + (i + 1) + ".png", true);
            drops[i].setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);
        }
    }

    /** A soft round light (pale blue). */
    private Texture makeGlow() {
        return makeGlow(0.65f, 0.82f, 1f);
    }

    private Texture makeGlow(float r, float g, float b) {
        int n = 32;
        Pixmap pm = new Pixmap(n, n, Pixmap.Format.RGBA8888);
        pm.setBlending(Pixmap.Blending.None);
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                float d = (float) Math.hypot(x - (n - 1) / 2f, y - (n - 1) / 2f) / (n / 2f);
                float a = MathUtils.clamp(1f - d, 0f, 1f);
                pm.setColor(r, g, b, a * a);
                pm.drawPixel(x, y);
            }
        }
        Texture t = new Texture(pm);
        t.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        pm.dispose();
        return t;
    }

    public void open(Leak leak) {
        target = leak;
        active = true;
        finishing = false;
        finishedEvent = false;
        caught = 0;
        spawnTimer = 0.8f;
        snapBucket = true;
        tilt = 0f;
        flash = 0f;
        missesPending = 0;
        catchesPending = 0;
        spawnsPending = 0;
        falling.clear();
        splashes.clear();
    }

    public void close() {
        active = false;
        finishing = false;
        target = null;
        falling.clear();
        splashes.clear();
    }

    public boolean isActive() { return active; }
    public Leak getTarget() { return target; }

    /** How many drops were missed since the last time this was asked. */
    public int takeMisses() {
        int m = missesPending;
        missesPending = 0;
        return m;
    }

    /** How many drops landed in the bucket since the last time this was asked. */
    public int takeCatches() {
        int c = catchesPending;
        catchesPending = 0;
        return c;
    }

    /** How many drops started to fall since the last time this was asked. */
    public int takeSpawns() {
        int s = spawnsPending;
        spawnsPending = 0;
        return s;
    }

    /** True once, when the last drop has been caught. */
    public boolean takeFinished() {
        boolean f = finishedEvent;
        finishedEvent = false;
        return f;
    }

    private float bucketWidth() {
        return BUCKET_H * bucket.getWidth() / bucket.getHeight();
    }

    private void spawn() {
        Drop d = new Drop();
        int idx = MathUtils.random(DROP_HEIGHT.length - 1);
        d.tex = drops[idx];
        d.h = DROP_HEIGHT[idx];
        d.w = d.h * d.tex.getWidth() / d.tex.getHeight();
        d.x = MathUtils.random(SIDE_MARGIN, Main.WORLD_WIDTH - SIDE_MARGIN);   // anywhere along the roof
        d.y = Main.WORLD_HEIGHT;                      // starts at the top edge of the screen
        float fastChance = Math.min(FAST_CHANCE_MAX, FAST_CHANCE + FAST_CHANCE_PER_CATCH * caught);
        d.fast = MathUtils.randomBoolean(fastChance);
        float mult = d.fast ? MathUtils.random(FAST_MIN, FAST_MAX) : MathUtils.random(0.9f, 1.2f);
        d.speed = Math.min(MAX_SPEED, (BASE_SPEED + SPEED_PER_CATCH * caught) * mult);   // later drops fall faster
        falling.add(d);
        spawnsPending++;
    }

    private void splash(float x, float y) {
        for (int i = 0; i < 7; i++) {
            Splash s = new Splash();
            s.x = x;
            s.y = y;
            s.vx = MathUtils.random(-130f, 130f);
            s.vy = MathUtils.random(110f, 260f);
            s.life = 0.45f;
            splashes.add(s);
        }
    }

    private void miss(float x, float y) {
        splash(x, y);
        missesPending++;
        flash = FLASH_TIME;
    }

    public void update(float delta, float mouseX, float mouseY) {
        // the glow glides in when the minigame opens and glides out after it closes
        float target = active ? 1f : 0f;
        float step = delta / (active ? GLOW_FADE_IN : GLOW_FADE_OUT);
        glowShown += MathUtils.clamp(target - glowShown, -step, step);
        if (!active) return;
        time += delta;
        if (flash > 0f) flash = Math.max(0f, flash - delta);

        // splash pieces
        for (int i = splashes.size - 1; i >= 0; i--) {
            Splash s = splashes.get(i);
            s.life -= delta;
            s.vy -= 900f * delta;
            s.x += s.vx * delta;
            s.y += s.vy * delta;
            if (s.life <= 0f) splashes.removeIndex(i);
        }

        if (finishing) {
            finishTimer -= delta;
            if (finishTimer <= 0f) close();
            return;
        }

        // the bucket follows the mouse, anywhere on the screen (the mouse is in the middle of the bucket)
        float bw = bucketWidth();
        float targetX = MathUtils.clamp(mouseX, bw / 2f, Main.WORLD_WIDTH - bw / 2f);
        float targetY = MathUtils.clamp(mouseY - BUCKET_H / 2f, 0f, Main.WORLD_HEIGHT - BUCKET_H);
        if (snapBucket) {
            bucketX = targetX;
            bucketY = targetY;
            prevBucketX = bucketX;
            snapBucket = false;
        }
        float prevBucketY = bucketY;
        bucketX += (targetX - bucketX) * Math.min(1f, 20f * delta);
        bucketY += (targetY - bucketY) * Math.min(1f, 20f * delta);
        if (delta > 0f) {
            float vx = (bucketX - prevBucketX) / delta;
            float wantTilt = -MathUtils.clamp(vx * 0.004f, -8f, 8f);
            tilt += (wantTilt - tilt) * Math.min(1f, 10f * delta);
        }
        prevBucketX = bucketX;

        // new drops
        spawnTimer -= delta;
        if (spawnTimer <= 0f) {
            spawn();
            spawnTimer = Math.max(MIN_SPAWN, START_SPAWN - SPAWN_FASTER * caught);
        }

        // falling drops
        float mouthPrev = prevBucketY + BUCKET_H * (1f - MOUTH_FROM_TOP);   // the opening of the bucket, last frame and now
        float mouthNow = bucketY + BUCKET_H * (1f - MOUTH_FROM_TOP);
        for (int i = falling.size - 1; i >= 0; i--) {
            Drop d = falling.get(i);
            float prevY = d.y;
            d.y -= d.speed * delta;

            // the drop goes down through the height of the opening (also counts when the bucket moves up into the drop)
            if (!d.passed && prevY - mouthPrev >= 0f && d.y - mouthNow < 0f) {
                d.passed = true;
                float dx = Math.abs(d.x - bucketX);
                if (dx <= bw * MOUTH_HALF) {            // caught!
                    falling.removeIndex(i);
                    caught++;
                    catchesPending++;
                    if (caught >= CATCHES_NEEDED) {
                        finishing = true;
                        finishTimer = FINISH_DELAY;
                        finishedEvent = true;
                        falling.clear();
                        return;
                    }
                    continue;
                } else if (dx <= bw * BODY_HALF) {      // it hit the rim: it splashes, but that is not a mistake
                    falling.removeIndex(i);
                    splash(d.x, mouthNow);
                    continue;
                }
            }

            if (d.y <= 0f) {                            // it fell out of the bottom of the screen: the only mistake
                falling.removeIndex(i);
                miss(d.x, 6f);
            }
        }
    }

    /** Draws a puddle in a room. */
    public void drawPuddle(SpriteBatch batch, Leak leak, float shade, float t) {
        float pulse = 0.9f + 0.1f * MathUtils.sin(t * 2f);
        batch.setColor(shade, shade, shade, pulse);
        batch.draw(puddle, leak.getX() - leak.getWidth() / 2f, leak.getY() - leak.getHeight() / 2f,
            leak.getWidth(), leak.getHeight());
        batch.setColor(Color.WHITE);
    }

    /** Draws the small bucket that replaces a puddle once its leak is stopped. */
    public void drawBucketSmall(SpriteBatch batch, Leak leak, float shade) {
        float h = leak.getWidth() * 0.7f;
        float w = h * bucket.getWidth() / bucket.getHeight();
        batch.setColor(shade, shade, shade, 1f);
        batch.draw(bucket, leak.getX() - w / 2f, leak.getY() - leak.getHeight() * 0.3f, w, h);
        batch.setColor(Color.WHITE);
    }

    /** Text with a dark shadow, so it can be read on top of the room. */
    private void shadowText(SpriteBatch batch, BitmapFont font, String text, float x, float y, float r, float g, float b) {
        font.setColor(0f, 0f, 0f, 0.9f);
        font.draw(batch, text, x + 2f, y - 2f);
        font.setColor(r, g, b, 1f);
        font.draw(batch, text, x, y);
    }

    public void render(SpriteBatch batch, BitmapFont font) {
        if (!active && glowShown <= 0f) return;
        batch.begin();

        // the room itself stays visible behind the game: only a light shade over it
        // (the shade and the glow fade in and out smoothly, they do not pop)
        float gs = glowShown * glowShown * (3f - 2f * glowShown);
        batch.setColor(0f, 0f, 0f, 0.25f * gs);
        batch.draw(pixel, 0, 0, Main.WORLD_WIDTH, Main.WORLD_HEIGHT);

        // a faint white glow behind everything, a little stronger in the middle (it breathes very slowly)
        float breathe = 0.5f + 0.5f * MathUtils.sin(time * 1.2f);
        batch.setColor(1f, 1f, 1f, (0.14f + 0.04f * breathe) * gs);
        batch.draw(whiteGlow, -240f, -170f, Main.WORLD_WIDTH + 480f, Main.WORLD_HEIGHT + 340f);
        batch.setColor(1f, 1f, 1f, 0.04f * gs);
        batch.draw(pixel, 0, 0, Main.WORLD_WIDTH, Main.WORLD_HEIGHT);

        if (!active) {   // the game is over: only the glow is still fading away
            batch.setColor(Color.WHITE);
            batch.end();
            return;
        }

        // falling drops: a soft light and a streak behind each one (longer for the fast ones), then the drop
        for (Drop d : falling) {
            float cx = d.x, cy = d.y + d.h / 2f;
            batch.setColor(1f, 1f, 1f, d.fast ? 0.55f : 0.4f);
            batch.draw(glow, cx - d.w * 1.6f, cy - d.h * 0.9f, d.w * 3.2f, d.h * 1.8f);
            float streak = d.speed * (d.fast ? 0.07f : 0.04f);
            batch.setColor(0.7f, 0.85f, 1f, d.fast ? 0.35f : 0.2f);
            batch.draw(pixel, cx - 1.5f, d.y + d.h, 3f, streak);
            batch.setColor(Color.WHITE);
            batch.draw(d.tex, d.x - d.w / 2f, d.y, d.w, d.h);
        }

        // the bucket
        batch.setColor(Color.WHITE);
        float bw = bucketWidth();
        batch.draw(bucket, bucketX - bw / 2f, bucketY, bw / 2f, 0f, bw, BUCKET_H,
            1f, 1f, tilt, 0, 0, bucket.getWidth(), bucket.getHeight(), false, false);

        // splashes
        for (Splash s : splashes) {
            batch.setColor(0.55f, 0.7f, 0.85f, MathUtils.clamp(s.life / 0.45f, 0f, 1f));
            batch.draw(pixel, s.x - 2.5f, s.y - 2.5f, 5f, 5f);
        }

        // red flash after a miss
        if (flash > 0f) {
            batch.setColor(0.8f, 0f, 0f, 0.35f * flash / FLASH_TIME);
            batch.draw(pixel, 0, 0, Main.WORLD_WIDTH, Main.WORLD_HEIGHT);
        }
        batch.setColor(Color.WHITE);

        // title
        font.getData().setScale(2f);
        layout.setText(font, "Catch the water!");
        shadowText(batch, font, "Catch the water!", (Main.WORLD_WIDTH - layout.width) / 2f, 708, 1f, 1f, 1f);

        // hint
        font.getData().setScale(1.1f);
        String hint = "Move the bucket anywhere with the mouse. Catch " + CATCHES_NEEDED + " drops. Don't let them fall out of the screen!   ESC = leave";
        layout.setText(font, hint);
        shadowText(batch, font, hint, (Main.WORLD_WIDTH - layout.width) / 2f, 680, 0.8f, 0.8f, 0.8f);

        // progress bar and counter
        float barX = 440f, barY = 645f, barW = 400f, barH = 14f;
        batch.setColor(0.3f, 0.3f, 0.35f, 1f);
        batch.draw(pixel, barX - 2, barY - 2, barW + 4, barH + 4);
        batch.setColor(0.05f, 0.05f, 0.08f, 1f);
        batch.draw(pixel, barX, barY, barW, barH);
        batch.setColor(0.3f, 0.6f, 0.9f, 1f);
        batch.draw(pixel, barX, barY, barW * caught / CATCHES_NEEDED, barH);
        batch.setColor(Color.WHITE);

        font.getData().setScale(1.3f);
        shadowText(batch, font, caught + " / " + CATCHES_NEEDED, barX + barW + 15f, barY + 14f, 1f, 1f, 1f);

        // message when done
        if (finishing) {
            font.getData().setScale(2.5f);
            layout.setText(font, "Leak stopped!");
            shadowText(batch, font, "Leak stopped!", (Main.WORLD_WIDTH - layout.width) / 2f, 420, 0.5f, 0.85f, 1f);
        }

        font.getData().setScale(1f);
        font.setColor(Color.WHITE);
        batch.end();
    }

    public void dispose() {
        pixel.dispose();
        bucket.dispose();
        puddle.dispose();
        glow.dispose();
        whiteGlow.dispose();
        for (Texture t : drops) t.dispose();
    }
}
