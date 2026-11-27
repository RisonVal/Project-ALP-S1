import javax.imageio.ImageIO;
import javax.sound.sampled.*;
import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/*
 * =====================================================================================
 *  B R A W E L A N  -  a 2D local-multiplayer platform fighter (ONE Java class, Java 11+)
 * =====================================================================================
 *  Compile & run:      javac Brawelan.java      then      java Brawelan
 *  (Run from the folder that contains the optional "assets" folder, see section C.)
 *
 *  CONTROLS (keyboard)
 *     P1: A / D move, W jump (press again in air = double jump), S fast-fall, F attack
 *     P2: Left / Right move, Up jump, Down fast-fall, "/" attack
 *     Menus: W/S/A/D or arrows, Enter / F / "/" confirm, ESC back / pause. Mouse works too.
 *  CONTROLLERS
 *     Java has no built-in gamepad API, so this file uses the free JInput library through
 *     REFLECTION (no compile-time dependency). Put jinput.jar + its native libs on the
 *     classpath:  java -cp .:jinput.jar -Djava.library.path=natives Brawelan
 *     - 1st gamepad -> P1, 2nd gamepad -> P2. A player that has a gamepad has the
 *       KEYBOARD DISABLED. A player without a gamepad keeps the keyboard. If nobody has
 *       a gamepad, both keyboards are active.
 *     - Stick / D-pad move, button 0 (A) jump, button 1 or 2 (B/X) attack, button 3 (Y) back/pause.
 *       (Button numbers differ per pad: edit the "switch (nm)" block in pollControllers().)
 *     If JInput is not found the game silently falls back to keyboard only.
 *
 *  PROGRAMMING STYLE NOTE (requested "ONE class")
 *     A Java file with "only one class" cannot use inner classes, so instead of
 *     "class Player { ... }" every entity is stored as PARALLEL ARRAYS: index p of
 *     px[], py[], pvx[] ... is player p. Weapons, characters and disasters are
 *     DATA TABLES (arrays) and the code is "data driven": the logic loops over the
 *     tables, so adding content = adding one value to each table. Used techniques:
 *     variables/arrays, if/switch conditionals, for/while loops, methods, lambdas
 *     (for the audio thread and line listeners) and reflection (for gamepads).
 *
 * =====================================================================================
 *  A) HOW TO ADD THINGS
 * =====================================================================================
 *  A1. ADD A CHARACTER   (section "1. DATA TABLES" -> CH_* arrays)
 *     Append ONE value at the END of EVERY array that starts with CH_ :
 *        CH_NAME, CH_CLASS, CH_COLOR, CH_SPEED, CH_JUMP, CH_WEIGHT, CH_PUNCH, CH_AFFINITY
 *     - CH_SPEED   run speed in px/frame (4-6 sensible)
 *     - CH_JUMP    jump power (13-15)
 *     - CH_WEIGHT  knockback resistance: higher = flies less (0.8 light ... 1.3 heavy)
 *     - CH_PUNCH   fist damage multiplier
 *     - CH_AFFINITY index of the weapon this character has a "relation" with
 *                  (picking it up = SYNERGY: +30% damage, +50% durability, -15% cooldown)
 *     The select screen builds its grid automatically (3 columns, rows grow; up to 9
 *     characters fit nicely). Optional extra look: add a case in drawAccessory().
 *
 *  A2. ADD A WEAPON   (W_* arrays; index 0 is the Fist, never remove it)
 *     Append ONE value to EVERY array starting with W_ :
 *        W_NAME, W_KIND, W_DMG, W_KB, W_RANGE, W_CD, W_DUR, W_PSPEED, W_PSIZE, W_SFX
 *     - W_KIND  0 = melee (hit box in front of you, W_RANGE = reach in px)
 *               1 = projectile (flies W_PSPEED px/frame, stops at first hit)
 *               2 = sound wave (pierces, hits once, big W_PSIZE) - the megaphone
 *     - W_DUR   number of HITS ON A PLAYER before it breaks (-1 = infinite). Swinging
 *               at air or at crates does not use durability.
 *     - W_SFX   name of the sound effect to play (add it in section A3 if new)
 *     Draw it: add a "case N:" in drawWeaponShape() (shapes point to the right, the
 *     origin (0,0) is the grip). Crates pick a random weapon from index 1..last, so the
 *     new weapon drops automatically. Give a character CH_AFFINITY = the new index
 *     to create a synergy pair.
 *
 *  A3. ADD A DISASTER   (DIS_* arrays + 3 methods)
 *     1) Append to DIS_NAME, DIS_MIN, DIS_MAX (duration range in frames, 60 = 1 s),
 *        DIS_TINT (screen colour), DIS_SFX (sound played when it starts).
 *     2) updateDisaster(): add a "case N:" that runs every frame while it is active.
 *        Use the global effect variables: gScale (gravity multiplier), windForce
 *        (horizontal push), or spawnStrike(type) for warning-circle strikes
 *        (types 0 meteor, 1 thunder; add your own type in updateStrikes()/
 *        strikeDamage()/drawStrike()). Healing rain shows an example of a direct effect.
 *     3) Optional visuals: spawn particles in the same case (see addParticle()).
 *     The scheduler (random start, random duration, random cooldown) is automatic:
 *     see startDisaster() and the disCooldown/disTimer variables.
 *
 * =====================================================================================
 *  B) HOW TO CHANGE THE 2D VISUALS
 * =====================================================================================
 *  Everything is drawn with Java2D vector shapes so the game runs with zero files.
 *  Two ways to restyle:
 *   1. REPLACE WITH PNG FILES (no code): drop transparent PNGs in  assets/  :
 *        assets/char_0.png ... char_N.png  character (suggest 64x80, facing RIGHT, feet at
 *                                          the bottom centre; the game mirrors it)
 *        assets/weapon_1.png ... weapon_N.png  weapon (facing right, grip at the left)
 *        assets/platform.png (600x170)   assets/background.png (1280x720)
 *        assets/crate.png (36x36)
 *      The game looks for them once, if a file is missing the vector art is used.
 *   2. EDIT THE CODE:
 *        Characters  -> drawBody() (body parts) and drawAccessory() (hair/helmet/hat)
 *        Weapons     -> drawWeaponShape()      (one case per weapon index)
 *        Projectiles -> drawProjectile()
 *        Disasters   -> drawStrike() (meteor/thunder), drawDisasterOverlay() (tints), and
 *                       the particle spawns inside updateDisaster()
 *        UI/menus    -> drawButton(), drawMainMenu(), drawSelect(), drawSettings(), drawHud(),
 *                       and the Font fields (F_TITLE, F_BIG, F_MID, F_SMALL)
 *        Platform    -> drawPlatform()  (size constants PX, PY, PW, PTH)
 *        Background  -> drawBackground()
 *
 * =====================================================================================
 *  C) HOW TO ADD SOUNDS
 * =====================================================================================
 *  The game ships with PROCEDURAL (synthesised) sounds so it works without any file.
 *  Every sound has a NAME. To use your own audio, put a WAV file with that name in
 *     assets/sfx/<name>.wav     (16-bit PCM WAV; it overrides the built-in sound)
 *  Names used by the game (these are the entries of SFX_NAMES):
 *     MENU MUSIC .... bgm_menu        BATTLE MUSIC ... bgm_battle   (both loop forever)
 *     MENU .......... menu_move, menu_select, pause
 *     WEAPON SFX .... punch, sword, bow, staff, megaphone, hammer, spear, hit,
 *                     weapon_break, crate_hit, crate_open, pickup, synergy
 *     PLAYER SFX .... jump, fastfall
 *     DEATH ......... death            RESPAWN ....... respawn
 *     MATCH START ... countdown (each 3-2-1 beat), go (FIGHT!)      GAME OVER ... gameover
 *     ENVIRONMENT ... disaster_start, meteor_warn, meteor_hit, thunder_warn, thunder_hit,
 *                     hurricane, lowgravity, heal
 *  To add a NEW sound: (1) append its name to SFX_NAMES and a row of 5 synth numbers to
 *  SFX_SYN (start Hz, end Hz, seconds, wave 0 sine/1 square/2 saw/3 noise, volume),
 *  or just provide the wav file; (2) call playSfx("yourName") wherever the event occurs
 *  (weapon sounds come from W_SFX, disaster start sounds from DIS_SFX).
 *  Volumes: final volume = master * (sfx or bgm slider), set from the Settings menu.
 * =====================================================================================
 */
public class BrawelanPrototype1 extends JPanel implements ActionListener, KeyListener, MouseListener, MouseMotionListener {

    // ============================== 1. DATA TABLES & CONSTANTS ==============================
    static final int W = 1280, H = 720;                       // logical screen size (auto scaled to the window)
    static final double PX = 340, PY = 470, PW = 600, PTH = 34; // platform: left, top surface, width, thickness
    static final double GRAV = 0.6;
    static final int BODY_W = 38, BODY_H = 68;                // hurt box of a fighter (feet = py)
    static final int START_STOCKS = 3;

    // game states
    static final int ST_MAIN = 0, ST_SELECT = 1, ST_SETTINGS = 2, ST_COUNT = 3, ST_PLAY = 4, ST_PAUSE = 5, ST_OVER = 6;

    // ---- characters (all arrays must have the same length) ----
    static final String[] CH_NAME  = {"Bruno", "Kael", "Lyra", "Zephyr", "Mika", "Dagan"};
    static final String[] CH_CLASS = {"Brawler", "Knight", "Archer", "Mage", "Idol", "Lancer"};
    static final Color[] CH_COLOR  = {new Color(220, 70, 60), new Color(90, 130, 220), new Color(70, 170, 90),
            new Color(150, 90, 210), new Color(240, 120, 180), new Color(230, 150, 40)};
    static final double[] CH_SPEED  = {4.6, 4.8, 5.6, 4.4, 5.2, 4.2};
    static final double[] CH_JUMP   = {13.5, 13.5, 14.5, 14.0, 14.5, 13.0};
    static final double[] CH_WEIGHT = {1.25, 1.10, 0.85, 0.80, 0.90, 1.15};
    static final double[] CH_PUNCH  = {1.35, 1.0, 1.0, 0.9, 1.0, 1.1};
    static final int[] CH_AFFINITY  = {5, 1, 2, 3, 4, 6};     // weapon index each character is "related" to

    // ---- weapons (index 0 = Fist) ----
    static final String[] W_NAME = {"Fist", "Sword", "Bow", "Mage Staff", "Megaphone", "Hammer", "Spear"};
    static final int[] W_KIND    = {0, 0, 1, 1, 2, 0, 0};                 // 0 melee, 1 projectile, 2 sound wave
    static final double[] W_DMG  = {3, 9, 7, 10, 4, 15, 8};
    static final double[] W_KB   = {4, 8, 6, 9, 17, 15, 7};
    static final int[] W_RANGE   = {40, 78, 0, 0, 0, 66, 118};           // melee reach in px
    static final int[] W_CD      = {16, 24, 32, 44, 50, 52, 28};          // cooldown in frames
    static final int[] W_DUR     = {-1, 12, 8, 7, 6, 8, 12};              // hits on a player before it breaks
    static final double[] W_PSPEED = {0, 0, 15, 9, 7, 0, 0};              // projectile speed
    static final int[] W_PSIZE   = {0, 0, 36, 24, 90, 0, 0};              // projectile size
    static final String[] W_SFX  = {"punch", "sword", "bow", "staff", "megaphone", "hammer", "spear"};
    static final double[] W_IDLE = {0, -0.9, 0, -0.2, 0, -1.0, -0.15};    // resting angle in hand
    static final Color[] W_COLOR = {Color.GRAY, new Color(200, 210, 225), new Color(150, 100, 50), new Color(220, 80, 220),
            new Color(230, 60, 60), new Color(110, 110, 125), new Color(190, 190, 200)};

    // ---- disasters ----
    static final String[] DIS_NAME = {"METEOR SHOWER", "THUNDERSTORM", "HURRICANE", "LOW GRAVITY", "HEALING RAIN"};
    static final int[] DIS_MIN = {420, 420, 420, 480, 300};               // min duration (frames)
    static final int[] DIS_MAX = {660, 660, 600, 720, 420};               // max duration (frames)
    static final Color[] DIS_TINT = {new Color(150, 40, 0, 40), new Color(10, 10, 40, 100), new Color(130, 130, 140, 60),
            new Color(130, 70, 220, 45), new Color(40, 200, 130, 35)};
    static final String[] DIS_SFX = {"meteor_warn", "thunder_warn", "hurricane", "lowgravity", "heal"};

    // ---- sounds: name + synth recipe {startHz, endHz, seconds, wave(0 sin,1 sq,2 saw,3 noise), volume} ----
    static final String[] SFX_NAMES = {"menu_move", "menu_select", "punch", "hit", "sword", "bow", "staff", "megaphone",
            "hammer", "spear", "fastfall", "crate_hit", "crate_open", "pickup", "weapon_break", "synergy", "jump", "death",
            "respawn", "countdown", "go", "gameover", "meteor_warn", "meteor_hit", "thunder_warn", "thunder_hit",
            "hurricane", "lowgravity", "heal", "disaster_start", "pause"};
    static final double[][] SFX_SYN = {{660, 880, .06, 1, .3}, {500, 1000, .15, 1, .35}, {200, 80, .09, 3, .5},
            {300, 60, .14, 3, .6}, {900, 300, .14, 2, .35}, {400, 1200, .12, 0, .4}, {300, 1500, .30, 0, .4},
            {120, 420, .35, 1, .45}, {120, 40, .25, 3, .7}, {1200, 500, .10, 2, .35}, {900, 150, .25, 2, .35},
            {160, 120, .08, 1, .45}, {300, 900, .25, 1, .4}, {600, 1400, .18, 0, .45}, {500, 60, .4, 3, .6},
            {523, 1568, .5, 0, .45}, {300, 600, .10, 0, .3}, {600, 40, .8, 2, .5}, {200, 800, .5, 0, .4},
            {440, 440, .2, 1, .4}, {880, 1760, .5, 1, .45}, {523, 130, 1.2, 0, .5}, {600, 900, .5, 1, .3},
            {100, 30, .7, 3, .9}, {1000, 700, .5, 1, .3}, {80, 20, .8, 3, 1.0}, {100, 300, 1.2, 3, .35},
            {800, 200, .8, 0, .4}, {400, 1200, .6, 0, .4}, {220, 110, .6, 2, .45}, {700, 500, .1, 1, .3}};
    // procedural background music: semitone offsets (-99 = rest) per step
    static final int[] BGM_MENU_LEAD = {0, 4, 7, 12, 11, 7, 4, 7, 9, 12, 16, 12, 7, 5, 4, 2};
    static final int[] BGM_MENU_BASS = {-12, -99, -12, -99, -17, -99, -17, -99, -15, -99, -15, -99, -19, -99, -19, -99};
    static final int[] BGM_BATTLE_LEAD = {0, 3, 7, 10, 12, 10, 7, 3, 0, 3, 7, 12, 15, 12, 10, 7, -2, 2, 5, 10, 14, 10, 5, 2, 0, 3, 7, 3, 0, -5, -2, 0};
    static final int[] BGM_BATTLE_BASS = {-12, -12, -99, -12, -12, -99, -12, -99, -12, -12, -99, -12, -12, -99, -12, -99,
            -14, -14, -99, -14, -14, -99, -14, -99, -12, -12, -99, -12, -17, -99, -17, -99};
    static final float SAMPLE = 22050f;
    static final AudioFormat FMT = new AudioFormat(SAMPLE, 16, 1, true, false);

    // ============================== 2. STATE VARIABLES ==============================
    int state = ST_MAIN, menuIdx = 0, tick = 0;
    double scale = 1, offX = 0, offY = 0;
    final Random rng = new Random();
    final Font F_TITLE = new Font("SansSerif", Font.BOLD, 96), F_BIG = new Font("SansSerif", Font.BOLD, 40),
            F_MID = new Font("SansSerif", Font.BOLD, 24), F_SMALL = new Font("SansSerif", Font.PLAIN, 16);

    // settings: 0 master, 1 sfx, 2 bgm
    double[] vol = {0.8, 0.8, 0.5};
    int settingsIdx = 0, sliderDrag = -1;
    // select
    int[] selChar = {0, 1};
    boolean[] ready = new boolean[2];

    // players
    int[] pChar = new int[2], pDir = new int[2], pJumps = new int[2], pStocks = new int[2], pStun = new int[2],
            pCooldown = new int[2], pAttackTimer = new int[2], pAttackLen = new int[2], pInvuln = new int[2],
            pRespawn = new int[2], pWeapon = new int[2], pDur = new int[2], pMaxDur = new int[2], pFlash = new int[2],
            pWalk = new int[2];
    double[] px = new double[2], py = new double[2], pvx = new double[2], pvy = new double[2], pDamage = new double[2];
    boolean[] pGround = new boolean[2], pAlive = new boolean[2], pFastFall = new boolean[2], pHitDone = new boolean[2],
            pCrateDone = new boolean[2], pFastDone = new boolean[2], pSyn = new boolean[2];
    int winner = -1, countTimer = 0;

    // crates (max 4), weapon items (max 6), projectiles (max 24)
    static final int CR_MAX = 4, IT_MAX = 6, PR_MAX = 24, HZ_MAX = 10, PT_MAX = 500, PP_MAX = 16;
    boolean[] crOn = new boolean[CR_MAX], crRest = new boolean[CR_MAX], crHitDone = new boolean[CR_MAX];
    double[] crX = new double[CR_MAX], crY = new double[CR_MAX], crVY = new double[CR_MAX];
    int[] crHP = new int[CR_MAX], crShake = new int[CR_MAX];
    int crateTimer = 300;
    boolean[] itOn = new boolean[IT_MAX];
    double[] itX = new double[IT_MAX], itY = new double[IT_MAX], itVY = new double[IT_MAX];
    int[] itW = new int[IT_MAX], itLife = new int[IT_MAX];
    boolean[] prOn = new boolean[PR_MAX], prHit = new boolean[PR_MAX];
    double[] prX = new double[PR_MAX], prY = new double[PR_MAX], prVX = new double[PR_MAX];
    int[] prOwner = new int[PR_MAX], prWeapon = new int[PR_MAX], prLife = new int[PR_MAX];
    boolean[] prSyn = new boolean[PR_MAX];

    // disasters
    boolean disActive = false;
    int disType = 0, disTimer = 0, disCooldown = 900, disBanner = 0, windDir = 1;
    double gScale = 1, windForce = 0;
    boolean[] hzOn = new boolean[HZ_MAX];
    int[] hzType = new int[HZ_MAX], hzPhase = new int[HZ_MAX], hzT = new int[HZ_MAX], hzTot = new int[HZ_MAX];
    double[] hzX = new double[HZ_MAX];
    int flash = 0, shake = 0;

    // particles & popups
    double[] ptX = new double[PT_MAX], ptY = new double[PT_MAX], ptVX = new double[PT_MAX], ptVY = new double[PT_MAX],
            ptSize = new double[PT_MAX], ptGrav = new double[PT_MAX];
    int[] ptLife = new int[PT_MAX], ptMax = new int[PT_MAX], ptType = new int[PT_MAX];
    Color[] ptCol = new Color[PT_MAX];
    String[] ppText = new String[PP_MAX];
    double[] ppX = new double[PP_MAX], ppY = new double[PP_MAX];
    int[] ppLife = new int[PP_MAX];
    Color[] ppCol = new Color[PP_MAX];
    double[] cloudX = new double[7], cloudY = new double[7], cloudS = new double[7];

    // input
    static final int A_LEFT = 0, A_RIGHT = 1, A_JUMP = 2, A_DOWN = 3, A_ATTACK = 4;
    final int[][] KEYMAP = {{KeyEvent.VK_A, KeyEvent.VK_D, KeyEvent.VK_W, KeyEvent.VK_S, KeyEvent.VK_F},
            {KeyEvent.VK_LEFT, KeyEvent.VK_RIGHT, KeyEvent.VK_UP, KeyEvent.VK_DOWN, KeyEvent.VK_SLASH}};
    boolean[] keys = new boolean[1024];
    boolean[][] in = new boolean[2][5], inPrev = new boolean[2][5];
    // controllers (JInput via reflection). cRaw: 0 left,1 right,2 up,3 down,4 btnA,5 btnAttack,6 btnBack
    boolean[] ctrlOn = new boolean[2];
    Object[] ctrlObj = new Object[2];
    Object[][] ctrlComps = new Object[2][];
    String[][] ctrlNames = new String[2][];
    boolean[][] cRaw = new boolean[2][7], cPrev = new boolean[2][7];
    Method mPoll, mPollData;

    // audio
    final HashMap<String, byte[]> sfxData = new HashMap<>();
    final HashMap<String, BufferedImage> spriteCache = new HashMap<>();
    final HashMap<String, byte[]> bgmData = new HashMap<>();
    ExecutorService audioExec;
    Clip bgmClip;
    String bgmName = "";

    // ============================== 3. ENTRY POINT ==============================
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            JFrame f = new JFrame("Brawelan");
            BrawelanPrototype1 game = new BrawelanPrototype1();
            f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            f.setContentPane(game);
            f.pack();
            f.setLocationRelativeTo(null);
            f.setVisible(true);
            game.requestFocusInWindow();
        });
    }

    public BrawelanPrototype1() {
        setPreferredSize(new Dimension(W, H));
        setFocusable(true);
        addKeyListener(this);
        addMouseListener(this);
        addMouseMotionListener(this);
        for (int i = 0; i < cloudX.length; i++) {
            cloudX[i] = rng.nextInt(W);
            cloudY[i] = 40 + rng.nextInt(260);
            cloudS[i] = 0.4 + rng.nextDouble() * 0.5;
        }
        initAudio();
        initControllers();
        playBgm("bgm_menu");
        new javax.swing.Timer(16, this).start(); // ~60 updates per second
    }

    // ============================== 4. AUDIO ==============================
    void initAudio() {
        audioExec = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "audio");
            t.setDaemon(true);
            return t;
        });
        for (int i = 0; i < SFX_NAMES.length; i++) {
            double[] s = SFX_SYN[i];
            sfxData.put(SFX_NAMES[i], synth(s[0], s[1], s[2], (int) s[3], s[4]));
        }
        bgmData.put("bgm_menu", synthBgm(BGM_MENU_LEAD, BGM_MENU_BASS, 0.28, 261.63, 0));
        bgmData.put("bgm_battle", synthBgm(BGM_BATTLE_LEAD, BGM_BATTLE_BASS, 0.16, 220.0, 1));
    }

    /** Synthesises one sound effect as 16-bit mono PCM (little endian). */
    static byte[] synth(double f0, double f1, double dur, int wave, double vol) {
        int n = (int) (SAMPLE * dur);
        byte[] out = new byte[n * 2];
        double phase = 0, lp = 0;
        Random r = new Random(7);
        for (int i = 0; i < n; i++) {
            double t = (double) i / n, f = f0 + (f1 - f0) * t;
            phase += 2 * Math.PI * f / SAMPLE;
            double s;
            switch (wave) {
                case 0: s = Math.sin(phase); break;
                case 1: s = Math.sin(phase) >= 0 ? 0.6 : -0.6; break;
                case 2: s = 2 * ((phase / (2 * Math.PI)) % 1.0) - 1; break;
                default:
                    lp += Math.min(1, 2 * Math.PI * f / SAMPLE) * ((r.nextDouble() * 2 - 1) - lp);
                    s = Math.max(-1, Math.min(1, lp * 2.5));
            }
            double env = Math.min(1, i / (SAMPLE * 0.005)) * Math.pow(1 - t, 1.5);
            short v = (short) (s * vol * env * 30000);
            out[2 * i] = (byte) (v & 0xff);
            out[2 * i + 1] = (byte) ((v >> 8) & 0xff);
        }
        return out;
    }

    /** Synthesises a looping melody (lead + bass tracks). */
    static byte[] synthBgm(int[] lead, int[] bass, double noteSec, double root, int leadWave) {
        int per = (int) (SAMPLE * noteSec), n = per * lead.length;
        byte[] out = new byte[n * 2];
        double pl = 0, pb = 0;
        for (int k = 0; k < lead.length; k++) {
            for (int i = 0; i < per; i++) {
                double lt = (double) i / per, env = Math.exp(-3 * lt), s = 0;
                if (lead[k] != -99) {
                    pl += 2 * Math.PI * root * Math.pow(2, lead[k] / 12.0) / SAMPLE;
                    s += (leadWave == 0 ? Math.sin(pl) : (Math.sin(pl) >= 0 ? 0.5 : -0.5)) * env * 0.5;
                }
                if (bass[k] != -99) {
                    pb += 2 * Math.PI * root * Math.pow(2, bass[k] / 12.0) / SAMPLE;
                    s += Math.sin(pb) * (1 - lt * 0.5) * 0.45;
                }
                short v = (short) (s * 20000);
                int idx = (k * per + i) * 2;
                out[idx] = (byte) (v & 0xff);
                out[idx + 1] = (byte) ((v >> 8) & 0xff);
            }
        }
        return out;
    }

    static void setGain(Clip c, double v) {
        try {
            FloatControl ctl = (FloatControl) c.getControl(FloatControl.Type.MASTER_GAIN);
            float db = v < 0.001 ? ctl.getMinimum() : (float) (20 * Math.log10(v));
            ctl.setValue(Math.max(ctl.getMinimum(), Math.min(ctl.getMaximum(), db)));
        } catch (Throwable ignored) { }
    }

    void playSfx(String name) {
        double v = vol[0] * vol[1];
        if (v < 0.001 || audioExec == null) return;
        audioExec.submit(() -> {
            try {
                Clip c = AudioSystem.getClip();
                File f = new File("assets/sfx/" + name + ".wav");
                if (f.exists()) c.open(AudioSystem.getAudioInputStream(f));
                else {
                    byte[] d = sfxData.get(name);
                    if (d == null) return;
                    c.open(FMT, d, 0, d.length);
                }
                setGain(c, v);
                c.addLineListener(e -> {
                    if (e.getLine() != null && e.getType() == LineEvent.Type.STOP) e.getLine().close();
                });
                c.start();
            } catch (Throwable ignored) { }
        });
    }

    void playBgm(String name) {
        if (name.equals(bgmName) && bgmClip != null) return;
        bgmName = name;
        if (audioExec == null) return;
        audioExec.submit(() -> {
            try {
                if (bgmClip != null) { bgmClip.stop(); bgmClip.close(); bgmClip = null; }
                Clip c = AudioSystem.getClip();
                File f = new File("assets/sfx/" + name + ".wav");
                if (f.exists()) c.open(AudioSystem.getAudioInputStream(f));
                else {
                    byte[] d = bgmData.get(name);
                    c.open(FMT, d, 0, d.length);
                }
                setGain(c, vol[0] * vol[2]);
                c.loop(Clip.LOOP_CONTINUOUSLY);
                bgmClip = c;
            } catch (Throwable ignored) { }
        });
    }

    void applyBgmVolume() {
        if (bgmClip != null) setGain(bgmClip, vol[0] * vol[2]);
    }

    // ============================== 5. CONTROLLERS (JInput through reflection) ==============================
    void initControllers() {
        try {
            Class<?> envC = Class.forName("net.java.games.input.ControllerEnvironment");
            Class<?> ctrlC = Class.forName("net.java.games.input.Controller");
            Class<?> compC = Class.forName("net.java.games.input.Component");
            Class<?> idC = Class.forName("net.java.games.input.Component$Identifier");
            Object env = envC.getMethod("getDefaultEnvironment").invoke(null);
            Object[] all = (Object[]) envC.getMethod("getControllers").invoke(env);
            mPoll = ctrlC.getMethod("poll");
            mPollData = compC.getMethod("getPollData");
            Method mComps = ctrlC.getMethod("getComponents"), mType = ctrlC.getMethod("getType");
            Method mIdent = compC.getMethod("getIdentifier"), mIdName = idC.getMethod("getName");
            int n = 0;
            for (Object c : all) {
                if (n >= 2) break;
                String type = String.valueOf(mType.invoke(c));
                if (type.equals("Gamepad") || type.equals("Stick")) {
                    Object[] comps = (Object[]) mComps.invoke(c);
                    ctrlNames[n] = new String[comps.length];
                    for (int i = 0; i < comps.length; i++)
                        ctrlNames[n][i] = String.valueOf(mIdName.invoke(mIdent.invoke(comps[i])));
                    ctrlComps[n] = comps;
                    ctrlObj[n] = c;
                    ctrlOn[n] = true;
                    n++;
                }
            }
        } catch (Throwable t) {
            ctrlOn[0] = false;
            ctrlOn[1] = false; // JInput missing -> keyboard only
        }
    }

    void pollControllers() {
        for (int p = 0; p < 2; p++) {
            System.arraycopy(cRaw[p], 0, cPrev[p], 0, 7);
            if (!ctrlOn[p]) continue;
            try {
                if (!(Boolean) mPoll.invoke(ctrlObj[p])) { ctrlOn[p] = false; cRaw[p] = new boolean[7]; continue; }
                boolean[] r = new boolean[7];
                for (int i = 0; i < ctrlComps[p].length; i++) {
                    String nm = ctrlNames[p][i];
                    float v = (Float) mPollData.invoke(ctrlComps[p][i]);
                    switch (nm) {
                        case "x": if (v < -0.5f) r[0] = true; if (v > 0.5f) r[1] = true; break;
                        case "y": if (v < -0.5f) r[2] = true; if (v > 0.5f) r[3] = true; break;
                        case "pov":
                            if (v == 1f || v == 0.875f || v == 0.125f) r[0] = true;
                            if (v == 0.5f || v == 0.375f || v == 0.625f) r[1] = true;
                            if (v == 0.25f || v == 0.125f || v == 0.375f) r[2] = true;
                            if (v == 0.75f || v == 0.625f || v == 0.875f) r[3] = true;
                            break;
                        case "0": if (v > 0.5f) r[4] = true; break;           // A / Cross  -> jump / confirm
                        case "1": case "2": if (v > 0.5f) r[5] = true; break; // B,X / Circle,Square -> attack / confirm
                        case "3": if (v > 0.5f) r[6] = true; break;           // Y / Triangle -> back / pause
                        default: break;
                    }
                }
                cRaw[p] = r;
            } catch (Throwable t) {
                ctrlOn[p] = false; // unplugged -> keyboard takes over again
            }
        }
    }

    /** Reads keyboard OR gamepad for each player (never both). */
    void computeInput() {
        for (int p = 0; p < 2; p++) {
            for (int a = 0; a < 5; a++) {
                inPrev[p][a] = in[p][a];
                boolean raw;
                if (ctrlOn[p]) {
                    switch (a) {
                        case A_LEFT: raw = cRaw[p][0]; break;
                        case A_RIGHT: raw = cRaw[p][1]; break;
                        case A_JUMP: raw = cRaw[p][2] || cRaw[p][4]; break;
                        case A_DOWN: raw = cRaw[p][3]; break;
                        default: raw = cRaw[p][5];
                    }
                } else raw = keys[KEYMAP[p][a]];
                in[p][a] = raw;
            }
        }
    }

    String inputLabel(int p) {
        return ctrlOn[p] ? "Gamepad" : "Keyboard";
    }

    // ============================== 6. MENU LOGIC ==============================
    /** Menu actions: 0 left, 1 right, 2 up, 3 down, 4 confirm, 5 back. p = player (-1 = generic key). */
    void nav(int p, int a) {
        switch (state) {
            case ST_MAIN: case ST_PAUSE: case ST_OVER: {
                int cnt = menuCount();
                if (a == 2) { menuIdx = (menuIdx + cnt - 1) % cnt; playSfx("menu_move"); }
                else if (a == 3) { menuIdx = (menuIdx + 1) % cnt; playSfx("menu_move"); }
                else if (a == 4) activateMenu(menuIdx);
                else if (a == 5) {
                    if (state == ST_PAUSE) { state = ST_PLAY; playSfx("pause"); }
                    else if (state == ST_OVER) goMainMenu();
                }
                break;
            }
            case ST_SELECT: {
                if (a == 5) {
                    if (p >= 0 && ready[p]) ready[p] = false; else goMainMenu();
                    return;
                }
                if (p < 0) { if (a == 4 && ready[0] && ready[1]) startMatch(); return; }
                if (ready[p]) { if (a == 4) ready[p] = false; return; }
                int n = CH_NAME.length, cols = 3, rows = (n + cols - 1) / cols;
                int c = selChar[p] % cols, r = selChar[p] / cols;
                if (a == 0) c = (c + cols - 1) % cols;
                if (a == 1) c = (c + 1) % cols;
                if (a == 2) r = (r + rows - 1) % rows;
                if (a == 3) r = (r + 1) % rows;
                if (a == 4) {
                    ready[p] = true;
                    playSfx("menu_select");
                    if (ready[0] && ready[1]) startMatch();
                    return;
                }
                selChar[p] = Math.min(n - 1, r * cols + c);
                playSfx("menu_move");
                break;
            }
            case ST_SETTINGS: {
                if (a == 2) { settingsIdx = (settingsIdx + 3) % 4; playSfx("menu_move"); }
                else if (a == 3) { settingsIdx = (settingsIdx + 1) % 4; playSfx("menu_move"); }
                else if ((a == 0 || a == 1) && settingsIdx < 3) {
                    vol[settingsIdx] = clampD(vol[settingsIdx] + (a == 1 ? 0.05 : -0.05), 0, 1);
                    applyBgmVolume();
                    playSfx("menu_move");
                } else if (a == 4 && settingsIdx == 3 || a == 5) goMainMenu();
                break;
            }
            case ST_PLAY:
                if (a == 5) { state = ST_PAUSE; menuIdx = 0; playSfx("pause"); }
                break;
            default: break;
        }
    }

    int menuCount() { return state == ST_MAIN ? 3 : 2; }

    String[] menuLabels() {
        if (state == ST_MAIN) return new String[]{"PLAY", "SETTINGS", "EXIT"};
        if (state == ST_PAUSE) return new String[]{"RESUME", "QUIT TO MENU"};
        return new String[]{"REMATCH", "MAIN MENU"};
    }

    int menuY0() { return state == ST_MAIN ? 340 : state == ST_PAUSE ? 320 : 440; }

    void activateMenu(int i) {
        playSfx("menu_select");
        if (state == ST_MAIN) {
            if (i == 0) { state = ST_SELECT; ready[0] = false; ready[1] = false; }
            else if (i == 1) { state = ST_SETTINGS; settingsIdx = 0; }
            else System.exit(0);
        } else if (state == ST_PAUSE) {
            if (i == 0) state = ST_PLAY; else goMainMenu();
        } else if (state == ST_OVER) {
            if (i == 0) startMatch(); else goMainMenu();
        }
    }

    void goMainMenu() {
        state = ST_MAIN;
        menuIdx = 0;
        playBgm("bgm_menu");
    }

    int menuIndexAt(int mx, int my) {
        int cnt = menuCount(), y0 = menuY0();
        for (int i = 0; i < cnt; i++) {
            int y = y0 + i * 80;
            if (mx >= W / 2 - 150 && mx <= W / 2 + 150 && my >= y && my <= y + 60) return i;
        }
        return -1;
    }

    int[] cardRect(int i) {
        int n = CH_NAME.length, cols = 3, rows = (n + cols - 1) / cols, gap = 20;
        int ch = Math.min(170, (430 - (rows - 1) * gap) / rows), cw = 240;
        int x0 = (W - (cols * cw + (cols - 1) * gap)) / 2;
        return new int[]{x0 + (i % cols) * (cw + gap), 115 + (i / cols) * (ch + gap), cw, ch};
    }

    // ============================== 7. MATCH SETUP ==============================
    void startMatch() {
        for (int p = 0; p < 2; p++) {
            pChar[p] = selChar[p];
            pStocks[p] = START_STOCKS;
            pDamage[p] = 0;
            pWeapon[p] = 0;
            pSyn[p] = false;
            spawnPlayer(p, false);
        }
        for (int i = 0; i < CR_MAX; i++) crOn[i] = false;
        for (int i = 0; i < IT_MAX; i++) itOn[i] = false;
        for (int i = 0; i < PR_MAX; i++) prOn[i] = false;
        for (int i = 0; i < HZ_MAX; i++) hzOn[i] = false;
        for (int i = 0; i < PT_MAX; i++) ptLife[i] = 0;
        for (int i = 0; i < PP_MAX; i++) ppLife[i] = 0;
        disActive = false;
        disCooldown = rnd(900, 1500); // first disaster after 15-25 s
        disBanner = 0;
        gScale = 0.2;
        windForce = 0;
        crateTimer = 300;
        winner = -1;
        countTimer = 240;
        state = ST_COUNT;
        menuIdx = 0;
        playBgm("bgm_battle");
    }

    void spawnPlayer(int p, boolean fromSky) {
        px[p] = fromSky ? PX + PW / 2 + (p == 0 ? -70 : 70) : (p == 0 ? PX + 150 : PX + PW - 150);
        py[p] = fromSky ? -60 : PY;
        pvx[p] = 0;
        pvy[p] = 0;
        pDir[p] = p == 0 ? 1 : -1;
        pAlive[p] = true;
        pGround[p] = !fromSky;
        pFastFall[p] = false;
        pJumps[p] = fromSky ? 1 : 0;
        pStun[p] = 0;
        pCooldown[p] = 0;
        pAttackTimer[p] = 0;
        pInvuln[p] = fromSky ? 150 : 0;
        pRespawn[p] = 0;
        pFlash[p] = 0;
        if (fromSky) { pDamage[p] = 0; playSfx("respawn"); }
    }

    // ============================== 8. MAIN LOOP ==============================
    @Override
    public void actionPerformed(ActionEvent e) {
        tick++;
        pollControllers();
        for (int p = 0; p < 2; p++) {                // controller -> menu navigation events
            if (!ctrlOn[p]) continue;
            int[] map = {0, 1, 2, 3, 4, 4, 5};
            for (int k = 0; k < 7; k++) if (cRaw[p][k] && !cPrev[p][k]) nav(p, map[k]);
        }
        computeInput();
        for (int i = 0; i < cloudX.length; i++) {
            cloudX[i] += 0.2 * cloudS[i];
            if (cloudX[i] > W + 150) cloudX[i] = -200;
        }
        if (state == ST_COUNT) updateCount();
        else if (state == ST_PLAY) updatePlay();
        if (state == ST_OVER || state == ST_COUNT) updateParticles();
        repaint();
    }

    void updateCount() {
        countTimer--;
        if (countTimer == 239 || countTimer == 179 || countTimer == 119) playSfx("countdown");
        if (countTimer == 59) playSfx("go");
        for (int p = 0; p < 2; p++) pDir[p] = p == 0 ? 1 : -1;
        if (countTimer <= 0) state = ST_PLAY;
    }

    void updatePlay() {
        updateDisaster();
        for (int p = 0; p < 2; p++) updatePlayer(p);
        for (int p = 0; p < 2; p++) if (pAlive[p]) { checkMelee(p); checkFastFall(p); }
        updateProjectiles();
        updateCrates();
        updateItems();
        updateStrikes();
        updateParticles();
        if (shake > 0) shake--;
        if (flash > 0) flash--;
        if (disBanner > 0) disBanner--;
    }

    // ============================== 9. PLAYERS ==============================
    void updatePlayer(int p) {
        if (!pAlive[p]) {
            if (pRespawn[p] > 0 && --pRespawn[p] == 0) spawnPlayer(p, true);
            return;
        }
        int ch = pChar[p];
        boolean left = in[p][A_LEFT], right = in[p][A_RIGHT], down = in[p][A_DOWN];
        boolean jumpPressed = in[p][A_JUMP] && !inPrev[p][A_JUMP];
        boolean downPressed = down && !inPrev[p][A_DOWN];
        boolean attackPressed = in[p][A_ATTACK] && !inPrev[p][A_ATTACK];
        boolean stunned = pStun[p] > 0;
        if (stunned) pStun[p]--;
        if (pCooldown[p] > 0) pCooldown[p]--;
        if (pAttackTimer[p] > 0) pAttackTimer[p]--;
        if (pInvuln[p] > 0) pInvuln[p]--;
        if (pFlash[p] > 0) pFlash[p]--;

        double maxSp = CH_SPEED[ch];
        if (!stunned) {
            int mv = (right ? 1 : 0) - (left ? 1 : 0);
            if (mv != 0) pDir[p] = mv;
            if (pGround[p]) {
                pvx[p] += (mv * maxSp - pvx[p]) * 0.3;
            } else if (mv != 0) {
                if (Math.abs(pvx[p]) <= maxSp) pvx[p] = clampD(pvx[p] + mv * 0.45, -maxSp, maxSp);
                else pvx[p] += mv * 0.05;
            } else pvx[p] *= 0.99;
            if (jumpPressed && pJumps[p] < 2) {
                pvy[p] = -CH_JUMP[ch] * (pJumps[p] == 0 ? 1.0 : 0.92);
                pJumps[p]++;
                pGround[p] = false;
                pFastFall[p] = false;
                playSfx("jump");
                spawnParticles(px[p], py[p], 6, new Color(255, 255, 255, 200), 2, 4, 20);
            }
            if (downPressed && !pGround[p] && !pFastFall[p]) {
                pFastFall[p] = true;
                pFastDone[p] = false;
                pvy[p] = 20;
                playSfx("fastfall");
            }
            if (attackPressed && pCooldown[p] <= 0) startAttack(p);
        } else pvx[p] *= pGround[p] ? 0.95 : 0.985;

        // gravity, wind, terminal velocity
        pvy[p] += GRAV * gScale;
        double term = pFastFall[p] ? 22 : 14 * Math.max(0.5, gScale);
        if (pvy[p] > term) pvy[p] = term;
        pvx[p] += windForce * (pGround[p] ? 0.4 : 1.0);

        double prevY = py[p];
        px[p] += pvx[p];
        py[p] += pvy[p];
        // one-way platform: land only when falling through the top surface
        if (pvy[p] >= 0 && prevY <= PY + 1 && py[p] >= PY && px[p] > PX - 12 && px[p] < PX + PW + 12) {
            if (pFastFall[p]) {
                spawnParticles(px[p], PY, 10, new Color(220, 200, 160), 4, 5, 25);
                shake = Math.max(shake, 5);
            }
            py[p] = PY;
            pvy[p] = 0;
            pGround[p] = true;
            pJumps[p] = 0;
            pFastFall[p] = false;
        } else {
            pGround[p] = false;
            if (pJumps[p] == 0) pJumps[p] = 1; // walked off the edge: one air jump left
        }
        if (pGround[p] && Math.abs(pvx[p]) > 0.5) pWalk[p]++;

        if (px[p] < -220 || px[p] > W + 220 || py[p] > H + 260 || py[p] < -420) knockOut(p);
    }

    void knockOut(int p) {
        pStocks[p]--;
        pAlive[p] = false;
        pWeapon[p] = 0;
        pSyn[p] = false;
        double bx = clampD(px[p], 20, W - 20), by = clampD(py[p], 20, H - 20);
        spawnParticles(bx, by, 50, CH_COLOR[pChar[p]], 9, 7, 45);
        shake = 14;
        playSfx("death");
        if (pStocks[p] <= 0) {
            winner = 1 - p;
            state = ST_OVER;
            menuIdx = 0;
            playSfx("gameover");
            playBgm("bgm_menu");
        } else pRespawn[p] = 100;
    }

    // ============================== 10. COMBAT ==============================
    void startAttack(int p) {
        int w = pWeapon[p];
        pCooldown[p] = (int) (W_CD[w] * (pSyn[p] && w != 0 ? 0.85 : 1.0));
        pAttackLen[p] = W_KIND[w] == 0 ? 14 : 12;
        pAttackTimer[p] = pAttackLen[p];
        pHitDone[p] = false;
        pCrateDone[p] = false;
        playSfx(W_SFX[w]);
        if (W_KIND[w] != 0) spawnProjectile(p);
    }

    double dmgMul(int p) {
        return (pWeapon[p] == 0 ? CH_PUNCH[pChar[p]] : 1.0) * (pSyn[p] && pWeapon[p] != 0 ? 1.3 : 1.0);
    }

    /** Melee: a rectangle in front of the fighter is active for a few frames of the swing. */
    void checkMelee(int p) {
        int w = pWeapon[p];
        if (W_KIND[w] != 0 || pAttackTimer[p] > 11 || pAttackTimer[p] < 5) return;
        int d = pDir[p];
        double x1 = px[p] + d * 14, x2 = px[p] + d * (14 + W_RANGE[w]);
        double rx = Math.min(x1, x2), rw = Math.abs(x2 - x1), ry = py[p] - 64, rh = 56;
        int o = 1 - p;
        if (!pHitDone[p] && pAlive[o] && pInvuln[o] <= 0 && overlap(rx, ry, rw, rh, px[o] - BODY_W / 2.0, py[o] - BODY_H, BODY_W, BODY_H)) {
            pHitDone[p] = true;
            applyHit(p, o, W_DMG[w] * dmgMul(p), W_KB[w], d, -0.55);
            if (w != 0) useDurability(p);
        }
        if (!pCrateDone[p]) {
            for (int c = 0; c < CR_MAX; c++) {
                if (crOn[c] && overlap(rx, ry, rw, rh, crX[c] - 18, crY[c] - 36, 36, 36)) {
                    pCrateDone[p] = true;
                    hitCrate(c);
                    break;
                }
            }
        }
    }

    /** Fast-falling onto the enemy = medium damage + knockback. */
    void checkFastFall(int p) {
        int o = 1 - p;
        if (!pFastFall[p] || pFastDone[p] || pvy[p] < 8 || !pAlive[o] || pInvuln[o] > 0) return;
        if (overlap(px[p] - BODY_W / 2.0, py[p] - BODY_H, BODY_W, BODY_H, px[o] - BODY_W / 2.0, py[o] - BODY_H, BODY_W, BODY_H)) {
            pFastDone[p] = true;
            int side = px[o] >= px[p] ? 1 : -1;
            if (pGround[o]) applyHit(p, o, 8 * CH_PUNCH[pChar[p]], 9, side * 0.6, -1);
            else applyHit(p, o, 8 * CH_PUNCH[pChar[p]], 9, side * 0.3, 1); // spike downwards
            pvy[p] = -8; // bounce off
            pFastFall[p] = false;
        }
    }

    /** Central damage function. attacker = -1 for environment. (dx,dy) = launch direction (normalised here). */
    void applyHit(int attacker, int v, double dmg, double kb, double dx, double dy) {
        double len = Math.hypot(dx, dy);
        if (len < 0.001) { dx = 0; dy = -1; len = 1; }
        dx /= len;
        dy /= len;
        pDamage[v] += dmg;
        double force = Math.min(38, kb * (0.8 + pDamage[v] / 100.0) / CH_WEIGHT[pChar[v]]);
        pvx[v] = dx * force;
        pvy[v] = dy * force;
        if (dy < 0) { pGround[v] = false; py[v] -= 2; }
        pStun[v] = (int) Math.min(40, 8 + force * 0.9);
        pFastFall[v] = false;
        pAttackTimer[v] = 0;
        pFlash[v] = 6;
        shake = Math.max(shake, (int) Math.min(10, 2 + force / 3));
        spawnParticles(px[v], py[v] - 34, 8 + (int) dmg, new Color(255, 230, 120), 4 + force / 4, 5, 22);
        addPopup(String.valueOf((int) Math.round(dmg)), px[v], py[v] - 90, new Color(255, 90, 60));
        playSfx(dmg < 4 ? "punch" : "hit");
    }

    void useDurability(int p) {
        if (pWeapon[p] == 0 || W_DUR[pWeapon[p]] < 0) return;
        pDur[p]--;
        if (pDur[p] <= 0) {
            addPopup(W_NAME[pWeapon[p]] + " broke!", px[p], py[p] - 100, Color.WHITE);
            spawnParticles(px[p] + pDir[p] * 20, py[p] - 34, 16, W_COLOR[pWeapon[p]], 5, 5, 30);
            pWeapon[p] = 0;
            pSyn[p] = false;
            playSfx("weapon_break");
        }
    }

    void setWeapon(int p, int w) {
        pWeapon[p] = w;
        pDur[p] = W_DUR[w];
        pSyn[p] = CH_AFFINITY[pChar[p]] == w;
        if (pSyn[p] && pDur[p] > 0) pDur[p] = (int) Math.ceil(pDur[p] * 1.5);
        pMaxDur[p] = pDur[p];
        playSfx("pickup");
        addPopup(W_NAME[w], px[p], py[p] - 100, Color.WHITE);
        if (pSyn[p]) {
            playSfx("synergy");
            addPopup("SYNERGY! +dmg +durability", px[p], py[p] - 125, new Color(255, 215, 0));
            spawnParticles(px[p], py[p] - 34, 24, new Color(255, 215, 0), 5, 5, 40);
        }
    }

    // ============================== 11. PROJECTILES, CRATES, ITEMS ==============================
    void spawnProjectile(int p) {
        int w = pWeapon[p];
        for (int i = 0; i < PR_MAX; i++) {
            if (prOn[i]) continue;
            prOn[i] = true;
            prHit[i] = false;
            prOwner[i] = p;
            prWeapon[i] = w;
            prSyn[i] = pSyn[p];
            prX[i] = px[p] + pDir[p] * 28;
            prY[i] = py[p] - 38;
            prVX[i] = pDir[p] * W_PSPEED[w];
            prLife[i] = W_KIND[w] == 2 ? 34 : 80;
            return;
        }
    }

    void updateProjectiles() {
        for (int i = 0; i < PR_MAX; i++) {
            if (!prOn[i]) continue;
            prX[i] += prVX[i];
            if (--prLife[i] <= 0 || prX[i] < -100 || prX[i] > W + 100) { prOn[i] = false; continue; }
            int w = prWeapon[i], own = prOwner[i], o = 1 - own, sz = W_PSIZE[w];
            boolean wave = W_KIND[w] == 2;
            double bw = wave ? 30 : sz, bh = wave ? sz : Math.max(8, sz / 3.0);
            double bx = prX[i] - bw / 2, by = prY[i] - bh / 2;
            for (int c = 0; c < CR_MAX; c++) {
                if (crOn[c] && !prHit[i] && overlap(bx, by, bw, bh, crX[c] - 18, crY[c] - 36, 36, 36)) {
                    hitCrate(c);
                    if (!wave) prOn[i] = false;
                }
            }
            if (prOn[i] && !prHit[i] && pAlive[o] && pInvuln[o] <= 0
                    && overlap(bx, by, bw, bh, px[o] - BODY_W / 2.0, py[o] - BODY_H, BODY_W, BODY_H)) {
                prHit[i] = true;
                double mul = prSyn[i] ? 1.3 : 1.0;
                applyHit(own, o, W_DMG[w] * mul, W_KB[w], Math.signum(prVX[i]), wave ? -0.25 : -0.4);
                if (pWeapon[own] == w) useDurability(own);
                if (!wave) prOn[i] = false;
            }
        }
    }

    void updateCrates() {
        if (--crateTimer <= 0) {
            crateTimer = rnd(480, 900);
            for (int i = 0; i < CR_MAX; i++) {
                if (!crOn[i]) {
                    crOn[i] = true;
                    crRest[i] = false;
                    crHitDone[i] = false;
                    crX[i] = PX + 60 + rng.nextDouble() * (PW - 120);
                    crY[i] = -40;
                    crVY[i] = 0;
                    crHP[i] = 3;
                    break;
                }
            }
        }
        for (int i = 0; i < CR_MAX; i++) {
            if (!crOn[i]) continue;
            if (crShake[i] > 0) crShake[i]--;
            if (crRest[i]) continue;
            double prev = crY[i];
            crVY[i] = Math.min(crVY[i] + 0.35 * Math.max(0.5, gScale), 7);
            crY[i] += crVY[i];
            if (!crHitDone[i]) { // a falling crate hurts a little (once)
                for (int p = 0; p < 2; p++) {
                    if (pAlive[p] && pInvuln[p] <= 0 && overlap(crX[i] - 18, crY[i] - 36, 36, 36, px[p] - BODY_W / 2.0, py[p] - BODY_H, BODY_W, BODY_H)) {
                        crHitDone[i] = true;
                        applyHit(-1, p, 2, 3, px[p] >= crX[i] ? 0.4 : -0.4, -1);
                        break;
                    }
                }
            }
            if (prev <= PY + 1 && crY[i] >= PY && crX[i] > PX && crX[i] < PX + PW) {
                crY[i] = PY;
                crRest[i] = true;
                spawnParticles(crX[i], PY, 8, new Color(184, 134, 75), 3, 4, 20);
            }
            if (crY[i] > H + 100) crOn[i] = false;
        }
    }

    void hitCrate(int c) {
        crHP[c]--;
        crShake[c] = 8;
        spawnParticles(crX[c], crY[c] - 18, 6, new Color(184, 134, 75), 3, 4, 18);
        if (crHP[c] > 0) { playSfx("crate_hit"); return; }
        crOn[c] = false;
        playSfx("crate_open");
        spawnParticles(crX[c], crY[c] - 18, 22, new Color(255, 240, 150), 6, 5, 35);
        for (int i = 0; i < IT_MAX; i++) {
            if (!itOn[i]) {
                itOn[i] = true;
                itX[i] = crX[c];
                itY[i] = crY[c] - 20;
                itVY[i] = -6;
                itW[i] = 1 + rng.nextInt(W_NAME.length - 1); // never the Fist
                itLife[i] = 1200;
                break;
            }
        }
    }

    void updateItems() {
        for (int i = 0; i < IT_MAX; i++) {
            if (!itOn[i]) continue;
            double prev = itY[i];
            itVY[i] = Math.min(itVY[i] + 0.4, 9);
            itY[i] += itVY[i];
            if (itVY[i] >= 0 && prev <= PY && itY[i] >= PY && itX[i] > PX && itX[i] < PX + PW) { itY[i] = PY; itVY[i] = 0; }
            if (--itLife[i] <= 0 || itY[i] > H + 100) { itOn[i] = false; continue; }
            for (int p = 0; p < 2; p++) {
                if (pAlive[p] && overlap(itX[i] - 24, itY[i] - 40, 48, 40, px[p] - BODY_W / 2.0 - 6, py[p] - BODY_H, BODY_W + 12, BODY_H)) {
                    setWeapon(p, itW[i]);
                    itOn[i] = false;
                    break;
                }
            }
        }
    }

    // ============================== 12. DISASTERS ==============================
    void startDisaster(int t) {
        disActive = true;
        disType = t;
        disTimer = rnd(DIS_MIN[t], DIS_MAX[t]);
        disBanner = 180;
        windDir = rng.nextBoolean() ? 1 : -1;
        playSfx("disaster_start");
        playSfx(DIS_SFX[t]);
        if (t == 0) spawnStrike(0);
        if (t == 1) spawnStrike(1);
    }

    void updateDisaster() {
        gScale = 1;
        windForce = 0;
        if (!disActive) {
            if (--disCooldown <= 0) startDisaster(rng.nextInt(DIS_NAME.length));
            return;
        }
        disTimer--;
        switch (disType) {
            case 0: if (disTimer % 80 == 0 && disTimer > 150) spawnStrike(0); break;
            case 1: if (disTimer % 100 == 0 && disTimer > 130) spawnStrike(1); break;
            case 2:
                windForce = windDir * 0.22;
                if (tick % 2 == 0) addParticle(windDir > 0 ? -20 : W + 20, rng.nextInt(H), windDir * (20 + rng.nextInt(8)), rng.nextDouble() - 0.5, 2, 70, new Color(255, 255, 255, 170), 1, 0);
                break;
            case 3:
                gScale = 0.35;
                if (tick % 4 == 0) addParticle(rng.nextInt(W), H + 10, 0, -(1 + rng.nextDouble() * 1.5), 4 + rng.nextInt(7), 160, new Color(190, 140, 255, 150), 0, 0);
                break;
            case 4:
                if (disTimer % 30 == 0) for (int p = 0; p < 2; p++) if (pAlive[p]) pDamage[p] = Math.max(0, pDamage[p] - 1.5);
                for (int k = 0; k < 2; k++) addParticle(rng.nextInt(W), -10, -1.5, 14, 2, 60, new Color(120, 255, 190, 170), 1, 0);
                break;
            default: break;
        }
        if (disTimer <= 0) {
            disActive = false;
            disCooldown = rnd(1200, 2100); // 20-35 s cooldown before the next one
        }
    }

    /** Warning circle first (2-2.5 s), then the strike. Aimed at a player half of the time. */
    void spawnStrike(int type) {
        for (int i = 0; i < HZ_MAX; i++) {
            if (hzOn[i]) continue;
            hzOn[i] = true;
            hzType[i] = type;
            hzPhase[i] = 0;
            hzTot[i] = type == 0 ? 150 : 120;
            hzT[i] = hzTot[i];
            double x = PX + 40 + rng.nextDouble() * (PW - 80);
            int p = rng.nextInt(2);
            if (rng.nextBoolean() && pAlive[p]) x = clampD(px[p], PX + 40, PX + PW - 40);
            hzX[i] = x;
            playSfx(type == 0 ? "meteor_warn" : "thunder_warn");
            return;
        }
    }

    void updateStrikes() {
        for (int i = 0; i < HZ_MAX; i++) {
            if (!hzOn[i] || --hzT[i] > 0) continue;
            if (hzPhase[i] == 0) {
                hzPhase[i] = 1;
                hzT[i] = hzType[i] == 0 ? 20 : 14;
                if (hzType[i] == 1) { strikeDamage(i); playSfx("thunder_hit"); flash = 8; shake = 8; }
            } else if (hzPhase[i] == 1) {
                hzPhase[i] = 2;
                hzT[i] = 20;
                if (hzType[i] == 0) {
                    strikeDamage(i);
                    playSfx("meteor_hit");
                    spawnParticles(hzX[i], PY - 10, 40, new Color(255, 150, 40), 9, 8, 40);
                    shake = 16;
                }
            } else hzOn[i] = false;
        }
    }

    void strikeDamage(int i) {
        for (int p = 0; p < 2; p++) {
            if (!pAlive[p] || pInvuln[p] > 0) continue;
            if (hzType[i] == 0) {
                double dx = px[p] - hzX[i], dy = (py[p] - 34) - (PY - 10), d = Math.hypot(dx, dy);
                if (d < 105) applyHit(-1, p, 14, 15, dx / Math.max(d, 1), dy / Math.max(d, 1) - 0.4);
            } else if (Math.abs(px[p] - hzX[i]) < 45) {
                applyHit(-1, p, 11, 10, px[p] >= hzX[i] ? 0.3 : -0.3, -1);
            }
        }
    }

    // ============================== 13. PARTICLES & POPUPS ==============================
    void addParticle(double x, double y, double vx, double vy, double size, int life, Color c, int type, double grav) {
        for (int i = 0; i < PT_MAX; i++) {
            if (ptLife[i] <= 0) {
                ptX[i] = x; ptY[i] = y; ptVX[i] = vx; ptVY[i] = vy; ptSize[i] = size;
                ptLife[i] = life; ptMax[i] = life; ptCol[i] = c; ptType[i] = type; ptGrav[i] = grav;
                return;
            }
        }
    }

    void spawnParticles(double x, double y, int n, Color c, double speed, double size, int life) {
        for (int i = 0; i < n; i++) {
            double a = rng.nextDouble() * Math.PI * 2, s = speed * (0.3 + rng.nextDouble() * 0.7);
            addParticle(x, y, Math.cos(a) * s, Math.sin(a) * s, size * (0.5 + rng.nextDouble() * 0.6), life, c, 0, 0.15);
        }
    }

    void updateParticles() {
        for (int i = 0; i < PT_MAX; i++) {
            if (ptLife[i] <= 0) continue;
            ptLife[i]--;
            ptX[i] += ptVX[i];
            ptY[i] += ptVY[i];
            ptVY[i] += ptGrav[i];
        }
        for (int i = 0; i < PP_MAX; i++) if (ppLife[i] > 0) { ppLife[i]--; ppY[i] -= 0.6; }
    }

    void addPopup(String t, double x, double y, Color c) {
        for (int i = 0; i < PP_MAX; i++) {
            if (ppLife[i] <= 0) { ppText[i] = t; ppX[i] = x; ppY[i] = y; ppLife[i] = 60; ppCol[i] = c; return; }
        }
    }

    // ============================== 14. RENDERING ==============================
    @Override
    protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        scale = Math.min(getWidth() / (double) W, getHeight() / (double) H);
        offX = (getWidth() - W * scale) / 2;
        offY = (getHeight() - H * scale) / 2;
        g.setColor(Color.BLACK);
        g.fillRect(0, 0, getWidth(), getHeight());
        g.translate(offX, offY);
        g.scale(scale, scale);
        g.setClip(0, 0, W, H);
        switch (state) {
            case ST_MAIN: drawMainMenu(g); break;
            case ST_SELECT: drawSelect(g); break;
            case ST_SETTINGS: drawSettings(g); break;
            default: drawWorld(g);
        }
        g.dispose();
    }

    void drawWorld(Graphics2D g) {
        if (shake > 0) g.translate(rng.nextInt(shake * 2 + 1) - shake, rng.nextInt(shake * 2 + 1) - shake);
        drawBackground(g);
        drawPlatform(g);
        for (int i = 0; i < HZ_MAX; i++) if (hzOn[i] && hzPhase[i] == 0) drawWarning(g, i);
        for (int i = 0; i < CR_MAX; i++) if (crOn[i]) drawCrate(g, i);
        for (int i = 0; i < IT_MAX; i++) if (itOn[i]) drawItem(g, i);
        for (int p = 0; p < 2; p++) drawPlayer(g, p);
        for (int i = 0; i < PR_MAX; i++) if (prOn[i]) drawProjectile(g, i);
        for (int i = 0; i < HZ_MAX; i++) if (hzOn[i] && hzPhase[i] > 0) drawStrike(g, i);
        drawParticles(g);
        drawDisasterOverlay(g);
        for (int i = 0; i < PP_MAX; i++) {
            if (ppLife[i] <= 0) continue;
            g.setFont(F_MID);
            int a = Math.min(255, ppLife[i] * 8);
            g.setColor(new Color(0, 0, 0, a / 2));
            drawCentered(g, ppText[i], (int) ppX[i] + 2, (int) ppY[i] + 2);
            g.setColor(new Color(ppCol[i].getRed(), ppCol[i].getGreen(), ppCol[i].getBlue(), a));
            drawCentered(g, ppText[i], (int) ppX[i], (int) ppY[i]);
        }
        if (shake > 0) g.setTransform(new AffineTransform(scale, 0, 0, scale, offX, offY));
        drawHud(g);
        if (state == ST_COUNT) {
            String s = countTimer > 180 ? "3" : countTimer > 120 ? "2" : countTimer > 60 ? "1" : "FIGHT!";
            g.setFont(F_TITLE);
            g.setColor(new Color(0, 0, 0, 120));
            drawCentered(g, s, W / 2 + 4, 244);
            g.setColor(Color.WHITE);
            drawCentered(g, s, W / 2, 240);
        }
        if (state == ST_PAUSE || state == ST_OVER) {
            g.setColor(new Color(0, 0, 0, 150));
            g.fillRect(0, 0, W, H);
            g.setFont(F_TITLE);
            g.setColor(Color.WHITE);
            if (state == ST_PAUSE) drawCentered(g, "PAUSED", W / 2, 250);
            else {
                g.setColor(winner == 0 ? new Color(90, 190, 255) : new Color(255, 150, 60));
                drawCentered(g, "P" + (winner + 1) + " WINS!", W / 2, 250);
                g.setFont(F_MID);
                g.setColor(Color.WHITE);
                drawCentered(g, CH_NAME[pChar[winner]] + " the " + CH_CLASS[pChar[winner]] + " is the champion", W / 2, 310);
            }
            String[] lb = menuLabels();
            for (int i = 0; i < lb.length; i++) drawButton(g, lb[i], W / 2 - 150, menuY0() + i * 80, 300, 60, i == menuIdx);
        }
        if (flash > 0) {
            g.setColor(new Color(255, 255, 255, flash * 20));
            g.fillRect(0, 0, W, H);
        }
    }

    void drawBackground(Graphics2D g) {
        BufferedImage bg = sprite("background");
        if (bg != null) { g.drawImage(bg, 0, 0, W, H, null); return; }
        g.setPaint(new GradientPaint(0, 0, new Color(40, 70, 150), 0, H, new Color(150, 205, 250)));
        g.fillRect(0, 0, W, H);
        g.setColor(new Color(255, 240, 170, 210));
        g.fillOval(980, 80, 110, 110);
        int[] mx = {0, 150, 320, 500, 700, 900, 1100, 1280, 1280, 0};
        int[] my = {520, 380, 480, 340, 470, 360, 500, 420, H, H};
        g.setColor(new Color(75, 100, 160, 200));
        g.fillPolygon(mx, my, mx.length);
        for (int i = 0; i < cloudX.length; i++) {
            int x = (int) cloudX[i], y = (int) cloudY[i], s = (int) (110 * cloudS[i] + 60);
            g.setColor(new Color(255, 255, 255, 190));
            g.fillOval(x, y, s, s / 2);
            g.fillOval(x + s / 3, y - s / 5, s / 2, s / 2);
            g.fillOval(x + s / 2, y + s / 10, s / 2, s / 3);
        }
    }

    void drawPlatform(Graphics2D g) {
        BufferedImage s = sprite("platform");
        if (s != null) { g.drawImage(s, (int) PX, (int) PY, (int) PW, 170, null); return; }
        int x = (int) PX, y = (int) PY, w = (int) PW, t = (int) PTH;
        g.setColor(new Color(105, 78, 55));
        g.fillPolygon(new int[]{x + 20, x + w - 20, x + w - 140, x + w / 2, x + 140},
                new int[]{y + t - 4, y + t - 4, y + t + 90, y + t + 150, y + t + 90}, 5);
        g.setColor(new Color(130, 95, 65));
        g.fillRect(x, y + 10, w, t - 10);
        g.setColor(new Color(95, 195, 85));
        g.fillRoundRect(x - 4, y, w + 8, 16, 10, 10);
        g.setColor(new Color(70, 160, 65));
        for (int i = 0; i < w; i += 24) g.fillRect(x + i, y + 12, 12, 6);
    }

    void drawCrate(Graphics2D g, int i) {
        BufferedImage s = sprite("crate");
        int sh = crShake[i] > 0 ? (crShake[i] % 2 == 0 ? 3 : -3) : 0;
        int x = (int) crX[i] - 18 + sh, y = (int) crY[i] - 36;
        if (s != null) { g.drawImage(s, x, y, 36, 36, null); return; }
        g.setColor(new Color(184, 134, 75)); // ONE colour only, nothing hints at the content
        g.fillRoundRect(x, y, 36, 36, 6, 6);
    }

    void drawItem(Graphics2D g, int i) {
        if (itLife[i] < 180 && (tick / 5) % 2 == 0) return;
        double bob = Math.sin(tick * 0.1 + i) * 4;
        g.setColor(new Color(255, 255, 200, 70));
        g.fillOval((int) itX[i] - 28, (int) (itY[i] - 46 + bob), 56, 56);
        drawWeaponShape(g, itW[i], itX[i] - 14, itY[i] - 18 + bob, 1, -0.5, 0.55);
    }

    void drawProjectile(Graphics2D g, int i) {
        int w = prWeapon[i];
        int d = prVX[i] >= 0 ? 1 : -1;
        double x = prX[i], y = prY[i];
        if (W_KIND[w] == 2) { // sound wave: three arcs
            for (int k = 0; k < 3; k++) {
                g.setColor(new Color(255, 80, 80, 200 - k * 55));
                g.setStroke(new BasicStroke(5 - k));
                double r = 20 + k * 14;
                g.draw(new Arc2D.Double(x - r + d * k * 8, y - r * 1.6, r * 2, r * 3.2, d > 0 ? -50 : 130, 100, Arc2D.OPEN));
            }
            g.setStroke(new BasicStroke(1));
        } else if (w == 3) { // magic orb
            g.setColor(new Color(240, 90, 240, 90));
            g.fillOval((int) x - 18, (int) y - 18, 36, 36);
            g.setColor(new Color(255, 170, 255));
            g.fillOval((int) x - 11, (int) y - 11, 22, 22);
            g.setColor(Color.WHITE);
            g.fillOval((int) x - 5, (int) y - 5, 10, 10);
        } else { // arrow
            g.setColor(new Color(130, 90, 50));
            g.setStroke(new BasicStroke(3));
            g.drawLine((int) (x - d * 18), (int) y, (int) (x + d * 14), (int) y);
            g.setStroke(new BasicStroke(1));
            g.setColor(new Color(210, 210, 220));
            g.fillPolygon(new int[]{(int) (x + d * 22), (int) (x + d * 12), (int) (x + d * 12)}, new int[]{(int) y, (int) y - 5, (int) y + 5}, 3);
        }
    }

    void drawWarning(Graphics2D g, int i) {
        double prog = 1.0 - hzT[i] / (double) hzTot[i];
        double R = hzType[i] == 0 ? 85 : 45;
        boolean blink = hzT[i] < 40 && (tick / 4) % 2 == 0;
        int a = blink ? 190 : 110 + (int) (50 * Math.sin(tick * 0.25));
        double x = hzX[i], ry = R * 0.5;
        g.setColor(new Color(255, 0, 0, 40));                   // vertical beam so it is easy to read
        g.fillRect((int) (x - R * 0.6), 0, (int) (R * 1.2), (int) PY);
        g.setColor(new Color(255, 30, 30, a / 2));
        g.fill(new Ellipse2D.Double(x - R * prog, PY - ry * prog, 2 * R * prog, 2 * ry * prog));
        g.setColor(new Color(255, 30, 30, Math.min(255, a + 60)));
        g.setStroke(new BasicStroke(4));
        g.draw(new Ellipse2D.Double(x - R, PY - ry, 2 * R, 2 * ry));
        g.setStroke(new BasicStroke(1));
        g.setFont(F_BIG);
        g.setColor(new Color(255, 255, 255, Math.min(255, a + 60)));
        drawCentered(g, "!", (int) x, (int) PY - 50);
    }

    void drawStrike(Graphics2D g, int i) {
        double x = hzX[i];
        if (hzType[i] == 0) {
            if (hzPhase[i] == 1) { // falling meteor
                double t = 1 - hzT[i] / 20.0, mx = x + (1 - t) * 260, my = -80 + t * (PY + 80);
                for (int k = 0; k < 6; k++) {
                    g.setColor(new Color(255, 140 + k * 15, 40, 160 - k * 25));
                    g.fillOval((int) (mx + k * 14 - 24 + k), (int) (my - k * 12 - 24 + k), 48 - k * 6, 48 - k * 6);
                }
                g.setColor(new Color(90, 50, 30));
                g.fillOval((int) mx - 26, (int) my - 26, 52, 52);
                g.setColor(new Color(255, 120, 30));
                g.fillOval((int) mx - 14, (int) my - 14, 28, 28);
            } else { // explosion ring
                double t = 1 - hzT[i] / 20.0, r = 30 + t * 90;
                g.setColor(new Color(255, 170, 50, (int) (200 * (1 - t))));
                g.fill(new Ellipse2D.Double(x - r, PY - 12 - r, r * 2, r * 2));
                g.setColor(new Color(255, 240, 180, (int) (230 * (1 - t))));
                g.setStroke(new BasicStroke(5));
                g.draw(new Ellipse2D.Double(x - r, PY - 12 - r, r * 2, r * 2));
                g.setStroke(new BasicStroke(1));
            }
        } else if (hzPhase[i] == 1) { // lightning bolt
            double cx = x, cy = -20;
            g.setStroke(new BasicStroke(7, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            while (cy < PY) {
                double nx = x + (rng.nextDouble() - 0.5) * 60, ny = Math.min(PY, cy + 40 + rng.nextInt(30));
                g.setColor(new Color(255, 255, 140, 120));
                g.draw(new Line2D.Double(cx, cy, nx, ny));
                g.setColor(Color.WHITE);
                g.setStroke(new BasicStroke(3));
                g.draw(new Line2D.Double(cx, cy, nx, ny));
                g.setStroke(new BasicStroke(7, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                cx = nx;
                cy = ny;
            }
            g.setStroke(new BasicStroke(1));
        } else {
            double t = 1 - hzT[i] / 20.0;
            g.setColor(new Color(255, 255, 160, (int) (150 * (1 - t))));
            g.fill(new Ellipse2D.Double(x - 45, PY - 14, 90, 28));
        }
    }

    void drawDisasterOverlay(Graphics2D g) {
        if (!disActive) return;
        g.setColor(DIS_TINT[disType]);
        g.fillRect(0, 0, W, H);
        if (disBanner > 0) {
            int a = Math.min(255, disBanner * 6);
            g.setColor(new Color(160, 20, 20, a * 3 / 4));
            g.fillRect(0, 40, W, 56);
            g.setFont(F_BIG);
            g.setColor(new Color(255, 255, 255, a));
            drawCentered(g, "DISASTER: " + DIS_NAME[disType], W / 2, 80);
        }
    }

    void drawParticles(Graphics2D g) {
        for (int i = 0; i < PT_MAX; i++) {
            if (ptLife[i] <= 0) continue;
            Color c = ptCol[i];
            int a = (int) (c.getAlpha() * (ptLife[i] / (double) ptMax[i]));
            g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0, Math.min(255, a))));
            if (ptType[i] == 1) {
                g.setStroke(new BasicStroke((float) ptSize[i]));
                g.draw(new Line2D.Double(ptX[i], ptY[i], ptX[i] - ptVX[i] * 1.6, ptY[i] - ptVY[i] * 1.6));
                g.setStroke(new BasicStroke(1));
            } else g.fill(new Ellipse2D.Double(ptX[i] - ptSize[i] / 2, ptY[i] - ptSize[i] / 2, ptSize[i], ptSize[i]));
        }
    }

    // ---- fighters ----
    void drawPlayer(Graphics2D g, int p) {
        if (!pAlive[p]) return;
        if (pInvuln[p] > 0 && (tick / 4) % 2 == 0) return; // blink while invulnerable
        double x = px[p], y = py[p];
        int d = pDir[p], ch = pChar[p], w = pWeapon[p];
        double leg = pGround[p] && Math.abs(pvx[p]) > 0.5 ? Math.sin(pWalk[p] * 0.5) * 6 : 0;
        drawBody(g, ch, x, y, d, pFlash[p] > 0, leg);
        double t = pAttackTimer[p] > 0 ? 1 - pAttackTimer[p] / (double) pAttackLen[p] : -1;
        if (w == 0) { // fist
            double ext = t >= 0 ? Math.sin(t * Math.PI) * 30 : 0;
            g.setColor(pFlash[p] > 0 ? Color.WHITE : new Color(255, 224, 189));
            g.fillOval((int) (x + d * (16 + ext) - 7), (int) (y - 36), 14, 14);
        } else {
            double ang = W_IDLE[w], off = 0;
            if (t >= 0) {
                if (w == 6) off = Math.sin(t * Math.PI) * 34;
                else if (W_KIND[w] == 0) ang = -1.3 + 2.4 * t;
                else off = -Math.sin(t * Math.PI) * 6;
            }
            drawWeaponShape(g, w, x + d * (16 + off), y - 30, d, ang, 1.0);
        }
        // P1 / P2 tag above the head
        Color tag = p == 0 ? new Color(60, 170, 255) : new Color(255, 140, 50);
        g.setColor(tag);
        g.fillRoundRect((int) x - 20, (int) y - 108, 40, 24, 10, 10);
        g.fillPolygon(new int[]{(int) x - 6, (int) x + 6, (int) x}, new int[]{(int) y - 85, (int) y - 85, (int) y - 78}, 3);
        g.setFont(F_MID);
        g.setColor(Color.WHITE);
        drawCentered(g, "P" + (p + 1), (int) x, (int) y - 89);
    }

    /** Draws one character body (also used by the select screen). Feet at (x,y). */
    void drawBody(Graphics2D g, int ch, double x, double y, int d, boolean flashWhite, double leg) {
        BufferedImage spr = sprite("char_" + ch);
        if (spr != null) {
            int sw = 64, sh = 80;
            g.drawImage(spr, (int) (x - d * sw / 2.0), (int) (y - sh), d * sw, sh, null);
            return;
        }
        Color base = flashWhite ? Color.WHITE : CH_COLOR[ch];
        Color dark = flashWhite ? Color.WHITE : base.darker().darker();
        g.setColor(dark);
        g.fillRoundRect((int) (x - 14 + leg), (int) y - 16, 12, 16, 5, 5);
        g.fillRoundRect((int) (x + 2 - leg), (int) y - 16, 12, 16, 5, 5);
        g.setColor(base);
        g.fillRoundRect((int) x - 17, (int) y - 46, 34, 32, 14, 14);
        g.setColor(flashWhite ? Color.WHITE : new Color(255, 224, 189));
        g.fillOval((int) x - 13, (int) y - 72, 26, 26);
        g.setColor(Color.WHITE);
        g.fillOval((int) (x + d * 4 - 5), (int) y - 63, 10, 10);
        g.setColor(Color.BLACK);
        g.fillOval((int) (x + d * 6 - 2), (int) y - 60, 5, 5);
        drawAccessory(g, ch, x, y, d);
    }

    void drawAccessory(Graphics2D g, int ch, double x, double y, int d) {
        int xi = (int) x, yi = (int) y;
        switch (ch) {
            case 0: g.setColor(new Color(255, 255, 255)); g.fillRect(xi - 14, yi - 66, 28, 6); break;               // headband
            case 1: g.setColor(new Color(170, 175, 190)); g.fillArc(xi - 15, yi - 76, 30, 30, 0, 180);
                    g.setColor(new Color(220, 50, 50)); g.fillRect(xi - 2, yi - 86, 4, 12); break;                   // helmet
            case 2: g.setColor(new Color(40, 120, 60)); g.fillArc(xi - 16, yi - 76, 32, 34, 0, 180); break;          // hood
            case 3: g.setColor(new Color(90, 50, 150)); g.fillPolygon(new int[]{xi - 18, xi + 18, xi}, new int[]{yi - 66, yi - 66, yi - 100}, 3); break; // hat
            case 4: g.setColor(new Color(255, 90, 160)); g.fillOval(xi - 22, yi - 66, 12, 24); g.fillOval(xi + 10, yi - 66, 12, 24); break;          // pigtails
            case 5: g.setColor(new Color(60, 40, 30)); g.fillPolygon(new int[]{xi - 14, xi - 8, xi - 2, xi + 4, xi + 10, xi + 14}, new int[]{yi - 66, yi - 82, yi - 68, yi - 84, yi - 68, yi - 66}, 6); break; // spikes
            default: break;
        }
    }

    /** Weapon shapes. They point to +x, the origin is the grip. d = facing, ang = rotation, s = scale. */
    void drawWeaponShape(Graphics2D g, int w, double x, double y, int d, double ang, double s) {
        BufferedImage spr = sprite("weapon_" + w);
        AffineTransform old = g.getTransform();
        g.translate(x, y);
        g.scale(d * s, s);
        g.rotate(ang);
        if (spr != null) g.drawImage(spr, 0, -spr.getHeight() / 2, null);
        else switch (w) {
            case 1: // sword
                g.setColor(new Color(215, 175, 60));
                g.fillRect(6, -9, 5, 18);
                g.setColor(new Color(110, 70, 40));
                g.fillRect(-8, -3, 14, 6);
                g.setColor(W_COLOR[1]);
                g.fillPolygon(new int[]{11, 66, 76, 66, 11}, new int[]{-5, -3, 0, 3, 5}, 5);
                break;
            case 2: // bow
                g.setColor(W_COLOR[2]);
                g.setStroke(new BasicStroke(4));
                g.draw(new Arc2D.Double(-12, -28, 24, 56, -90, 180, Arc2D.OPEN));
                g.setStroke(new BasicStroke(1));
                g.setColor(Color.WHITE);
                g.drawLine(0, -28, 0, 28);
                break;
            case 3: // mage staff
                g.setColor(new Color(120, 80, 45));
                g.fillRect(-10, -2, 66, 4);
                g.setColor(new Color(240, 90, 240, 100));
                g.fillOval(46, -14, 28, 28);
                g.setColor(W_COLOR[3]);
                g.fillOval(52, -8, 16, 16);
                break;
            case 4: // megaphone
                g.setColor(Color.WHITE);
                g.fillPolygon(new int[]{0, 16, 42, 42, 16, 0}, new int[]{-6, -6, -20, 20, 6, 6}, 6);
                g.setColor(W_COLOR[4]);
                g.fillPolygon(new int[]{16, 42, 42, 16}, new int[]{-6, -20, 20, 6}, 4);
                g.setColor(Color.DARK_GRAY);
                g.fillRect(-4, 2, 8, 14);
                break;
            case 5: // hammer
                g.setColor(new Color(120, 80, 45));
                g.fillRect(-6, -3, 56, 6);
                g.setColor(W_COLOR[5]);
                g.fillRoundRect(42, -17, 28, 34, 6, 6);
                g.setColor(new Color(170, 170, 185));
                g.fillRect(46, -14, 6, 28);
                break;
            case 6: // spear
                g.setColor(new Color(130, 90, 50));
                g.fillRect(-24, -2, 124, 4);
                g.setColor(W_COLOR[6]);
                g.fillPolygon(new int[]{98, 126, 98}, new int[]{-8, 0, 8}, 3);
                break;
            default:
                g.setColor(Color.GRAY);
                g.fillRect(0, -3, 30, 6);
        }
        g.setTransform(old);
    }

    // ---- HUD ----
    void drawHud(Graphics2D g) {
        for (int p = 0; p < 2; p++) {
            int x = p == 0 ? 50 : W - 50 - 320, y = H - 118;
            Color tag = p == 0 ? new Color(60, 170, 255) : new Color(255, 140, 50);
            g.setColor(new Color(0, 0, 0, 150));
            g.fillRoundRect(x, y, 320, 100, 18, 18);
            g.setColor(tag);
            g.fillRoundRect(x, y, 8, 100, 6, 6);
            g.setFont(F_MID);
            g.drawString("P" + (p + 1) + "  " + CH_NAME[pChar[p]], x + 20, y + 28);
            double dm = pDamage[p];
            int rr = 255, gg = (int) clampD(255 - dm * 1.8, 40, 255), bb = gg;
            g.setFont(F_BIG);
            g.setColor(new Color(rr, gg, bb));
            g.drawString((int) dm + "%", x + 20, y + 72);
            for (int s = 0; s < START_STOCKS; s++) {
                g.setColor(s < pStocks[p] ? CH_COLOR[pChar[p]] : new Color(80, 80, 80));
                g.fillOval(x + 218 + s * 30 - 0, y + 12, 20, 20);
            }
            g.setFont(F_SMALL);
            g.setColor(Color.WHITE);
            g.drawString(W_NAME[pWeapon[p]] + (pSyn[p] ? "  (SYNERGY)" : ""), x + 150, y + 56);
            if (pWeapon[p] != 0 && pMaxDur[p] > 0) {
                g.setColor(new Color(60, 60, 60));
                g.fillRect(x + 150, y + 66, 150, 10);
                g.setColor(pDur[p] <= 2 ? new Color(255, 80, 60) : new Color(120, 230, 120));
                g.fillRect(x + 150, y + 66, (int) (150.0 * pDur[p] / pMaxDur[p]), 10);
            }
        }
    }

    // ---- menus ----
    void drawMenuBackdrop(Graphics2D g) {
        drawBackground(g);
        g.setColor(new Color(0, 0, 20, 110));
        g.fillRect(0, 0, W, H);
        drawPlatformDecor(g);
    }

    void drawPlatformDecor(Graphics2D g) {
        g.translate(0, 160);
        drawPlatform(g);
        g.translate(0, -160);
    }

    void drawMainMenu(Graphics2D g) {
        drawMenuBackdrop(g);
        g.setFont(F_TITLE);
        int bob = (int) (Math.sin(tick * 0.05) * 6);
        g.setColor(new Color(0, 0, 0, 140));
        drawCentered(g, "BRAWELAN", W / 2 + 5, 195 + bob);
        g.setPaint(new GradientPaint(0, 120 + bob, new Color(255, 230, 90), 0, 200 + bob, new Color(255, 90, 60)));
        drawCentered(g, "BRAWELAN", W / 2, 190 + bob);
        g.setFont(F_MID);
        g.setColor(Color.WHITE);
        drawCentered(g, "2D PLATFORM FIGHTER  -  LOCAL 1v1", W / 2, 245);
        String[] lb = menuLabels();
        for (int i = 0; i < lb.length; i++) drawButton(g, lb[i], W / 2 - 150, menuY0() + i * 80, 300, 60, i == menuIdx);
        g.setFont(F_SMALL);
        g.setColor(new Color(255, 255, 255, 200));
        drawCentered(g, "P1: " + inputLabel(0) + "     P2: " + inputLabel(1), W / 2, H - 30);
    }

    void drawSelect(Graphics2D g) {
        drawMenuBackdrop(g);
        g.setFont(F_BIG);
        g.setColor(Color.WHITE);
        drawCentered(g, "CHOOSE YOUR FIGHTER", W / 2, 80);
        for (int i = 0; i < CH_NAME.length; i++) {
            int[] r = cardRect(i);
            g.setColor(new Color(15, 20, 40, 220));
            g.fillRoundRect(r[0], r[1], r[2], r[3], 20, 20);
            drawBody(g, i, r[0] + r[2] / 2.0, r[1] + r[3] - 52, 1, false, 0);
            g.setFont(F_MID);
            g.setColor(CH_COLOR[i]);
            drawCentered(g, CH_NAME[i], r[0] + r[2] / 2, r[1] + r[3] - 24);
            g.setFont(F_SMALL);
            g.setColor(Color.LIGHT_GRAY);
            drawCentered(g, CH_CLASS[i], r[0] + r[2] / 2, r[1] + r[3] - 6);
            for (int p = 0; p < 2; p++) {
                if (selChar[p] != i) continue;
                g.setColor(p == 0 ? new Color(60, 170, 255) : new Color(255, 140, 50));
                g.setStroke(new BasicStroke(5));
                g.drawRoundRect(r[0] + p * 5, r[1] + p * 5, r[2] - p * 10, r[3] - p * 10, 20, 20);
                g.setStroke(new BasicStroke(1));
                g.fillRoundRect(r[0] + 8 + p * 44, r[1] + 8, 40, 22, 8, 8);
                g.setFont(F_SMALL);
                g.setColor(Color.WHITE);
                drawCentered(g, "P" + (p + 1) + (ready[p] ? " OK" : ""), r[0] + 28 + p * 44, r[1] + 24);
            }
        }
        for (int p = 0; p < 2; p++) {
            int x = p == 0 ? 60 : W - 60 - 540, y = 560, c = selChar[p];
            g.setColor(new Color(0, 0, 0, 170));
            g.fillRoundRect(x, y, 540, 140, 18, 18);
            g.setFont(F_MID);
            g.setColor(p == 0 ? new Color(60, 170, 255) : new Color(255, 140, 50));
            g.drawString("P" + (p + 1) + " (" + inputLabel(p) + "): " + CH_NAME[c] + (ready[p] ? "  - READY!" : ""), x + 16, y + 30);
            g.setFont(F_SMALL);
            g.setColor(Color.WHITE);
            drawStat(g, "Speed", CH_SPEED[c] / 6.0, x + 16, y + 52);
            drawStat(g, "Jump", CH_JUMP[c] / 15.0, x + 16, y + 74);
            drawStat(g, "Weight", CH_WEIGHT[c] / 1.4, x + 16, y + 96);
            drawStat(g, "Punch", CH_PUNCH[c] / 1.5, x + 16, y + 118);
            g.setColor(new Color(255, 215, 0));
            g.drawString("Synergy weapon:", x + 300, y + 60);
            g.setFont(F_MID);
            g.drawString(W_NAME[CH_AFFINITY[c]], x + 300, y + 90);
            drawWeaponShape(g, CH_AFFINITY[c], x + 300, y + 112, 1, -0.2, 0.45);
        }
        g.setFont(F_SMALL);
        g.setColor(Color.WHITE);
        drawCentered(g, "P1: A/D/W/S + F     P2: arrows + /     Mouse: left click = P1, right click = P2     ESC: back", W / 2, 105);
    }

    void drawStat(Graphics2D g, String label, double frac, int x, int y) {
        g.setColor(Color.WHITE);
        g.drawString(label, x, y);
        g.setColor(new Color(60, 60, 60));
        g.fillRect(x + 70, y - 11, 160, 10);
        g.setColor(new Color(120, 230, 140));
        g.fillRect(x + 70, y - 11, (int) (160 * clampD(frac, 0, 1)), 10);
    }

    static final String[] SLIDER_NAMES = {"MAIN VOLUME", "SOUND EFFECTS VOLUME", "BGM VOLUME"};

    void drawSettings(Graphics2D g) {
        drawMenuBackdrop(g);
        g.setFont(F_BIG);
        g.setColor(Color.WHITE);
        drawCentered(g, "SETTINGS", W / 2, 120);
        for (int i = 0; i < 3; i++) {
            int y = 260 + i * 90;
            g.setFont(F_MID);
            g.setColor(i == settingsIdx ? new Color(255, 230, 90) : Color.WHITE);
            g.drawString(SLIDER_NAMES[i], 420, y - 22);
            g.setColor(new Color(30, 30, 50, 220));
            g.fillRoundRect(420, y - 8, 440, 16, 16, 16);
            g.setColor(new Color(90, 190, 255));
            g.fillRoundRect(420, y - 8, (int) (440 * vol[i]), 16, 16, 16);
            g.setColor(Color.WHITE);
            g.fillOval(420 + (int) (440 * vol[i]) - 13, y - 13, 26, 26);
            g.setFont(F_MID);
            g.drawString((int) Math.round(vol[i] * 100) + "%", 880, y + 8);
        }
        drawButton(g, "BACK", W / 2 - 120, 540, 240, 56, settingsIdx == 3);
    }

    void drawButton(Graphics2D g, String text, int x, int y, int w, int h, boolean sel) {
        g.setColor(sel ? new Color(255, 200, 60) : new Color(30, 40, 70, 230));
        g.fillRoundRect(x, y, w, h, 22, 22);
        g.setColor(sel ? new Color(255, 255, 255) : new Color(110, 140, 200));
        g.setStroke(new BasicStroke(3));
        g.drawRoundRect(x, y, w, h, 22, 22);
        g.setStroke(new BasicStroke(1));
        g.setFont(F_MID);
        g.setColor(sel ? new Color(40, 20, 0) : Color.WHITE);
        drawCentered(g, text, x + w / 2, y + h / 2 + 9);
    }

    void drawCentered(Graphics2D g, String s, int cx, int baseY) {
        g.drawString(s, cx - g.getFontMetrics().stringWidth(s) / 2, baseY);
    }

    BufferedImage sprite(String key) {
        if (spriteCache.containsKey(key)) return spriteCache.get(key);
        BufferedImage img = null;
        File f = new File("assets/" + key + ".png");
        if (f.exists()) {
            try { img = ImageIO.read(f); } catch (Exception ignored) { }
        }
        spriteCache.put(key, img);
        return img;
    }

    // ============================== 15. HELPERS ==============================
    static boolean overlap(double ax, double ay, double aw, double ah, double bx, double by, double bw, double bh) {
        return ax < bx + bw && ax + aw > bx && ay < by + bh && ay + ah > by;
    }

    static double clampD(double v, double lo, double hi) { return Math.max(lo, Math.min(hi, v)); }

    int rnd(int a, int b) { return a + rng.nextInt(b - a + 1); }

    // ============================== 16. KEYBOARD & MOUSE ==============================
    @Override
    public void keyPressed(KeyEvent e) {
        int k = e.getKeyCode();
        if (k < 0 || k >= keys.length) return;
        boolean repeat = keys[k];
        keys[k] = true;
        if (repeat && state == ST_PLAY) return;
        for (int p = 0; p < 2; p++) {
            if (ctrlOn[p]) continue; // keyboard is disabled for a player that uses a gamepad
            for (int a = 0; a < 5; a++) {
                if (k != KEYMAP[p][a]) continue;
                int[] map = {0, 1, 2, 3, 4};
                nav(p, map[a]);
            }
        }
        if (k == KeyEvent.VK_ENTER || k == KeyEvent.VK_SPACE) nav(-1, 4);
        if (k == KeyEvent.VK_ESCAPE) nav(-1, 5);
        if (k == KeyEvent.VK_M && state == ST_PAUSE) goMainMenu();
    }

    @Override public void keyReleased(KeyEvent e) {
        int k = e.getKeyCode();
        if (k >= 0 && k < keys.length) keys[k] = false;
    }

    @Override public void keyTyped(KeyEvent e) { }

    int mx(MouseEvent e) { return (int) ((e.getX() - offX) / scale); }
    int my(MouseEvent e) { return (int) ((e.getY() - offY) / scale); }

    @Override
    public void mousePressed(MouseEvent e) {
        int x = mx(e), y = my(e);
        if (state == ST_MAIN || state == ST_PAUSE || state == ST_OVER) {
            int i = menuIndexAt(x, y);
            if (i >= 0) { menuIdx = i; activateMenu(i); }
        } else if (state == ST_SETTINGS) {
            for (int i = 0; i < 3; i++) {
                int sy = 260 + i * 90;
                if (x >= 405 && x <= 875 && Math.abs(y - sy) < 26) { sliderDrag = i; settingsIdx = i; setSlider(x); }
            }
            if (x >= W / 2 - 120 && x <= W / 2 + 120 && y >= 540 && y <= 596) { playSfx("menu_select"); goMainMenu(); }
        } else if (state == ST_SELECT) {
            for (int i = 0; i < CH_NAME.length; i++) {
                int[] r = cardRect(i);
                if (x >= r[0] && x <= r[0] + r[2] && y >= r[1] && y <= r[1] + r[3]) {
                    int p = SwingUtilities.isRightMouseButton(e) ? 1 : 0;
                    selChar[p] = i;
                    ready[p] = !ready[p];
                    playSfx("menu_select");
                    if (ready[0] && ready[1]) startMatch();
                }
            }
        }
    }

    void setSlider(int x) {
        if (sliderDrag < 0) return;
        vol[sliderDrag] = clampD((x - 420) / 440.0, 0, 1);
        applyBgmVolume();
    }

    @Override public void mouseDragged(MouseEvent e) { if (sliderDrag >= 0) setSlider(mx(e)); }

    @Override
    public void mouseReleased(MouseEvent e) {
        if (sliderDrag == 1) playSfx("hit"); // preview the SFX volume
        sliderDrag = -1;
    }

    @Override
    public void mouseMoved(MouseEvent e) {
        if (state == ST_MAIN || state == ST_PAUSE || state == ST_OVER) {
            int i = menuIndexAt(mx(e), my(e));
            if (i >= 0 && i != menuIdx) { menuIdx = i; playSfx("menu_move"); }
        }
    }

    @Override public void mouseClicked(MouseEvent e) { }
    @Override public void mouseEntered(MouseEvent e) { }
    @Override public void mouseExited(MouseEvent e) { }
}
