package io.github.lights_out;

import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.utils.Array;

/** One room: its picture, its doors, and which rooms its screen edges lead to. */
public class Room {
    private final String id;
    private final String displayName;
    private String texturePath;
    private final float brightness;
    private final Array<Hotspot> hotspots = new Array<>();

    private String leftTarget;   // room reached by clicking the left side of the screen
    private String rightTarget;  // room reached by clicking the right side of the screen
    private Texture texture;
    private String leakTexturePath;  // optional picture of this room with its puddle (used while the leak is not stopped)
    private Texture leakTexture;
    private String bucketTexturePath;  // optional picture of this room with its puddle AND the buckets still standing in it (until you take them)
    private Texture bucketTexture;
    private String bucketNoLeakTexturePath;  // optional picture of this room WITHOUT the puddle, with the buckets standing in it (before the leaks task)
    private Texture bucketNoLeakTexture;
    private String openWindowTexturePath;  // optional picture of this room with its window open (while the windows must be closed)
    private Texture openWindowTexture;
    private int leakUntilTask = -1;        // storm rooms: show the "with leak" pictures from the storm until this task is done
    // pictures for rooms with more than one window: bit 0 = first window open, bit 1 = second window open
    // (1 = only the first is open, 2 = only the second, 3 = both)
    private final String[] openMaskPaths = new String[4];
    private final Texture[] openMaskTextures = new Texture[4];

    public Room(String id, String displayName, String texturePath, float brightness) {
        this.id = id;
        this.displayName = displayName;
        this.texturePath = texturePath;
        this.brightness = brightness;
    }

    public void load() {
        texture = Preload.texture(texturePath, false);
        texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        if (leakTexturePath != null) {
            leakTexture = Preload.texture(leakTexturePath, false);
            leakTexture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        }
        if (bucketNoLeakTexturePath != null) {
            bucketNoLeakTexture = Preload.texture(bucketNoLeakTexturePath, false);
            bucketNoLeakTexture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        }
        if (bucketTexturePath != null) {
            bucketTexture = Preload.texture(bucketTexturePath, false);
            bucketTexture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        }
        if (openWindowTexturePath != null) {
            openWindowTexture = Preload.texture(openWindowTexturePath, false);
            openWindowTexture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        }
        for (int i = 0; i < openMaskPaths.length; i++) {
            if (openMaskPaths[i] == null) continue;
            openMaskTextures[i] = Preload.texture(openMaskPaths[i], false);
            openMaskTextures[i].setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        }
    }

    /** Swaps the picture of this room for another one (for example the bedroom without the first aid kit). */
    public void changeTexture(String path) {
        Texture old = texture;
        texturePath = path;
        texture = Preload.texture(path, false);
        texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        if (old != null) old.dispose();
    }

    public void dispose() {
        if (texture != null) texture.dispose();
        if (leakTexture != null) leakTexture.dispose();
        if (bucketTexture != null) bucketTexture.dispose();
        if (bucketNoLeakTexture != null) bucketNoLeakTexture.dispose();
        if (openWindowTexture != null) openWindowTexture.dispose();
        for (Texture t : openMaskTextures) if (t != null) t.dispose();
    }

    public void addHotspot(Hotspot h) { hotspots.add(h); }

    public Hotspot hotspotAt(float x, float y) {
        for (Hotspot h : hotspots) {
            if (h.contains(x, y)) return h;
        }
        return null;
    }

    public String getId() { return id; }
    public String getDisplayName() { return displayName; }
    public float getBrightness() { return brightness; }
    public Texture getTexture() { return texture; }

    /** Gives the room a second picture that already has the puddle drawn in it. */
    public void setLeakTexturePath(String path) { leakTexturePath = path; }
    public Texture getLeakTexture() { return leakTexture; }

    /** Gives the room a picture with the puddle and the buckets (shown until the player takes the buckets). */
    public void setBucketTexturePath(String path) { bucketTexturePath = path; }
    public Texture getBucketTexture() { return bucketTexture; }

    /** Gives the room a picture without the puddle but with the buckets (shown from the start until the leaks task begins). */
    public void setBucketNoLeakTexturePath(String path) { bucketNoLeakTexturePath = path; }
    public Texture getBucketNoLeakTexture() { return bucketNoLeakTexture; }

    /** The room shows the "with leak" pictures (open or closed windows) from the storm until currentTask reaches this. */
    public void setLeakUntilTask(int task) { leakUntilTask = task; }
    public int getLeakUntilTask() { return leakUntilTask; }

    /** Gives the room a picture with its window open (shown while that window is not closed yet). */
    public void setOpenWindowTexturePath(String path) { openWindowTexturePath = path; }
    public Texture getOpenWindowTexture() { return openWindowTexture; }

    /** For a room with two windows: the picture to show when the windows in openMask (1, 2 or 3) are open. */
    public void setOpenWindowTexturePath(int openMask, String path) { openMaskPaths[openMask] = path; }

    /** The picture for this combination of open windows (falls back to the single open-window picture). */
    public Texture getOpenWindowTexture(int openMask) {
        if (openMask >= 0 && openMask < openMaskTextures.length && openMaskTextures[openMask] != null) {
            return openMaskTextures[openMask];
        }
        return openWindowTexture;
    }

    public String getLeftTarget() { return leftTarget; }
    public String getRightTarget() { return rightTarget; }
    public void setLeftTarget(String id) { leftTarget = id; }
    public void setRightTarget(String id) { rightTarget = id; }
}
