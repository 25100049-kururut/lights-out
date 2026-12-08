package io.github.lights_out;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.Array;

/**
 * The plugs you can see in the background of the rooms: every device (computer, TV, fans) has a wall outlet with its plug in it
 * and a cord. When the device is unplugged (task 4), the plug falls out of the outlet and stays hanging on its cord.
 *
 * The outlet sits FLAT ON THE WALL: it is drawn in the same perspective as the wall (slanted edges, like the painted outlets),
 * and the plug sticks out of it like a little box. Everything here is only decoration (the clicking is done by Device and UnplugMinigame).
 */
public class WallPlugs {
    private static final float PULL_SPEED = 2.4f;   // how fast the plug leaves the outlet (1 / seconds)

    private static class Entry {
        Device device;
        float ox, oy;            // the middle of the outlet (world units)
        float pw, ph;            // size of the outlet plate
        float slope, lean;       // the perspective of the wall: how much horizontal lines slope and vertical lines lean
        float outX, outY;        // how far the plug sticks out of the wall on the screen
        float ax, ay;            // where the cord ends on the device
        float rdx, rdy;          // where the middle of the plug hangs once it is out, relative to the outlet
        float sag;               // how much the cord hangs down while the plug is in
        float scale;             // size of the plug
        float tone;              // how bright things are around this outlet
        float[] cover;           // optional: a dark patch (x0, y0, x1, y1) that hides a plug painted in the room picture
        float pull = 0f;         // 0 = plugged in, 1 = hanging out
        float swayTime = 10f;    // time since the plug came out (for the swing)
    }

    private final Texture pixel;
    private final Array<Entry> entries = new Array<>();
    private final float[] v = new float[20];   // one quad for SpriteBatch.draw(texture, vertices, ...)

    public WallPlugs(Array<Device> devices) {
        Pixmap pm = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        pm.setColor(Color.WHITE);
        pm.fill();
        pixel = new Texture(pm);
        pm.dispose();

        for (Device d : devices) {
            String key = d.getRoomId() + ":" + d.getName();
            Entry e = new Entry();
            e.device = d;
            e.pull = d.isDone() ? 1f : 0f;
            switch (key) {
                case "bedroom:computer":
                    // the wall faces us, so the plate is straight (like the painted one)
                    place(e, 886, 310, 26, 16, 0.02f, 0f, 2f, -4f, 947, 290, 14, -46, 30, 0.75f, 0.30f);
                    break;
                case "living:TV":
                    // the right wall: horizontal lines slope down to the right, exactly like the painted outlet
                    place(e, 1068, 286, 28, 27, -0.62f, 0.2f, -9f, -1f, 1046, 296, -6, -42, 26, 0.8f, 0.17f);
                    break;
                case "living:fan":
                    // the wall behind the table faces us
                    place(e, 655, 340, 18, 22, 0f, 0f, 2f, -3f, 702, 382, 13, -50, 40, 0.65f, 0.20f);
                    break;
                case "kitchen:fan":
                    // the left wall: horizontal lines slope up to the right
                    place(e, 86, 223, 40, 26, 0.2f, 0f, 6f, -2f, 172, 206, 26, -46, 36, 0.9f, 0.14f);
                    e.cover = new float[] {40, 196, 133, 250};   // the plug that is already painted in the kitchen picture
                    break;
                default:
                    continue;   // a device without a visible outlet
            }
            entries.add(e);
        }
    }

    private void place(Entry e, float ox, float oy, float pw, float ph, float slope, float lean, float outX, float outY,
                       float ax, float ay, float rdx, float rdy, float sag, float scale, float tone) {
        e.ox = ox; e.oy = oy; e.pw = pw; e.ph = ph;
        e.slope = slope; e.lean = lean;
        e.outX = outX; e.outY = outY;
        e.ax = ax; e.ay = ay;
        e.rdx = rdx; e.rdy = rdy;
        e.sag = sag;
        e.scale = scale;
        e.tone = tone;
    }

    /** Call every frame: when a device is unplugged, its plug starts to fall out of the outlet. */
    public void update(float delta) {
        delta = Math.min(delta, 0.05f);
        for (Entry e : entries) {
            if (e.device.isDone()) {
                if (e.pull < 1f) {
                    e.pull = Math.min(1f, e.pull + delta * PULL_SPEED);
                    if (e.pull >= 1f) e.swayTime = 0f;
                } else {
                    e.swayTime += delta;
                }
            } else {
                e.pull = 0f;   // plugged in again (a new game)
                e.swayTime = 10f;
            }
        }
    }

    /** Draws the outlets, cords and plugs of this room. shade = the brightness of the room. Call between batch.begin() and end(). */
    public void render(SpriteBatch batch, String roomId, float shade) {
        for (Entry e : entries) {
            if (!e.device.getRoomId().equals(roomId)) continue;
            drawEntry(batch, e, shade);
        }
        batch.setColor(Color.WHITE);
    }

    // ---- drawing helpers ----

    /** A flat four-cornered shape (the corners go around in order). */
    private void quad(SpriteBatch batch, float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3,
                      float r, float g, float b, float a) {
        float c = Color.toFloatBits(MathUtils.clamp(r, 0f, 1f), MathUtils.clamp(g, 0f, 1f), MathUtils.clamp(b, 0f, 1f), a);
        v[0] = x0;  v[1] = y0;  v[2] = c;  v[3] = 0.5f;  v[4] = 0.5f;
        v[5] = x1;  v[6] = y1;  v[7] = c;  v[8] = 0.5f;  v[9] = 0.5f;
        v[10] = x2; v[11] = y2; v[12] = c; v[13] = 0.5f; v[14] = 0.5f;
        v[15] = x3; v[16] = y3; v[17] = c; v[18] = 0.5f; v[19] = 0.5f;
        batch.draw(pixel, v, 0, 20);
    }

    /** A thick line from (x0, y0) to (x1, y1). */
    private void line(SpriteBatch batch, float x0, float y0, float x1, float y1, float thick,
                      float r, float g, float b, float a) {
        float dx = x1 - x0, dy = y1 - y0;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 0.001f) return;
        float nx = -dy / len * thick / 2f, ny = dx / len * thick / 2f;
        quad(batch, x0 - nx, y0 - ny, x0 + nx, y0 + ny, x1 + nx, y1 + ny, x1 - nx, y1 - ny, r, g, b, a);
    }

    private void drawEntry(SpriteBatch batch, Entry e, float shade) {
        float t = e.pull;
        float ease = t * t * (3f - 2f * t);
        float s = e.scale;

        // a point on the wall: u to the right along the wall, w up along the wall (in the perspective of the wall)
        // x = ox + u + lean * w,  y = oy + w + slope * u
        float hw = e.pw / 2f, hh = e.ph / 2f;

        // the dark patch over a plug that is painted in the room picture
        if (e.cover != null) {
            float k = 0.012f * shade;
            float[] c = e.cover;
            quad(batch, c[0] - 6f, c[1] - 4f, c[0] - 6f, c[3] + 4f, c[2] + 6f, c[3] + 4f, c[2] + 6f, c[1] - 4f, k, k * 1.1f, k, 0.55f);
            quad(batch, c[0], c[1], c[0], c[3], c[2], c[3], c[2], c[1], k, k * 1.1f, k, 1f);
        }

        // ---- the outlet plate, lying on the wall ----
        float plate = e.tone * 1.25f * shade;
        // a soft shadow on the wall under the plate
        quadWall(batch, e, -hw - 1f, -hh - 3f, hw + 2f, hh - 1f, 1.5f, -2f, 0f, 0f, 0f, 0.28f);
        // the edge, then the face of the plate
        quadWall(batch, e, -hw - 1.5f, -hh - 1.5f, hw + 1.5f, hh + 1.5f, 0f, 0f, plate * 0.35f, plate * 0.35f, plate * 0.38f, 1f);
        quadWall(batch, e, -hw, -hh, hw, hh, 0f, 0f, plate, plate, plate * 1.06f, 1f);
        // light along the top edge (like the painted outlets have)
        quadWall(batch, e, -hw, hh - 1.6f, hw, hh, 0f, 0f, plate * 1.5f, plate * 1.5f, plate * 1.55f, 1f);

        // the slots (and the round hole below, when the plate is tall)
        float slot = 0.03f * shade;
        if (e.pw > e.ph) {
            float sw = Math.max(1.6f, e.pw * 0.09f), sh = e.ph * 0.5f;
            quadWall(batch, e, -e.pw * 0.24f - sw / 2f, -sh / 2f, -e.pw * 0.24f + sw / 2f, sh / 2f, 0f, 0f, slot, slot, slot, 1f);
            quadWall(batch, e, e.pw * 0.24f - sw / 2f, -sh / 2f, e.pw * 0.24f + sw / 2f, sh / 2f, 0f, 0f, slot, slot, slot, 1f);
        } else {
            float sw = Math.max(1.6f, e.pw * 0.1f), sh = e.ph * 0.26f;
            float sy = e.ph * 0.2f;
            quadWall(batch, e, -e.pw * 0.2f - sw / 2f, sy - sh / 2f, -e.pw * 0.2f + sw / 2f, sy + sh / 2f, 0f, 0f, slot, slot, slot, 1f);
            quadWall(batch, e, e.pw * 0.2f - sw / 2f, sy - sh / 2f, e.pw * 0.2f + sw / 2f, sy + sh / 2f, 0f, 0f, slot, slot, slot, 1f);
            float hs = Math.max(2f, e.pw * 0.14f);
            quadWall(batch, e, -hs / 2f, -e.ph * 0.25f - hs / 2f, hs / 2f, -e.ph * 0.25f + hs / 2f, 0f, 0f, slot, slot, slot, 1f);
        }

        // ---- where the plug is: in the outlet (a box sticking out of the wall) or out of it ----
        float outX = e.outX, outY = e.outY;
        float cx0 = e.ox + outX, cy0 = e.oy + outY;        // the middle of the front of the plugged plug
        float L = 20f * s, W = 13f * s;                    // the plug: length and width

        // where the plug is when it hangs (the middle of its body)
        float hx = e.ox + e.rdx, hy = e.oy + e.rdy;
        float swing = e.swayTime < 3f ? (float) (Math.exp(-3.0 * e.swayTime) * Math.sin(e.swayTime * 11f)) : 0f;

        // the way the plug points (where its prongs go): into the wall while plugged, down once it hangs
        float angPlugged = MathUtils.atan2(-outY, -outX) * MathUtils.radiansToDegrees;
        float angHang = -90f + swing * 16f;
        float ang = angleLerp(angPlugged, angHang, ease);
        float rad = ang * MathUtils.degreesToRadians;
        float dX = (float) Math.cos(rad), dY = (float) Math.sin(rad);   // along the plug, toward its prongs
        float pX = -dY, pY = dX;                                          // across the plug

        float px = cx0 + (hx - cx0) * ease + (float) Math.sin(t * Math.PI) * Math.signum(e.rdx == 0f ? 1f : e.rdx) * 6f + swing * 5f;
        float py = cy0 + (hy - cy0) * ease * ease;

        // where the cord leaves the plug (its back end)
        float sx, sy;
        float fw = e.pw * 0.31f, fh = e.ph * 0.35f;
        if (t <= 0f) {
            sx = cx0 + (-fw + fw) * 0.5f;             // bottom middle of the front of the plug box
            sy = cy0 - fh - 1f;
        } else {
            sx = px - dX * L * 0.5f;
            sy = py - dY * L * 0.5f;
        }

        // the cord: hangs in a loop while the plug is in, and goes up from the hanging plug to the device once it is out
        float cordTone = e.tone * 1.15f * shade;
        float plugCx = (sx + e.ax) / 2f, plugCy = Math.min(sy, e.ay) - e.sag * 0.45f;
        float hangCx = sx + (e.ax - sx) * 0.15f, hangCy = sy + (e.ay - sy) * 0.55f - 4f;
        float ccx = MathUtils.lerp(plugCx, hangCx, ease), ccy = MathUtils.lerp(plugCy, hangCy, ease);
        float thick = 2.2f + 0.9f * s;
        for (int pass = 0; pass < 2; pass++) {
            float th = pass == 0 ? thick + 1.8f : thick;
            float k = pass == 0 ? 0.3f : 1f;
            float lx = sx, ly = sy;
            int steps = 20;
            for (int i = 1; i <= steps; i++) {
                float u = i / (float) steps;
                float bx = (1 - u) * (1 - u) * sx + 2 * (1 - u) * u * ccx + u * u * e.ax;
                float by = (1 - u) * (1 - u) * sy + 2 * (1 - u) * u * ccy + u * u * e.ay;
                line(batch, lx, ly, bx, by, th, cordTone * k, cordTone * k, cordTone * k * 1.05f, 1f);
                lx = bx;
                ly = by;
            }
        }

        // ---- the plug itself ----
        float body = e.tone * shade;
        if (t <= 0f) {
            // plugged in: a small box. Back face is on the wall, front face is moved out of the wall by (outX, outY).
            float[] bx = new float[4], by = new float[4];
            float[][] corners = {{-fw, -fh}, {-fw, fh}, {fw, fh}, {fw, -fh}};
            for (int i = 0; i < 4; i++) {
                bx[i] = e.ox + corners[i][0] + e.lean * corners[i][1];
                by[i] = e.oy + corners[i][1] + e.slope * corners[i][0];
            }
            // the sides (darker)
            for (int i = 0; i < 4; i++) {
                int j = (i + 1) % 4;
                quad(batch, bx[i], by[i], bx[j], by[j], bx[j] + outX, by[j] + outY, bx[i] + outX, by[i] + outY,
                    body * 0.45f, body * 0.45f, body * 0.48f, 1f);
            }
            // the front (lighter) with an edge and a bit of light on top
            quad(batch, bx[0] + outX - 1f, by[0] + outY - 1f, bx[1] + outX - 1f, by[1] + outY + 1f,
                bx[2] + outX + 1f, by[2] + outY + 1f, bx[3] + outX + 1f, by[3] + outY - 1f,
                body * 0.3f, body * 0.3f, body * 0.32f, 1f);
            quad(batch, bx[0] + outX, by[0] + outY, bx[1] + outX, by[1] + outY, bx[2] + outX, by[2] + outY, bx[3] + outX, by[3] + outY,
                body * 1.05f, body * 1.05f, body * 1.1f, 1f);
            quad(batch, bx[1] + outX, by[1] + outY - 1.8f, bx[1] + outX, by[1] + outY, bx[2] + outX, by[2] + outY, bx[2] + outX, by[2] + outY - 1.8f,
                body * 1.6f, body * 1.6f, body * 1.7f, 1f);
        } else {
            // out of the outlet: a plug that points along (dX, dY), with two metal prongs at its front
            float hl = L / 2f, hwd = W / 2f;
            // prongs
            float metal = Math.min(1f, e.tone * 3.2f) * shade;
            float prong = 7f * s;
            for (int sgn = -1; sgn <= 1; sgn += 2) {
                float ox2 = px + pX * hwd * 0.5f * sgn, oy2 = py + pY * hwd * 0.5f * sgn;
                line(batch, ox2 + dX * hl, oy2 + dY * hl, ox2 + dX * (hl + prong), oy2 + dY * (hl + prong), 2.4f * s + 0.4f,
                    metal, metal, metal * 1.05f, 1f);
            }
            // the body: edge, face, a bit of light along one side
            quad(batch, px - dX * (hl + 1f) - pX * (hwd + 1f), py - dY * (hl + 1f) - pY * (hwd + 1f),
                px - dX * (hl + 1f) + pX * (hwd + 1f), py - dY * (hl + 1f) + pY * (hwd + 1f),
                px + dX * (hl + 1f) + pX * (hwd + 1f), py + dY * (hl + 1f) + pY * (hwd + 1f),
                px + dX * (hl + 1f) - pX * (hwd + 1f), py + dY * (hl + 1f) - pY * (hwd + 1f),
                body * 0.3f, body * 0.3f, body * 0.32f, 1f);
            quad(batch, px - dX * hl - pX * hwd, py - dY * hl - pY * hwd, px - dX * hl + pX * hwd, py - dY * hl + pY * hwd,
                px + dX * hl + pX * hwd, py + dY * hl + pY * hwd, px + dX * hl - pX * hwd, py + dY * hl - pY * hwd,
                body * 1.05f, body * 1.05f, body * 1.1f, 1f);
            float lw = 2.2f * s + 0.5f;
            quad(batch, px - dX * hl + pX * (hwd - lw), py - dY * hl + pY * (hwd - lw), px - dX * hl + pX * hwd, py - dY * hl + pY * hwd,
                px + dX * hl + pX * hwd, py + dY * hl + pY * hwd, px + dX * hl + pX * (hwd - lw), py + dY * hl + pY * (hwd - lw),
                body * 1.6f, body * 1.6f, body * 1.7f, 1f);
        }
    }

    /** A rectangle lying on the wall: from (u0, w0) to (u1, w1) around the outlet, in the perspective of the wall, moved by (mx, my). */
    private void quadWall(SpriteBatch batch, Entry e, float u0, float w0, float u1, float w1, float mx, float my,
                          float r, float g, float b, float a) {
        quad(batch,
            e.ox + u0 + e.lean * w0 + mx, e.oy + w0 + e.slope * u0 + my,
            e.ox + u0 + e.lean * w1 + mx, e.oy + w1 + e.slope * u0 + my,
            e.ox + u1 + e.lean * w1 + mx, e.oy + w1 + e.slope * u1 + my,
            e.ox + u1 + e.lean * w0 + mx, e.oy + w0 + e.slope * u1 + my,
            r, g, b, a);
    }

    /** Turns from angle a to angle b (degrees) the short way. */
    private float angleLerp(float a, float b, float t) {
        float d = ((b - a + 540f) % 360f) - 180f;
        return a + d * t;
    }

    public void dispose() {
        pixel.dispose();
    }
}
