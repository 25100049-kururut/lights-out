package io.github.lights_out;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.Array;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * The little drops that fall from the ceiling of a room onto its puddle.
 * After the leak minigame the leak is still there: the drops keep falling, but now they land in the bucket on the floor.
 * Everything here is only decoration (no clicks, no mistakes).
 */
public class LeakDrips {
    private static final float START_Y = 640f;       // the ceiling spot where a drop forms (world units)
    private static final float GRAVITY = 1700f;      // drops speed up while they fall
    private static final float MIN_GAP = 1.1f;       // seconds between two drops of one leak (a bit random)
    private static final float MAX_GAP = 2.3f;
    private static final float BEAD_TIME = 0.6f;     // the drop swells at the ceiling for this long before it lets go
    private static final float BUCKET_ASPECT = 1536f / 2048f;   // width / height of leak_bucket.png (see LeakMinigame.drawBucketSmall)

    private static class Source {            // the spot on the ceiling above one leak
        String roomId;
        float x, y;                         // where the drop forms
        float timer;                        // counts down to the next drop
        float spread;                       // how far from the middle of the leak the drops may land
        float dx;                           // -1..1, where in that range the current drop falls
        float bead;                         // 0 = nothing at the ceiling, up to 1 = full drop about to fall
        boolean on;
        boolean wasDone;
    }

    private static class Drip {
        Source source;
        float x, y, vy, landY, ripple;
        boolean bucket;
    }

    private static class Ripple {
        float x, y, age, life, maxW;
    }

    private static class Spark {
        float x, y, vx, vy, life;
    }

    private final Texture pixel;
    private final Texture dropTex;
    private final Texture ringTex;
    private final Texture glowTex;

    private final Map<Leak, Source> sources = new IdentityHashMap<>();
    private final Array<Drip> drips = new Array<>();
    private final Array<Ripple> ripples = new Array<>();
    private final Array<Spark> sparks = new Array<>();
    private String lastRoom = "";

    public LeakDrips() {
        Pixmap pm = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        pm.setColor(Color.WHITE);
        pm.fill();
        pixel = new Texture(pm);
        pm.dispose();

        dropTex = makeDrop();
        ringTex = makeRing();
        glowTex = makeGlow();
    }

    /** A teardrop: pointed at the top, round at the bottom, pale blue with a bright spot. */
    private Texture makeDrop() {
        int w = 24, h = 40;
        Pixmap pm = new Pixmap(w, h, Pixmap.Format.RGBA8888);
        pm.setBlending(Pixmap.Blending.None);
        for (int y = 0; y < h; y++) {
            float half;
            if (y < 28) half = 9f * (float) Math.pow(Math.max(0f, (y - 1f) / 27f), 1.5f);
            else half = (float) Math.sqrt(Math.max(0f, 81f - (y - 28f) * (y - 28f) * (81f / 100f)));
            for (int x = 0; x < w; x++) {
                float d = Math.abs(x - (w - 1) / 2f);
                float a = MathUtils.clamp((half - d) / 1.6f, 0f, 1f);
                if (a <= 0f) { pm.setColor(0, 0, 0, 0); pm.drawPixel(x, y); continue; }
                float hl = MathUtils.clamp(1f - (float) Math.hypot(x - 9f, y - 27f) / 5f, 0f, 1f);   // the bright spot
                pm.setColor(0.62f + 0.38f * hl, 0.80f + 0.2f * hl, 0.95f + 0.05f * hl, a * 0.9f);
                pm.drawPixel(x, y);
            }
        }
        Texture t = new Texture(pm);
        t.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        pm.dispose();
        return t;
    }

    /** A thin soft ring (it is squashed flat and grows to make a ripple on the water). */
    private Texture makeRing() {
        int s = 64;
        Pixmap pm = new Pixmap(s, s, Pixmap.Format.RGBA8888);
        pm.setBlending(Pixmap.Blending.None);
        for (int y = 0; y < s; y++) {
            for (int x = 0; x < s; x++) {
                float d = (float) Math.hypot(x - (s - 1) / 2f, y - (s - 1) / 2f);
                float a = MathUtils.clamp(1f - Math.abs(d - 28f) / 3f, 0f, 1f);
                pm.setColor(0.75f, 0.88f, 1f, a);
                pm.drawPixel(x, y);
            }
        }
        Texture t = new Texture(pm);
        t.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        pm.dispose();
        return t;
    }

    /** A soft round glow (the shine of the drop that is about to fall). */
    private Texture makeGlow() {
        int s = 32;
        Pixmap pm = new Pixmap(s, s, Pixmap.Format.RGBA8888);
        pm.setBlending(Pixmap.Blending.None);
        for (int y = 0; y < s; y++) {
            for (int x = 0; x < s; x++) {
                float d = (float) Math.hypot(x - (s - 1) / 2f, y - (s - 1) / 2f) / (s / 2f);
                float a = MathUtils.clamp(1f - d, 0f, 1f);
                pm.setColor(0.7f, 0.85f, 1f, a * a);
                pm.drawPixel(x, y);
            }
        }
        Texture t = new Texture(pm);
        t.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        pm.dispose();
        return t;
    }

    /**
     * Call every frame. puddleShown: the room picture shows the puddles of leaks that are not stopped yet.
     * bucketShown: the buckets of stopped leaks are on the floor (so the drops fall into them).
     */
    public void update(float delta, Array<Leak> leaks, String roomId, boolean puddleShown, boolean bucketShown) {
        delta = Math.min(delta, 0.05f);
        if (!roomId.equals(lastRoom)) {   // another room: start fresh
            lastRoom = roomId;
            drips.clear();
            ripples.clear();
            sparks.clear();
        }

        for (Leak l : leaks) {
            Source s = sources.get(l);
            if (s == null) {
                s = new Source();
                s.roomId = l.getRoomId();
                s.x = l.getX();
                s.y = START_Y;
                s.timer = BEAD_TIME + MathUtils.random(0.3f, 1.6f);
                s.dx = MathUtils.random(-1f, 1f);
                s.wasDone = l.isDone();
                sources.put(l, s);
            }
            s.bead = 0f;
            if (!l.getRoomId().equals(roomId)) { s.on = false; continue; }

            if (s.wasDone != l.isDone()) {   // the bucket was just placed: the old drops are gone, new ones fall into the bucket
                s.wasDone = l.isDone();
                s.timer = BEAD_TIME + 0.4f;
                for (int i = drips.size - 1; i >= 0; i--) if (drips.get(i).source == s) drips.removeIndex(i);
            }
            s.on = l.isDone() ? bucketShown : puddleShown;
            s.spread = l.isDone() ? l.getWidth() * 0.7f * BUCKET_ASPECT * 0.14f : l.getWidth() * 0.18f;
            if (!s.on) continue;

            s.timer -= delta;
            if (s.timer < BEAD_TIME) s.bead = MathUtils.clamp(1f - s.timer / BEAD_TIME, 0f, 1f);
            if (s.timer <= 0f) {
                spawn(l, s);
                s.timer = BEAD_TIME + MathUtils.random(MIN_GAP, MAX_GAP);
                s.dx = MathUtils.random(-1f, 1f);
            }
        }

        // falling drops
        for (int i = drips.size - 1; i >= 0; i--) {
            Drip d = drips.get(i);
            if (!d.source.on) { drips.removeIndex(i); continue; }
            d.vy += GRAVITY * delta;
            d.y -= d.vy * delta;
            if (d.y <= d.landY) {
                land(d);
                drips.removeIndex(i);
            }
        }

        for (int i = ripples.size - 1; i >= 0; i--) {
            Ripple r = ripples.get(i);
            r.age += delta;
            if (r.age >= r.life) ripples.removeIndex(i);
        }
        for (int i = sparks.size - 1; i >= 0; i--) {
            Spark p = sparks.get(i);
            p.life -= delta;
            p.vy -= 900f * delta;
            p.x += p.vx * delta;
            p.y += p.vy * delta;
            if (p.life <= 0f) sparks.removeIndex(i);
        }
    }

    private void spawn(Leak l, Source s) {
        Drip d = new Drip();
        d.source = s;
        d.bucket = l.isDone();
        d.x = l.getX() + s.dx * s.spread;
        d.y = START_Y - 14f;
        d.vy = 0f;
        if (d.bucket) {
            float h = l.getWidth() * 0.7f;                  // the same size and spot as LeakMinigame.drawBucketSmall
            float w = h * BUCKET_ASPECT;
            float bottom = l.getY() - l.getHeight() * 0.3f;
            d.landY = bottom + h * 0.57f;                    // the opening of the bucket
            d.ripple = w * 0.55f;
        } else {
            d.landY = l.getY() + MathUtils.random(-0.08f, 0.08f) * l.getHeight();
            d.ripple = l.getWidth() * 0.36f;
        }
        drips.add(d);
    }

    private void land(Drip d) {
        for (int k = 0; k < 2; k++) {
            Ripple r = new Ripple();
            r.x = d.x;
            r.y = d.landY;
            r.age = -0.14f * k;                              // the second ring starts a moment later
            r.life = 0.75f;
            r.maxW = Math.max(14f, d.ripple) * (k == 0 ? 1f : 0.65f);
            ripples.add(r);
        }
        int n = d.bucket ? 4 : 5;
        for (int i = 0; i < n; i++) {
            Spark p = new Spark();
            p.x = d.x;
            p.y = d.landY;
            p.vx = MathUtils.random(-55f, 55f);
            p.vy = MathUtils.random(70f, 150f);
            p.life = 0.35f;
            sparks.add(p);
        }
    }

    /** Draws the drops, rings and splashes. shade = the brightness of the room. Call between batch.begin() and end(). */
    public void render(SpriteBatch batch, float shade) {
        // drops swelling at the ceiling
        for (Source s : sources.values()) {
            if (s.bead <= 0f || !s.on || !s.roomId.equals(lastRoom)) continue;
            float x = s.x + s.dx * s.spread;
            float h = 10f + 16f * s.bead;
            float w = h * 0.55f;
            batch.setColor(shade, shade, shade, 0.35f * s.bead);
            batch.draw(glowTex, x - 14f, START_Y - 10f - 14f, 28f, 28f);
            batch.setColor(shade, shade, shade, 0.85f * Math.min(1f, s.bead * 1.5f));
            batch.draw(dropTex, x - w / 2f, START_Y - h, w, h);
        }

        // falling drops: they stretch the faster they go
        for (Drip d : drips) {
            float h = MathUtils.clamp(16f + d.vy * 0.012f, 16f, 34f);
            float w = 8f;
            batch.setColor(shade, shade, shade, 0.9f);
            batch.draw(dropTex, d.x - w / 2f, d.y - h / 2f, w, h);
        }

        // rings on the water
        for (Ripple r : ripples) {
            if (r.age < 0f) continue;
            float p = r.age / r.life;
            float w = r.maxW * (0.25f + 0.75f * p);
            float h = w * 0.3f;
            batch.setColor(shade, shade, shade, 0.7f * (1f - p));
            batch.draw(ringTex, r.x - w / 2f, r.y - h / 2f, w, h);
        }

        // tiny splash pieces
        for (Spark p : sparks) {
            batch.setColor(0.75f * shade, 0.88f * shade, shade, MathUtils.clamp(p.life / 0.35f, 0f, 1f));
            batch.draw(pixel, p.x - 1.5f, p.y - 1.5f, 3f, 3f);
        }
        batch.setColor(Color.WHITE);
    }

    public void dispose() {
        pixel.dispose();
        dropTex.dispose();
        ringTex.dispose();
        glowTex.dispose();
    }
}
