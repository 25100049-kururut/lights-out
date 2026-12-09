package io.github.lights_out;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.IntArray;

/**
 * Task 7: pack the emergency kit.
 * Every material has an outline inside the open medkit. Drag each material into its own outline.
 * Dropping it in the wrong outline is a mistake. Dropping it anywhere else just sends it back to the tray.
 */
public class MedkitMinigame {
    // ---- the six materials: name, label (for dialogue), picture ----
    public static final String[] NAMES = {"pills", "thermometer", "alcohol", "matches", "bandage", "bandaid"};
    public static final String[] LABELS = {
        "the pills", "a thermometer", "a bottle of alcohol", "a box of matches", "a roll of bandage", "a pack of band-aids"
    };
    private static final String[] FILES = {
        "med_pills.png", "thermometer.png", "alcohol.png", "match.png", "bandage.png", "bandaid.png"
    };

    // ---- where each outline sits inside the open medkit (share of the kit picture, y counted from the top) ----
    private static final float[] SLOT_FX = {0.74f, 0.40f, 0.30f, 0.50f, 0.50f, 0.72f};
    private static final float[] SLOT_FY = {0.70f, 0.295f, 0.68f, 0.80f, 0.60f, 0.295f};
    private static final float[] SLOT_ROT = {0f, -57f, 0f, 0f, 0f, 0f};          // degrees
    private static final float[] LONG_SIDE = {112f, 157f, 200f, 100f, 118f, 108f}; // size of each item inside the kit

    // ---- the medkit on screen (world units) ----
    private static final float KIT_CX = 470f, KIT_CY = 365f, KIT_S = 600f;      // the open kit picture is a square
    private static final float OPEN_CENTER_X = 858f, OPEN_CENTER_Y = 815.5f, OPEN_SIZE = 1653f; // where the kit is inside that picture
    private static final float CLOSED_W = 1600f, CLOSED_H = 1652f;               // the closed kit picture
    private static final float CLOSED_CX = 796f, CLOSED_CY = 824.5f, CLOSED_BODY_W = 1281f;
    private static final float CLOSED_SHOWN_W = 440f;                            // how wide the closed kit is drawn

    // ---- the tray on the right ----
    private static final float TRAY_X = 800f, TRAY_Y = 150f, TRAY_W = 400f, TRAY_H = 480f;
    private static final float[] TRAY_COL = {900f, 1100f};
    private static final float[] TRAY_ROW = {525f, 380f, 235f};
    private static final float TRAY_SCALE = 0.7f;   // items are smaller in the tray

    private static final int MAX_PIXELS = 300;       // pictures are shrunk to this size when loaded
    private static final float SPECK_LIMIT = 0.02f;  // pieces smaller than this share of the main shape are erased
    private static final int EDGE = 3;               // thickness of the outline (in picture pixels)

    private static final float FLASH_TIME = 0.45f;   // red flash after a wrong outline
    private static final float FINISH_DELAY = 1.6f;  // pause while the kit closes

    private static class Piece {
        int index;
        Texture tex, outline;
        int tw, th;                  // size of the trimmed picture in pixels
        float unit;                  // world units per picture pixel (at full size)
        float x, y, rot, scale;      // where it is right now (centre), rotation, size factor
        float tx, ty, trot, tscale;  // where it is heading
        float homeX, homeY;          // its place in the tray
        boolean placed;
    }

    private final GlyphLayout layout = new GlyphLayout();
    private final Array<Piece> pieces = new Array<>();   // in draw order (the last one is on top)
    private final float[] slotX = new float[NAMES.length];
    private final float[] slotY = new float[NAMES.length];
    private final float[] slotR = new float[NAMES.length];   // how close a drop must be to count as "in" the outline
    private final float[] slotBad = new float[NAMES.length]; // red flash of an outline after a wrong drop

    private Texture pixel, kitOpen, kitClosed;
    private boolean loaded = false;

    // The slow part of loading (reading the 6 big pictures, shrinking them, erasing specks, making the outlines)
    // is done on a helper thread long before the minigame opens, so clicking the medkit does not freeze the game.
    private final Pixmap[] prepSprite = new Pixmap[NAMES.length];
    private final Pixmap[] prepEdge = new Pixmap[NAMES.length];
    private Thread prepThread = null;

    private boolean active = false;
    private boolean closing = false;
    private float finishTimer = 0f;
    private float openAmt = 0f;      // 0 = kit closed, 1 = kit open
    private float flash = 0f;
    private float time = 0f;

    private Piece dragged = null;
    private float grabOX, grabOY;

    private int placedCount = 0;
    private int placedPending = 0;
    private int failsPending = 0;
    private String lastWrong = "";
    private boolean finishedEvent = false;

    // ---------- helpers other classes can use ----------

    /** Which material this item name is (0 to 5), or -1 if it is not a medkit material. */
    public static int indexOf(String name) {
        for (int i = 0; i < NAMES.length; i++) if (NAMES[i].equals(name)) return i;
        return -1;
    }

    public static boolean isMaterial(String name) {
        return indexOf(name) >= 0;
    }

    // ---------- loading ----------

    /** Starts the slow part of loading on a helper thread (call this when the game screen starts). */
    public void prepareInBackground() {
        if (prepThread != null || loaded) return;
        prepThread = new Thread(new Runnable() {
            @Override public void run() {
                try {
                    for (int i = 0; i < NAMES.length; i++) {
                        Pixmap sprite = loadTrimmed(FILES[i]);
                        Pixmap edge = makeOutline(sprite);
                        synchronized (prepSprite) {
                            prepSprite[i] = sprite;
                            prepEdge[i] = edge;
                        }
                    }
                } catch (Exception e) {
                    Gdx.app.error("MedkitMinigame", "Background loading failed (it loads normally instead): " + e);
                }
            }
        }, "medkit-prep");
        prepThread.setDaemon(true);
        prepThread.start();
    }

    private void ensureLoaded() {
        if (loaded) return;
        loaded = true;

        // if the helper thread is still busy (it normally finished long ago), wait for it: faster than doing it twice
        if (prepThread != null) {
            try { prepThread.join(); } catch (InterruptedException ignored) { }
        }

        Pixmap pm = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        pm.setColor(Color.WHITE);
        pm.fill();
        pixel = new Texture(pm);
        pm.dispose();

        kitOpen = Preload.texture("medkit_open.png", true);     // (already loaded in the background)
        kitOpen.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);
        kitClosed = Preload.texture("medkit_close.png", true);
        kitClosed.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);

        float left = KIT_CX - KIT_S / 2f;
        float top = KIT_CY + KIT_S / 2f;
        for (int i = 0; i < NAMES.length; i++) {
            slotX[i] = left + SLOT_FX[i] * KIT_S;
            slotY[i] = top - SLOT_FY[i] * KIT_S;
        }
        // an outline's catching area: half the item's size, but never more than half the way to the next outline
        for (int i = 0; i < NAMES.length; i++) {
            float nearest = Float.MAX_VALUE;
            for (int j = 0; j < NAMES.length; j++) {
                if (j == i) continue;
                float dx = slotX[i] - slotX[j], dy = slotY[i] - slotY[j];
                nearest = Math.min(nearest, (float) Math.sqrt(dx * dx + dy * dy));
            }
            slotR[i] = Math.min(0.5f * LONG_SIDE[i], 0.48f * nearest);
        }

        // the tray places, shuffled so the order is different every game
        int[] cells = {0, 1, 2, 3, 4, 5};
        for (int i = cells.length - 1; i > 0; i--) {
            int j = MathUtils.random(i);
            int t = cells[i];
            cells[i] = cells[j];
            cells[j] = t;
        }

        for (int i = 0; i < NAMES.length; i++) {
            Pixmap sprite, edge;
            synchronized (prepSprite) {   // the helper thread already made these (if not: do it now, the slow way)
                sprite = prepSprite[i];
                edge = prepEdge[i];
                prepSprite[i] = null;
                prepEdge[i] = null;
            }
            if (sprite == null || edge == null) {
                sprite = loadTrimmed(FILES[i]);
                edge = makeOutline(sprite);
            }

            Piece p = new Piece();
            p.index = i;
            p.tw = sprite.getWidth();
            p.th = sprite.getHeight();
            p.unit = LONG_SIDE[i] / Math.max(p.tw, p.th);
            p.tex = new Texture(sprite, true);
            p.tex.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);
            p.outline = new Texture(edge, true);
            p.outline.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);
            sprite.dispose();
            edge.dispose();

            int cell = cells[i];
            p.homeX = TRAY_COL[cell % 2];
            p.homeY = TRAY_ROW[cell / 2];
            p.x = p.tx = p.homeX;
            p.y = p.ty = p.homeY;
            p.rot = p.trot = 0f;
            p.scale = p.tscale = TRAY_SCALE;
            pieces.add(p);
        }
    }

    /** Loads a picture, shrinks it, erases stray specks and crops the empty space around it. */
    private static Pixmap loadTrimmed(String file) {
        Pixmap big = new Pixmap(Gdx.files.internal(file));
        float s = Math.min(1f, (float) MAX_PIXELS / Math.max(big.getWidth(), big.getHeight()));
        int sw = Math.max(1, Math.round(big.getWidth() * s));
        int sh = Math.max(1, Math.round(big.getHeight() * s));

        Pixmap small = new Pixmap(sw, sh, Pixmap.Format.RGBA8888);
        small.setBlending(Pixmap.Blending.None);
        small.setFilter(Pixmap.Filter.BiLinear);
        small.drawPixmap(big, 0, 0, big.getWidth(), big.getHeight(), 0, 0, sw, sh);
        big.dispose();

        removeSpecks(small, sw, sh);

        int minX = sw, minY = sh, maxX = -1, maxY = -1;
        for (int y = 0; y < sh; y++) {
            for (int x = 0; x < sw; x++) {
                if ((small.getPixel(x, y) & 0xff) > 40) {
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                }
            }
        }
        if (maxX < 0) { minX = 0; minY = 0; maxX = sw - 1; maxY = sh - 1; }

        int w = maxX - minX + 1;
        int h = maxY - minY + 1;
        Pixmap out = new Pixmap(w, h, Pixmap.Format.RGBA8888);
        out.setBlending(Pixmap.Blending.None);
        out.drawPixmap(small, 0, 0, minX, minY, w, h);
        small.dispose();
        return out;
    }

    /** Erases tiny pieces that are not connected to the main shape (stray dots and lines). */
    private static void removeSpecks(Pixmap pm, int width, int height) {
        int[] label = new int[width * height];
        IntArray sizes = new IntArray();
        IntArray stack = new IntArray();

        for (int start = 0; start < width * height; start++) {
            int sx = start % width;
            int sy = start / width;
            if (label[start] != 0 || (pm.getPixel(sx, sy) & 0xff) <= 40) continue;

            int id = sizes.size + 1;
            int count = 0;
            stack.clear();
            stack.add(start);
            label[start] = id;
            while (stack.size > 0) {
                int p = stack.pop();
                count++;
                int px = p % width;
                int py = p / width;
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        int nx = px + dx;
                        int ny = py + dy;
                        if (nx < 0 || ny < 0 || nx >= width || ny >= height) continue;
                        int n = ny * width + nx;
                        if (label[n] != 0 || (pm.getPixel(nx, ny) & 0xff) <= 40) continue;
                        label[n] = id;
                        stack.add(n);
                    }
                }
            }
            sizes.add(count);
        }

        int biggest = 0;
        for (int i = 0; i < sizes.size; i++) biggest = Math.max(biggest, sizes.get(i));

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int id = label[y * width + x];
                if (id != 0 && sizes.get(id - 1) < biggest * SPECK_LIMIT) pm.drawPixel(x, y, 0);
            }
        }
    }

    /** Makes the outline of a picture: a bright line around its shape and a faint fill inside. */
    private static Pixmap makeOutline(Pixmap src) {
        int w = src.getWidth(), h = src.getHeight();
        boolean[] solid = new boolean[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) solid[y * w + x] = (src.getPixel(x, y) & 0xff) > 40;
        }

        Pixmap out = new Pixmap(w, h, Pixmap.Format.RGBA8888);
        out.setBlending(Pixmap.Blending.None);
        int edgeColor = Color.rgba8888(0.82f, 0.94f, 1f, 0.95f);
        int fillColor = Color.rgba8888(1f, 1f, 1f, 0.16f);

        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (!solid[y * w + x]) {
                    out.drawPixel(x, y, 0);
                    continue;
                }
                boolean edge = false;
                for (int dy = -EDGE; dy <= EDGE && !edge; dy++) {
                    for (int dx = -EDGE; dx <= EDGE; dx++) {
                        int nx = x + dx, ny = y + dy;
                        if (nx < 0 || ny < 0 || nx >= w || ny >= h || !solid[ny * w + nx]) {
                            edge = true;
                            break;
                        }
                    }
                }
                out.drawPixel(x, y, edge ? edgeColor : fillColor);
            }
        }
        return out;
    }

    // ---------- open / close ----------

    public void open() {
        ensureLoaded();
        active = true;
        closing = false;
        dragged = null;
        flash = 0f;
        openAmt = 0f;                 // the lid opens when the minigame starts
        for (Piece p : pieces) if (!p.placed) sendHome(p);
    }

    public void close() {
        if (dragged != null) sendHome(dragged);
        dragged = null;
        active = false;
    }

    public boolean isActive() { return active; }
    public boolean isDone() { return placedCount >= NAMES.length; }
    public int placedCount() { return placedCount; }

    /** How many materials were put in their outline since the last time this was asked. */
    public int takePlaced() {
        int n = placedPending;
        placedPending = 0;
        return n;
    }

    /** How many wrong outlines were used since the last time this was asked. */
    public int takeFails() {
        int n = failsPending;
        failsPending = 0;
        return n;
    }

    /** The label of the last material that was put in the wrong outline. */
    public String getLastWrong() { return lastWrong; }

    /** True once, when the last material is in place. */
    public boolean takeFinished() {
        boolean f = finishedEvent;
        finishedEvent = false;
        return f;
    }

    // ---------- the mouse ----------

    private float halfW(Piece p) { return p.tw * p.unit * p.scale / 2f; }
    private float halfH(Piece p) { return p.th * p.unit * p.scale / 2f; }

    private Piece pieceAt(float x, float y) {
        for (int i = pieces.size - 1; i >= 0; i--) {
            Piece p = pieces.get(i);
            if (p.placed) continue;
            if (Math.abs(x - p.x) <= halfW(p) && Math.abs(y - p.y) <= halfH(p)) return p;
        }
        return null;
    }

    /** True if the mouse is over a material that can be picked up (for the hand cursor). */
    public boolean isOverPiece(float x, float y) {
        return active && !closing && (dragged != null || pieceAt(x, y) != null);
    }

    private void sendHome(Piece p) {
        p.tx = p.homeX;
        p.ty = p.homeY;
        p.trot = 0f;
        p.tscale = TRAY_SCALE;
    }

    private void drop(Piece p) {
        // which outline is the nearest, and is the piece inside its catching area?
        int best = -1;
        float bestD = Float.MAX_VALUE;
        for (int i = 0; i < NAMES.length; i++) {
            float dx = p.x - slotX[i], dy = p.y - slotY[i];
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            if (d < bestD) {
                bestD = d;
                best = i;
            }
        }

        if (best < 0 || bestD > slotR[best]) {   // dropped somewhere else: back to the tray, no mistake
            sendHome(p);
            return;
        }

        if (best == p.index) {                   // the right outline
            p.placed = true;
            p.tx = slotX[best];
            p.ty = slotY[best];
            p.trot = SLOT_ROT[best];
            p.tscale = 1f;
            placedCount++;
            placedPending++;
            if (placedCount >= NAMES.length) {
                closing = true;
                finishTimer = FINISH_DELAY;
                finishedEvent = true;
            }
        } else {                                 // the wrong outline: a mistake
            failsPending++;
            lastWrong = LABELS[p.index];
            slotBad[best] = FLASH_TIME;
            flash = FLASH_TIME;
            sendHome(p);
        }
    }

    public void update(float delta, float mx, float my, boolean pressed, boolean held) {
        if (!active) return;
        time += delta;
        if (flash > 0f) flash = Math.max(0f, flash - delta);
        for (int i = 0; i < slotBad.length; i++) if (slotBad[i] > 0f) slotBad[i] = Math.max(0f, slotBad[i] - delta);

        // the lid opens, or closes at the end
        if (closing) openAmt = Math.max(0f, openAmt - delta * 1.6f);
        else openAmt = Math.min(1f, openAmt + delta * 2.2f);

        // everything glides to where it is heading
        float k = Math.min(1f, 16f * delta);
        for (Piece p : pieces) {
            if (p == dragged) continue;
            p.x += (p.tx - p.x) * k;
            p.y += (p.ty - p.y) * k;
            p.rot += (p.trot - p.rot) * k;
            p.scale += (p.tscale - p.scale) * k;
        }

        if (closing) {
            finishTimer -= delta;
            if (finishTimer <= 0f) active = false;
            return;
        }

        if (dragged == null) {
            if (pressed && openAmt > 0.7f) {
                Piece p = pieceAt(mx, my);
                if (p != null) {
                    dragged = p;
                    grabOX = p.x - mx;
                    grabOY = p.y - my;
                    p.tscale = 1f;
                    p.trot = 0f;
                    pieces.removeValue(p, true);   // bring it to the front
                    pieces.add(p);
                }
            }
        } else {
            // the piece follows the mouse, and grows to its full size
            dragged.x = MathUtils.clamp(mx + grabOX, 40f, Main.WORLD_WIDTH - 40f);
            dragged.y = MathUtils.clamp(my + grabOY, 60f, Main.WORLD_HEIGHT - 40f);
            dragged.scale += (1f - dragged.scale) * k;
            dragged.rot += (0f - dragged.rot) * k;
            if (!held) {
                Piece p = dragged;
                dragged = null;
                drop(p);
            }
        }
    }

    // ---------- drawing ----------

    private void drawPiece(SpriteBatch batch, Texture tex, Piece p, float x, float y, float rot, float scale, float alpha) {
        float w = p.tw * p.unit * scale;
        float h = p.th * p.unit * scale;
        batch.setColor(1f, 1f, 1f, alpha);
        batch.draw(tex, x - w / 2f, y - h / 2f, w / 2f, h / 2f, w, h, 1f, 1f, rot, 0, 0, p.tw, p.th, false, false);
    }

    public void render(SpriteBatch batch, BitmapFont font) {
        if (!active) return;
        batch.begin();

        // dim everything behind
        batch.setColor(0f, 0f, 0f, 0.9f);
        batch.draw(pixel, 0, 0, Main.WORLD_WIDTH, Main.WORLD_HEIGHT);

        // the medkit: the closed one fades into the open one (and back at the end)
        float closedScale = CLOSED_SHOWN_W / CLOSED_BODY_W;
        float openCx = KIT_CX + (OPEN_CENTER_X - OPEN_SIZE / 2f) / OPEN_SIZE * KIT_S;
        float openCy = KIT_CY - (OPEN_CENTER_Y - OPEN_SIZE / 2f) / OPEN_SIZE * KIT_S;
        if (openAmt < 1f) {
            batch.setColor(1f, 1f, 1f, 1f - openAmt);
            batch.draw(kitClosed, openCx - CLOSED_CX * closedScale, openCy - (CLOSED_H - CLOSED_CY) * closedScale,
                CLOSED_W * closedScale, CLOSED_H * closedScale);
        }
        if (openAmt > 0f) {
            batch.setColor(1f, 1f, 1f, openAmt);
            batch.draw(kitOpen, KIT_CX - KIT_S / 2f, KIT_CY - KIT_S / 2f, KIT_S, KIT_S);
        }

        // the outlines (only the ones that are still empty)
        float pulse = 0.65f + 0.3f * MathUtils.sin(time * 4f);
        for (Piece p : pieces) {
            if (p.placed) continue;
            int i = p.index;
            if (slotBad[i] > 0f) batch.setColor(1f, 0.25f, 0.25f, openAmt);
            else batch.setColor(1f, 1f, 1f, pulse * openAmt);
            float w = p.tw * p.unit, h = p.th * p.unit;
            batch.draw(p.outline, slotX[i] - w / 2f, slotY[i] - h / 2f, w / 2f, h / 2f, w, h, 1f, 1f, SLOT_ROT[i],
                0, 0, p.tw, p.th, false, false);
        }

        // the tray
        if (!closing) {
            batch.setColor(0.35f, 0.3f, 0.3f, 1f);
            batch.draw(pixel, TRAY_X - 4, TRAY_Y - 4, TRAY_W + 8, TRAY_H + 8);
            batch.setColor(0.17f, 0.18f, 0.22f, 1f);
            batch.draw(pixel, TRAY_X, TRAY_Y, TRAY_W, TRAY_H);
        }

        // the materials: the ones in place first, then the others, the dragged one on top
        for (Piece p : pieces) {
            if (p.placed) drawPiece(batch, p.tex, p, p.x, p.y, p.rot, p.scale, openAmt);
        }
        if (!closing) {
            for (Piece p : pieces) {
                if (!p.placed) drawPiece(batch, p.tex, p, p.x, p.y, p.rot, p.scale, 1f);
            }
        }

        // red flash after a wrong outline
        if (flash > 0f) {
            batch.setColor(0.9f, 0.05f, 0.05f, 0.35f * flash / FLASH_TIME);
            batch.draw(pixel, 0, 0, Main.WORLD_WIDTH, Main.WORLD_HEIGHT);
        }
        batch.setColor(Color.WHITE);

        // texts
        font.getData().setScale(2f);
        font.setColor(Color.WHITE);
        layout.setText(font, "Pack the medkit!");
        font.draw(batch, "Pack the medkit!", (Main.WORLD_WIDTH - layout.width) / 2f, 706);

        font.getData().setScale(1.1f);
        font.setColor(0.65f, 0.65f, 0.65f, 1f);
        String hint = "Drag each item into its own outline. A wrong outline is a mistake!   ESC = leave";
        layout.setText(font, hint);
        font.draw(batch, hint, (Main.WORLD_WIDTH - layout.width) / 2f, 676);

        if (!closing) {
            font.getData().setScale(1.3f);
            font.setColor(0.75f, 0.75f, 0.75f, 1f);
            font.draw(batch, "MATERIALS  " + placedCount + " / " + NAMES.length, TRAY_X + 16f, TRAY_Y + TRAY_H - 14f);
        } else {
            font.getData().setScale(2.5f);
            font.setColor(0.5f, 1f, 0.6f, 1f);
            layout.setText(font, "Kit packed!");
            font.draw(batch, "Kit packed!", KIT_CX - layout.width / 2f, 640f);
        }

        font.getData().setScale(1f);
        font.setColor(Color.WHITE);
        batch.end();
    }

    public void dispose() {
        synchronized (prepSprite) {   // pictures that were prepared but never used
            for (int i = 0; i < NAMES.length; i++) {
                if (prepSprite[i] != null) { prepSprite[i].dispose(); prepSprite[i] = null; }
                if (prepEdge[i] != null) { prepEdge[i].dispose(); prepEdge[i] = null; }
            }
        }
        if (!loaded) return;
        pixel.dispose();
        kitOpen.dispose();
        kitClosed.dispose();
        for (Piece p : pieces) {
            p.tex.dispose();
            p.outline.dispose();
        }
    }
}
