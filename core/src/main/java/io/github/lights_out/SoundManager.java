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
    private static final String[] EFFECTS = {
        // general
        "sfx_power_down", "sfx_creak", "sfx_thump", "sfx_heartbeat", "sfx_sting", "sfx_click", "sfx_flashlight",
        "sfx_bell", "sfx_ding", "sfx_lightning_1", "sfx_lightning_2", "sfx_lightning_3",
        // the close thunder when PLAY is clicked, and the scare in the storage room
        "sfx_play_thunder", "sfx_storage_scare", "sfx_psst", "sfx_laugh",
        // the wrong-answer buzzer (medkit task) and the water splash while wiping the door with the cloth
        "sfx_wrong", "sfx_wipe",
        // the radio voice in the opening scene
        "sfx_typhoon_signal", "sfx_emergency_kits",
        // the heartbeat that plays when you make a mistake: 1, 2 or 3 "thud-thud" beats (cut from your heartbeat recording)
        "sfx_mistake_heart_1", "sfx_mistake_heart_2", "sfx_mistake_heart_3",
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
    private static final float[] LOOP_MAX = {1.0f, 0.85f, 0.85f};  // loudest each loop can get
    private static final float FADE_SPEED = 0.5f;                 // how fast volumes glide to their target (per second)

    // The background should be ONLY the storm recording. Set this to true to bring the background music back.
    private static final boolean MUSIC_ENABLED = false;

    private final Music[] loops = new Music[LOOP_FILES.length];
    private final float[] volume = new float[LOOP_FILES.length];  // volume right now
    private final float[] target = new float[LOOP_FILES.length];  // volume it is moving toward
    private final Sound[] thunders = new Sound[THUNDER.length];
    private final Map<String, Sound> effects = new HashMap<>();

    private float master = 1f;          // the volume that is really used (0 while muted, otherwise userVolume)
    private float userVolume = 1f;      // the volume the player chose with the slider (0 to 1)
    private boolean muted = false;
    private boolean ambienceOn = false;

    private int lastThunder = -1;

    private Sound voiceSound = null;   // the voice line that is talking right now (the radio)
    private long voiceId = -1;

    // The horror music of task 8 (the dark with the faces). It fades in when the dark starts and fades out when it ends.
    private static final String[] HORROR_FILES = {"whisper_before_dawn.mp3", "horror_music.ogg", "horror_music.wav"};   // the first one that exists is used
    private static final float HORROR_MAX = 0.75f;       // how loud the horror music gets (0 to 1)
    private static final float HORROR_FADE_IN = 0.8f;    // volume per second while it fades in
    private static final float HORROR_FADE_OUT = 1.2f;   // ... and while it fades out
    private Music horror = null;
    private float horrorVolume = 0f;
    private boolean horrorWanted = false;

    // The music of the opening scene (the bedroom at the start of the game). The scene chooses how loud it is:
    // faint at first, a bit louder after the lights go out, and a slow fade out when the screen fades to black.
    private static final String[] OPENING_FILES = {"opening_music.ogg", "opening_music.mp3"};   // the first one that exists is used
    private Music opening = null;
    private boolean openingOn = false;
    private float openingVolume = 0f;    // volume right now (0 to 1)
    private float openingTarget = 0f;    // the volume it is gliding to
    private float openingRate = 0.5f;    // how fast it glides (volume per second)

    // The music of the fail cutscene (the picture + safety tip after the jumpscare). FailScreen sets how loud it is every frame,
    // so it can fade out together with the black fade at the end.
    private static final String FAIL_FILE = "fail_music.mp3";
    private static final float FAIL_MAX = 0.9f;   // how loud it gets (0 to 1)
    private Music failMusic = null;
    private float failLevel = 0f;                 // 0 to 1, set by FailScreen

    // The music of the "YOU SURVIVED THE NIGHT" screen (task 8 finished). It starts at 0:56 of the original track.
    private static final String VICTORY_FILE = "victory_music.mp3";
    private static final float VICTORY_MAX = 0.8f;    // how loud it is (0 to 1)
    private static final float VICTORY_FADE_OUT = 1.5f;   // seconds it takes to fade out when you leave the screen
    private Music victoryMusic = null;
    private float victoryVolume = 0f;
    private boolean victoryWanted = false;

    private float heartIntensity = 0f;   // 0 = no heartbeat, 1 = fast and loud
    private float heartTimer = 0f;

    private float timerBeatInterval = 0f;   // heartbeat of the task timer: seconds between beats (0 = off)
    private float timerBeatVolume = 0f;
    private float timerBeatTimer = 0f;

    public SoundManager() {
        int missing = 0;
        for (int i = 0; i < LOOP_FILES.length; i++) {
            if (!exists(LOOP_FILES[i])) { missing++; continue; }
            loops[i] = Gdx.audio.newMusic(Gdx.files.internal(LOOP_FILES[i]));
            loops[i].setLooping(true);
            loops[i].setVolume(0f);
        }
        for (String f : HORROR_FILES) {
            if (Gdx.files.internal(f).exists()) {
                horror = Gdx.audio.newMusic(Gdx.files.internal(f));
                horror.setLooping(true);
                horror.setVolume(0f);
                break;
            }
        }
        for (String f : OPENING_FILES) {
            if (Gdx.files.internal(f).exists()) {
                opening = Gdx.audio.newMusic(Gdx.files.internal(f));
                opening.setLooping(true);   // (the scene can take longer than the song)
                opening.setVolume(0f);
                break;
            }
        }
        if (Gdx.files.internal(FAIL_FILE).exists()) {
            failMusic = Gdx.audio.newMusic(Gdx.files.internal(FAIL_FILE));
            failMusic.setLooping(false);
            failMusic.setVolume(0f);
        } else {
            missing++;
            Gdx.app.error("SoundManager", "Missing sound file: " + FAIL_FILE + " (the music of the fail cutscenes)");
        }
        if (Gdx.files.internal(VICTORY_FILE).exists()) {
            victoryMusic = Gdx.audio.newMusic(Gdx.files.internal(VICTORY_FILE));
            victoryMusic.setLooping(false);
            victoryMusic.setVolume(0f);
        } else {
            missing++;
            Gdx.app.error("SoundManager", "Missing sound file: " + VICTORY_FILE + " (the music of the survived screen)");
        }
        if (opening == null) {
            missing++;
            Gdx.app.error("SoundManager", "Missing sound file: opening_music.ogg (the music of the opening scene)");
        }
        if (horror == null) {
            missing++;
            Gdx.app.error("SoundManager", "Missing sound file: horror_music.ogg (the music of task 8)");
        }
        for (int i = 0; i < THUNDER.length; i++) {
            if (!exists(THUNDER[i])) { missing++; continue; }
            thunders[i] = Gdx.audio.newSound(Gdx.files.internal(THUNDER[i]));
        }
        for (String name : EFFECTS) {
            if (!exists(name + ".wav")) { missing++; continue; }
            effects.put(name, Gdx.audio.newSound(Gdx.files.internal(name + ".wav")));
        }
        // task 8: the whoosh when you click a face away (an mp3)
        if (exists("sfx_whoosh.mp3")) effects.put("sfx_whoosh", Gdx.audio.newSound(Gdx.files.internal("sfx_whoosh.mp3")));
        else missing++;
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

    /** The opening music starts from the beginning and fades in to this volume (0 to 1) in fadeInSeconds. */
    public void startOpeningMusic(float volume, float fadeInSeconds) {
        if (opening == null) return;
        opening.stop();
        opening.setVolume(0f);
        openingOn = true;
        openingVolume = 0f;
        openingTarget = MathUtils.clamp(volume, 0f, 1f);
        openingRate = openingTarget / Math.max(0.1f, fadeInSeconds);
        opening.play();
    }

    /** The opening music glides to a new volume (0 to 1) in this many seconds (for example: louder after the lights go out). */
    public void setOpeningMusicVolume(float volume, float seconds) {
        openingTarget = MathUtils.clamp(volume, 0f, 1f);
        openingRate = Math.abs(openingTarget - openingVolume) / Math.max(0.1f, seconds);
    }

    /** The opening music fades out to nothing in this many seconds, and then stops. (It keeps fading after the screen changes.) */
    public void fadeOutOpeningMusic(float seconds) {
        openingTarget = 0f;
        openingRate = openingVolume / Math.max(0.1f, seconds);
    }

    /** The fail cutscene begins: the music starts from the beginning at full volume. */
    public void startFailMusic() {
        if (failMusic == null) return;
        failMusic.stop();
        failLevel = 1f;
        failMusic.setVolume(FAIL_MAX * master);
        failMusic.play();
    }

    /** How loud the fail music is right now (0 to 1). FailScreen calls this every frame so it fades with the screen. */
    public void setFailMusicLevel(float level) {
        failLevel = MathUtils.clamp(level, 0f, 1f);
        if (failMusic != null) failMusic.setVolume(failLevel * FAIL_MAX * master);
    }

    /** Stops the fail music. */
    public void stopFailMusic() {
        failLevel = 0f;
        if (failMusic != null) failMusic.stop();
    }

    /** The "YOU SURVIVED THE NIGHT" screen shows up: the music starts from the beginning. */
    public void startVictoryMusic() {
        if (victoryMusic == null) return;
        victoryMusic.stop();
        victoryWanted = true;
        victoryVolume = 1f;
        victoryMusic.setVolume(VICTORY_MAX * master);
        victoryMusic.play();
    }

    /** The survived music fades out (and stops). */
    public void stopVictoryMusic() {
        victoryWanted = false;
    }

    /** Task 8: the horror music fades in and plays (it loops) until stopHorrorMusic() is called. */
    public void startHorrorMusic() {
        horrorWanted = true;
    }

    /** The horror music fades out. */
    public void stopHorrorMusic() {
        horrorWanted = false;
    }

    /** instant = true: the music stops right now (used when the jumpscare scream must be heard clean). */
    public void stopHorrorMusic(boolean instant) {
        horrorWanted = false;
        if (instant) {
            horrorVolume = 0f;
            if (horror != null) { horror.setVolume(0f); horror.stop(); }
        }
    }

    /** Kept so old calls still work. Nothing is left to turn off (no random noises, no whispers). */
    public void setHorrorEvents(boolean on) { }

    /**
     * The player made a mistake: the entity comes closer, and you hear a heartbeat.
     * danger: 0 (safe) to 1 (almost caught). The first mistakes give a short, quiet "thud-thud";
     * the more mistakes you make, the louder (and longer) the heartbeat gets.
     */
    public void mistake(float danger) {
        float d = MathUtils.clamp(danger, 0f, 1f);
        int beats = d <= 0.2f ? 1 : (d <= 0.5f ? 2 : 3);   // how many "thud-thud" pairs
        float vol = 0.12f + 0.88f * d;                      // first mistake (danger 0.1) is about 0.2: quiet
        Sound s = effects.get("sfx_mistake_heart_" + beats);
        if (s != null) s.play(vol * master, 1f, 0f);
    }

    /** 0 = no heartbeat. Closer to 1 = faster and louder. */
    public void setHeartbeat(float intensity) {
        heartIntensity = MathUtils.clamp(intensity, 0f, 1f);
    }

    /**
     * The heartbeat of the task timer. It is the same "thud-thud" you hear after a mistake, repeated.
     * interval: seconds between beats (smaller = faster), 0 turns it off. volume: 0 to 1.
     */
    public void setTimerHeartbeat(float interval, float volume) {
        timerBeatInterval = Math.max(0f, interval);
        timerBeatVolume = MathUtils.clamp(volume, 0f, 1f);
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

    /** Stops every copy of this sound that is playing right now (for example all the laughs). */
    public void stopEffect(String name) {
        Sound s = effects.get(name);
        if (s != null) s.stop();
    }

    /** Plays a voice line (the radio). A voice that is still talking is stopped first, so two voices never overlap. */
    public void playVoice(String name, float vol) {
        stopVoice();
        Sound s = effects.get(name);
        if (s != null) {
            voiceSound = s;
            voiceId = s.play(vol * master);
        }
    }

    /** Stops the voice that is talking right now (if there is one). */
    public void stopVoice() {
        if (voiceSound != null && voiceId != -1) voiceSound.stop(voiceId);
        voiceSound = null;
        voiceId = -1;
    }

    /** Same, with a pitch (1 = normal, 0.5 to 2) and a pan (-1 = left, 0 = middle, 1 = right). */
    public void play(String name, float vol, float pitch, float pan) {
        Sound s = effects.get(name);
        if (s != null) s.play(vol * master, MathUtils.clamp(pitch, 0.5f, 2f), MathUtils.clamp(pan, -1f, 1f));
    }

    public void toggleMute() {
        muted = !muted;
        master = muted ? 0f : userVolume;
    }

    /** The volume slider (0 to 1). Moving it also un-mutes the game. */
    public void setVolume(float v) {
        userVolume = MathUtils.clamp(v, 0f, 1f);
        if (muted && userVolume > 0f) muted = false;
        master = muted ? 0f : userVolume;
    }

    public float getVolume() { return userVolume; }

    /** The volume that is really used right now (0 while muted). */
    public float getMaster() { return master; }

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

        // the music of the opening scene: glides to the volume the scene asked for
        if (opening != null && openingOn) {
            if (openingVolume < openingTarget) openingVolume = Math.min(openingTarget, openingVolume + openingRate * delta);
            else if (openingVolume > openingTarget) openingVolume = Math.max(openingTarget, openingVolume - openingRate * delta);
            if (openingTarget == 0f && openingVolume == 0f) {   // faded out completely
                opening.stop();
                openingOn = false;
            } else {
                if (!opening.isPlaying()) opening.play();       // (this also starts it again if it ever stops by itself)
                opening.setVolume(openingVolume * master);
            }
        }

        // the survived-screen music: plays until it is told to stop, then fades out
        if (victoryMusic != null && (victoryWanted || victoryVolume > 0f)) {
            if (!victoryWanted) {
                victoryVolume = Math.max(0f, victoryVolume - delta / VICTORY_FADE_OUT);
                if (victoryVolume == 0f) victoryMusic.stop();
            }
            victoryMusic.setVolume(victoryVolume * VICTORY_MAX * master);
        }

        // the fail cutscene music follows the mute button
        if (failMusic != null && failMusic.isPlaying()) failMusic.setVolume(failLevel * FAIL_MAX * master);

        // the horror music of task 8: fades in, plays, fades out
        if (horror != null) {
            if (horrorWanted) {
                horrorVolume = Math.min(1f, horrorVolume + HORROR_FADE_IN * delta);
                if (!horror.isPlaying()) horror.play();   // (this also starts it again if it ever stops by itself)
            } else if (horrorVolume > 0f) {
                horrorVolume = Math.max(0f, horrorVolume - HORROR_FADE_OUT * delta);
                if (horrorVolume == 0f) horror.stop();
            }
            horror.setVolume(horrorVolume * HORROR_MAX * master);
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

        // heartbeat of the task timer (the mistake heartbeat, repeated)
        if (timerBeatInterval > 0f) {
            timerBeatTimer -= delta;
            if (timerBeatTimer <= 0f) {
                timerBeatTimer = timerBeatInterval;
                Sound s = effects.get("sfx_mistake_heart_1");
                if (s != null) s.play(timerBeatVolume * master, 1f, 0f);
            }
        } else {
            timerBeatTimer = 0f;
        }
    }

    public void dispose() {
        for (Music m : loops) if (m != null) m.dispose();
        if (horror != null) horror.dispose();
        if (opening != null) opening.dispose();
        if (failMusic != null) failMusic.dispose();
        if (victoryMusic != null) victoryMusic.dispose();
        for (Sound s : thunders) if (s != null) s.dispose();
        for (Sound s : effects.values()) s.dispose();
    }
}
