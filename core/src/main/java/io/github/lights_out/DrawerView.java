package io.github.lights_out;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.utils.Array;

/**
 * The screen that shows what is inside a drawer or a cabinet. Items can be dragged, and some are sharp.
 * There are 7 places to search:
 * 0 and 1 = the two small kitchen drawers (the flashlight is buried in one of them),
 * 2 and 3 = the two bottom kitchen drawers (left and right),
 * 4 and 5 = the two top kitchen cabinets (left and right),
 * 6 = the drawer in the living room.
 * Places 2 to 5 have a shelf (divider) in the middle, so they show two sections.
 * No item picture is used in two different places (except the plates and the mug).
 */
public class DrawerView {
    public static final int BOX_COUNT = 7;
    /** The name of the key for the main doors (key_2.png). It lies in the small kitchen drawer that has no flashlight. */
    public static final String KEY_NAME = "house_key";

    private static final float PANEL_X = 190f;
    private static final float PANEL_Y = 150f;
    private static final float PANEL_W = 900f;
    private static final float PANEL_H = 420f;

    // the shelf (divider) of the top cabinet: the top of the middle board, and the top of the bottom board
    private static final float SHELF_TOP = 368f;
    private static final float SHELF_THICK = 16f;
    private static final float FLOOR_TOP = 166f;

    private static final float DARK_FLASHLIGHT = 0.6f; // the small kitchen drawers: lower = darker = harder to find things
    private static final float DARK_OTHER = 0.9f;      // the other places are easier to see
    private static final float HURT_TIME = 0.4f;       // how long the red flash lasts
    private static final float JOLT_TIME = 0.3f;       // how long the little jolt lasts (a wrong item in the medkit task)
    private static final float JOLT_SIZE = 12f;        // how far the item jumps around during the jolt
    private static final float OVERLAP_STEP = 2f;      // how finely we check if something still lies on the flashlight

    private static final String[] TITLES = {
        "Searching the drawer...", "Searching the drawer...",      // small kitchen drawers
        "Searching the drawer...", "Searching the drawer...",      // bottom kitchen drawers
        "Searching the cabinet...", "Searching the cabinet...",    // top kitchen cabinets
        "Searching the drawer..."                                  // living room drawer
    };

    private final Array<Array<Item>> boxes = new Array<>();
    private final Item flashlight;
    private final int flashlightBox;   // which place the flashlight is buried in (0 or 1)
    private final int keyBox;          // which place holds the key for the main doors (the other small kitchen drawer)
    private final Texture pixel;

    private boolean loaded = false;
    private int open = -1;       // -1 = closed, otherwise which place is open
    private Item dragged = null; // the item being dragged right now
    private float grabDX, grabDY;
    private float hurtTimer = 0f;
    private float joltTimer = 0f;
    private Item joltItem = null;      // the wrong item that is jolting right now
    private boolean flashlightBuried = true;   // true while any item still lies on top of the flashlight

    /** flashlightDrawer: 0 or 1, the kitchen drawer the flashlight is buried in. */
    public DrawerView(int flashlightDrawer) {
        Pixmap pm = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        pm.setColor(Color.WHITE);
        pm.fill();
        pixel = new Texture(pm);
        pm.dispose();

        for (int i = 0; i < BOX_COUNT; i++) boxes.add(new Array<Item>());

        flashlightBox = (flashlightDrawer == 0) ? 0 : 1;
        keyBox = (flashlightBox == 0) ? 1 : 0;
        flashlight = buildBuriedDrawer(boxes.get(flashlightBox));
        buildDecoyDrawer(boxes.get(keyBox));

        buildBottomLeftDrawer(boxes.get(2));
        buildBottomRightDrawer(boxes.get(3));
        buildTopCabinetLeft(boxes.get(4));
        buildTopCabinetRight(boxes.get(5));
        buildLivingDrawer(boxes.get(6));
    }

    /**
     * The flashlight is at the bottom of the pile. The sharp things lie on top of it,
     * and the harmless pills and key cover the only part that is free of sharp things.
     * Item(name, file, dangerous?, x, y, size, rotation). Items are drawn in this order.
     */
    private Item buildBuriedDrawer(Array<Item> list) {
        Item f = new Item("flashlight", "flashlight.png", false, 640, 380, 240, 0);
        list.add(f);
        list.add(new Item("knife", "knife.png", true, 700, 442, 340, 225));
        list.add(new Item("scissors", "scissors.png", true, 749, 307, 260, 270));
        list.add(new Item("screwdriver", "screwdriver.png", true, 646, 312, 310, 180));
        list.add(new Item("pills", "med_pills.png", false, 615, 383, 170, 30));
        list.add(new Item("key", "key_1.png", false, 606, 390, 140, 60));
        // two more sharp things lying across the pile: only their blades hurt, the handles stick out so you can move them
        list.add(new Item("chef_knife", "Knife2.png", true, 800, 465, 340, 90));
        list.add(new Item("butcher_knife", "Butcher_knife.png", true, 830, 245, 340, 90));
        return f;
    }

    /** The other small kitchen drawer: no flashlight. It has a few things, the thermometer and the key for the main doors. */
    private void buildDecoyDrawer(Array<Item> list) {
        list.add(new Item("thermometer", "thermometer.png", false, 320, 370, 215, 0));
        list.add(new Item("fork", "fork.png", true, 800, 330, 230, 60));
        list.add(new Item(KEY_NAME, "key_2.png", false, 460, 400, 150, 25));   // the real key (task 5)
        list.add(new Item("key", "key_3.png", false, 600, 280, 150, -40));
    }

    // Places 2 to 5 have a shelf in the middle. These are the heights (centre) of things standing on it:
    private static final float TOP = SHELF_TOP;     // things on the middle shelf: centre y = TOP + half their height
    private static final float BOTTOM = FLOOR_TOP;  // things on the bottom board: centre y = BOTTOM + half their height

    /**
     * Bottom kitchen drawer on the left: the alcohol, the utensils and a tupperware on the shelf;
     * the casserole, a stack of plates and a mug below.
     */
    private void buildBottomLeftDrawer(Array<Item> list) {
        list.add(new Item("alcohol", "alcohol.png", false, 300, TOP + 92f, 185, 0));
        list.add(new Item("utensils", "Utensils.png", false, 490, TOP + 85f, 170, 0));
        list.add(new Item("tupperware", "Tupperware.png", false, 720, TOP + 85f, 170, 0));
        list.add(new Item("casserole", "Caserole.png", false, 330, BOTTOM + 72f, 205, 0));
        list.add(new Item("plates", "stackedPlates.png", false, 620, BOTTOM + 80f, 190, 0));
        list.add(new Item("mug", "mug.png", false, 860, BOTTOM + 70f, 150, 0));
    }

    /**
     * Bottom kitchen drawer on the right: a stack of plates and the tupperwares on the shelf;
     * another stack of plates and the Mary Kurt frame below.
     */
    private void buildBottomRightDrawer(Array<Item> list) {
        list.add(new Item("plates", "stackedPlates.png", false, 380, TOP + 80f, 190, 0));
        list.add(new Item("tupperware", "Tupperware.png", false, 700, TOP + 85f, 170, 0));
        list.add(new Item("plates", "stackedPlates.png", false, 380, BOTTOM + 80f, 190, 0));
        list.add(new Item("frame_marykurt", "MaryKurt.png", false, 700, BOTTOM + 92f, 250, 0));
    }

    /** Top kitchen cabinet 1 (left): 2 stacks of plates on the shelf; the mug, a casserole and the band-aid below. */
    private void buildTopCabinetLeft(Array<Item> list) {
        list.add(new Item("plates", "stackedPlates.png", false, 430, TOP + 80f, 190, 0));
        list.add(new Item("plates", "stackedPlates.png", false, 700, TOP + 80f, 190, 0));
        list.add(new Item("mug", "mug.png", false, 330, BOTTOM + 70f, 150, 0));
        list.add(new Item("casserole", "Caserole.png", false, 580, BOTTOM + 72f, 205, 0));
        list.add(new Item("bandaid", "bandaid.png", false, 830, BOTTOM + 84f, 168, -6));
    }

    /** Top kitchen cabinet 2 (right): the salt, pepper and a tupperware on the shelf; a stack of plates and a mug below. */
    private void buildTopCabinetRight(Array<Item> list) {
        list.add(new Item("salt", "Salt.png", false, 470, TOP + 76f, 150, 0));
        list.add(new Item("pepper", "Pepper.png", false, 620, TOP + 76f, 150, 0));
        list.add(new Item("tupperware", "Tupperware.png", false, 830, TOP + 85f, 170, 0));
        list.add(new Item("plates", "stackedPlates.png", false, 400, BOTTOM + 80f, 190, 0));
        list.add(new Item("mug", "mug.png", false, 700, BOTTOM + 70f, 150, 0));
    }

    /** The drawer in the living room: the gauze (bandage) and the John Pork picture frame. */
    private void buildLivingDrawer(Array<Item> list) {
        list.add(new Item("bandage", "bandage.png", false, 420, 350, 200, 0));
        list.add(new Item("frame_johnpork", "John_Pork.png", false, 730, 350, 330, 0));
    }

    /**
     * Starts reading the item pictures on a helper thread, so the drawers open without a freeze later.
     * (Opening a drawer for the first time would otherwise stop the game for a moment while ~30 big pictures are read.)
     */
    public void prepareInBackground() {
        // a plain copy of the items, so the helper thread never touches the lists the main thread uses
        Array<Item> all = new Array<>();
        for (int i = 0; i < boxes.size; i++) {
            Array<Item> list = boxes.get(i);
            for (int j = 0; j < list.size; j++) all.add(list.get(j));
        }
        final Item[] snapshot = all.toArray(Item.class);
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                try {
                    for (Item it : snapshot) it.prepare();
                } catch (Exception e) {
                    Gdx.app.error("DrawerView", "Background loading failed (the items load normally instead): " + e);
                }
            }
        }, "drawer-items");
        t.setDaemon(true);
        t.start();
    }

    private void ensureLoaded() {
        if (loaded) return;
        for (Array<Item> list : boxes) for (Item it : list) it.load();
        loaded = true;
    }

    private Array<Item> current() {
        return boxes.get(open);
    }

    private float darkness() {
        return (open == 0 || open == 1) ? DARK_FLASHLIGHT : DARK_OTHER;
    }

    public void open(int box) {
        ensureLoaded();
        open = MathUtils.clamp(box, 0, BOX_COUNT - 1);
        dragged = null;
        updateBuried();
    }

    public void close() {
        open = -1;
        dragged = null;
    }

    public boolean isOpen() { return open >= 0; }
    public boolean isDragging() { return dragged != null; }

    public void takeFlashlight() {
        flashlight.setVisible(false);
        flashlightBuried = false;
    }

    /** Which place holds the key for the main doors (task 5). */
    public int getKeyBox() { return keyBox; }

    /** True while the key for the main doors is still lying in its drawer. */
    public boolean isKeyInDrawer() {
        for (Item it : boxes.get(keyBox)) {
            if (it.isVisible() && it.getName().equals(KEY_NAME)) return true;
        }
        return false;
    }

    /** The key went into the player's bag: it is not in the drawer any more. */
    public void takeKey() {
        for (Item it : boxes.get(keyBox)) {
            if (it.getName().equals(KEY_NAME)) it.setVisible(false);
        }
    }

    /** True while something still lies on top of the flashlight (it cannot be grabbed until all of it is moved away). */
    public boolean isFlashlightBuried() { return flashlightBuried; }

    /** Checks every item of the flashlight's drawer: does any of them still cover a part of the flashlight? */
    private void updateBuried() {
        if (!flashlight.isVisible()) { flashlightBuried = false; return; }
        boolean buried = false;
        for (Item it : boxes.get(flashlightBox)) {
            if (it != flashlight && flashlight.overlaps(it, OVERLAP_STEP)) { buried = true; break; }
        }
        flashlightBuried = buried;
    }

    /** True if the point is on a part of the flashlight that sticks out, but it is still buried under other items. */
    public boolean isOverBuriedFlashlight(float x, float y) {
        return open == flashlightBox && flashlightBuried && flashlight.contains(x, y) && itemAt(x, y) == null;
    }

    /** True if this place still has a medkit material in it that was not collected yet. */
    public boolean hasMaterial(int box) {
        if (box < 0 || box >= BOX_COUNT) return false;
        for (Item it : boxes.get(box)) {
            if (it.isVisible() && MedkitMinigame.isMaterial(it.getName())) return true;
        }
        return false;
    }

    /** Call when the player gets hurt: flashes the screen red. */
    public void hurt() { hurtTimer = HURT_TIME; }

    /** A little jolt: only this item jumps for a moment (used when a wrong item is picked in the medkit task). */
    public void jolt(Item item) {
        joltItem = item;
        joltTimer = JOLT_TIME;
    }

    public void update(float delta) {
        if (hurtTimer > 0f) hurtTimer = Math.max(0f, hurtTimer - delta);
        if (joltTimer > 0f) joltTimer = Math.max(0f, joltTimer - delta);
    }

    public boolean insidePanel(float x, float y) {
        return x >= PANEL_X - 12 && x <= PANEL_X + PANEL_W + 12
            && y >= PANEL_Y - 12 && y <= PANEL_Y + PANEL_H + 12;
    }

    /** The item under the mouse (the top-most one), or null. */
    public Item itemAt(float x, float y) {
        if (open < 0) return null;
        Array<Item> list = current();
        for (int i = list.size - 1; i >= 0; i--) {
            Item it = list.get(i);
            if (it == flashlight && flashlightBuried) continue;   // cannot be clicked until everything is moved off it
            if (it.contains(x, y)) return it;
        }
        return null;
    }

    /** Picks up the item under the mouse and brings it to the front. Returns it (or null). */
    public Item grab(float x, float y) {
        Item it = itemAt(x, y);
        if (it == null) return null;
        dragged = it;
        grabDX = it.getX() - x;
        grabDY = it.getY() - y;
        Array<Item> list = current();
        list.removeValue(it, true);
        list.add(it);
        return it;
    }

    public void dragTo(float x, float y) {
        if (dragged == null) return;
        float nx = MathUtils.clamp(x + grabDX, PANEL_X + 20, PANEL_X + PANEL_W - 20);
        float ny = MathUtils.clamp(y + grabDY, PANEL_Y + 20, PANEL_Y + PANEL_H - 20);
        dragged.setPosition(nx, ny);
        if (open == flashlightBox) updateBuried();
    }

    public void release() {
        dragged = null;
        if (open == flashlightBox) updateBuried();
    }

    public void render(SpriteBatch batch, BitmapFont font) {
        if (open < 0) return;
        batch.begin();

        // dim everything behind
        batch.setColor(0f, 0f, 0f, 0.82f);
        batch.draw(pixel, 0, 0, Main.WORLD_WIDTH, Main.WORLD_HEIGHT);


        // frame and inside
        if (isShelved(open)) {
            drawCabinetBackground(batch);
        } else {
            batch.setColor(0.22f, 0.15f, 0.10f, 1f);
            batch.draw(pixel, PANEL_X - 12, PANEL_Y - 12, PANEL_W + 24, PANEL_H + 24);
            batch.setColor(0.09f, 0.09f, 0.11f, 1f);
            batch.draw(pixel, PANEL_X, PANEL_Y, PANEL_W, PANEL_H);
        }

        // items
        float shade = darkness();
        for (Item it : current()) {
            if (it == joltItem && joltTimer > 0f) {
                // the wrong item jolts: it jumps around a little (and settles down again). Nothing else moves.
                float k = joltTimer / JOLT_TIME;
                float jx = MathUtils.random(-1f, 1f) * JOLT_SIZE * k;
                float jy = MathUtils.random(-1f, 1f) * JOLT_SIZE * k;
                Matrix4 tm = batch.getTransformMatrix();
                tm.translate(jx, jy, 0f);
                batch.setTransformMatrix(tm);
                it.draw(batch, shade);
                tm = batch.getTransformMatrix();
                tm.translate(-jx, -jy, 0f);
                batch.setTransformMatrix(tm);
            } else {
                it.draw(batch, shade);
            }
        }

        // red flash when hurt
        if (hurtTimer > 0f) {
            batch.setColor(0.8f, 0f, 0f, 0.4f * (hurtTimer / HURT_TIME));
            batch.draw(pixel, 0, 0, Main.WORLD_WIDTH, Main.WORLD_HEIGHT);
        }
        batch.setColor(Color.WHITE);

        // labels (above the panel, so the dialogue bar never covers them)
        font.getData().setScale(1.5f);
        font.setColor(0.75f, 0.75f, 0.75f, 1f);
        font.draw(batch, TITLES[open], PANEL_X, PANEL_Y + PANEL_H + 48);
        font.getData().setScale(1.1f);
        font.setColor(0.55f, 0.55f, 0.55f, 1f);
        font.draw(batch, "Drag items to move them. Watch out for sharp edges and tips!   Click outside or press ESC to close.",
            PANEL_X, PANEL_Y + PANEL_H + 26);
        font.getData().setScale(1f);
        font.setColor(Color.WHITE);

        batch.end();
    }

    /** True for the places that have a shelf (divider) in the middle: the bottom drawers and the top cabinets. */
    private static boolean isShelved(int box) {
        return box >= 2 && box <= 5;
    }

    /** The inside of a cabinet or drawer with a divider: pale walls and a shelf board in the middle that splits it into two sections. */
    private void drawCabinetBackground(SpriteBatch batch) {
        // the pale cabinet frame
        batch.setColor(0.46f, 0.47f, 0.51f, 1f);
        batch.draw(pixel, PANEL_X - 12, PANEL_Y - 12, PANEL_W + 24, PANEL_H + 24);
        // the back wall
        batch.setColor(0.20f, 0.21f, 0.25f, 1f);
        batch.draw(pixel, PANEL_X, PANEL_Y, PANEL_W, PANEL_H);
        // the side walls
        batch.setColor(0.27f, 0.28f, 0.32f, 1f);
        batch.draw(pixel, PANEL_X, PANEL_Y, 16f, PANEL_H);
        batch.draw(pixel, PANEL_X + PANEL_W - 16f, PANEL_Y, 16f, PANEL_H);
        // the ceiling shadow
        batch.setColor(0f, 0f, 0f, 0.28f);
        batch.draw(pixel, PANEL_X, PANEL_Y + PANEL_H - 34f, PANEL_W, 34f);

        // the middle shelf: shadow underneath, the front of the board, a bright top edge
        float shelfBottom = SHELF_TOP - SHELF_THICK;
        batch.setColor(0f, 0f, 0f, 0.35f);
        batch.draw(pixel, PANEL_X + 16f, shelfBottom - 26f, PANEL_W - 32f, 26f);
        batch.setColor(0.40f, 0.41f, 0.46f, 1f);
        batch.draw(pixel, PANEL_X, shelfBottom, PANEL_W, SHELF_THICK);
        batch.setColor(0.62f, 0.63f, 0.68f, 1f);
        batch.draw(pixel, PANEL_X, SHELF_TOP - 3f, PANEL_W, 3f);

        // the bottom board
        batch.setColor(0.34f, 0.35f, 0.39f, 1f);
        batch.draw(pixel, PANEL_X, PANEL_Y, PANEL_W, FLOOR_TOP - PANEL_Y);
        batch.setColor(0.58f, 0.59f, 0.64f, 1f);
        batch.draw(pixel, PANEL_X, FLOOR_TOP - 3f, PANEL_W, 3f);
    }

    public void dispose() {
        pixel.dispose();
        for (Array<Item> list : boxes) for (Item it : list) it.dispose();
    }
}
