package io.github.lights_out;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Cursor;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

public class GameScreen implements Screen {
    private static final float EDGE_ZONE = 110f;       // how close to the side the mouse must be (click area)
    private static final float SHADE_WIDTH = 230f;     // how far the edge shadow reaches into the room
    private static final float SHADE_STRENGTH = 0.6f;  // edge shadow darkness (0 to 1)
    private static final float LIGHT_STRENGTH = 0.12f; // faint light when the mouse reaches the side
    private static final float FADE_SPEED = 5f;        // room change fade (higher = faster)

    private static final float LIGHT_BOOST = 0.3f;     // how much lighter the rooms get after the flashlight
    private static final float LIGHT_SPEED = 0.5f;     // how fast the rooms get lighter

    private static final int START_OPEN = 4;           // how open the windows start (4 = wide open = 4 hits each)
    private static final int MAX_CHANCES = 10;         // how many mistakes you can make before the jumpscare (hidden from the player)
    private static final int CHANCES_PER_TASK = 2;     // chances you get back when you finish a task
    private static final float TASK_TIME = 120f;       // seconds (2 minutes) you get to finish a whole task, counted from the moment the task starts (then the jumpscare). Hidden from the player.
    private static final int LAST_TIMED_TASK = 6;      // tasks 1 to 6 have the timer (windows, leaks, plugs, doors, seeps, medkit). Task 0 and 7 do not.
    private static final float BEAT_SOFT_AT = 60f;     // after 1 minute: a soft heartbeat (the same one as after a mistake)
    private static final float BEAT_FAST_AT = 90f;     // after 1 minute 30: a faster and louder heartbeat
    private static final float GUIDE_AT = 60f;         // after 1 minute: the guide circles appear (they go away when that part is finished)
    private static final float DREAD_START = 0.5f;     // share of the time used when the screen starts to get dark and red (0.5 = after 1 minute)
    private static final int LOW_CHANCES = 3;          // at this many chances or fewer, the warnings start

    private static final float FLASH_BRIGHTNESS = 0.5f; // how bright the brightest lightning flash is (0 to 1)

    // What shows at the top-left for each task (big line, small line)
    private static final String[] OBJECTIVE = {
        "Find the Flashlight", "Close the windows", "Stop the leaks", "Unplug the devices",
        "Lock the front and back doors", "Stop the rain water", "Store the emergency kit", "Get to the storage room"
    };
    private static final String[] OBJECTIVE_INFO = {
        "in the Kitchen drawers", "every window in the house", "use the buckets", "before the power surges",
        "the living room and the kitchen", "coming in under the door", "and some supplies", "the only room with no windows"
    };

    // What you say when you grab something sharp
    private static final String[] OUCH = {
        "Ouch! That's sharp!",
        "Ah! I cut myself. Careful...",
        "Ow! Maybe I should move the other things first."
    };

    // What you say when you miss the green
    private static final String[] MISS = {
        "No! The wind pushed it open more!",
        "Too slow! It's opening wider!",
        "Come on, focus... it's swinging open!"
    };

    // What you say when a water drop is missed
    private static final String[] SPILL = {
        "Ugh! It spilled on the floor!",
        "No! I missed it!",
        "The floor is getting soaked!"
    };

    // What you say when you pull the plug too fast or too slow
    private static final String[] TOO_FAST = {
        "Whoa, too fast! It sparked!",
        "Don't yank it! Gently...",
        "Too quick! The outlet shocked me."
    };
    private static final String[] TOO_SLOW = {
        "Too slow! It's sparking!",
        "Don't hesitate! Pull it out smoothly!",
        "Come on, it's getting hot... faster!"
    };

    // What you say when a door lock check goes wrong
    private static final String[] DOOR_WRONG = {
        "Wrong key! The bolt jammed!",
        "No, not that one! It's stuck!",
        "Focus! The lock is jamming..."
    };
    private static final String[] DOOR_EARLY = {
        "Too early! The lock slipped!",
        "Wait for it... the bolt slid back!",
        "Not yet! Patience..."
    };
    private static final String[] DOOR_SLOW = {
        "Too slow! The bolt slid back!",
        "I hesitated... it unlocked again!",
        "Come on, faster! The lock is loosening!"
    };

    // What you say when the cloth slips off the line or skips a spot (task 6)
    private static final String[] TOWEL_OUTSIDE = {
        "No! The water slipped past the cloth!",
        "Stay on the gap! It's leaking through!",
        "Careful... the cloth moved off the line!"
    };
    private static final String[] TOWEL_SKIPPED = {
        "I missed a spot! Water is getting through!",
        "Too sloppy! There's still a hole there!",
        "Slow down... I skipped part of the gap!"
    };

    // Where the cloth lies in storage room 1 (centre x, centre y, width), and how big its click area is
    private static final float CLOTH_X = 733f, CLOTH_Y = 160f, CLOTH_W = 150f;

    private final Main game;
    private final FitViewport viewport = new FitViewport(Main.WORLD_WIDTH, Main.WORLD_HEIGHT);
    private final ShapeRenderer shapes = new ShapeRenderer();
    private final GlyphLayout layout = new GlyphLayout();
    private final Map<String, Room> rooms = new HashMap<>();
    private final DrawerView drawers;
    private final DialogueBox dialogue = new DialogueBox();
    private final Jumpscare jumpscare = new Jumpscare();
    private final Lightning lightning;   // random lightning flashes (the crack and thunder come with them)

    private final WindowFrames windowFrames = new WindowFrames();
    private final Array<GameWindow> windows = new Array<>();
    private final WindowMinigame minigame = new WindowMinigame();
    private boolean windowsActive = false;

    private final LeakMinigame leakGame = new LeakMinigame();
    private final Array<Leak> leaks = new Array<>();
    private WallPlugs wallPlugs;   // the plugs and cords you can see in the rooms (they come out of the outlet when a device is unplugged)
    private final WindGusts windGusts = new WindGusts();   // wind blowing in through the windows that are still open (task 2)
    private final LeakDrips leakDrips = new LeakDrips();   // drops falling from the ceiling onto the puddles (and into the buckets)

    private final UnplugMinigame unplugGame = new UnplugMinigame();
    private final Array<Device> devices = new Array<>();

    private final DoorMinigame doorGame = new DoorMinigame();
    private final Array<MainDoor> doors = new Array<>();

    private final TowelMinigame towelGame = new TowelMinigame();
    private final Array<SeepDoor> seepDoors = new Array<>();
    private boolean hasCloth = false;      // the cloth from the storage room (task 6)

    // Task 3: the buckets stand in storage room 1 (click area = pixels in its 3840x2160 picture). You need them to catch the leaks.
    private final BucketPickup bucketPickup = BucketPickup.fromImage("storage1", 908f, 1280f, 1401f, 1609f, 3840f, 2160f);

    // Task 6 scare: when you go to storage room 2 with the cloth, someone stands near the door; a second later
    // the lightning strikes and the figure is gone.
    private static final float GHOST_TIME = 1f;                                            // seconds before the lightning
    private static final float GHOST_NOISE_START = 0.16f;                                  // white noise strength when it pops out (0 to 1)
    private static final float GHOST_NOISE = 0.09f;                                         // ... and for the rest of the time
    private Texture[] noiseTex = null;                                                     // the white noise pictures (made when first needed)
    private boolean ghostDone = false;     // the scare already happened
    private float ghostTimer = -1f;        // seconds since the figure appeared (-1 = not there)
    private static final String SCARE_FACE_FILE = "storageRoom_jumpscare.jpg";   // the close-up face of the task 6 scare
    private static final float SCARE_FOCUS = 0.42f;   // which part of the (tall) picture stays in the middle: 0 = top, 1 = bottom
    private static final float SCARE_FADE = 0.28f;    // how long the face takes to fade (the laugh starts with it)
    private Texture scareFace = null;
    private boolean scareLaughed = false;
    private static final float PSST_WAIT = 1.0f;     // after you take the cloth, the "psst" starts after this many seconds
    private static final float PSST_LENGTH = 0.7f;   // the "psst" sound is 0.64 seconds long
    private float psstDelay = -1f;         // counts down to the "psst"
    private float psstLock = 0f;           // from taking the cloth until the "psst" is over, nothing can be clicked
    private Lightning scareLightning = null;   // the normal lightning (same flash, crack and thunder), started with the figure

    // ---- task 7: store the emergency kit ----
    private final MedkitMinigame medkitGame = new MedkitMinigame();
    private final boolean[] kitFound = new boolean[MedkitMinigame.NAMES.length]; // which materials were collected

    // ---- task 7: the checklist (an old paper in the top right corner) ----
    // It lists everything that must be found. When an item is found, a pen line is drawn through its name.
    private static final String LIST_TITLE = "EMERGENCY KIT";
    private static final String[] LIST_ITEMS = {"Pills", "Thermometer", "Alcohol", "Matches", "Bandage roll", "Band-aids"}; // same order as MedkitMinigame.NAMES
    private static final float LIST_W = 180f, LIST_H = 296f;              // size of the paper
    private static final float LIST_X = 1280f - LIST_W - 8f, LIST_Y = 360f; // where its left and bottom edge are
    private static final float LIST_TILT = -2.5f;                         // the paper lies a little crooked (degrees)
    private static final float LIST_ROW_START = 78f;                      // distance from the top of the paper to the first row
    private static final float LIST_ROW_GAP = 36f;                        // distance between two rows
    private static final float LIST_SLIDE_SPEED = 2.5f;                   // how fast the paper slides in and out
    private static final float LIST_STRIKE_SPEED = 3.2f;                  // how fast the pen line is drawn
    private static final Color LIST_INK = new Color(0.16f, 0.11f, 0.07f, 1f);
    private static final Color LIST_INK_FOUND = new Color(0.36f, 0.29f, 0.21f, 0.85f);
    private static final Color LIST_PEN = new Color(0.55f, 0.07f, 0.05f, 0.92f);   // the red-brown pen line
    private final float[] listStrike = new float[LIST_ITEMS.length];      // 0 = not crossed out, 1 = crossed out
    private float listShow = 0f;                                          // 0 = paper is away, 1 = paper is on screen
    private Texture listPaper, listPixel;
    private boolean kitPaperOpened = false; // the table note must be clicked before the checklist appears
    private int kitWrongIndex = 0;
    private static final Rectangle MEDKIT_AREA = new Rectangle(708, 330, 62, 54); // the medkit next to the bed (bedroom)
    // yellow hint dots for each place to search: room, x, y
    // (kitchen drawer 1, kitchen drawer 2, bottom kitchen drawer left, bottom kitchen drawer right,
    //  top kitchen cabinet 1 (left), top kitchen cabinet 2 (right), living drawer)
    private static final String[] BOX_ROOM = {"kitchen", "kitchen", "kitchen", "kitchen", "kitchen", "kitchen", "living"};
    private static final float[] BOX_MARK_X = {454f, 593f, 459f, 590f, 579f, 728f, 979f};
    private static final float[] BOX_MARK_Y = {388f, 388f, 312f, 312f, 578f, 578f, 281f};

    // The box of matches lying on the kitchen table: centre x, centre y, width, height, tilt (world units / degrees)
    private static final int MATCH_INDEX = MedkitMinigame.indexOf("matches");
    private static final float MATCH_X = 975f, MATCH_Y = 283f, MATCH_W = 62f, MATCH_H = 48f, MATCH_ROT = 6f;
    private static final float MATCH_SHADE = 0.6f;   // matches the dim light of the room

    // The small medkit note lies flat on the kitchen table, immediately to the
    // right of the matchbox. These four corners follow the red perspective
    // outline in the reference screenshot (world coordinates, bottom-left origin).
    // Order: top-left, top-right, bottom-right, bottom-left.
    private static final float KIT_NOTE_SHADE = 0.40f;   // how dark the note on the table is (1 = bright paper, lower = darker; 0.4 fits the dark kitchen)
    private static final float KIT_NOTE_TL_X = 1057f, KIT_NOTE_TL_Y = 300f;
    private static final float KIT_NOTE_TR_X = 1092f, KIT_NOTE_TR_Y = 300f;
    private static final float KIT_NOTE_BR_X = 1087f, KIT_NOTE_BR_Y = 260f;
    private static final float KIT_NOTE_BL_X = 1048f, KIT_NOTE_BL_Y = 261f;
    private Texture matchTex;

    // The storm blast after the flashlight is found: a big white flash, the lightning crack and a howling wind.
    // The windows blow open (and the rooms switch to the pictures with the open window and the puddles) while the screen is white.
    private static final float BLAST_TIME = 1.3f;       // how long the whole blast lasts
    private static final float BLAST_SWAP = 0.12f;      // when the windows open (the screen is fully white then)
    private static final float BLAST_THUNDER = 0.45f;   // when the thunder clap follows the flash
    private float blastT = -1f;                         // seconds since the blast started (-1 = no blast)
    private boolean blastSwapped = true;
    private boolean blastThunder = true;
    // What you say when you put a material in the wrong outline
    private static final String[] KIT_WRONG = {
        "That doesn't go there...",
        "Wrong spot. Look at the outline.",
        "It doesn't fit! Check the shape."
    };

    private final PauseMenu pauseMenu;                  // the ESC menu (continue / main menu / restart / ??? / volume)
    private boolean pausePending = false;               // ESC was pressed: the menu opens at the end of this frame (with a picture of the game)
    private Texture menuScareFace = null;               // the picture of the ??? button's jumpscare (loaded when it is first used)
    private static final String MENU_SCARE_FILE = "menu_scare_face.jpg";
    private static final float MENU_SCARE_SIZE = 1.3f;   // how tall the head picture is, in screen heights (0.9 = the whole head fits, 1.3 = closer; bigger = even closer)
    private final Tutorial tutorial = new Tutorial();   // the "?" help button and its slides
    private String tutorialRoomId = "";                  // the room last frame (moving rooms counts as activity)
    private boolean gameOver = false;
    private int failedTask = 0;   // the task you were doing when the jumpscare started (picks the picture of the fail screen)
    private float gameOverTimer = 0f;
    private String gameOverTitle = "THE POWER CAME BACK";
    private String gameOverText = "You lost.";

    private Room current;
    private String pendingRoom = null;
    private boolean fadingOut = false;
    private float fade = 0f;
    private float leftReveal = 0f;   // 0 = shadow, 1 = shadow gone and light on
    private float rightReveal = 0f;
    private float time = 0f;

    private int currentTask;
    private boolean flashlightFound = false;
    private float lightLevel = 0f;   // 0 = rooms as they were, 1 = lighter (flashlight found)
    private int mistakes = 0;        // counts every mistake (the entity will use this later)
    private int chances = MAX_CHANCES; // mistakes left before the jumpscare
    private static final int MAX_SHARP_HITS = 5;   // task 1 (the flashlight drawer): this many cuts and the jumpscare comes
    private int sharpHits = 0;                     // how many sharp things you touched in the drawer so far
    private boolean warnedLow = false;
    private int ouchIndex = 0;
    private int missIndex = 0;
    private int spillIndex = 0;
    private int plugIndex = 0;
    private int doorIndex = 0;
    private final HeadsMinigame headsGame = new HeadsMinigame();   // task 8: survive in the dark, click the faces away

    // ---- task 8: the laughter and the horror sounds in the dark ----
    private static final float CLICK_LAUGH_MIN = 0.20f;   // chance that a laugh follows when you click a face away (at the start)...
    private static final float CLICK_LAUGH_MAX = 0.55f;   // ... and at the end of the minute
    private static final float LAUGH_GAP_START = 1.8f;    // intense part: seconds between laughs when it just got intense...
    private static final float LAUGH_GAP_END = 0.35f;     // ... and at the end (the laughter goes crazy)
    private static final float HORROR_GAP_START = 3.2f;   // intense part: seconds between horror sounds at first...
    private static final float HORROR_GAP_END = 0.6f;     // ... and at the end
    private static final String[] HEAD_HORROR = {
        "sfx_sting", "sfx_creak", "sfx_thump", "sfx_psst", "sfx_gust", "sfx_power_down"
    };
    private float laughCooldown = 0f;     // after a laugh, a short pause (so the calm part does not get too many laughs)
    private float laughTimer = 0f;        // counts down to the next crazy laugh
    private float headsHorrorTimer = 0f;  // counts down to the next horror sound
    private boolean crazyStarted = false; // the intense part has begun (the big change sound was played)
    private boolean darkStarted = false;     // task 8: the lights went out in storage room 1
    private boolean survived = false;        // task 8: the minute is over and you made it
    private float survivedTimer = 0f;
    private boolean victory = false;         // the end screen is the "you survived" one
    private static final float SURVIVED_FADE = 1.5f;  // the screen fades to black this fast, right after the faces minigame ends
    private static final float SURVIVED_WAIT = 3.0f;  // seconds after the minigame ends until the final cutscene fades in
    private boolean hasKey = false;    // task 5: the key for the main doors (key_2 from a kitchen drawer)
    private int towelIndex = 0;

    // hidden task clock: starts when a task starts (windows, leaks, plugs, doors, seeps) and keeps running until it is finished
    private int clockTask = -1;        // the task the clock is counting for
    private float taskClock = 0f;      // seconds since that task started
    private float timerDanger = 0f;    // 0 = plenty of time, 1 = time is up
    private float guideAlpha = 0f;     // 0 = guide circles hidden, 1 = fully shown (they fade in after GUIDE_AT seconds)
    private float dreadBeat = 0f;      // beat of the dark red pulse

    // timers for the sounds that repeat on their own

    private float crackleTimer = 0.5f;  // wet outlet crackling

    public GameScreen(Main game, int startTask) {
        this.game = game;
        this.pauseMenu = new PauseMenu(game, false);
        if (startTask > 0) game.runTime = 0f;   // (starting in the middle of the game: the timer starts here)
        this.currentTask = Math.min(startTask, OBJECTIVE.length - 1);
        this.lightning = new Lightning(game.audio, 5f, 7f, 20f);
        if (Gdx.files.internal(SCARE_FACE_FILE).exists()) {
            scareFace = new Texture(Gdx.files.internal(SCARE_FACE_FILE), true);
            scareFace.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);
        }
        game.audio.startAmbience();
        game.audio.setHorrorEvents(true);

        // the flashlight is buried in a random drawer (0 or 1)
        drawers = new DrawerView(MathUtils.random(1));
        drawers.prepareInBackground();   // the item pictures are read in the background, so the first drawer opens without a freeze
        medkitGame.prepareInBackground();   // ... and the medkit pictures too, so clicking the medkit does not freeze the game

        buildRooms();

        matchTex = Preload.texture("match.png", true);
        matchTex.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);

        if (startTask >= 1) {
            flashlightFound = true;
            lightLevel = 1f;
            drawers.takeFlashlight();
            windowsActive = true;
            for (GameWindow w : windows) {
                w.setLevel(startTask >= 2 ? 0 : START_OPEN);
                w.snap();
            }
        }
        if (startTask >= 3) {
            bucketPickup.setTaken(true);
            for (Leak l : leaks) l.setDone(true);
        }
        if (startTask >= 4) {
            for (Device d : devices) d.setDone(true);
        }
        if (startTask >= 5) {
            hasKey = true;
            drawers.takeKey();
            for (MainDoor d : doors) d.setDone(true);
        }
        if (startTask >= 6) {
            ghostDone = true;
            hasCloth = true;
            for (SeepDoor d : seepDoors) d.setDone(true);
        }

        current = rooms.get("bedroom");

        if (startTask >= 7) {
            for (int i = 0; i < kitFound.length; i++) kitFound[i] = true;
            rooms.get("bedroom").changeTexture("bedroom_cw_no_firstaid.png");   // the first aid kit is packed and gone
        }
    }

    private void addRoom(Room r) {
        r.load();
        rooms.put(r.getId(), r);
    }

    private void buildRooms() {
        // Bedroom: the door on the left leads to the living room
        Room bedroom = new Room("bedroom", "Bedroom", "bedroom_cw_with_firstaid.png", 0.55f);   // gray picture (after the lights went out), window closed
        bedroom.setOpenWindowTexturePath("bedroom_ow_with_firstaid.png");   // shown while its window is still open
        bedroom.addHotspot(new Hotspot(new Rectangle(0, 215, 150, 295), "living"));
        addRoom(bedroom);

        // Living room: right door -> bedroom, left side of screen -> kitchen
        // (its pictures are 3840x2160: the click areas below are pixels in a 2576x1449 version of them)
        Room living = new Room("living", "Living Room", "livingroom_cw_no_leak.png", 1f);
        living.setLeakTexturePath("livingroom_cw_with_leak.png");                    // shown while the puddle is there
        living.setOpenWindowTexturePath(1, "livingroom_first_ow_with_leak.png");     // only the left window is open
        living.setOpenWindowTexturePath(2, "livingroom_second_ow_with_leak.png");    // only the right window is open
        living.setOpenWindowTexturePath(3, "livingroom_both_ow_with_leak.png");      // both windows are open
        living.setLeakUntilTask(3);   // with-leak pictures from the storm until the rain water task (3) is finished
        living.addHotspot(Hotspot.fromImage(2230, 500, 2570, 1300, "bedroom", 2576f, 1449f));
        // the drawer under the TV (it holds the gauze and the John Pork frame). The drawer under the fan has no click area any more.
        living.addHotspot(Hotspot.actionFromImage(1895, 845, 2045, 945, "drawer6", 2576f, 1449f));
        living.setLeftTarget("kitchen");
        addRoom(living);

        // Kitchen: left door -> storage 1, left AND right side of screen -> living room, two small drawers,
        // two bottom drawers and the top cabinet
        // (its pictures are 2048x1152: the click areas below are pixels in that picture)
        Room kitchen = new Room("kitchen", "Kitchen", "kitchen_cw_no_leak.png", 1f);
        kitchen.setLeakTexturePath("kitchen_cw_with_leak.png");        // shown while the puddle is there
        kitchen.setOpenWindowTexturePath("kitchen_ow_with_leak.png");  // shown while the window must be closed
        kitchen.setLeakUntilTask(3);   // with-leak pictures from the storm until the rain water task (3) is finished
        kitchen.addHotspot(Hotspot.fromImage(372, 360, 482, 705, "storage1", 2048f, 1152f));
        kitchen.addHotspot(Hotspot.actionFromImage(633, 568, 822, 600, "drawer0", 2048f, 1152f));
        kitchen.addHotspot(Hotspot.actionFromImage(845, 568, 1052, 600, "drawer1", 2048f, 1152f));
        kitchen.addHotspot(Hotspot.actionFromImage(638, 600, 832, 706, "drawer2", 2048f, 1152f));    // bottom kitchen drawer (left)
        kitchen.addHotspot(Hotspot.actionFromImage(838, 600, 1050, 706, "drawer3", 2048f, 1152f));   // bottom kitchen drawer (right)
        kitchen.addHotspot(Hotspot.actionFromImage(820, 160, 1033, 295, "drawer4", 2048f, 1152f));   // top kitchen cabinet 1 (left)
        kitchen.addHotspot(Hotspot.actionFromImage(1038, 160, 1290, 295, "drawer5", 2048f, 1152f));  // top kitchen cabinet 2 (right)
        kitchen.setLeftTarget("living");
        kitchen.setRightTarget("living");
        addRoom(kitchen);

        // Storage 1: left AND right side of screen -> storage 2
        // (its pictures are 3840x2160: no leak / the puddle / the puddle with the buckets still standing there)
        Room storage1 = new Room("storage1", "Storage Room 1", "storageroom1_no_leak.png", 1f);
        storage1.setLeakTexturePath("storageroom1_with_leak.png");                   // shown while the puddle is there
        storage1.setBucketTexturePath("storageroom1_with_leak_with_buckets.png");    // ... and the buckets are not taken yet
        storage1.setBucketNoLeakTexturePath("storageroom1_no_leak_with_buckets.png");   // the buckets are there from the very start (no puddle yet)
        storage1.setLeftTarget("storage2");
        storage1.setRightTarget("storage2");
        addRoom(storage1);

        // Storage 2: left AND right side of screen -> storage 1, door -> kitchen
        // (its pictures are 2576x1449: the click areas below are pixels in that picture)
        Room storage2 = new Room("storage2", "Storage Room 2", "storageroom2_no_leak.png", 1f);
        storage2.setLeakTexturePath("storageroom2_with_leak.png");   // shown while the puddle is there
        storage2.addHotspot(Hotspot.fromImage(1345, 352, 1575, 900, "kitchen", 2576f, 1449f));
        // (the boxes in this room are only decoration: they cannot be clicked or opened)
        storage2.setLeftTarget("storage1");
        storage2.setRightTarget("storage1");
        addRoom(storage2);

        // The windows that must be closed. These are the windows already in the room pictures:
        // room, x, y, width, height (the click area on the window)
        windows.add(new GameWindow("bedroom", 842, 325, 123, 276));
        windows.add(new GameWindow("living", 406, 408, 163, 157));
        windows.add(new GameWindow("living", 744, 408, 168, 157));
        windows.add(new GameWindow("kitchen", 531, 421, 130, 49));

        // The puddles (leaks): room, x of the middle, y of the middle, width
        leaks.add(new Leak("kitchen", 638, 223, 100));   // on the puddle of kitchen_cw_with_leak.png
        leaks.add(new Leak("living", 507, 116, 160));   // on the puddle of livingroom_cw_with_leak.png
        leaks.add(new Leak("storage1", 385, 123, 150, 210, 64));   // on the puddle of storageroom1_with_leak.png
        leaks.add(new Leak("storage2", 507, 149, 150));   // on the puddle of storageroom2_with_leak.png

        // The devices to unplug: room, name, x, y, width, height (the click area on the device).
        // setOutlet(x, y, width, height) adds a click area on the wall outlet it is plugged into.
        Device computer = new Device("bedroom", "computer", 1086, 320, 148, 100);
        computer.setOutlet(864, 292, 48, 34);   // the plug and outlet on the wall: clicking them works like clicking the computer
        devices.add(computer);

        Device tv = new Device("living", "TV", 966, 283, 87, 152);
        tv.setOutlet(1046, 254, 50, 58);         // the TV's plug and outlet
        devices.add(tv);
        Device livingFan = new Device("living", "fan", 670, 376, 70, 116);
        livingFan.setOutlet(636, 322, 38, 36);   // the fan's plug and outlet (on the wall behind the table)
        devices.add(livingFan);

        Device kitchenFan = new Device("kitchen", "fan", 134, 179, 109, 297);
        kitchenFan.setOutlet(45, 200, 83, 46);
        devices.add(kitchenFan);
        wallPlugs = new WallPlugs(devices);

        // The main doors to lock: room, name, then the click area in the 1920x953 room picture
        doors.add(MainDoor.fromImage("living", "front door", 400, 388, 665, 740, 2576f, 1449f));
        doors.add(MainDoor.fromImage("kitchen", "back door", 1358, 328, 1690, 625, 2048f, 1152f));

        // The doors the rain water seeps under (task 6): the same two doors, room, name, then the door in the room picture
        seepDoors.add(SeepDoor.fromImage("living", "front door", 400, 388, 665, 740, 2576f, 1449f));
        seepDoors.add(SeepDoor.fromImage("kitchen", "back door", 1358, 328, 1690, 625, 2048f, 1152f));
    }

    private void goTo(String roomId) {
        pendingRoom = roomId;
        fadingOut = true;
    }

    private int closedCount() {
        int n = 0;
        for (GameWindow w : windows) if (w.isClosed()) n++;
        return n;
    }

    private int leaksLeft() {
        int n = 0;
        for (Leak l : leaks) if (!l.isDone()) n++;
        return n;
    }

    private int devicesLeft() {
        int n = 0;
        for (Device d : devices) if (!d.isDone()) n++;
        return n;
    }

    private int doorsLeft() {
        int n = 0;
        for (MainDoor d : doors) if (!d.isDone()) n++;
        return n;
    }

    private int seepLeft() {
        int n = 0;
        for (SeepDoor d : seepDoors) if (!d.isDone()) n++;
        return n;
    }

    private void fail(int count, String line) {
        mistakes += count;
        chances = Math.max(0, chances - count);
        game.audio.mistake(1f - (float) chances / MAX_CHANCES);   // a heartbeat: quiet at first, louder with every mistake

        if (chances <= 0) {
            startJumpscare();
            return;
        }
        if (chances <= LOW_CHANCES && !warnedLow) {
            warnedLow = true;
            dialogue.say(line, "I'm running out of chances... Something is in the house.");
        } else {
            dialogue.say(line);
        }
    }


    private void gainChances() {
        chances = Math.min(MAX_CHANCES, chances + CHANCES_PER_TASK);
        game.audio.play("sfx_bell", 0.9f);   // a whole task finished: bell
        if (chances > LOW_CHANCES) warnedLow = false;
    }

    private void startJumpscare() {
        startJumpscare("IT FOUND YOU", "You made too many mistakes. It heard every one.");
    }


    private void updateTaskClock(float delta) {
        if (currentTask != clockTask) {   // a new task just started: the clock starts from 0
            clockTask = currentTask;
            taskClock = 0f;
        }
        timerDanger = 0f;
        guideAlpha = 0f;
        if (currentTask < 1 || currentTask > LAST_TIMED_TASK) return;

        taskClock += delta;
        timerDanger = Math.min(1f, taskClock / TASK_TIME);
        guideAlpha = MathUtils.clamp((taskClock - GUIDE_AT) / 1.5f, 0f, 1f);   // fades in over 1.5 seconds
        if (taskClock >= TASK_TIME) {
            taskClock = 0f;
            startJumpscare("TIME RAN OUT", "You took too long. It found you.");
        }
    }

    private void playHeadLaugh(float vol, float pitch) {
        game.audio.play("sfx_laugh", vol, pitch, MathUtils.random(-0.7f, 0.7f));
    }


    private void updateHeadsHorror(float delta) {
        if (laughCooldown > 0f) laughCooldown -= delta;
        if (!headsGame.isActive() || survived || !headsGame.isFast()) return;   // (before that: only the laughs when you click)

        float crazy = headsGame.getCrazy();   // 0 when it just got intense, 1 at the end

        if (!crazyStarted) {
            // the change: a sting, a deep thump and a big laugh
            crazyStarted = true;
            game.audio.play("sfx_sting", 0.9f, 0.8f, 0f);
            game.audio.play("sfx_thump", 0.9f, 0.7f, 0f);
            playHeadLaugh(0.85f, 0.85f);
            laughTimer = 0.8f;
            headsHorrorTimer = 1.6f;
        }

        // the laughter goes crazy: several laughs at once, with different pitches, from different sides
        laughTimer -= delta;
        if (laughTimer <= 0f) {
            int laughs = 1 + (crazy > 0.35f ? 1 : 0) + (crazy > 0.7f ? 1 : 0);
            for (int i = 0; i < laughs; i++) {
                playHeadLaugh(MathUtils.random(0.45f, 0.65f) + 0.3f * crazy, MathUtils.random(0.6f, 1.4f));
            }
            laughTimer = MathUtils.lerp(LAUGH_GAP_START, LAUGH_GAP_END, crazy) * MathUtils.random(0.7f, 1.3f);
        }

        // more horror sounds: stings, creaks, thumps, whispers, deep wind, a dying power hum
        headsHorrorTimer -= delta;
        if (headsHorrorTimer <= 0f) {
            int sounds = crazy > 0.6f && MathUtils.randomBoolean() ? 2 : 1;
            for (int i = 0; i < sounds; i++) {
                String name = HEAD_HORROR[MathUtils.random(HEAD_HORROR.length - 1)];
                // low pitches make everything darker and bigger
                game.audio.play(name, MathUtils.random(0.5f, 0.75f) + 0.2f * crazy, MathUtils.random(0.6f, 1.05f),
                    MathUtils.random(-0.8f, 0.8f));
            }
            headsHorrorTimer = MathUtils.lerp(HORROR_GAP_START, HORROR_GAP_END, crazy) * MathUtils.random(0.6f, 1.4f);
        }
    }

    private void stopHeadsSounds() {
        game.audio.stopEffect("sfx_laugh");
        for (String name : HEAD_HORROR) game.audio.stopEffect(name);
    }

    private void startDark() {
        darkStarted = true;
        laughCooldown = 0f;
        crazyStarted = false;
        headsGame.start();
        game.audio.startHorrorMusic();   // the horror music plays during the dark
        dialogue.say("It's pitch black in here... I can't see anything.",
            "Something is coming. Click the faces to make them go away!");
    }

    private void startMenuScare() {
        if (menuScareFace == null && Gdx.files.internal(MENU_SCARE_FILE).exists()) {
            menuScareFace = new Texture(Gdx.files.internal(MENU_SCARE_FILE), true);
            menuScareFace.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);
        }
        jumpscare.setVolume(game.audio.getMaster());
        if (menuScareFace != null) jumpscare.start(menuScareFace, 0.5f, MENU_SCARE_SIZE);   // 0.5 = the head stays in the middle of the screen
        else jumpscare.start();
    }

    private void startJumpscare(String title, String text) {
        startJumpscare(title, text, null, 0.5f);
    }

    private void startJumpscare(String title, String text, Texture pic, float focusY) {
        drawers.close();
        headsGame.stop();
        stopHeadsSounds();
        game.audio.stopHorrorMusic(true);   // the music stops at once: only the scream (jumpscare.wav, the same for every jumpscare)
        minigame.close();
        leakGame.close();
        unplugGame.close();
        medkitGame.close();
        doorGame.close();
        towelGame.close();
        game.audio.setMood(0.1f, 0.05f, 0f);   // the storm goes quiet: only the scream (jumpscare.wav)
        game.audio.setMusic(0f, 0f);
        game.audio.setHorrorEvents(false);
        game.audio.setHeartbeat(0f);
        game.audio.setTimerHeartbeat(0f, 0f);
        gameOver = true;
        failedTask = currentTask;
        gameOverTimer = 0f;
        gameOverTitle = title;
        gameOverText = text;
        victory = false;
        jumpscare.setVolume(game.audio.getMaster());   // (the scream follows the volume slider)
        if (pic != null) jumpscare.start(pic, focusY);
        else jumpscare.start();
    }

    private GameWindow windowAt(float x, float y, boolean wantClosed) {
        if (!windowsActive) return null;
        for (GameWindow w : windows) {
            if (w.getRoomId().equals(current.getId()) && w.isClosed() == wantClosed && w.contains(x, y)) {
                return w;
            }
        }
        return null;
    }

    private com.badlogic.gdx.graphics.Texture roomPicture() {
        // kitchen and living room: from the storm until the leaks task is finished the pictures always have the leak
        // (windows open -> open window picture, windows closed -> closed window picture, both with the leak)
        if (current.getLeakUntilTask() >= 0 && windowsActive) {
            if (currentTask >= current.getLeakUntilTask()) return current.getTexture();
            int openMask = 0, bit = 0;
            for (GameWindow w : windows) {
                if (!w.getRoomId().equals(current.getId())) continue;
                if (!w.isClosed()) openMask |= (1 << bit);
                bit++;
            }
            if (openMask != 0 && current.getOpenWindowTexture(openMask) != null) {
                return current.getOpenWindowTexture(openMask);
            }
            // the bucket is placed in this room: the picture without the leak
            for (Leak l : leaks) {
                if (l.getRoomId().equals(current.getId()) && l.isDone()) return current.getTexture();
            }
            return current.getLeakTexture() != null ? current.getLeakTexture() : current.getTexture();
        }

        // while a window of the room is still open (the windows task), show the picture with the open window
        if (current.getOpenWindowTexture(1) != null && windowsActive) {
            int openMask = 0, bit = 0;   // which of the room's windows are open (first = bit 0, second = bit 1)
            for (GameWindow w : windows) {
                if (!w.getRoomId().equals(current.getId())) continue;
                if (!w.isClosed()) openMask |= (1 << bit);
                bit++;
            }
            if (openMask != 0) return current.getOpenWindowTexture(openMask);
        }
        // storage room 1: the buckets stand in the room from the very start, until you take them
        // (next to the puddle during the leaks task, before that there is no puddle yet)
        if (current.getBucketTexture() != null && !bucketPickup.isTaken()) {
            if (currentTask == 2) return current.getBucketTexture();
            if (current.getBucketNoLeakTexture() != null) return current.getBucketNoLeakTexture();
        }
        if (current.getLeakTexture() != null && currentTask >= 2) {
            for (Leak l : leaks) {
                if (l.getRoomId().equals(current.getId()) && !l.isDone()) return current.getLeakTexture();
            }
        }
        return current.getTexture();
    }

    private Leak leakAt(float x, float y) {
        if (currentTask < 2) return null;
        for (Leak l : leaks) {
            if (l.getRoomId().equals(current.getId()) && l.contains(x, y)) return l;
        }
        return null;
    }

    private Device deviceAt(float x, float y) {
        if (currentTask < 3) return null;
        for (Device d : devices) {
            if (d.getRoomId().equals(current.getId()) && d.contains(x, y)) return d;
        }
        return null;
    }

    private MainDoor doorAt(float x, float y) {
        if (currentTask < 4) return null;
        for (MainDoor d : doors) {
            if (d.getRoomId().equals(current.getId()) && d.contains(x, y)) return d;
        }
        return null;
    }

    private SeepDoor seepAt(float x, float y) {
        if (currentTask < 5) return null;
        for (SeepDoor d : seepDoors) {
            if (d.getRoomId().equals(current.getId()) && d.contains(x, y)) return d;
        }
        return null;
    }

    private boolean clothAt(float x, float y) {
        if (currentTask < 5 || hasCloth || !current.getId().equals("storage1")) return false;
        return Math.abs(x - CLOTH_X) <= CLOTH_W / 2f + 10f && Math.abs(y - CLOTH_Y) <= 55f;
    }

    private boolean bucketAt(float x, float y) {
        if (currentTask != 2 || bucketPickup.isTaken() || !current.getId().equals(bucketPickup.getRoomId())) return false;
        return bucketPickup.contains(x, y);
    }

    private int kitCount() {
        int n = 0;
        for (boolean b : kitFound) if (b) n++;
        return n;
    }

    private boolean medkitAt(float x, float y) {
        return currentTask == 6 && current.getId().equals("bedroom") && MEDKIT_AREA.contains(x, y);
    }

    private void openMedkit() {
        int total = MedkitMinigame.NAMES.length;
        if (currentTask > 6 || medkitGame.isDone()) {
            dialogue.say("The kit is already packed.");
        } else if (kitCount() < total) {
            dialogue.say("An empty first aid case. I still need " + (total - kitCount()) + " more things for it.");
        } else {
            game.audio.play("sfx_click", 0.8f, 0.9f, 0f);
            medkitGame.open();
        }
    }

    private boolean collectKitItem(Item item) {
        int idx = MedkitMinigame.indexOf(item.getName());
        if (idx < 0 || kitFound[idx]) return false;
        item.setVisible(false);
        takeKitMaterial(idx);
        return true;
    }

    private void takeKitMaterial(int idx) {
        kitFound[idx] = true;
        game.audio.play("sfx_pickup");
        int left = MedkitMinigame.NAMES.length - kitCount();
        if (left == 0) {
            dialogue.say("Got " + MedkitMinigame.LABELS[idx] + ". That's everything!",
                "Now where's the medkit? I think I left it in my room, next to the bed.");
        } else {
            dialogue.say("Got " + MedkitMinigame.LABELS[idx] + ". " + left + " more things to find.");
        }
    }

    private boolean matchOnTable() {
        return current.getId().equals("kitchen") && !kitFound[MATCH_INDEX];
    }

    private boolean kitNoteOnTable() {
        // The player takes the physical note when they open it; it must no longer
        // be drawn or clickable on the kitchen table afterward.
        return current.getId().equals("kitchen") && !kitPaperOpened;
    }

    private boolean kitNoteAt(float x, float y) {
        if (currentTask != 6 || !kitNoteOnTable()) return false;
        // Slightly generous bounds around the same tabletop footprint as the drawing.
        return x >= 1042f && x <= 1098f && y >= 254f && y <= 306f;
    }

    private boolean matchAt(float x, float y) {
        return matchOnTable() && Math.abs(x - MATCH_X) <= MATCH_W / 2f + 8f && Math.abs(y - MATCH_Y) <= MATCH_H / 2f + 10f;
    }

    private void onGrab(Item item, float x, float y) {
        // medkit task: clicking something that is NOT part of the medkit (knife, plates, tupperware...) = wrong answer
        boolean wrongKitItem = currentTask == 6 && !item.getName().equals("flashlight")
            && !MedkitMinigame.isMaterial(item.getName());
        if (wrongKitItem) {
            drawers.jolt(item);
            game.audio.play("sfx_wrong", 0.8f);
        }

        if (item.getName().equals("flashlight")) {
            drawers.takeFlashlight();
            drawers.close();
            game.audio.play("sfx_flashlight");   // the click, then the bell from gainChances()
            flashlightFound = true;
            currentTask = Math.max(currentTask, 1);
            gainChances();

            // the storm blows the windows open: task 2 begins (a flash of lightning and howling wind hide the switch)
            startWindowBlast();

            dialogue.say("Found it! Come on, turn on...",
                "The battery is almost dead. It barely lights anything.",
                "The windows just blew open... and the ceiling is leaking too!",
                "I should close the windows first.");
        } else if (item.getName().equals(DrawerView.KEY_NAME) && currentTask == 4 && !hasKey) {
            // task 5: the key for the main doors goes into the bag
            item.setVisible(false);
            hasKey = true;
            game.audio.play("sfx_pickup");
            dialogue.say("Got the key! This must be the one for the doors.",
                "One door in the living room, one in the kitchen. Let's lock them!");
        } else if (item.getName().equals("key") && currentTask == 4 && !hasKey) {
            // the other keys are decoys
            game.audio.play("sfx_clatter", 0.6f, MathUtils.random(0.85f, 1.2f), 0f);
            dialogue.say("Not this one. It doesn't look like the key for the doors.");
        } else if (currentTask == 6 && collectKitItem(item)) {
            // a medkit material went into the bag
        } else if (item.isSharpAt(x, y)) {
            // only the sharp part (blade, tip, prongs) hurts; handles are safe
            drawers.hurt();
            game.audio.play("sfx_cut");
            game.audio.play("sfx_ouch");
            game.audio.play("sfx_hurt", 0.6f);
            sharpHits++;
            if (currentTask == 0 && sharpHits >= MAX_SHARP_HITS) {
                startJumpscare();   // too many cuts while searching for the flashlight
            } else {
                fail(1, OUCH[ouchIndex % OUCH.length]);
            }
            ouchIndex++;
        } else if (!wrongKitItem) {
            // harmless items (keys, pills) and the safe parts of sharp things (handles) can be moved with no penalty
            game.audio.play("sfx_clatter", 0.6f, MathUtils.random(0.85f, 1.2f), 0f);
        }
    }

    private void startWindowBlast() {
        blastT = 0f;
        blastSwapped = false;
        blastThunder = false;
        game.audio.lightning(1f);      // the crack happens WITH the flash
        game.audio.play("sfx_howl", 1f);   // the wind starts howling
    }

    private void updateWindowBlast(float delta) {
        if (blastT < 0f) return;
        blastT += delta;
        if (!blastSwapped && blastT >= BLAST_SWAP) {
            // the screen is white now: switch to the open windows and the puddles
            blastSwapped = true;
            windowsActive = true;
            for (GameWindow w : windows) {
                w.setLevel(START_OPEN);
                w.snap();
            }
            game.audio.play("sfx_gust", 0.9f);
        }
        if (!blastThunder && blastT >= BLAST_THUNDER) {
            blastThunder = true;
            game.audio.thunder(1f);
        }
        if (blastT >= BLAST_TIME) blastT = -1f;
    }

    private float blastFlash() {
        if (blastT < 0f) return 0f;
        float t = blastT;
        if (t < BLAST_SWAP) return t / BLAST_SWAP;                 // very fast rise to full white
        if (t < 0.20f) return 1f;                                  // fully white (the switch happens here)
        if (t < 0.30f) return 1f - 0.65f * (t - 0.20f) / 0.10f;    // drops to a flicker
        if (t < 0.38f) return 0.35f + 0.45f * (t - 0.30f) / 0.08f; // second flash
        return 0.8f * Math.max(0f, 1f - (t - 0.38f) / (BLAST_TIME - 0.38f));   // slow fade out
    }

    private void drawBlast() {
        float f = blastFlash();
        if (f < 0.01f) return;
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.setColor(0.93f, 0.96f, 1f, f);
        shapes.rect(0, 0, Main.WORLD_WIDTH, Main.WORLD_HEIGHT);
        shapes.end();
    }

    private void onWindowPress() {
        GameWindow w = minigame.getTarget();
        WindowMinigame.Result result = minigame.press();

        if (result == WindowMinigame.Result.SUCCESS) {
            if (w != null && w.isClosed()) {
                game.audio.play("sfx_shut");   // the window slams shut
                if (closedCount() == windows.size) {
                    currentTask = Math.max(currentTask, 2);
                    gainChances();
                    dialogue.say("That's all of them. The wind can't get in now.",
                        "Now the leaks. I'll need a bucket to catch the water... I saw some in the storage room.");
                } else {
                    game.audio.play("sfx_ding", 0.7f);
                    dialogue.say("That one's shut. " + (windows.size - closedCount()) + " more to go.");
                }
            } else {
                game.audio.play("sfx_window_step");   // the window moves one step closer to closed
            }
        } else if (result == WindowMinigame.Result.FAIL) {
            game.audio.play("sfx_gust");               // the wind pushes it open again
            fail(1, MISS[missIndex % MISS.length]);
            missIndex++;
        }
    }

    @Override
    public void render(float delta) {
        game.muteKeyEnabled = !doorGame.isActive();   // M (mute) is also one of the letters of the door minigame: do not mute then
        // ESC closes the minigame or the drawer first, otherwise goes back to the menu
        if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) {
            if (pauseMenu.isOpen()) {
                pauseMenu.close();                 // ESC again = continue
            } else if (tutorial.isOpen()) {
                tutorial.close();
            } else if (medkitGame.isActive()) {
                medkitGame.close();
            } else if (towelGame.isActive()) {
                towelGame.close();
            } else if (doorGame.isActive()) {
                doorGame.close();
            } else if (unplugGame.isActive()) {
                unplugGame.close();
            } else if (leakGame.isActive()) {
                leakGame.close();
            } else if (minigame.isActive()) {
                minigame.close();
            } else if (drawers.isOpen()) {
                drawers.close();
                game.audio.play("sfx_drawer_close");
            } else if (gameOver) {
                game.setScreen(new MainMenuScreen(game));   // (on the end screens ESC still goes straight to the menu)
                return;
            } else if (!jumpscare.isActive()) {
                pausePending = true;                       // the pause menu opens at the end of this frame
            }
        }

        // the game is lost (jumpscare)
        if (gameOver) {
            renderGameOver(delta);
            return;
        }

        // the ??? button: a jumpscare that is NOT game over (the game goes on afterwards)
        if (jumpscare.isActive()) {
            viewport.apply();
            Gdx.graphics.setSystemCursor(Cursor.SystemCursor.Arrow);
            jumpscare.update(delta);
            ScreenUtils.clear(0, 0, 0, 1);
            game.batch.setProjectionMatrix(viewport.getCamera().combined);
            jumpscare.render(game.batch);
            return;
        }

        // the pause menu: the game stands still behind it
        if (pauseMenu.isOpen()) {
            viewport.apply();
            Vector2 pm = viewport.unproject(new Vector2(Gdx.input.getX(), Gdx.input.getY()));
            PauseMenu.Action action = pauseMenu.update(delta, pm.x, pm.y, Gdx.input.justTouched(), Gdx.input.isTouched());
            if (action == PauseMenu.Action.MAIN_MENU) {
                game.setScreen(new MainMenuScreen(game));
                return;
            }
            if (action == PauseMenu.Action.RESTART) {
                game.fadeFromBlack(1.2f);
                game.setScreen(new OpeningScene(game));   // the whole game starts again from the opening scene
                return;
            }
            if (action == PauseMenu.Action.CONTINUE) pauseMenu.close();
            if (action == PauseMenu.Action.SCARE) {
                pauseMenu.close();
                startMenuScare();
            }
            pauseMenu.render(viewport.getCamera().combined, pm.x, pm.y, true);   // (also in the frame where it closes, so nothing flickers)
            return;
        }

        // the help guide: the "?" button (it lights up when you do nothing for 15 seconds) and the slides
        viewport.apply();
        Vector2 tutMouse = viewport.unproject(new Vector2(Gdx.input.getX(), Gdx.input.getY()));
        boolean tutJustOpened = false;
        if (!tutorial.isOpen()) {
            boolean activity = Gdx.input.isTouched() || Gdx.input.isKeyJustPressed(Input.Keys.ANY_KEY)
                || !current.getId().equals(tutorialRoomId);
            tutorialRoomId = current.getId();
            tutorial.updateIdle(delta, activity);
            if (!survived && !fadingOut && Gdx.input.justTouched() && tutorial.buttonContains(tutMouse.x, tutMouse.y)) {
                tutorial.open(tutorialSlideForContext());
                tutJustOpened = true;
            }
        }
        if (tutorial.isOpen()) {   // the game stands still while the slides are open
            if (!tutJustOpened) tutorial.handleInput(tutMouse.x, tutMouse.y, Gdx.input.justTouched());
            if (tutorial.isOpen()) {
                tutorial.update(delta);
                tutorial.render(game, viewport.getCamera().combined, tutMouse.x, tutMouse.y);
                return;
            }
        }

        time += delta;
        if (!survived) game.runTime += delta;   // the play time (not counted while paused or in the help slides)
        lightning.update(delta);
        updateWindowBlast(delta);
        updateAudioMood();
        updateTaskSounds(delta);
        viewport.apply();
        Vector2 mouse = viewport.unproject(new Vector2(Gdx.input.getX(), Gdx.input.getY()));

        dialogue.update(delta);
        drawers.update(delta);
        minigame.update(delta);
        leakGame.update(delta, mouse.x, mouse.y);
        // the ceiling drips: onto the puddle while the picture shows it, into the bucket once the leak is stopped (the leak keeps dripping)
        boolean puddleShown = currentTask >= 2
            || (current.getLeakUntilTask() >= 0 && windowsActive && currentTask < current.getLeakUntilTask());
        if (!leakGame.isActive()) leakDrips.update(delta, leaks, current.getId(), puddleShown, currentTask >= 2);   // the ceiling drips wait while you play the minigame
        wallPlugs.update(delta);
        windGusts.update(delta, windows, current.getId(), windowsActive);   // wind blows in through every window that is still open
        float gustVol = windGusts.takeGustSound();
        if (gustVol > 0f) game.audio.play("sfx_gust", 0.3f * gustVol, MathUtils.random(0.9f, 1.1f), 0f);   // a soft whoosh when a strong gust bursts in
        unplugGame.update(delta, mouse.x, mouse.y, Gdx.input.justTouched(), Gdx.input.isTouched());
        medkitGame.update(delta, mouse.x, mouse.y, Gdx.input.justTouched(), Gdx.input.isTouched());
        headsGame.update(delta, mouse.x, mouse.y, Gdx.input.justTouched());

        doorGame.update(delta, Gdx.input.justTouched());
        towelGame.update(delta, mouse.x, mouse.y, Gdx.input.justTouched(), Gdx.input.isTouched());
        for (GameWindow w : windows) w.update(delta);
        if (flashlightFound && lightLevel < 1f) {
            lightLevel = Math.min(1f, lightLevel + delta * LIGHT_SPEED);
        }

        // leak minigame: the ONLY sound is a drop landing in the bucket (no dripping, no splashing)
        leakGame.takeSpawns();   // (just forget it: a drop leaving the ceiling makes no sound)
        if (leakGame.takeCatches() > 0) {
            game.audio.play("sfx_plink", 0.9f, MathUtils.random(0.9f, 1.3f), 0f);  // a drop lands in the bucket
        }
        int misses = leakGame.takeMisses();
        if (misses > 0) {
            fail(misses, SPILL[spillIndex % SPILL.length]);
            spillIndex++;
        }

        // the 20th drop was caught: this leak is stopped
        if (leakGame.takeFinished()) {
            Leak l = leakGame.getTarget();
            if (l != null) l.setDone(true);
            if (leaksLeft() == 0) {
                currentTask = Math.max(currentTask, 3);
                gainChances();
                dialogue.say("That's the last leak. The floor is finally safe.",
                    "The power could surge back any second! I have to unplug everything, fast!");
            } else {
                game.audio.play("sfx_ding", 0.7f);
                dialogue.say("Leak stopped. " + leaksLeft() + " more to go.");
            }
        }

        // pulled the plug too fast or too slow: the fail effect
        int plugFails = unplugGame.takeZaps();
        if (plugFails > 0) {
            game.audio.play("sfx_spark", 0.9f);   // a slight spark
            String[] lines = unplugGame.wasTooFast() ? TOO_FAST : TOO_SLOW;
            fail(plugFails, lines[plugIndex % lines.length]);
            plugIndex++;
        }

        // the plug came out: this device is unplugged
        if (unplugGame.takeFinished()) {
            Device d = unplugGame.getTarget();
            if (d != null) d.setDone(true);
            game.audio.play("sfx_unplug");
            if (devicesLeft() == 0) {
                currentTask = Math.max(currentTask, 4);
                gainChances();
                dialogue.say("That's everything. No more sparks... for now.",
                    "Now I have to lock both main doors. One in the living room, one in the kitchen!",
                    "But I need the key first... I think I saw some keys in the kitchen drawers.");
            } else {
                game.audio.play("sfx_ding", 0.7f);
                dialogue.say("Unplugged. " + devicesLeft() + " more to go!");
            }
        }

        // the spam bar of the door lock ran completely empty: instant jumpscare
        if (doorGame.takeDrained()) {
            startJumpscare("THE DOOR WAS NEVER LOCKED", "The bolt slid back. It was already inside.");
        }

        // wrong letter, too early or too slow on the lock: the fail effect
        int doorFails = doorGame.takeFails();
        if (doorFails > 0) {
            game.audio.play("sfx_jam");
            String[] lines = doorGame.getFailReason() == DoorMinigame.FAIL_WRONG_KEY ? DOOR_WRONG
                : doorGame.getFailReason() == DoorMinigame.FAIL_TOO_EARLY ? DOOR_EARLY : DOOR_SLOW;
            fail(doorFails, lines[doorIndex % lines.length]);
            doorIndex++;
        }

        // the lock clicked: this door is locked
        if (doorGame.takeFinished()) {
            MainDoor d = doorGame.getTarget();
            if (d != null) d.setDone(true);
            game.audio.play("sfx_key_turn");      // the key turns...
            game.audio.play("sfx_lock", 1f, 1f, 0f); // ...and the bolt clicks
            if (doorsLeft() == 0) {
                currentTask = Math.max(currentTask, 5);
                gainChances();
                dialogue.say("Both doors are locked. Nothing is coming in that way.",
                    "...But I can hear rain water coming in under the door!");
            } else {
                game.audio.play("sfx_ding", 0.7f);
                dialogue.say("Door locked. " + doorsLeft() + " more to go!");
            }
        }

        // the cloth slipped off the line or skipped a spot: the fail effect
        if (towelGame.takeWipe()) {   // wiping the gap with the cloth: the water splash
            game.audio.play("sfx_wipe", 0.8f, MathUtils.random(0.92f, 1.12f), 0f);
        }
        int towelFails = towelGame.takeFails();
        if (towelFails > 0) {
            game.audio.play("sfx_splash", 0.8f);
            String[] lines = towelGame.getFailReason() == TowelMinigame.FAIL_OUTSIDE ? TOWEL_OUTSIDE : TOWEL_SKIPPED;
            fail(towelFails, lines[towelIndex % lines.length]);
            towelIndex++;
        }

        // the gap is covered: this door is sealed
        if (towelGame.takeFinished()) {
            SeepDoor d = towelGame.getTarget();
            if (d != null) d.setDone(true);
            game.audio.play("sfx_shut", 0.6f);
            if (seepLeft() == 0) {
                currentTask = Math.max(currentTask, 6);
                gainChances();
                dialogue.say("Both doors are sealed. The water has stopped coming in.",
                    "...I should store the emergency kit before anything else happens.");
            } else {
                game.audio.play("sfx_ding", 0.7f);
                dialogue.say("Sealed! " + seepLeft() + " more to go.");
            }
        }

        // the hidden task clock: when it reaches 2 minutes, the jumpscare starts
        updateTaskClock(delta);

        // a mistake used up the last chance: the jumpscare starts
        if (gameOver) {
            renderGameOver(delta);
            return;
        }

        // The checklist stays visible while materials remain to be found. Once all
        // six are collected, it smoothly slides back out to the right.
        updateKitList(delta, kitPaperOpened && currentTask == 6
            && kitCount() < MedkitMinigame.NAMES.length
            && !medkitGame.isDone() && !medkitGame.isActive());

        // task 7: packing the medkit
        if (medkitGame.takePlaced() > 0) {
            game.audio.play("sfx_ding", 0.8f, MathUtils.random(0.95f, 1.1f), 0f);
        }
        int kitWrong = medkitGame.takeFails();
        if (kitWrong > 0) {
            game.audio.play("sfx_clatter", 0.8f, MathUtils.random(0.9f, 1.1f), 0f);
            fail(kitWrong, KIT_WRONG[kitWrongIndex % KIT_WRONG.length]);
            kitWrongIndex++;
        }
        if (medkitGame.takeFinished()) {
            game.audio.play("sfx_shut");
            currentTask = Math.max(currentTask, 7);
            gainChances();
            rooms.get("bedroom").changeTexture("bedroom_cw_no_firstaid.png");   // the first aid kit is gone from the picture
            dialogue.say("The kit is packed and ready.", "Now I need to get to the storage room, quick!",
                "It's the only safe place in the house. It has no windows.");
        }

        // task 8: the faces in the dark
        if (headsGame.takeBanished() > 0) {
            game.audio.play("sfx_whoosh", 0.8f, MathUtils.random(0.95f, 1.05f), 0f);   // a face goes away
            // sometimes a laugh follows (more often the more intense it gets)
            float intensity = headsGame.getIntensity();
            if (laughCooldown <= 0f && MathUtils.random() < MathUtils.lerp(CLICK_LAUGH_MIN, CLICK_LAUGH_MAX, intensity)) {
                playHeadLaugh(0.55f + 0.25f * intensity, MathUtils.random(0.85f, 1.15f));
                laughCooldown = headsGame.isFast() ? 0.5f : 2.5f;
            }
        }
        updateHeadsHorror(delta);
        if (headsGame.takeSpawns() > 0) {
            game.audio.play("sfx_creak", 0.5f, MathUtils.random(0.55f, 0.8f), MathUtils.random(-0.6f, 0.6f));   // something moves in the dark
        }
        int headScare = headsGame.takeScare();
        if (headScare >= 0) {   // a face was not clicked in time
            startJumpscare("YOU WERE TOO SLOW", "It reached you in the dark.",
                headsGame.getScareTexture(headScare), HeadsMinigame.SCARE_FOCUS[headScare]);
        }
        if (headsGame.takeFinished()) {   // the minute is over
            stopHeadsSounds();              // the laughter and the horror sounds stop
            game.audio.stopHorrorMusic();   // the music fades out
            survived = true;
            survivedTimer = 0f;
            game.audio.setHorrorEvents(false);
        }
        if (survived && !gameOver) {
            survivedTimer += delta;
            if (survivedTimer >= SURVIVED_WAIT) {   // the final cutscene (click to continue), then the "you survived" card
                game.fadeFromBlack(2.0f);   // the final cutscene fades in from black
                game.setScreen(new FinalScene(game));
                return;
            }
        }

        // fade between rooms
        if (fadingOut) {
            fade += delta * FADE_SPEED;
            if (fade >= 1f) {
                fade = 1f;
                current = rooms.get(pendingRoom);
                if (currentTask == 7 && !darkStarted && current.getId().equals("storage1")) startDark();
                fadingOut = false;
                leftReveal = 0f;
                rightReveal = 0f;
            }
        } else if (fade > 0f) {
            fade = Math.max(0f, fade - delta * FADE_SPEED);
        }
        // task 6 scare: you turn around to storage room 2 with the cloth and someone is standing by the door
        if (psstDelay >= 0f) {   // waiting for the "psst"
            psstDelay -= delta;
            if (psstDelay < 0f) game.audio.play("sfx_psst", 0.9f, 1f, -0.25f);
        }
        if (psstLock > 0f) psstLock = Math.max(0f, psstLock - delta);   // the player must wait until the "psst" is over
        if (scareLightning != null) {
            scareLightning.update(delta);
            if (scareLightning.getFlash() > 0f) scareLightning.setEnabled(false);   // it struck once, that is all
        }
        if (ghostTimer < 0f) {
            if (!ghostDone && currentTask == 5 && hasCloth && current.getId().equals("storage2")) {
                ghostTimer = 0f;
                scareLaughed = false;                   // the face is a quick close-up (see the drawing below)
                game.audio.play("sfx_storage_scare");   // the scare sound as the figure appears (skipped if the sound file is missing)
                // the usual lightning (nothing changed in it): its first strike comes after GHOST_TIME seconds
                scareLightning = new Lightning(game.audio, GHOST_TIME, 1000f, 1000f);
            }
        } else if (!current.getId().equals("storage2")) {
            ghostTimer = -1f;                    // you left before the lightning: it happens next time
            if (scareLightning != null) scareLightning.setEnabled(false);
        } else {
            ghostTimer += delta;
            if (!scareLaughed && ghostTimer >= GHOST_TIME - SCARE_FADE) {   // the laugh starts as the face fades
                scareLaughed = true;
                game.audio.play("sfx_laugh");
            }
            if (scareLightning != null && scareLightning.getFlash() > 0f) {
                ghostTimer = -1f;                // the lightning strikes and the face is gone
                ghostDone = true;
                Gdx.app.log("Scare", "The lightning struck (the usual crack + thunder were played).");
            }
        }

        boolean busy = fadingOut || fade > 0f || psstLock > 0f;   // (no clicking while the "psst" plays)
        boolean drawerOpen = drawers.isOpen();
        boolean windowOpen = minigame.isActive();
        boolean leakOpen = leakGame.isActive();
        boolean unplugOpen = unplugGame.isActive();
        boolean doorOpen = doorGame.isActive();
        boolean towelOpen = towelGame.isActive();
        boolean medkitOpen = medkitGame.isActive();
        boolean headsOpen = headsGame.isActive();
        boolean roomActive = !busy && !drawerOpen && !windowOpen && !leakOpen && !unplugOpen && !doorOpen
            && !towelOpen && !medkitOpen && !headsOpen && !survived;

        boolean inside = mouse.x >= 0 && mouse.x <= Main.WORLD_WIDTH
            && mouse.y >= 0 && mouse.y <= Main.WORLD_HEIGHT;

        Hotspot hs = (roomActive && inside) ? current.hotspotAt(mouse.x, mouse.y) : null;
        boolean free = roomActive && inside && hs == null;
        boolean hoverMedkit = free && medkitAt(mouse.x, mouse.y);
        GameWindow openWindow = free ? windowAt(mouse.x, mouse.y, false) : null;  // an open window
        GameWindow shutWindow = free ? windowAt(mouse.x, mouse.y, true) : null;   // an already closed window
        Leak hoverLeak = free ? leakAt(mouse.x, mouse.y) : null;
        Device hoverDevice = free ? deviceAt(mouse.x, mouse.y) : null;
        MainDoor hoverDoor = free ? doorAt(mouse.x, mouse.y) : null;
        SeepDoor hoverSeep = free ? seepAt(mouse.x, mouse.y) : null;
        boolean hoverCloth = free && clothAt(mouse.x, mouse.y);
        boolean hoverBucket = free && bucketAt(mouse.x, mouse.y);
        boolean hoverMatch = free && matchAt(mouse.x, mouse.y);
        boolean hoverKitNote = free && kitNoteAt(mouse.x, mouse.y);
        boolean overLeft = roomActive && inside && current.getLeftTarget() != null && mouse.x < EDGE_ZONE;
        boolean overRight = roomActive && inside && current.getRightTarget() != null
            && mouse.x > Main.WORLD_WIDTH - EDGE_ZONE;
        Item hoverItem = (drawerOpen && !busy && inside) ? drawers.itemAt(mouse.x, mouse.y) : null;
        boolean overButton = windowOpen && !busy && minigame.buttonContains(mouse.x, mouse.y);

        // the shadow lifts and the light grows as the mouse gets closer to that side
        float leftAim = overLeft ? 1f - mouse.x / EDGE_ZONE : 0f;
        float rightAim = overRight ? 1f - (Main.WORLD_WIDTH - mouse.x) / EDGE_ZONE : 0f;
        float smooth = Math.min(1f, delta * 6f);
        leftReveal += (leftAim - leftReveal) * smooth;
        rightReveal += (rightAim - rightReveal) * smooth;

        boolean overPuddle = hoverLeak != null && !hoverLeak.isDone();
        boolean overPlugged = hoverDevice != null && !hoverDevice.isDone();
        boolean overUnlocked = hoverDoor != null && !hoverDoor.isDone();
        boolean overSeep = hoverSeep != null && !hoverSeep.isDone();
        boolean overPlug = unplugOpen && (unplugGame.isGrabbed() || unplugGame.isOverPlug(mouse.x, mouse.y));
        Gdx.graphics.setSystemCursor(
            (hs != null || openWindow != null || overPuddle || overPlugged || overUnlocked || overLeft || overRight
                || overSeep || hoverCloth || hoverBucket || hoverMatch || hoverKitNote || towelOpen
                || hoverMedkit || (medkitOpen && medkitGame.isOverPiece(mouse.x, mouse.y))
                || (headsOpen && headsGame.isOverHead(mouse.x, mouse.y))
                || hoverItem != null || drawers.isDragging() || overButton || overPlug)
                ? Cursor.SystemCursor.Hand
                : Cursor.SystemCursor.Arrow);

        // clicks and dragging
        if (windowOpen && !busy) {
            boolean pressed = Gdx.input.justTouched() && overButton;
            if (pressed || Gdx.input.isKeyJustPressed(Input.Keys.SPACE)) onWindowPress();
        } else if (leakOpen || unplugOpen || doorOpen || towelOpen || medkitOpen || headsOpen) {
            // the minigames read the mouse and keys by themselves; here we only add the door rattle sound
            if (doorOpen && (Gdx.input.justTouched() || Gdx.input.isKeyJustPressed(Input.Keys.SPACE))) {
                game.audio.play("sfx_rattle", 0.5f, MathUtils.random(0.8f, 1.25f), 0f);
            }
        } else if (drawerOpen && !busy) {
            if (Gdx.input.justTouched()) {
                if (hoverItem != null) {
                    Item grabbed = drawers.grab(mouse.x, mouse.y);
                    if (grabbed != null) onGrab(grabbed, mouse.x, mouse.y);
                } else if (drawers.isOverBuriedFlashlight(mouse.x, mouse.y)) {
                    // something is still lying on top of it: it cannot be grabbed yet
                    game.audio.play("sfx_clatter", 0.35f, 0.9f, 0f);
                    dialogue.say("The flashlight is buried under all this stuff...",
                        "I have to move everything off it first!");
                } else if (!drawers.insidePanel(mouse.x, mouse.y)) {
                    drawers.close();
                    game.audio.play("sfx_drawer_close");
                }
            }
            if (drawers.isDragging()) {
                if (Gdx.input.isTouched()) drawers.dragTo(mouse.x, mouse.y);
                else drawers.release();
            }
        } else if (!busy && Gdx.input.justTouched()) {
            if (hs != null) {
                if (hs.getAction() != null) {
                    int box = Integer.parseInt(hs.getAction().substring("drawer".length()));
                    if (box >= 2 && currentTask < 6) {
                        // the cabinets and the living room drawer only matter for task 7
                        game.audio.play("sfx_clatter", 0.3f, 1.2f, 0f);
                        dialogue.say("Just old stuff in here. Nothing I need right now.");
                    } else {
                        drawers.open(box);
                        game.audio.play("sfx_drawer");   // the drawer slides open
                    }
                } else {
                    goTo(hs.getTargetRoom());
                }
            } else if (hoverMedkit) {
                openMedkit();
            } else if (hoverKitNote) {
                if (!kitPaperOpened) {
                    kitPaperOpened = true;
                    game.audio.play("sfx_click", 0.8f, 1f, 0f);
                }
            } else if (hoverMatch) {
                if (currentTask == 6) {
                    takeKitMaterial(MATCH_INDEX);
                } else {
                    game.audio.play("sfx_click", 0.5f, 1.2f, 0f);
                    dialogue.say("A box of matches.", "I don't need it right now.");
                }
            } else if (openWindow != null) {
                minigame.open(openWindow);
            } else if (shutWindow != null) {
                dialogue.say("This window is already closed.");
            } else if (hoverBucket) {
                bucketPickup.setTaken(true);
                game.audio.play("sfx_clatter", 0.7f, 1.1f, 0f);   // (sfx_pickup is not in SoundManager.EFFECTS, so it would be silent)
                dialogue.say("Two sturdy buckets. These will catch the water.",
                    "Now I have to find every leak and put one under it!");
            } else if (hoverLeak != null) {
                if (hoverLeak.isDone()) dialogue.say("I already put a bucket here.");
                else if (!bucketPickup.isTaken()) {
                    // the water drips, but there is nothing to catch it with yet
                    game.audio.play("sfx_click", 0.5f, 0.9f, 0f);
                    dialogue.say("Water is dripping through the ceiling!",
                        "I need a bucket to catch it. I saw some in the storage room.");
                }
                else leakGame.open(hoverLeak);
            } else if (hoverDevice != null) {
                if (hoverDevice.isDone()) dialogue.say("The " + hoverDevice.getName() + " is already unplugged.");
                else unplugGame.open(hoverDevice);
            } else if (hoverSeep != null) {
                if (hoverSeep.isDone()) dialogue.say("The " + hoverSeep.getName() + " is already sealed.");
                else if (!hasCloth) {
                    // the door is locked, but the water still seeps under it: a towel or cloth is needed first
                    game.audio.play("sfx_click", 0.5f, 0.9f, 0f);
                    dialogue.say("I need a towel first. A thick cloth would block the gap... maybe in the storage room.");
                }
                else towelGame.open(hoverSeep);
            } else if (hoverCloth) {
                hasCloth = true;
                game.audio.play("sfx_pickup");
                psstDelay = PSST_WAIT;                           // one second later: a "psst" calling for your attention
                psstLock = PSST_WAIT + PSST_LENGTH;              // you can't click anything until the "psst" is over
                dialogue.say("A thick cloth. This should block the gap.",
                    "Now to seal both doors before the water floods the house!");
            } else if (hoverDoor != null) {
                if (hoverDoor.isDone()) {
                    dialogue.say("The " + hoverDoor.getName() + " is already locked.");
                } else if (!hasKey) {
                    game.audio.play("sfx_rattle", 0.5f, MathUtils.random(0.8f, 1.25f), 0f);
                    dialogue.say("I can't lock it without the key.", "I think I saw some keys in the kitchen drawers.");
                } else {
                    doorGame.open(hoverDoor);
                }
            } else if (overLeft) {
                goTo(current.getLeftTarget());
            } else if (overRight) {
                goTo(current.getRightTarget());
            }
        }

        ScreenUtils.clear(0, 0, 0, 1);
        game.batch.setProjectionMatrix(viewport.getCamera().combined);
        shapes.setProjectionMatrix(viewport.getCamera().combined);

        // room picture (a bit lighter once the flashlight is found)
        float b = current.getBrightness();
        game.batch.begin();
        game.batch.setColor(b, b, b, 1f);
        game.batch.draw(roomPicture(), 0, 0, Main.WORLD_WIDTH, Main.WORLD_HEIGHT);
        if (lightLevel > 0f) {
            game.batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE); // adds light
            game.batch.setColor(b, b, b, LIGHT_BOOST * lightLevel);
            game.batch.draw(roomPicture(), 0, 0, Main.WORLD_WIDTH, Main.WORLD_HEIGHT);
            game.batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        }

        // the puddles (a small bucket replaces a puddle once its leak is stopped)
        if (currentTask >= 2) {
            for (Leak l : leaks) {
                if (!l.getRoomId().equals(current.getId())) continue;
                if (l.isDone()) leakGame.drawBucketSmall(game.batch, l, b);
                else if (current.getLeakTexture() == null) leakGame.drawPuddle(game.batch, l, b, time);   // (a room with a leak picture already shows its puddle)
            }
        }
        wallPlugs.render(game.batch, current.getId(), b);   // the outlets, plugs and cords of the devices
        windGusts.render(game.batch, b);                    // the wind coming in through the open windows
        if (!leakGame.isActive()) leakDrips.render(game.batch, b);   // the drops from the ceiling (hidden during the leak minigame, so they are not mistaken for its drops)

        // task 6 scare: the face slams in as a close-up (you do not die), shakes, then fades as the lightning strikes
        if (ghostTimer >= 0f && scareFace != null && current.getId().equals("storage2")) {
            float progress = MathUtils.clamp(ghostTimer / GHOST_TIME, 0f, 1f);
            float pop = 1f - MathUtils.clamp(ghostTimer / 0.10f, 0f, 1f);   // too big for a split second, then it snaps back
            pop = pop * pop;
            float scale = (Main.WORLD_WIDTH / scareFace.getWidth()) * (1f + 0.25f * progress + 0.8f * pop);
            float fw = scareFace.getWidth() * scale;
            float fh = scareFace.getHeight() * scale;
            float shake = 26f * (1f - 0.65f * progress) * (1f + 0.8f * pop);
            float fx = Main.WORLD_WIDTH / 2f - fw / 2f + MathUtils.random(-shake, shake);
            float fy = Main.WORLD_HEIGHT / 2f - fh * (1f - SCARE_FOCUS) + MathUtils.random(-shake, shake);
            float fadeStart = GHOST_TIME - SCARE_FADE;
            float alpha = ghostTimer > fadeStart ? 1f - MathUtils.clamp((ghostTimer - fadeStart) / SCARE_FADE, 0f, 1f) : 1f;
            game.batch.setColor(1f, 1f, 1f, alpha);
            game.batch.draw(scareFace, fx, fy, fw, fh);
            game.batch.setColor(Color.WHITE);
        }

        // the cloth lies in storage room 1 from the very start (you can pick it up in task 6; the doors only get the droplet mark, see drawSeepMarks)
        if (!hasCloth && current.getId().equals("storage1")) {
            towelGame.drawFloorCloth(game.batch, CLOTH_X, CLOTH_Y, CLOTH_W, b);
        }
        // The medkit note is a physical prop on the kitchen table from the start.
        if (kitNoteOnTable()) drawKitTableNote(b);

        // the box of matches on the kitchen table
        if (matchOnTable()) {
            float shade = b * MATCH_SHADE;
            game.batch.setColor(shade, shade, shade, 1f);
            game.batch.draw(matchTex, MATCH_X - MATCH_W / 2f, MATCH_Y - MATCH_H / 2f, MATCH_W / 2f, MATCH_H / 2f,
                MATCH_W, MATCH_H, 1f, 1f, MATCH_ROT, 170, 279, 1367, 1063, false, false);
        }
        game.batch.setColor(Color.WHITE);
        game.batch.end();

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);

        // The floating yellow arrow points out the table note at the start of the medkit task.
        // It stops immediately after the player clicks the note (kitPaperOpened becomes true).
        if (currentTask == 6 && current.getId().equals("kitchen") && !kitPaperOpened && !medkitGame.isDone()) {
            drawKitNoteArrow();
        }

        // guide circles: they only appear once the task has taken 1 minute, and each one goes away when its part is finished
        if (guideAlpha > 0f) {
            if (currentTask == 2) drawBucketMark();
            if (currentTask == 3) drawDeviceMarks();
            if (currentTask == 4) { if (hasKey) drawDoorMarks(); else drawKeyMark(); }
            if (currentTask == 5) drawSeepMarks();
            drawKitMarks();   // (only during task 7)
        }

        // edge shadows (and faint light) on the sides that lead somewhere
        if (!drawerOpen && !windowOpen && !leakOpen && !unplugOpen && !doorOpen && !towelOpen && !medkitOpen
            && !headsOpen && !survived) {
            if (current.getLeftTarget() != null) drawEdgeShade(true, leftReveal);
            if (current.getRightTarget() != null) drawEdgeShade(false, rightReveal);
        }

        // black fade while changing rooms
        if (fade > 0f) {
            shapes.begin(ShapeRenderer.ShapeType.Filled);
            shapes.setColor(0f, 0f, 0f, fade);
            shapes.rect(0, 0, Main.WORLD_WIDTH, Main.WORLD_HEIGHT);
            shapes.end();
        }

        // the fewer chances you have, the redder and darker the screen edges get
        drawVignette();

        // white noise (TV static) over the screen while the figure is there
        drawGhostNoise();

        // lightning flash over the room
        lightning.draw(shapes, FLASH_BRIGHTNESS);
        if (scareLightning != null) scareLightning.draw(shapes, FLASH_BRIGHTNESS);   // the task 6 scare lightning
        drawBlast();   // the big white flash after the flashlight is found

        // the open drawer and the minigames
        drawers.render(game.batch, game.font);
        drawKitList();   // the medkit checklist (on top of the drawer, under the minigames)
        minigame.render(game.batch, game.font, windowFrames, mouse.x, mouse.y);
        leakGame.render(game.batch, game.font);
        unplugGame.render(game.batch, game.font);
        doorGame.render(game.batch, game.font);
        towelGame.render(game.batch, game.font);
        medkitGame.render(game.batch, game.font);
        headsGame.render(game.batch);   // task 8: the pitch black dark with the faces in it

        // running out of time: darker, redder and pulsing (on top of everything)
        drawTimerDread(delta);

        // text
        game.batch.begin();
        if (!survived) {   // (after the faces minigame there is no text at all: only the fade to black)

            // measure how wide the "> " is, so the second line can start exactly under the first word
            game.font.getData().setScale(1.8f);
            layout.setText(game.font, "> Find");
            float withArrow = layout.width;
            layout.setText(game.font, "Find");
            float indent = withArrow - layout.width;

            game.font.setColor(Color.WHITE);
            String objectiveText = survived ? "You survived"
                : (headsGame.isActive() ? "Survive the dark" : OBJECTIVE[currentTask]);
            game.font.draw(game.batch, "> " + objectiveText, 30, 690);

            String info;
            if (currentTask == 1) info = "Windows closed: " + closedCount() + " of " + windows.size;
            else if (currentTask == 2) info = bucketPickup.isTaken() ? "Leaks stopped: " + (leaks.size - leaksLeft()) + " of " + leaks.size
                : "get the buckets in the storage room";
            else if (currentTask == 3) info = "Devices unplugged: " + (devices.size - devicesLeft()) + " of " + devices.size;
            else if (currentTask == 4) info = hasKey ? "Doors locked: " + (doors.size - doorsLeft()) + " of " + doors.size
                : "find the key in the kitchen drawers";
            else if (currentTask == 5) info = hasCloth ? "Doors sealed: " + (seepDoors.size - seepLeft()) + " of " + seepDoors.size
                : "find a cloth in the storage room";
            else if (currentTask == 6) info = kitCount() < MedkitMinigame.NAMES.length
                ? "Materials found: " + kitCount() + " of " + MedkitMinigame.NAMES.length
                : (medkitGame.placedCount() > 0
                ? "Packed: " + medkitGame.placedCount() + " of " + MedkitMinigame.NAMES.length
                : "bring them to the medkit in the bedroom");
            else if (currentTask == 7) info = survived ? "the storm is over"
                : (darkStarted ? "click the faces before they reach you" : OBJECTIVE_INFO[currentTask]);
            else info = OBJECTIVE_INFO[currentTask];
            game.font.getData().setScale(1.2f);
            game.font.setColor(0.85f, 0.85f, 0.85f, 1f);
            game.font.draw(game.batch, info, 30 + indent, 658);

            game.font.getData().setScale(1f);
            game.font.setColor(0.7f, 0.7f, 0.7f, 1f);
            game.font.draw(game.batch, "Task " + (currentTask + 1) + " of 8   |   "
                + current.getDisplayName(), 30, 630);

            game.font.getData().setScale(1f);
            game.font.setColor(Color.WHITE);
            dialogue.render(game.batch, game.font);
            game.font.setColor(Color.WHITE);
        }
        game.batch.end();

        // the "?" help button (top-right) and, while the mouse is on it, a picture of the game for the pop-up's background
        if (!survived) tutorial.drawButton(game, viewport.getCamera().combined, mouse.x, mouse.y, time);
        tutorial.captureIfHovering(mouse.x, mouse.y, delta, viewport.getScreenX(), viewport.getScreenY(),
            viewport.getScreenWidth(), viewport.getScreenHeight());

        // ESC was pressed: take a picture of this finished frame and open the pause menu on top of it
        if (pausePending) {
            pausePending = false;
            pauseMenu.open(PauseMenu.capture(viewport));
        }

        // the faces minigame is over: everything (even the text) fades to black, then the final cutscene fades in
        if (survived && !gameOver) drawSurvivedFade();
    }

    /** The screen goes black, slowly and smoothly (it starts the moment the faces minigame is over). */
    private void drawSurvivedFade() {
        float k = MathUtils.clamp(survivedTimer / SURVIVED_FADE, 0f, 1f);
        k = k * k * (3f - 2f * k);   // smooth start and end
        if (k <= 0f) return;
        viewport.apply();
        shapes.setProjectionMatrix(viewport.getCamera().combined);
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.setColor(0f, 0f, 0f, k);
        shapes.rect(0, 0, Main.WORLD_WIDTH, Main.WORLD_HEIGHT);
        shapes.end();
    }

    private int tutorialSlideForContext() {
        if (minigame.isActive()) return Tutorial.WINDOWS;
        if (leakGame.isActive()) return Tutorial.LEAKS;
        if (unplugGame.isActive()) return Tutorial.UNPLUG;
        if (doorGame.isActive()) return Tutorial.DOORS;
        if (towelGame.isActive()) return Tutorial.RAIN;
        if (medkitGame.isActive()) return Tutorial.MEDKIT;
        if (headsGame.isActive()) return Tutorial.STORAGE;
        if (drawers.isOpen()) return currentTask == 6 ? Tutorial.MATERIALS : Tutorial.FLASHLIGHT;
        return Tutorial.NAVIGATE;
    }


    private void updateAudioMood() {
        boolean windowsOpen = windowsActive && closedCount() < windows.size;
        game.audio.setMood(windowsOpen ? 1.0f : 0.72f, 0f, 0f);
        float chanceBeat = chances <= LOW_CHANCES ? 1f - (float) chances / (LOW_CHANCES + 1) : 0f;
        game.audio.setHeartbeat(chanceBeat);

        // the task timer: the mistake heartbeat, repeated.
        // 1:00 to 1:30 = soft and slow. From 1:30 = faster and louder, and it speeds up until the time is up.
        float beatInterval = 0f, beatVolume = 0f;
        if (timerDanger > 0f && taskClock >= BEAT_FAST_AT) {
            float p = MathUtils.clamp((taskClock - BEAT_FAST_AT) / (TASK_TIME - BEAT_FAST_AT), 0f, 1f);
            beatInterval = MathUtils.lerp(0.95f, 0.65f, p);
            beatVolume = MathUtils.lerp(0.6f, 1f, p);
        } else if (timerDanger > 0f && taskClock >= BEAT_SOFT_AT) {
            beatInterval = 1.6f;
            beatVolume = 0.2f;
        }
        // task 8: a heartbeat in the dark: slow, and fast once the faces come faster
        if (headsGame.isActive() && !survived) {
            beatInterval = headsGame.isFast() ? 0.7f : 1.3f;
            beatVolume = headsGame.isFast() ? 0.9f : 0.3f;
        }
        game.audio.setTimerHeartbeat(beatInterval, beatVolume);
    }

    private void updateTaskSounds(float delta) {
        // task 4: the wet outlet crackles while you try to unplug it
        if (unplugGame.isActive()) {
            crackleTimer -= delta;
            if (crackleTimer <= 0f) {
                crackleTimer = MathUtils.random(0.35f, 1.1f);
                game.audio.play("sfx_spark", 0.18f, MathUtils.random(0.8f, 1.3f), MathUtils.random(-0.4f, 0.4f));
            }
        }
    }

    static String formatTime(float seconds) {   // (also used by the final scene)
        int total = Math.max(0, (int) seconds);
        int h = total / 3600;
        int m = (total % 3600) / 60;
        int s = total % 60;
        String ss = (s < 10 ? "0" : "") + s;
        if (h > 0) return h + ":" + (m < 10 ? "0" : "") + m + ":" + ss;
        return m + ":" + ss;
    }

    private void renderGameOver(float delta) {
        viewport.apply();
        Gdx.graphics.setSystemCursor(Cursor.SystemCursor.Arrow);

        // the jumpscare
        if (jumpscare.isActive()) {
            jumpscare.update(delta);
            ScreenUtils.clear(0, 0, 0, 1);
            game.batch.setProjectionMatrix(viewport.getCamera().combined);
            jumpscare.render(game.batch);
            return;
        }

        // lost: no "IT FOUND YOU" screen, straight to the fail loading screen (the picture + tip, then the main menu)
        if (!victory) {
            game.setScreen(new FailScreen(game, failedTask));
            return;
        }

        gameOverTimer += delta;

        ScreenUtils.clear(0, 0, 0, 1);
        game.batch.setProjectionMatrix(viewport.getCamera().combined);
        game.batch.begin();
        float dim = victory ? 0.3f : 0.12f;
        game.batch.setColor(dim, dim, dim, 1f);
        game.batch.draw(current.getTexture(), 0, 0, Main.WORLD_WIDTH, Main.WORLD_HEIGHT);
        game.batch.setColor(Color.WHITE);

        game.font.getData().setScale(4f);
        if (victory) game.font.setColor(0.55f, 0.95f, 0.6f, 1f);
        else game.font.setColor(0.85f, 0.05f, 0.05f, 1f);
        layout.setText(game.font, gameOverTitle);
        game.font.draw(game.batch, gameOverTitle, (Main.WORLD_WIDTH - layout.width) / 2f, 430f);

        game.font.getData().setScale(1.8f);
        game.font.setColor(Color.WHITE);
        layout.setText(game.font, gameOverText);
        game.font.draw(game.batch, gameOverText, (Main.WORLD_WIDTH - layout.width) / 2f, 350f);

        // how long it took to finish the game (above the "click" line)
        if (victory) {
            String timeText = "Time completed: " + formatTime(game.runTime);
            game.font.getData().setScale(1.7f);
            game.font.setColor(1f, 0.9f, 0.55f, 1f);
            layout.setText(game.font, timeText);
            game.font.draw(game.batch, timeText, (Main.WORLD_WIDTH - layout.width) / 2f, 295f);
        }

        if (gameOverTimer > 1f) {
            game.font.getData().setScale(1.5f);
            game.font.setColor(0.7f, 0.7f, 0.7f, 1f);
            String again = victory ? "Click to play again" : "Click to continue";
            layout.setText(game.font, again);
            game.font.draw(game.batch, again, (Main.WORLD_WIDTH - layout.width) / 2f, victory ? 225f : 290f);
        }

        game.font.getData().setScale(1f);
        game.font.setColor(Color.WHITE);
        game.batch.end();

        if (gameOverTimer > 1f && Gdx.input.justTouched()) {
            if (victory) {
                game.fadeFromBlack(1.2f);                 // back to the main menu (it fades in from black)
                game.setScreen(new MainMenuScreen(game));
            } else game.setScreen(new FailScreen(game, failedTask));   // how you died + a safety tip, then the main menu
        }
    }

    private float dreadLevel() {
        return MathUtils.clamp((timerDanger - DREAD_START) / (1f - DREAD_START), 0f, 1f);
    }

    private void drawTimerDread(float delta) {
        float t = dreadLevel();
        if (t <= 0f) {
            dreadBeat = 0f;
            return;
        }
        float interval = 1.15f - 0.55f * (0.2f + 0.8f * t);   // same speed as the heartbeat sound
        dreadBeat += delta / interval;
        float pulse = (float) Math.pow(1f - (dreadBeat % 1f), 3f);   // a thump that fades out

        float W = Main.WORLD_WIDTH, H = Main.WORLD_HEIGHT;
        float edge = 0.35f + 0.5f * t;
        float a = Math.min(1f, edge * (0.75f + 0.25f * pulse));
        float w = 260f + 160f * t;
        Color dark = new Color(0.4f, 0f, 0f, a);
        Color clear = new Color(0.4f, 0f, 0f, 0f);

        Gdx.gl.glEnable(GL20.GL_BLEND);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.setColor(0.05f, 0f, 0f, 0.4f * t);                                // everything gets darker
        shapes.rect(0, 0, W, H);
        shapes.setColor(0.5f, 0f, 0f, 0.16f * t * pulse);                        // a red flush on every beat
        shapes.rect(0, 0, W, H);
        shapes.rect(0, 0, w, H, dark, clear, clear, dark);                       // red edges
        shapes.rect(W - w, 0, w, H, clear, dark, dark, clear);
        shapes.rect(0, H - w, W, w, clear, clear, dark, dark);
        shapes.rect(0, 0, W, w, dark, dark, clear, clear);
        shapes.end();
    }

    private void drawGhostNoise() {
        if (ghostTimer < 0f || !current.getId().equals("storage2")) return;

        if (noiseTex == null) {   // small pictures full of random grey dots, stretched over the screen (so the dots are big)
            noiseTex = new Texture[6];
            for (int i = 0; i < noiseTex.length; i++) {
                com.badlogic.gdx.graphics.Pixmap pm = new com.badlogic.gdx.graphics.Pixmap(192, 108, com.badlogic.gdx.graphics.Pixmap.Format.RGBA8888);
                for (int y = 0; y < 108; y++) {
                    for (int x = 0; x < 192; x++) {
                        float g = MathUtils.random();
                        pm.setColor(g, g, g, 1f);
                        pm.drawPixel(x, y);
                    }
                }
                noiseTex[i] = new Texture(pm);
                noiseTex[i].setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
                pm.dispose();
            }
        }

        float strength = ghostTimer < 0.4f ? GHOST_NOISE_START : GHOST_NOISE;
        float alpha = MathUtils.clamp(strength * MathUtils.random(0.8f, 1.15f), 0f, 1f);
        Texture n = noiseTex[MathUtils.random(noiseTex.length - 1)];

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        game.batch.begin();
        game.batch.setColor(1f, 1f, 1f, alpha);
        game.batch.draw(n, 0, 0, Main.WORLD_WIDTH, Main.WORLD_HEIGHT, 0, 0, n.getWidth(), n.getHeight(),
            MathUtils.randomBoolean(), MathUtils.randomBoolean());
        game.batch.setColor(Color.WHITE);
        game.batch.end();
    }

    private void drawVignette() {
        float strength = (1f - (float) chances / MAX_CHANCES) * 0.55f;
        if (chances <= LOW_CHANCES) strength *= 0.8f + 0.2f * MathUtils.sin(time * 6f);
        if (strength < 0.02f) return;

        float w = 230f;
        float W = Main.WORLD_WIDTH, H = Main.WORLD_HEIGHT;
        Color dark = new Color(0.25f, 0f, 0f, strength);
        Color clear = new Color(0.25f, 0f, 0f, 0f);

        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.rect(0, 0, w, H, dark, clear, clear, dark);          // left
        shapes.rect(W - w, 0, w, H, clear, dark, dark, clear);      // right
        shapes.rect(0, H - w, W, w, clear, clear, dark, dark);      // top
        shapes.rect(0, 0, W, w, dark, dark, clear, clear);          // bottom
        shapes.end();
    }

    private void drawDeviceMarks() {
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        for (Device d : devices) {
            if (d.isDone() || !d.getRoomId().equals(current.getId())) continue;   // unplugged: the guide is gone

            Rectangle r = d.getRect();
            float cx = r.x + r.width / 2f;
            float cy = r.y + r.height + 14f;
            setMarkColor(d.isDone(), cx);
            shapes.circle(cx, cy, 7f);

            Rectangle o = d.getOutlet();
            if (o != null) {
                float ox = o.x + o.width / 2f;
                setMarkColor(d.isDone(), ox);
                shapes.circle(ox, o.y + o.height + 10f, 5f);
            }
        }
        shapes.end();
    }

    private void drawBucketMark() {
        if (bucketPickup.isTaken() || !current.getId().equals(bucketPickup.getRoomId())) return;
        Rectangle r = bucketPickup.getRect();
        float cx = r.x + r.width / 2f;
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        setMarkColor(false, cx);
        shapes.circle(cx, r.y + r.height + 14f, 7f);
        shapes.end();
    }

    private void drawKeyMark() {
        int box = drawers.getKeyBox();
        if (!drawers.isKeyInDrawer() || !BOX_ROOM[box].equals(current.getId())) return;
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        setMarkColor(false, BOX_MARK_X[box]);
        shapes.circle(BOX_MARK_X[box], BOX_MARK_Y[box], 6f);
        shapes.end();
    }

    private void drawDoorMarks() {
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        for (MainDoor d : doors) {
            if (d.isDone() || !d.getRoomId().equals(current.getId())) continue;   // locked: the guide is gone
            Rectangle r = d.getRect();
            float cx = r.x + r.width / 2f;
            setMarkColor(false, cx);
            shapes.circle(cx, r.y + r.height + 14f, 7f);
        }
        shapes.end();
    }


    private void drawSeepMarks() {
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        for (SeepDoor d : seepDoors) {
            if (d.isDone() || !d.getRoomId().equals(current.getId())) continue;   // sealed: the guide is gone
            Rectangle r = d.getRect();
            float cx = r.x + r.width / 2f;
            float cy = r.y + r.height + 20f;   // above the door
            float a = (0.5f + 0.5f * Math.max(0f, MathUtils.sin(time * 7f + cx))) * guideAlpha;
            shapes.setColor(0.3f, 0.7f, 1f, a);
            shapes.circle(cx, cy + 22f, 8f);
            shapes.triangle(cx - 7.5f, cy + 25f, cx + 7.5f, cy + 25f, cx, cy + 42f);   // the tip of the drop
        }
        if (!hasCloth && current.getId().equals("storage1")) {
            setMarkColor(false, CLOTH_X);
            shapes.circle(CLOTH_X, CLOTH_Y + 58f, 7f);
        }
        shapes.end();
    }

    /** A small yellow down arrow that gently bobs above the note until it is clicked. */
    private void drawKitNoteArrow() {
        // Centre it over the paper's trapezoid and keep its tip aimed at the note.
        float x = 1070f;
        float bob = MathUtils.sin(time * 2.6f) * 4.5f;
        float tipY = 307f + bob;
        float shaftW = 5.5f;
        float shaftH = 15f;
        float headW = 19f;
        float headH = 11f;

        shapes.begin(ShapeRenderer.ShapeType.Filled);
        // A dark edge keeps the yellow marker readable against the dim tabletop.
        shapes.setColor(0.12f, 0.09f, 0.025f, 0.9f);
        shapes.rect(x - shaftW / 2f - 1.5f, tipY + headH - 1f, shaftW + 3f, shaftH + 2f);
        shapes.triangle(x - headW / 2f - 1.5f, tipY + headH + 1f,
            x + headW / 2f + 1.5f, tipY + headH + 1f, x, tipY - 1.5f);

        shapes.setColor(1f, 0.78f, 0.12f, 1f);
        shapes.rect(x - shaftW / 2f, tipY + headH, shaftW, shaftH);
        shapes.triangle(x - headW / 2f, tipY + headH + 2f,
            x + headW / 2f, tipY + headH + 2f, x, tipY);
        shapes.end();
    }

    /** Draws the small, clickable medkit note lying flat beside the matches. */
    private void drawKitTableNote(float roomBrightness) {
        if (listPaper == null) makeListPaper();

        // The soft shadow is offset down/right, following the tabletop plane.
        game.batch.setColor(0f, 0f, 0f, 0.30f);
        drawKitNoteQuad(listPixel,
            KIT_NOTE_BL_X + 3f, KIT_NOTE_BL_Y - 3f,
            KIT_NOTE_TL_X + 3f, KIT_NOTE_TL_Y - 3f,
            KIT_NOTE_TR_X + 3f, KIT_NOTE_TR_Y - 3f,
            KIT_NOTE_BR_X + 3f, KIT_NOTE_BR_Y - 3f);

        game.batch.setColor(roomBrightness * 0.94f * KIT_NOTE_SHADE, roomBrightness * 0.88f * KIT_NOTE_SHADE,
            roomBrightness * 0.70f * KIT_NOTE_SHADE, 1f);   // dark, dusty paper that sits in the dim room
        drawKitNoteQuad(listPaper,
            KIT_NOTE_BL_X, KIT_NOTE_BL_Y,
            KIT_NOTE_TL_X, KIT_NOTE_TL_Y,
            KIT_NOTE_TR_X, KIT_NOTE_TR_Y,
            KIT_NOTE_BR_X, KIT_NOTE_BR_Y);

        // Six short ruled lines, each projected onto the same trapezoid so they
        // follow the paper's perspective instead of floating as a flat rectangle.
        game.batch.setColor(0.20f * roomBrightness, 0.16f * roomBrightness, 0.11f * roomBrightness, 0.95f);
        for (int i = 0; i < 6; i++) {
            float t = 0.27f + i * 0.105f; // measured down from the top edge
            drawKitNoteRule(0.22f, 0.78f, t, 1.0f);
        }
        game.batch.setColor(Color.WHITE);
    }

    /** Draws a textured quad in bottom-left, top-left, top-right, bottom-right vertex order. */
    private void drawKitNoteQuad(Texture texture,
                                 float blX, float blY, float tlX, float tlY,
                                 float trX, float trY, float brX, float brY) {
        float c = game.batch.getPackedColor();
        float[] v = {
            blX, blY, c, 0f, 1f,
            tlX, tlY, c, 0f, 0f,
            trX, trY, c, 1f, 0f,
            brX, brY, c, 1f, 1f
        };
        game.batch.draw(texture, v, 0, v.length);
    }

    /** Draws one thin horizontal rule at a normalized height across the paper. */
    private void drawKitNoteRule(float fromU, float toU, float t, float thickness) {
        float leftTopX = MathUtils.lerp(KIT_NOTE_TL_X, KIT_NOTE_BL_X, t);
        float leftTopY = MathUtils.lerp(KIT_NOTE_TL_Y, KIT_NOTE_BL_Y, t);
        float rightTopX = MathUtils.lerp(KIT_NOTE_TR_X, KIT_NOTE_BR_X, t);
        float rightTopY = MathUtils.lerp(KIT_NOTE_TR_Y, KIT_NOTE_BR_Y, t);

        float x1 = MathUtils.lerp(leftTopX, rightTopX, fromU);
        float y1 = MathUtils.lerp(leftTopY, rightTopY, fromU);
        float x2 = MathUtils.lerp(leftTopX, rightTopX, toU);
        float y2 = MathUtils.lerp(leftTopY, rightTopY, toU);
        float dx = x2 - x1, dy = y2 - y1;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        float nx = -dy / len * thickness * 0.5f;
        float ny = dx / len * thickness * 0.5f;
        drawKitNoteQuad(listPixel,
            x1 - nx, y1 - ny,
            x1 + nx, y1 + ny,
            x2 + nx, y2 + ny,
            x2 - nx, y2 - ny);
    }

    // ---------- task 7: the checklist ----------

    /** Every frame: the paper slides in or out, and the pen lines of the found items are drawn smoothly. */
    private void updateKitList(float delta, boolean visible) {
        listShow = MathUtils.clamp(listShow + (visible ? 1f : -1f) * LIST_SLIDE_SPEED * delta, 0f, 1f);
        for (int i = 0; i < LIST_ITEMS.length; i++) {
            float target = kitFound[i] ? 1f : 0f;
            if (listStrike[i] < target) listStrike[i] = Math.min(target, listStrike[i] + LIST_STRIKE_SPEED * delta);
            else if (listStrike[i] > target) listStrike[i] = Math.max(target, listStrike[i] - LIST_STRIKE_SPEED * delta);
        }
    }

    /** Draws the old paper with the names of the things to find (found ones are crossed out). */
    private void drawKitList() {
        if (listShow <= 0.01f) return;
        if (listPaper == null) makeListPaper();

        float ease = listShow * listShow * (3f - 2f * listShow);
        float px = LIST_X + (1f - ease) * (LIST_W + 40f);   // slides in from the right
        float py = LIST_Y;

        game.batch.begin();
        Matrix4 saved = new Matrix4(game.batch.getTransformMatrix());
        float cx = px + LIST_W / 2f, cy = py + LIST_H / 2f;
        game.batch.setTransformMatrix(new Matrix4().translate(cx, cy, 0f).rotate(0f, 0f, 1f, LIST_TILT).translate(-cx, -cy, 0f));

        // a soft shadow under the paper, then the paper
        game.batch.setColor(0f, 0f, 0f, 0.35f);
        game.batch.draw(listPixel, px + 6f, py - 6f, LIST_W, LIST_H);
        game.batch.setColor(0.95f, 0.93f, 0.9f, 1f);
        game.batch.draw(listPaper, px, py, LIST_W, LIST_H);

        // the title with a hand-drawn underline
        game.font.getData().setScale(1.2f);
        game.font.setColor(LIST_INK);
        layout.setText(game.font, LIST_TITLE);
        float titleX = px + (LIST_W - layout.width) / 2f;
        float titleTop = py + LIST_H - 24f;
        game.font.draw(game.batch, LIST_TITLE, titleX, titleTop);
        listLine(titleX - 4f, titleTop - 27f, layout.width + 8f, 2.2f, -0.6f, LIST_INK.r, LIST_INK.g, LIST_INK.b, 0.8f);

        // the rows
        game.font.getData().setScale(1.15f);
        for (int i = 0; i < LIST_ITEMS.length; i++) {
            float top = py + LIST_H - LIST_ROW_START - i * LIST_ROW_GAP;   // top of the text
            float boxX = px + 16f, boxY = top - 19f;                       // the little box
            float textX = boxX + 18f + 9f;
            float st = listStrike[i];

            // a faint ruled line under the row
            listLine(px + 12f, top - 25f, LIST_W - 24f, 1.2f, 0f, 0.35f, 0.4f, 0.5f, 0.22f);

            // the box
            game.batch.setColor(LIST_INK.r, LIST_INK.g, LIST_INK.b, 0.85f);
            game.batch.draw(listPixel, boxX, boxY, 18f, 2f);
            game.batch.draw(listPixel, boxX, boxY + 16f, 18f, 2f);
            game.batch.draw(listPixel, boxX, boxY, 2f, 18f);
            game.batch.draw(listPixel, boxX + 16f, boxY, 2f, 18f);

            // the name (faded once it is found)
            game.font.setColor(st > 0.5f ? LIST_INK_FOUND : LIST_INK);
            game.font.draw(game.batch, LIST_ITEMS[i], textX, top);

            if (st > 0.01f) {
                // the tick in the box (appears together with the pen line)
                if (st > 0.35f) {
                    listLine(boxX + 3f, boxY + 9f, 6f, 2.6f, -50f, LIST_PEN.r, LIST_PEN.g, LIST_PEN.b, LIST_PEN.a);
                    listLine(boxX + 6f, boxY + 4.5f, 13f, 2.6f, 52f, LIST_PEN.r, LIST_PEN.g, LIST_PEN.b, LIST_PEN.a);
                }
                // the pen line through the name: it is drawn from left to right
                layout.setText(game.font, LIST_ITEMS[i]);
                float len = (layout.width + 12f) * st;
                listLine(textX - 6f, top - 9f, len, 3f, 1.4f, LIST_PEN.r, LIST_PEN.g, LIST_PEN.b, LIST_PEN.a);
            }
        }

        game.batch.setTransformMatrix(saved);
        game.batch.setColor(Color.WHITE);
        game.font.getData().setScale(1f);
        game.font.setColor(Color.WHITE);
        game.batch.end();
    }

    /** A straight line (a thin rectangle) starting at (x, y), with a length, a thickness, tilted by angle degrees. */
    private void listLine(float x, float y, float len, float thick, float angle, float r, float g, float b, float a) {
        game.batch.setColor(r, g, b, a);
        game.batch.draw(listPixel, x, y - thick / 2f, 0f, thick / 2f, len, thick, 1f, 1f, angle, 0, 0, 1, 1, false, false);
    }

    /** Makes the picture of the old paper with code (no picture file needed): stains, a fold and burnt, torn edges. */
    private void makeListPaper() {
        Pixmap one = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        one.setColor(Color.WHITE);
        one.fill();
        listPixel = new Texture(one);
        one.dispose();

        final int w = (int) (LIST_W * 2), h = (int) (LIST_H * 2);   // twice as big, so it stays sharp
        Random rnd = new Random(7);

        // a ragged, torn edge: how far each edge row/column is cut away
        int[] top = listRagged(w, rnd), bottom = listRagged(w, rnd), left = listRagged(h, rnd), right = listRagged(h, rnd);

        // a few dark stains
        int stains = 7;
        float[] sx = new float[stains], sy = new float[stains], sr = new float[stains], ss = new float[stains];
        for (int i = 0; i < stains; i++) {
            sx[i] = rnd.nextFloat() * w;
            sy[i] = rnd.nextFloat() * h;
            sr[i] = 40f + rnd.nextFloat() * 90f;
            ss[i] = 0.10f + rnd.nextFloat() * 0.16f;
        }

        Pixmap pp = new Pixmap(w, h, Pixmap.Format.RGBA8888);
        pp.setBlending(Pixmap.Blending.None);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                // how far inside the ragged edge is this pixel (negative = outside = transparent)
                float inside = Math.min(Math.min(y - top[x], (h - 1 - bottom[x]) - y), Math.min(x - left[y], (w - 1 - right[y]) - x));
                if (inside < 0f) {
                    pp.drawPixel(x, y, 0);
                    continue;
                }

                // the paper colour with a little fibre noise
                float n = (rnd.nextFloat() - 0.5f) * 0.07f;
                float r = 0.89f + n, g = 0.81f + n, b = 0.60f + n;

                // the stains darken the paper
                float stain = 0f;
                for (int i = 0; i < stains; i++) {
                    float dx = x - sx[i], dy = y - sy[i];
                    float d = (float) Math.sqrt(dx * dx + dy * dy) / sr[i];
                    if (d < 1f) stain += ss[i] * (1f - d) * (1f - d);
                }
                r *= 1f - stain * 1.1f;
                g *= 1f - stain * 1.2f;
                b *= 1f - stain * 1.5f;

                // a fold across the paper
                float fold = Math.abs(y - h * 0.56f);
                if (fold < 3f) {
                    float k = 0.10f * (1f - fold / 3f);
                    r -= k;
                    g -= k;
                    b -= k;
                }

                // burnt, darker edges
                float burn = MathUtils.clamp(1f - inside / 26f, 0f, 1f);
                burn *= burn;
                r = MathUtils.lerp(r, 0.42f, burn * 0.8f);
                g = MathUtils.lerp(g, 0.28f, burn * 0.8f);
                b = MathUtils.lerp(b, 0.14f, burn * 0.8f);

                float a = MathUtils.clamp(inside / 1.5f, 0f, 1f);   // smooth edge
                pp.drawPixel(x, y, Color.rgba8888(MathUtils.clamp(r, 0f, 1f), MathUtils.clamp(g, 0f, 1f),
                    MathUtils.clamp(b, 0f, 1f), a));
            }
        }
        listPaper = new Texture(pp, true);
        listPaper.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);
        pp.dispose();
    }

    /** A wobbly line of cut-away amounts between 0 and 9 pixels (a random walk), for the torn edge of the paper. */
    private static int[] listRagged(int length, Random rnd) {
        int[] out = new int[length];
        float v = 3f;
        for (int i = 0; i < length; i++) {
            v += (rnd.nextFloat() - 0.5f) * 1.6f;
            v = MathUtils.clamp(v, 0f, 9f);
            out[i] = Math.round(v);
        }
        return out;
    }

    private void drawKitMarks() {
        if (currentTask != 6) return;
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        if (kitCount() < MedkitMinigame.NAMES.length) {
            for (int i = 0; i < DrawerView.BOX_COUNT; i++) {
                if (!BOX_ROOM[i].equals(current.getId()) || !drawers.hasMaterial(i)) continue;
                setMarkColor(false, BOX_MARK_X[i]);
                shapes.circle(BOX_MARK_X[i], BOX_MARK_Y[i], 6f);
            }
            if (matchOnTable()) {   // the matches on the kitchen table
                setMarkColor(false, MATCH_X);
                shapes.circle(MATCH_X, MATCH_Y + 38f, 6f);
            }
        } else if (current.getId().equals("bedroom") && !medkitGame.isDone()) {
            setMarkColor(false, MEDKIT_AREA.x);
            shapes.circle(MEDKIT_AREA.x + MEDKIT_AREA.width / 2f, MEDKIT_AREA.y + MEDKIT_AREA.height + 12f, 7f);
        }
        shapes.end();
    }

    private void setMarkColor(boolean done, float seed) {
        if (done) {
            shapes.setColor(0.2f, 0.85f, 0.35f, 0.9f * guideAlpha);
        } else {
            float a = (0.45f + 0.55f * Math.max(0f, MathUtils.sin(time * 9f + seed))) * guideAlpha;
            shapes.setColor(1f, 0.85f, 0.2f, a);
        }
    }

    private void drawEdgeShade(boolean left, float reveal) {
        float h = Main.WORLD_HEIGHT;

        // shadow (fades away as the mouse gets close)
        float a = SHADE_STRENGTH * (1f - reveal);
        if (a >= 0.01f) {
            Color dark = new Color(0f, 0f, 0f, a);
            Color clear = new Color(0f, 0f, 0f, 0f);
            shapes.begin(ShapeRenderer.ShapeType.Filled);
            if (left) {
                shapes.rect(0, 0, SHADE_WIDTH, h, dark, clear, clear, dark);
            } else {
                shapes.rect(Main.WORLD_WIDTH - SHADE_WIDTH, 0, SHADE_WIDTH, h, clear, dark, dark, clear);
            }
            shapes.end();
        }

        // faint light (grows as the mouse gets close)
        float l = LIGHT_STRENGTH * reveal;
        if (l >= 0.005f) {
            float lightWidth = 120f;
            Color on = new Color(0.8f, 0.85f, 0.95f, l);
            Color off = new Color(0.8f, 0.85f, 0.95f, 0f);
            Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE); // additive = light
            shapes.begin(ShapeRenderer.ShapeType.Filled);
            if (left) {
                shapes.rect(0, 0, lightWidth, h, on, off, off, on);
            } else {
                shapes.rect(Main.WORLD_WIDTH - lightWidth, 0, lightWidth, h, off, on, on, off);
            }
            shapes.end();
            Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        }
    }

    @Override public void resize(int width, int height) { viewport.update(width, height, true); }
    @Override public void show() { }
    @Override public void pause() { }
    @Override public void resume() { }

    @Override
    public void hide() {
        game.muteKeyEnabled = true;
        Gdx.graphics.setSystemCursor(Cursor.SystemCursor.Arrow);
        dispose();
    }

    @Override
    public void dispose() {
        for (Room r : rooms.values()) r.dispose();
        drawers.dispose();
        if (matchTex != null) matchTex.dispose();
        if (noiseTex != null) for (Texture n : noiseTex) n.dispose();
        game.audio.setHeartbeat(0f);               // no heartbeat left over in the menu
        game.audio.setTimerHeartbeat(0f, 0f);
        game.audio.stopHorrorMusic(true);          // no horror music left over in the menu
        game.audio.stopVictoryMusic();             // the survived music fades out when you leave the screen
        Preload.queueGameAssets();   // load the pictures again in the background, so the next game starts without a freeze
        dialogue.dispose();
        windowFrames.dispose();
        minigame.dispose();
        leakGame.dispose();
        leakDrips.dispose();
        windGusts.dispose();
        wallPlugs.dispose();
        unplugGame.dispose();
        doorGame.dispose();
        towelGame.dispose();
        if (scareFace != null) scareFace.dispose();
        medkitGame.dispose();
        if (listPaper != null) listPaper.dispose();
        if (listPixel != null) listPixel.dispose();
        headsGame.dispose();
        jumpscare.dispose();
        tutorial.dispose();
        pauseMenu.dispose();
        if (menuScareFace != null) menuScareFace.dispose();
        shapes.dispose();
    }
}
