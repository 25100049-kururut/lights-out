package io.github.lights_out;

import com.badlogic.gdx.math.Rectangle;

/**
 * The buckets that stand in a room until the player takes them (task 3: you need them to catch the leaks).
 * Clicking the buckets takes them. This class only knows where they are and if they were taken.
 */
public class BucketPickup {
    private final String roomId;
    private final Rectangle rect;   // click area (world units)
    private boolean taken = false;

    private BucketPickup(String roomId, Rectangle rect) {
        this.roomId = roomId;
        this.rect = rect;
    }

    /** Positions are pixels in a room picture that is imgW x imgH big (for example the 3840x2160 backgrounds). */
    public static BucketPickup fromImage(String roomId, float x1, float y1, float x2, float y2, float imgW, float imgH) {
        float sx = Main.WORLD_WIDTH / imgW;
        float sy = Main.WORLD_HEIGHT / imgH;
        return new BucketPickup(roomId, new Rectangle(x1 * sx, (imgH - y2) * sy, (x2 - x1) * sx, (y2 - y1) * sy));
    }

    public boolean contains(float x, float y) { return rect.contains(x, y); }

    public String getRoomId() { return roomId; }
    public Rectangle getRect() { return rect; }
    public boolean isTaken() { return taken; }
    public void setTaken(boolean taken) { this.taken = taken; }
}
