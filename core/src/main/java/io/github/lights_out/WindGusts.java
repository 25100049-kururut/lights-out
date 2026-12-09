package io.github.lights_out;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.Array;

/**
 * Task 2 (close the windows): wind blowing into the house through every window that is still open.
 * A light breeze all the time (curved streaks of air, bits of leaves, sprays of rain), and now and then a strong gust
 * that bursts in with a glow around the window. The more open a window is, the stronger its wind.
 * It stops by itself when the window gets closed. Everything here is only decoration.
 */
public class WindGusts {
    private static final int TRAIL = 14;                 // points in the tail of one streak of air
    private static final float TRAIL_STEP = 0.028f;      // seconds between two points of the tail
    private static final int MAX_STREAKS = 160, MAX_LEAVES = 40, MAX_SPRAY = 160;

    private static class Streak {
        float x, y, vx, vy, age, life, phase, amp, thick, alpha, sample;
        final float[] tx = new float[TRAIL], ty = new float[TRAIL];
        int count;
    }

    private static class Leaf {
        float x, y, vx, vy, rot, spin, size, age, life, phase;
        float r, g, b;
    }

    private static class Spray {
        float x, y, vx, vy, age, life, len;
    }

    private static class Haze {            // the glow around a window when a gust bursts in
        float cx, cy, w, h, age, strength;
    }

    private final Texture pixel;
    private final Texture glow;
    private final Array<Streak> streaks = new Array<>();
    private final Array<Leaf> leaves = new Array<>();
    private final Array<Spray> sprays = new Array<>();
    private final Array<Haze> hazes = new Array<>();
    private final float[] v = new float[20];

    private String lastRoom = "";
    private float gustTimer = 1.2f;       // time until the next strong gust
    private float gustLeft = 0f;          // while > 0 a gust is blowing (a lot more wind)
    private float gustSound = 0f;         // set when a gust starts (the screen plays the sound once)
    private float breezeAcc = 0f, leafAcc = 0f, sprayAcc = 0f;

    public WindGusts() {
        Pixmap pm = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        pm.setColor(Color.WHITE);
        pm.fill();
        pixel = new Texture(pm);
        pm.dispose();

        int n = 32;
        Pixmap g = new Pixmap(n, n, Pixmap.Format.RGBA8888);
        g.setBlending(Pixmap.Blending.None);
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                float d = (float) Math.hypot(x - (n - 1) / 2f, y - (n - 1) / 2f) / (n / 2f);
                float a = MathUtils.clamp(1f - d, 0f, 1f);
                g.setColor(0.85f, 0.92f, 1f, a * a);
                g.drawPixel(x, y);
            }
        }
        glow = new Texture(g);
        glow.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        g.dispose();
    }

    /** If a strong gust started in this frame: how strong (0 to 1) so the screen can play a whoosh. 0 = no gust. */
    public float takeGustSound() {
        float s = gustSound;
        gustSound = 0f;
        return s;
    }

    /** How strong the wind of a window is: 0 when it is closed, up to 1 when it is wide open. */
    private float strength(GameWindow w) {
        return MathUtils.clamp(w.getShown() / GameWindow.MAX_LEVEL, 0f, 1f);
    }

    public void update(float delta, Array<GameWindow> windows, String roomId, boolean windowsActive) {
        delta = Math.min(delta, 0.05f);
        if (!roomId.equals(lastRoom)) {   // another room: start fresh
            lastRoom = roomId;
            streaks.clear();
            leaves.clear();
            sprays.clear();
            hazes.clear();
            gustTimer = MathUtils.random(0.8f, 2f);
            gustLeft = 0f;
        }

        // which windows of this room are open, and how much
        float total = 0f;
        if (windowsActive) {
            for (GameWindow w : windows) if (w.getRoomId().equals(roomId)) total += strength(w);
        }

        if (total > 0.01f) {
            // a strong gust now and then
            gustTimer -= delta;
            if (gustTimer <= 0f) {
                gustTimer = MathUtils.random(3.2f, 5.5f);
                gustLeft = 0.7f;
                gustSound = Math.min(1f, total);
                for (GameWindow w : windows) {
                    if (!w.getRoomId().equals(roomId) || strength(w) <= 0.01f) continue;
                    Rectangle r = w.getRect();
                    Haze h = new Haze();
                    h.cx = r.x + r.width / 2f;
                    h.cy = r.y + r.height / 2f;
                    h.w = r.width;
                    h.h = r.height;
                    h.strength = strength(w);
                    hazes.add(h);
                }
            }
            if (gustLeft > 0f) gustLeft -= delta;
            float mult = gustLeft > 0f ? 5f : 1f;

            for (GameWindow w : windows) {
                if (!w.getRoomId().equals(roomId)) continue;
                float st = strength(w);
                if (st <= 0.01f) continue;
                Rectangle r = w.getRect();
                // air streaks
                breezeAcc += delta * (2.5f + 6f * st) * mult;
                while (breezeAcc >= 1f) { breezeAcc -= 1f; spawnStreak(r, st, gustLeft > 0f); }
                // bits of leaves
                leafAcc += delta * (0.5f + 1.2f * st) * (gustLeft > 0f ? 4f : 1f);
                while (leafAcc >= 1f) { leafAcc -= 1f; spawnLeaf(r, st); }
                // rain blown in
                sprayAcc += delta * (6f + 14f * st) * (gustLeft > 0f ? 3f : 1f);
                while (sprayAcc >= 1f) { sprayAcc -= 1f; spawnSpray(r, st); }
            }
        } else {
            gustLeft = 0f;
        }

        // move the streaks
        for (int i = streaks.size - 1; i >= 0; i--) {
            Streak s = streaks.get(i);
            s.age += delta;
            if (s.age >= s.life) { streaks.removeIndex(i); continue; }
            // they speed up as they leave the window, and wobble from side to side
            float speed = (float) Math.sqrt(s.vx * s.vx + s.vy * s.vy);
            float nx = -s.vy / speed, ny = s.vx / speed;
            float wob = (float) Math.cos(s.age * 6f + s.phase) * s.amp * 6f;
            s.x += (s.vx + nx * wob) * delta;
            s.y += (s.vy + ny * wob) * delta;
            s.vx *= 1f + 0.7f * delta;
            s.vy *= 1f + 0.7f * delta;
            s.sample -= delta;
            if (s.sample <= 0f) {
                s.sample = TRAIL_STEP;
                if (s.count == TRAIL) {
                    System.arraycopy(s.tx, 1, s.tx, 0, TRAIL - 1);
                    System.arraycopy(s.ty, 1, s.ty, 0, TRAIL - 1);
                    s.count--;
                }
                s.tx[s.count] = s.x;
                s.ty[s.count] = s.y;
                s.count++;
            }
        }

        for (int i = leaves.size - 1; i >= 0; i--) {
            Leaf l = leaves.get(i);
            l.age += delta;
            if (l.age >= l.life) { leaves.removeIndex(i); continue; }
            l.vx *= 1f + 0.5f * delta;
            l.x += l.vx * delta;
            l.y += (l.vy + (float) Math.sin(l.age * 7f + l.phase) * 70f) * delta;   // flutters up and down
            l.vy -= 60f * delta;
            l.rot += l.spin * delta;
        }

        for (int i = sprays.size - 1; i >= 0; i--) {
            Spray p = sprays.get(i);
            p.age += delta;
            if (p.age >= p.life) { sprays.removeIndex(i); continue; }
            p.x += p.vx * delta;
            p.y += p.vy * delta;
        }

        for (int i = hazes.size - 1; i >= 0; i--) {
            Haze h = hazes.get(i);
            h.age += delta;
            if (h.age >= 0.9f) hazes.removeIndex(i);
        }
    }

    /** The direction the wind blows: away from the middle of the window, towards the room (and a bit to the side and down). */
    private void spawnStreak(Rectangle r, float st, boolean gust) {
        if (streaks.size >= MAX_STREAKS) return;
        Streak s = new Streak();
        float px = r.x + MathUtils.random(0.1f, 0.9f) * r.width;
        float py = r.y + MathUtils.random(0.1f, 0.9f) * r.height;
        float cx = r.x + r.width / 2f, cy = r.y + r.height / 2f;
        float dx = (px - cx) / (r.width / 2f) * 0.9f + 0.55f + MathUtils.random(-0.25f, 0.25f);   // flares out and leans to the right
        float dy = (py - cy) / (r.height / 2f) * 0.35f - 0.4f + MathUtils.random(-0.2f, 0.2f);    // and sweeps down
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        dx /= len;
        dy /= len;
        float speed = MathUtils.random(110f, 210f) * (0.7f + 0.6f * st) * (gust ? 1.4f : 1f);
        s.x = px;
        s.y = py;
        s.vx = dx * speed;
        s.vy = dy * speed;
        s.life = MathUtils.random(1.1f, 1.7f);
        s.phase = MathUtils.random(0f, 6.28f);
        s.amp = MathUtils.random(8f, 22f);
        s.thick = MathUtils.random(3f, 5.5f);
        s.alpha = (gust ? 0.42f : 0.26f) * (0.6f + 0.4f * st);
        streaks.add(s);
    }

    private void spawnLeaf(Rectangle r, float st) {
        if (leaves.size >= MAX_LEAVES) return;
        Leaf l = new Leaf();
        l.x = r.x + MathUtils.random(0.1f, 0.9f) * r.width;
        l.y = r.y + MathUtils.random(0.2f, 0.9f) * r.height;
        float speed = MathUtils.random(200f, 380f) * (0.7f + 0.5f * st);
        float ang = MathUtils.random(-35f, 10f) * MathUtils.degreesToRadians;
        l.vx = (float) Math.cos(ang) * speed;
        l.vy = (float) Math.sin(ang) * speed;
        l.rot = MathUtils.random(0f, 360f);
        l.spin = MathUtils.random(-500f, 500f);
        l.size = MathUtils.random(4f, 8f);
        l.life = MathUtils.random(1.4f, 2.2f);
        l.phase = MathUtils.random(0f, 6.28f);
        float c = MathUtils.random(0f, 1f);
        if (c < 0.5f) { l.r = 0.30f; l.g = 0.36f; l.b = 0.18f; }        // green leaf
        else if (c < 0.85f) { l.r = 0.42f; l.g = 0.30f; l.b = 0.16f; }  // dry leaf
        else { l.r = 0.75f; l.g = 0.75f; l.b = 0.72f; }                 // a bit of paper
        leaves.add(l);
    }

    private void spawnSpray(Rectangle r, float st) {
        if (sprays.size >= MAX_SPRAY) return;
        Spray p = new Spray();
        p.x = r.x + MathUtils.random(0f, 1f) * r.width;
        p.y = r.y + MathUtils.random(0.2f, 1f) * r.height;
        float speed = MathUtils.random(380f, 620f) * (0.7f + 0.5f * st);
        float ang = MathUtils.random(-50f, -25f) * MathUtils.degreesToRadians;   // blown down and to the right
        p.vx = (float) Math.cos(ang) * speed;
        p.vy = (float) Math.sin(ang) * speed;
        p.life = MathUtils.random(0.35f, 0.6f);
        p.len = MathUtils.random(14f, 30f);
        sprays.add(p);
    }

    // ---- drawing ----

    private void quad(SpriteBatch batch, float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3,
                      float r, float g, float b, float a) {
        float c = Color.toFloatBits(MathUtils.clamp(r, 0f, 1f), MathUtils.clamp(g, 0f, 1f), MathUtils.clamp(b, 0f, 1f), MathUtils.clamp(a, 0f, 1f));
        v[0] = x0;  v[1] = y0;  v[2] = c;  v[3] = 0.5f;  v[4] = 0.5f;
        v[5] = x1;  v[6] = y1;  v[7] = c;  v[8] = 0.5f;  v[9] = 0.5f;
        v[10] = x2; v[11] = y2; v[12] = c; v[13] = 0.5f; v[14] = 0.5f;
        v[15] = x3; v[16] = y3; v[17] = c; v[18] = 0.5f; v[19] = 0.5f;
        batch.draw(pixel, v, 0, 20);
    }

    /** Draws the wind of the room you are in. shade = the brightness of the room. Call between batch.begin() and end(). */
    public void render(SpriteBatch batch, float shade) {
        // the glow around a window when a gust bursts in
        for (Haze h : hazes) {
            float p = h.age / 0.9f;
            float grow = 1.6f + 1.2f * p;
            float w = h.w * grow * 1.6f, hh = h.h * grow * 1.3f;
            float a = 0.2f * h.strength * (p < 0.15f ? p / 0.15f : 1f - (p - 0.15f) / 0.85f);
            batch.setColor(shade, shade, shade, Math.max(0f, a));
            batch.draw(glow, h.cx - w / 2f, h.cy - hh / 2f, w, hh);
        }

        // the streaks of air: curved lines, thick at the front and fading at the tail
        for (Streak s : streaks) {
            if (s.count < 2) continue;
            float p = s.age / s.life;
            float fade = Math.min(1f, s.age / 0.18f) * (1f - p * p);
            for (int i = 1; i < s.count; i++) {
                float tail = i / (float) (s.count - 1);          // 0 = the end of the tail, 1 = the front
                float a = s.alpha * fade * tail;
                float th = s.thick * (0.25f + 0.75f * tail) * (0.7f + 0.8f * p);
                float x0 = s.tx[i - 1], y0 = s.ty[i - 1], x1 = s.tx[i], y1 = s.ty[i];
                float dx = x1 - x0, dy = y1 - y0;
                float len = (float) Math.sqrt(dx * dx + dy * dy);
                if (len < 0.001f) continue;
                float nx = -dy / len * th / 2f, ny = dx / len * th / 2f;
                quad(batch, x0 - nx, y0 - ny, x0 + nx, y0 + ny, x1 + nx, y1 + ny, x1 - nx, y1 - ny,
                    0.85f * shade + 0.1f, 0.92f * shade + 0.08f, shade * 0.5f + 0.5f, a);
            }
        }

        // rain blown in
        for (Spray p : sprays) {
            float t = p.age / p.life;
            float a = 0.5f * (1f - t);
            float sp = (float) Math.sqrt(p.vx * p.vx + p.vy * p.vy);
            float ux = p.vx / sp, uy = p.vy / sp;
            float nx = -uy * 0.8f, ny = ux * 0.8f;
            quad(batch, p.x - ux * p.len - nx, p.y - uy * p.len - ny, p.x - ux * p.len + nx, p.y - uy * p.len + ny,
                p.x + nx, p.y + ny, p.x - nx, p.y - ny, 0.7f * shade + 0.15f, 0.85f * shade + 0.1f, 1f, a * 0.4f);
            quad(batch, p.x - ux * p.len * 0.5f - nx, p.y - uy * p.len * 0.5f - ny, p.x - ux * p.len * 0.5f + nx, p.y - uy * p.len * 0.5f + ny,
                p.x + nx, p.y + ny, p.x - nx, p.y - ny, 0.8f * shade + 0.15f, 0.9f * shade + 0.1f, 1f, a);
        }

        // leaves and bits of paper, spinning in the wind
        for (Leaf l : leaves) {
            float t = l.age / l.life;
            float a = Math.min(1f, l.age / 0.12f) * (1f - t * t * t);
            float rad = l.rot * MathUtils.degreesToRadians;
            float c = (float) Math.cos(rad), sn = (float) Math.sin(rad);
            float hw = l.size * (0.5f + 0.5f * Math.abs((float) Math.cos(l.age * 9f + l.phase))), hl = l.size * 0.55f;   // it turns over as it flies
            quad(batch,
                l.x + (-hl) * c - (-hw) * sn, l.y + (-hl) * sn + (-hw) * c,
                l.x + (-hl) * c - (hw) * sn, l.y + (-hl) * sn + (hw) * c,
                l.x + (hl) * c - (hw) * sn, l.y + (hl) * sn + (hw) * c,
                l.x + (hl) * c - (-hw) * sn, l.y + (hl) * sn + (-hw) * c,
                l.r * shade + 0.05f, l.g * shade + 0.05f, l.b * shade + 0.05f, a);
        }
        batch.setColor(Color.WHITE);
    }

    public void dispose() {
        pixel.dispose();
        glow.dispose();
    }
}
