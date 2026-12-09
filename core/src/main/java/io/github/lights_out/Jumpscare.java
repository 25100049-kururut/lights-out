package io.github.lights_out;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.MathUtils;

/**
 * The jumpscare: a split second of black, then the face SLAMS onto the screen together with the scream.
 * It shakes violently, flickers white, has a red/blue colour split, and a layer of white noise (TV static)
 * over everything. Then it quickly fades to black.
 */
public class Jumpscare {
    private static final String[] IMAGE_FILES = {"jumpscare_1.png", "jumpscare.png"}; // the first one that exists is used

    private static final float PRE_DELAY = 0.08f;   // a split second of black, then the slam (the scream starts at the same moment)
    private static final float SCARE_TIME = 1.7f;   // how long the face stays on screen
    private static final float FADE_TIME = 0.4f;    // quick fade to black at the end
    private static final float POP_TIME = 0.10f;    // how fast the face slams in
    private static final float POP_SIZE = 0.8f;     // the face starts 80% bigger and snaps back to normal size
    private static final float SHAKE = 30f;         // how hard the face shakes (it calms down a little over time)
    private static final float ZOOM = 0.35f;        // how much closer the face comes (0.35 = 35% bigger)
    private static final float TILT = 1.5f;         // how many degrees the picture jitters left and right
    private static final float SPLIT = 6f;          // how far the red and blue copies of the face are pushed apart
    private static final float NOISE_START = 0.28f; // how strong the white noise is at the start (0 to 1)
    private static final float NOISE_END = 0.10f;   // ... and at the end
    private static final boolean COVER_SCREEN = false; // false = the whole picture fits on screen
    // true = the picture fills the screen (the edges get cut off)

    private static final int NOISE_FRAMES = 8;      // different noise pictures, shown in random order
    private static final int NOISE_W = 192;
    private static final int NOISE_H = 108;

    private final Texture image;
    private final Texture pixel;
    private final Texture[] noise = new Texture[NOISE_FRAMES];
    private Sound sound = null;      // the scream (jumpscare.ogg / .wav / .mp3 in assets)

    private float volume = 1f;       // the game's volume (0 to 1): the scream follows the volume slider
    private boolean active = false;
    private boolean soundPlayed = false;
    private float t = 0f;
    private Texture picture = null;      // another picture for this jumpscare (null = the normal one)
    private float pictureFocus = 0.5f;   // for that picture: which part stays in the middle of the screen (0 = top, 1 = bottom)
    private float pictureFit = 0f;       // for that picture: how tall it is, in screen heights (0 = it fills the screen WIDTH instead)

    public Jumpscare() {
        String file = "jumpscare.png";
        for (String f : IMAGE_FILES) {
            if (Gdx.files.internal(f).exists()) {
                file = f;
                break;
            }
        }
        image = new Texture(Gdx.files.internal(file), true);
        image.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);

        Pixmap pm = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        pm.setColor(Color.WHITE);
        pm.fill();
        pixel = new Texture(pm);
        pm.dispose();

        // the white noise: small pictures full of random grey dots, stretched over the screen (so the dots are big and blocky)
        for (int i = 0; i < NOISE_FRAMES; i++) {
            Pixmap np = new Pixmap(NOISE_W, NOISE_H, Pixmap.Format.RGBA8888);
            for (int y = 0; y < NOISE_H; y++) {
                for (int x = 0; x < NOISE_W; x++) {
                    float g = MathUtils.random();
                    np.setColor(g, g, g, 1f);
                    np.drawPixel(x, y);
                }
            }
            noise[i] = new Texture(np);
            noise[i].setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
            np.dispose();
        }

        String[] names = {"jumpscare.ogg", "jumpscare.wav", "jumpscare.mp3"};
        for (String n : names) {
            if (Gdx.files.internal(n).exists()) {
                sound = Gdx.audio.newSound(Gdx.files.internal(n));
                break;
            }
        }
    }

    public void setVolume(float v) { volume = v; }

    public void start() {
        picture = null;
        pictureFit = 0f;
        active = true;
        soundPlayed = false;
        t = 0f;
    }

    /**
     * A jumpscare with another picture, for example a tall photo. The picture fills the width of the screen and
     * the part at focusY (0 = top, 1 = bottom) stays in the middle. The picture is not disposed here.
     */
    public void start(Texture pic, float focusY) {
        start();
        picture = pic;
        pictureFocus = focusY;
    }

    /**
     * Same, but the picture is not as close: it is pictureHeight screen heights tall (1.25 = a little taller than the
     * screen, so the whole face fits; 2.0 or more = very close). Use this for a tall photo that is too zoomed in.
     */
    public void start(Texture pic, float focusY, float pictureHeight) {
        start(pic, focusY);
        pictureFit = pictureHeight;
    }

    public boolean isActive() { return active; }

    public void update(float delta) {
        if (!active) return;
        t += delta;
        if (!soundPlayed && t >= PRE_DELAY) {   // the scream hits at the same moment as the picture
            soundPlayed = true;
            if (sound != null) sound.play(volume);
        }
        if (t >= PRE_DELAY + SCARE_TIME + FADE_TIME) active = false;
    }

    public void render(SpriteBatch batch) {
        if (!active) return;
        batch.begin();

        // black screen
        batch.setColor(0f, 0f, 0f, 1f);
        batch.draw(pixel, 0, 0, Main.WORLD_WIDTH, Main.WORLD_HEIGHT);

        float s = t - PRE_DELAY;
        if (s >= 0f) {
            float progress = MathUtils.clamp(s / SCARE_TIME, 0f, 1f);

            // the slam: the face starts too big and snaps to its size in a split second, then keeps creeping closer
            float pop = 1f - MathUtils.clamp(s / POP_TIME, 0f, 1f);
            pop = pop * pop;
            Texture img = picture != null ? picture : image;
            boolean cover = picture != null || COVER_SCREEN;   // a special picture always fills the screen width
            float focus = picture != null ? pictureFocus : 0.5f;
            float scaleW = Main.WORLD_WIDTH / img.getWidth();
            float scaleH = Main.WORLD_HEIGHT / img.getHeight();
            float base = cover ? (picture != null ? scaleW : Math.max(scaleW, scaleH)) : Math.min(scaleW, scaleH);
            if (picture != null && pictureFit > 0f) base = Main.WORLD_HEIGHT * pictureFit / img.getHeight();
            float scale = base * (1f + ZOOM * progress + POP_SIZE * pop);
            float imgW = img.getWidth() * scale;
            float imgH = img.getHeight() * scale;

            // violent shake and tilt (extra violent in the first moment)
            float shake = SHAKE * (1f - 0.65f * progress) * (1f + 0.8f * pop);
            float cx = Main.WORLD_WIDTH / 2f + MathUtils.random(-shake, shake);
            float cy = Main.WORLD_HEIGHT / 2f + MathUtils.random(-shake, shake);
            float tilt = MathUtils.random(-TILT, TILT) * (1f - 0.5f * progress);
            float originY = imgH * (1f - focus);   // the part at "focus" stays at the middle of the screen
            float x = cx - imgW / 2f;
            float y = cy - originY;
            int iw = img.getWidth();
            int ih = img.getHeight();

            // a red copy and a blue copy of the face, pushed apart (the glitchy colour split)
            float split = SPLIT * (0.5f + MathUtils.random()) * (1f - 0.5f * progress);
            batch.setColor(1f, 0.15f, 0.15f, 0.35f);
            batch.draw(img, x - split, y, imgW / 2f, originY, imgW, imgH, 1f, 1f, tilt, 0, 0, iw, ih, false, false);
            batch.setColor(0.15f, 1f, 1f, 0.35f);
            batch.draw(img, x + split, y, imgW / 2f, originY, imgW, imgH, 1f, 1f, tilt, 0, 0, iw, ih, false, false);

            // the face itself
            batch.setColor(Color.WHITE);
            batch.draw(img, x, y, imgW / 2f, originY, imgW, imgH, 1f, 1f, tilt, 0, 0, iw, ih, false, false);

            // white noise (TV static) over everything: strong at the start, a bit weaker later, always flickering
            float noiseAlpha = (NOISE_START + (NOISE_END - NOISE_START) * progress) * MathUtils.random(0.75f, 1.15f);
            Texture n = noise[MathUtils.random(NOISE_FRAMES - 1)];
            batch.setColor(1f, 1f, 1f, MathUtils.clamp(noiseAlpha, 0f, 1f));
            batch.draw(n, 0, 0, Main.WORLD_WIDTH, Main.WORLD_HEIGHT, 0, 0, n.getWidth(), n.getHeight(),
                MathUtils.randomBoolean(), MathUtils.randomBoolean());

            // a few bright glitch lines flashing across the screen
            if (MathUtils.random() < 0.3f) {
                for (int i = 0; i < 2; i++) {
                    batch.setColor(1f, 1f, 1f, MathUtils.random(0.04f, 0.12f));
                    batch.draw(pixel, 0, MathUtils.random(Main.WORLD_HEIGHT), Main.WORLD_WIDTH, MathUtils.random(3f, 28f));
                }
            }

            // white strobe flashes in the first moments: on, off, on, off...
            if (s < 0.20f && ((int) (s / 0.045f)) % 2 == 0) {
                batch.setColor(1f, 1f, 1f, 0.45f * (1f - s / 0.20f));
                batch.draw(pixel, 0, 0, Main.WORLD_WIDTH, Main.WORLD_HEIGHT);
            }

            // quick fade to black at the end
            if (s > SCARE_TIME) {
                batch.setColor(0f, 0f, 0f, MathUtils.clamp((s - SCARE_TIME) / FADE_TIME, 0f, 1f));
                batch.draw(pixel, 0, 0, Main.WORLD_WIDTH, Main.WORLD_HEIGHT);
            }
        }

        batch.setColor(Color.WHITE);
        batch.end();
    }

    public void dispose() {
        image.dispose();
        pixel.dispose();
        for (Texture n : noise) if (n != null) n.dispose();
        if (sound != null) sound.dispose();
    }
}
