package io.github.lights_out;

import com.badlogic.gdx.math.Rectangle;


public class Hotspot {
    private final Rectangle area;
    private final String targetRoom; // room to go to (or null)
    private final String action;     // action name, e.g. "drawer0" (or null)

    public Hotspot(Rectangle area, String targetRoom) {
        this(area, targetRoom, null);
    }

    private Hotspot(Rectangle area, String targetRoom, String action) {
        this.area = area;
        this.targetRoom = targetRoom;
        this.action = action;
    }

    public boolean contains(float x, float y) {
        return area.contains(x, y);
    }

    public String getTargetRoom() { return targetRoom; }
    public String getAction() { return action; }

    private static Rectangle rectFromImage(float x1, float y1, float x2, float y2) {
        float sx = Main.WORLD_WIDTH / 1920f;
        float sy = Main.WORLD_HEIGHT / 953f;
        return new Rectangle(x1 * sx, (953f - y2) * sy, (x2 - x1) * sx, (y2 - y1) * sy);
    }


    private static Rectangle rectFromImage(float x1, float y1, float x2, float y2, float imgW, float imgH) {
        float sx = Main.WORLD_WIDTH / imgW;
        float sy = Main.WORLD_HEIGHT / imgH;
        return new Rectangle(x1 * sx, (imgH - y2) * sy, (x2 - x1) * sx, (y2 - y1) * sy);
    }


    public static Hotspot fromImage(float x1, float y1, float x2, float y2, String target, float imgW, float imgH) {
        return new Hotspot(rectFromImage(x1, y1, x2, y2, imgW, imgH), target, null);
    }


    public static Hotspot actionFromImage(float x1, float y1, float x2, float y2, String action, float imgW, float imgH) {
        return new Hotspot(rectFromImage(x1, y1, x2, y2, imgW, imgH), null, action);
    }


    public static Hotspot fromImage(float x1, float y1, float x2, float y2, String target) {
        return new Hotspot(rectFromImage(x1, y1, x2, y2), target, null);
    }


    public static Hotspot actionFromImage(float x1, float y1, float x2, float y2, String action) {
        return new Hotspot(rectFromImage(x1, y1, x2, y2), null, action);
    }
}
