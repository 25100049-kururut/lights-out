package io.github.lights_out;

/** A puddle on the floor. Clicking it starts the "catch the water drops" minigame. */
public class Leak {
    private static final float PUDDLE_ASPECT = 461f / 598f; // height / width of water_puddle.png

    private final String roomId;
    private final float x, y;          // centre of the puddle (world units)
    private final float width, height;
    private final float hitWidth, hitHeight;   // the click area (usually the same as the puddle)
    private boolean done = false;

    public Leak(String roomId, float x, float y, float width) {
        this(roomId, x, y, width, width, width * PUDDLE_ASPECT);
    }

    /**
     * Same, but with its own click area. For a room picture whose puddle is long and flat,
     * where the normal puddle shape would reach too far above and below it.
     * (width still decides how big the small bucket is that replaces the puddle.)
     */
    public Leak(String roomId, float x, float y, float width, float hitWidth, float hitHeight) {
        this.roomId = roomId;
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = width * PUDDLE_ASPECT;
        this.hitWidth = hitWidth;
        this.hitHeight = hitHeight;
    }

    public boolean contains(float px, float py) {
        return Math.abs(px - x) <= hitWidth / 2f + 12f && Math.abs(py - y) <= hitHeight / 2f + 12f;
    }

    public String getRoomId() { return roomId; }
    public float getX() { return x; }
    public float getY() { return y; }
    public float getWidth() { return width; }
    public float getHeight() { return height; }
    public boolean isDone() { return done; }
    public void setDone(boolean done) { this.done = done; }
}
