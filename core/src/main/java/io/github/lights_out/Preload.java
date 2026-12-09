package io.github.lights_out;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;

/**
 * Loads the big room pictures in the BACKGROUND while the player is in the menu and in the opening scene,
 * so the game does not freeze (and the storm sound does not stutter) when the game starts.
 *
 * How it works:
 * 1. A helper thread reads and decodes the picture files (this is the slow part and needs no graphics card).
 * 2. Main.render() calls update() every frame. update() sends ONE finished picture to the graphics card per frame.
 * 3. When a room asks for a picture with Preload.texture(), it gets the ready one. If it is not ready yet,
 *    the picture is simply loaded the normal (slow) way, so nothing can break.
 */
public final class Preload {
    private Preload() { }

    private static final class Job {
        final String file;
        final boolean mipmap;
        Job(String file, boolean mipmap) { this.file = file; this.mipmap = mipmap; }
        String key() { return Preload.key(file, mipmap); }
    }

    private static final class Decoded {
        final Job job;
        final Pixmap pixmap;
        Decoded(Job job, Pixmap pixmap) { this.job = job; this.pixmap = pixmap; }
    }

    // only 2 decoded pictures wait at the same time, so the helper thread never fills up the memory
    private static final BlockingQueue<Decoded> decoded = new ArrayBlockingQueue<>(2);
    private static final List<Job> pending = new ArrayList<>();      // jobs not started yet (guarded by 'pending')
    private static final Set<String> skip = new HashSet<>();         // jobs somebody already loaded the slow way (guarded by 'pending')
    private static final Map<String, Texture> ready = new HashMap<>();   // finished pictures (main thread only)
    private static Thread worker;

    private static String key(String file, boolean mipmap) { return file + (mipmap ? "#m" : "#n"); }

    /** Every big picture the game screen needs right at the start. Call once at the start of the program. */
    public static void queueGameAssets() {
        // the rooms
        queue("bedroom_cw_with_firstaid.png", false);
        queue("bedroom_ow_with_firstaid.png", false);
        queue("bedroom_cw_no_firstaid.png", false);   // the bedroom after the first aid kit is packed (task 7)
        queue("kitchen_cw_no_leak.png", false);
        queue("kitchen_cw_with_leak.png", false);
        queue("kitchen_ow_with_leak.png", false);
        queue("storageroom1_no_leak.png", false);
        queue("storageroom1_with_leak.png", false);
        queue("storageroom1_with_leak_with_buckets.png", false);
        queue("storageroom1_no_leak_with_buckets.png", false);   // the buckets are in the room from the very start
        queue("livingroom_cw_no_leak.png", false);
        queue("livingroom_cw_with_leak.png", false);
        queue("livingroom_first_ow_with_leak.png", false);
        queue("livingroom_second_ow_with_leak.png", false);
        queue("livingroom_both_ow_with_leak.png", false);
        queue("storageroom2_no_leak.png", false);
        queue("storageroom2_with_leak.png", false);
        // the window frames and the matches on the table
        for (int i = 0; i < 5; i++) queue("window_" + i + ".png", true);
        queue("match.png", true);
        queue("medkit_open.png", true);    // the medkit minigame (task 7)
        queue("medkit_close.png", true);
        // the pictures of the minigames (they are all created when the game screen starts)
        queue("bottomdoor.png", true);
        queue("bottomdoor_water.png", true);
        queue("bottomdoor_towel.png", true);
        queue("cloth_not_picked_up.png", true);
        queue("cloth_picked_up.png", true);
        queue("leak_bucket.png", true);
        queue("water_puddle.png", true);
        for (int i = 1; i <= 8; i++) queue("water_drop_" + i + ".png", true);
        for (int i = 1; i <= 3; i++) queue("doorknob_" + i + ".png", true);
    }

    /** Asks the helper thread to decode a picture. Safe to call many times for the same picture. */
    public static void queue(String file, boolean mipmap) {
        if (!Gdx.files.internal(file).exists()) return;
        String k = key(file, mipmap);
        if (ready.containsKey(k)) return;
        synchronized (pending) {
            for (Job j : pending) if (j.key().equals(k)) return;
            skip.remove(k);
            pending.add(new Job(file, mipmap));
            if (worker == null) {
                worker = new Thread(new Runnable() {
                    @Override public void run() { work(); }
                }, "preload");
                worker.setDaemon(true);   // it never keeps the program open
                worker.start();
            }
            pending.notifyAll();
        }
    }

    /** The helper thread: decodes one picture after the other, forever, as new jobs arrive. */
    private static void work() {
        while (true) {
            Job job;
            synchronized (pending) {
                while (pending.isEmpty()) {
                    try { pending.wait(); } catch (InterruptedException e) { return; }
                }
                job = pending.remove(0);
                if (skip.remove(job.key())) continue;   // already loaded the slow way
            }
            try {
                Pixmap pm = new Pixmap(Gdx.files.internal(job.file));   // the slow part, no graphics card needed
                decoded.put(new Decoded(job, pm));                       // waits here while 2 pictures are already waiting
            } catch (Exception e) {
                Gdx.app.error("Preload", "Could not preload " + job.file + ": " + e);
            }
        }
    }

    /** Call once per frame from the main thread: sends one finished picture to the graphics card. */
    public static void update() {
        Decoded d = decoded.poll();
        if (d == null) return;
        boolean wasSkipped;
        synchronized (pending) { wasSkipped = skip.remove(d.job.key()); }
        if (wasSkipped || ready.containsKey(d.job.key())) {
            d.pixmap.dispose();
            return;
        }
        ready.put(d.job.key(), new Texture(d.pixmap, d.job.mipmap));
        d.pixmap.dispose();
    }

    /** True while pictures are still being loaded in the background. */
    public static boolean isBusy() {
        synchronized (pending) { return !pending.isEmpty() || !decoded.isEmpty(); }
    }

    /**
     * Gives a ready-made texture (the caller must dispose it later, like any texture).
     * If it is not ready yet, it is loaded the normal way (slower, but it always works).
     */
    public static Texture texture(String file, boolean mipmap) {
        String k = key(file, mipmap);
        Texture t = ready.remove(k);
        if (t != null) return t;
        synchronized (pending) { skip.add(k); }   // the helper thread must not load it again
        return new Texture(Gdx.files.internal(file), mipmap);
    }
}
