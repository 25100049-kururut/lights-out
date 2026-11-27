package io.github.lights_out;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Music;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.math.MathUtils;

import java.util.HashMap;
import java.util.Map;

/**
 * All the sound of the game in one place: the looping storm recording (storm_loop.ogg: rain, wind and
 * thunder in one real recording), the lightning crack and thunder clap that come with each flash,
 * the heartbeat, and short sound effects.
 *
 * One SoundManager lives in Main, so the ambience keeps playing when the screen changes.
 * A missing sound file is simply skipped (the game never crashes because of audio).
 */
public class SoundManager {
    private static final String[] THUNDER = {"thunder_1.wav", "thunder_2.wav", "thunder_3.wav"};
    private static final String[] LIGHTNING = {"sfx_lightning_1", "sfx_lightning_2", "sfx_lightning_3"};
    private static final String[] WHISPERS = {
        "sfx_whisper_1", "sfx_whisper_2", "sfx_whisper_3", "sfx_whisper_4", "sfx_whisper_5"
    };
    private static final String[] EFFECTS = {
        // general
        "sfx_power_down", "sfx_creak", "sfx_thump", "sfx_heartbeat", "sfx_sting", "sfx_click", "sfx_flashlight",
        "sfx_bell", "sfx_ding", "sfx_lightning_1", "sfx_lightning_2", "sfx_lightning_3",
        // the entity whispering when you make a mistake
        "sfx_whisper_1", "sfx_whisper_2", "sfx_whisper_3", "sfx_whisper_4", "sfx_whisper_5",
        // task 1: drawers and sharp things
        "sfx_drawer", "sfx_drawer_close", "sfx_clatter", "sfx_ouch", "sfx_cut", "sfx_hurt",
        // task 2: windows
        "sfx_howl", "sfx_gust", "sfx_window_step", "sfx_shut",
        // task 3: leaks
        "sfx_drip", "sfx_plink", "sfx_splash",
        // task 4: plugs
        "sfx_spark", "sfx_unplug", "sfx_zap",
        // task 5: doors
        "sfx_key_turn", "sfx_jam", "sfx_rattle", "sfx_lock"
    };

    // loops: 0 = the storm recording, 1 = calm creepy music box, 2 = tense horror music
    private static final String[] LOOP_FILES = {
        "storm_loop.ogg", "music_menu_loop.wav", "music_tense_loop.wav"
    };
    private static final float[] LOOP_MAX = {0.9f, 0.85f, 0.85f};  // loudest each loop can get
    private static final float FADE_SPEED = 0.5f;                 // how fast volumes glide to their target (per second)

    // The background should be ONLY the storm recording. Set this to true to bring the background music back.
    private static final boolean MUSIC_ENABLED = false;

    private final Music[] loops = new Music[LOOP_FILES.length];
    private final float[] volume = new float[LOOP_FILES.length];  // volume right now
    private final float[] target = new float[LOOP_FILES.length];  // volume it is moving toward
    private final Sound[] thunders = new Sound[THUNDER.length];
    private final Map<String, Sound> effects = new HashMap<>();

    private float master = 1f;
    private boolean muted = false;
    private boolean ambienceOn = false;

    private int lastThunder = -1;

    private float whisperTimer = -1f;    // counts down to the whisper after a mistake (-1 = none waiting)
    private float whisperVol = 0.7f;

    private float heartIntensity = 0f;   // 0 = no heartbeat, 1 = fast and loud
    private float heartTimer = 0f;

    public SoundManager() {
        int missing = 0;
        for (int i = 0; i < LOOP_FILES.length; i++) {
            if (!exists(LOOP_FILES[i])) { missing++; continue; }
            loops[i] = Gdx.audio.newMusic(Gdx.files.internal(LOOP_FILES[i]));
            loops[i].setLooping(true);
            loops[i].setVolume(0f);
        }
        for (int i = 0; i < THUNDER.length; i++) {
            if (!exists(THUNDER[i])) { missing++; continue; }
            thunders[i] = Gdx.audio.newSound(Gdx.files.internal(THUNDER[i]));
        }
        for (String name : EFFECTS) {
            if (!exists(name + ".wav")) { missing++; continue; }
            effects.put(name, Gdx.audio.newSound(Gdx.files.internal(name + ".wav")));
        }
        // tell the developer in the console if the sound files were not copied into assets/
        if (missing > 0) {
            Gdx.app.error("SoundManager", missing + " sound file(s) are missing from the assets folder. "
                + "Copy all the .wav files into assets/ or the game will be silent.");
        } else {
            Gdx.app.log("SoundManager", "All sound files loaded.");
        }
    }

    private boolean exists(String file) {
        boolean found = Gdx.files.internal(file).exists();
        if (!found) Gdx.app.error("SoundManager", "Missing sound file: " + file);
        return found;
    }

    /** Starts the storm recording (silent at first, it fades in). Safe to call many times. */
    public void startAmbience() {
        if (ambienceOn) return;
        ambienceOn = true;
        if (loops[0] != null) loops[0].play();
        if (MUSIC_ENABLED) {
            for (int i = 1; i < loops.length; i++) if (loops[i] != null) loops[i].play();
        }
    }

    /**
     * How loud the storm recording should be (0 to 1). The volume glides there smoothly.
     * The wind and drone values are ignored now: there is no separate wind or drone sound any more.
     */
    public void setMood(float storm, float unusedWind, float unusedDrone) {
        target[0] = MathUtils.clamp(storm, 0f, 1f);
    }

    /** How loud the two music tracks should be (0 to 1). Does nothing while MUSIC_ENABLED is false. */
    public void setMusic(float calm, float tense) {
        if (!MUSIC_ENABLED) return;
        target[1] = MathUtils.clamp(calm, 0f, 1f);
        target[2] = MathUtils.clamp(tense, 0f, 1f);
    }

    /** Kept so old calls still work. The random creepy noises are gone; false only cancels a waiting whisper. */
    public void setHorrorEvents(boolean on) {
        if (!on) whisperTimer = -1f;   // no whisper after the game is over
    }

    /**
     * The player made a mistake: a dull thud now, then a creepy whisper a moment later,
     * as if the entity heard it. danger: 0 (safe) to 1 (almost caught). Whispers get louder with danger.
     */
    public void mistake(float danger) {
        play("sfx_thump", 0.8f);
        whisperTimer = MathUtils.random(0.3f, 0.9f);
        whisperVol = 0.6f + 0.4f * MathUtils.clamp(danger, 0f, 1f);
    }

    private void whisper(float vol) {
        Sound s = effects.get(WHISPERS[MathUtils.random(WHISPERS.length - 1)]);
        if (s != null) s.play(vol * master, MathUtils.random(0.92f, 1.05f), MathUtils.random(-0.8f, 0.8f));   // from a random side
    }

    /** 0 = no heartbeat. Closer to 1 = faster and louder. */
    public void setHeartbeat(float intensity) {
        heartIntensity = MathUtils.clamp(intensity, 0f, 1f);
    }

    /** Plays a thunder clap. volume: 0 to 1 (far away = quiet). */
    public void thunder(float vol) {
        int n = THUNDER.length;
        int pick = MathUtils.random(n - 1);
        if (pick == lastThunder) pick = (pick + 1) % n;   // never the same clap twice in a row
        lastThunder = pick;
        if (thunders[pick] != null) {
            thunders[pick].play(vol * master, MathUtils.random(0.9f, 1.08f), MathUtils.random(-0.3f, 0.3f));
        }
    }

    /** The crack of a lightning strike. Plays at the same moment as the flash. */
    public void lightning(float vol) {
        Sound s = effects.get(LIGHTNING[MathUtils.random(LIGHTNING.length - 1)]);
        if (s != null) s.play(vol * master, MathUtils.random(0.92f, 1.08f), MathUtils.random(-0.3f, 0.3f));
    }

    /** Plays a short sound effect by name, e.g. play("sfx_hurt"). */
    public void play(String name) {
        play(name, 1f);
    }

    public void play(String name, float vol) {
        Sound s = effects.get(name);
        if (s != null) s.play(vol * master);
    }

    /** Same, with a pitch (1 = normal, 0.5 to 2) and a pan (-1 = left, 0 = middle, 1 = right). */
    public void play(String name, float vol, float pitch, float pan) {
        Sound s = effects.get(name);
        if (s != null) s.play(vol * master, MathUtils.clamp(pitch, 0.5f, 2f), MathUtils.clamp(pan, -1f, 1f));
    }

    public void toggleMute() {
        muted = !muted;
        master = muted ? 0f : 1f;
    }

    public boolean isMuted() { return muted; }

    /** Call once per frame (Main does it). */
    public void update(float delta) {
        // glide each loop toward its target volume
        for (int i = 0; i < loops.length; i++) {
            // watchdog: if a loop ever stops by itself, start it again, so the storm never goes quiet
            if (ambienceOn && loops[i] != null && (i == 0 || MUSIC_ENABLED) && !loops[i].isPlaying()) loops[i].play();

            float step = FADE_SPEED * delta;
            if (volume[i] < target[i]) volume[i] = Math.min(target[i], volume[i] + step);
            else volume[i] = Math.max(target[i], volume[i] - step);
            if (loops[i] != null) loops[i].setVolume(volume[i] * LOOP_MAX[i] * master);
        }

        // the whisper that follows a mistake
        if (whisperTimer >= 0f) {
            whisperTimer -= delta;
            if (whisperTimer < 0f) {
                whisperTimer = -1f;
                whisper(whisperVol);
            }
        }

        // heartbeat when the player is in danger
        if (heartIntensity > 0.01f) {
            heartTimer -= delta;
            if (heartTimer <= 0f) {
                heartTimer = 1.15f - 0.55f * heartIntensity;
                Sound s = effects.get("sfx_heartbeat");
                if (s != null) s.play((0.35f + 0.65f * heartIntensity) * master);
            }
        } else {
            heartTimer = 0f;
        }
    }

    public void dispose() {
        for (Music m : loops) if (m != null) m.dispose();
        for (Sound s : thunders) if (s != null) s.dispose();
        for (Sound s : effects.values()) s.dispose();
    }
}
