import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.util.Random;

/**
 * ============================================================================
 *  BRAWELAN  -  a 2D platform fighter (inspired by Brawlhalla / Smash Bros)
 *  ONE class, ONE file. Java 8+ . Compile:  javac Brawelan.java
 *                                   Run:      java Brawelan
 * ============================================================================
 *
 *  CONTROLS
 *    Character select : P1 = A / D to browse, F to ready   | P2 = LEFT / RIGHT, / (slash) to ready
 *    Fight            : P1 = A D move, W jump (double jump), S fast-fall, F attack
 *                       P2 = LEFT RIGHT move, UP jump (double jump), DOWN fast-fall, / attack
 *    Game over        : ENTER returns to character select
 *
 *  HOW TO WIN
 *    Every hit raises the victim's damage %. The higher the %, the farther
 *    they fly. Knock the opponent outside the screen (blast zone) to take 1
 *    stock. Lose all 3 stocks and you are out.
 *
 *  PROGRAMMING STYLE (structured programming only)
 *    - Variables + arrays : every character / weapon / disaster is a row of
 *                           "parallel arrays" (same index = same thing).
 *    - Conditionals       : if / else if / switch
 *    - Loops              : for / while
 *    - Methods            : one small method per job (update, attack, hit...)
 *    The only "extra" technique is that the class extends JPanel and
 *    implements ActionListener + KeyListener. That is NOT object-oriented
 *    design, it is just how Java Swing delivers the game timer (ActionListener)
 *    and the keyboard events (KeyListener) to our methods. Everything else is
 *    plain structured code with no extra classes, no lambdas, no inheritance
 *    trees.
 *
 * ============================================================================
 *  HOW TO ADD A NEW CHARACTER  (example: "BOLT", a fast ninja)
 * ============================================================================
 *  A character is ONE COLUMN across the CH_* arrays below. Do these 4 steps:
 *   1. Add the name to CH_NAME, e.g. "BOLT".
 *   2. Add a line to CH_ROLE, e.g. "Ninja".
 *   3. Add one number to EACH of: CH_SPEED, CH_JUMP, CH_WEIGHT, CH_PUNCH,
 *      CH_PUNCH_CD, CH_FAV (favorite weapon id) and CH_COLOR.
 *        CH_SPEED     walking speed in pixels/frame (3.5 slow ... 5.5 fast)
 *        CH_JUMP      jump power              (11 low ... 14 high)
 *        CH_WEIGHT    knockback resistance    (0.8 light/floaty ... 1.6 heavy)
 *        CH_PUNCH     fist damage             (4 weak ... 8 strong)
 *        CH_PUNCH_CD  frames between punches  (14 fast ... 30 slow)
 *        CH_FAV       weapon id that gives the SYNERGY bonus (W_SWORD, ...)
 *   4. Change CH_COUNT to the new total. Done - the select screen, stats bars
 *      and the fight pick it up automatically. Keep every array the SAME length!
 *
 * ============================================================================
 *  HOW TO ADD A NEW WEAPON  (example: "Hammer", a slow heavy melee)
 * ============================================================================
 *  A weapon is ONE COLUMN across the W_* arrays.
 *   1. Add a constant id at "WEAPON IDS" (e.g. W_HAMMER=4) and raise W_COUNT.
 *   2. Add one value to each array: W_NAME, W_TYPE (0 = melee hit-box in
 *      front of you, 1 = projectile), W_DMG (damage), W_KB (knockback power),
 *      W_CD (cooldown frames), W_USES (how many attacks before it breaks),
 *      W_RANGE (melee reach in px, 0 for projectiles), W_PSPEED / W_PSIZE /
 *      W_PLIFE (projectile speed, size, lifetime in frames, 0 for melee),
 *      W_COLOR (color of the crate, weapon and projectile).
 *   3. (Optional) give it a look: add a  case W_HAMMER:  in drawWeapon().
 *   4. (Optional) make it a character's favorite by putting W_HAMMER in
 *      CH_FAV. Matching character + weapon = SYNERGY: +40% damage,
 *      +25% knockback, 25% faster attacks and +3 extra uses (see SYN_*).
 *   Crates drop random weapons using W_COUNT, so it appears in-game at once.
 *
 * ============================================================================
 *  HOW TO ADD A NEW RANDOM DISASTER  (example: "Sticky Mud")
 * ============================================================================
 *   1. Add an id constant (D_MUD=4) and raise D_COUNT.
 *   2. Add one entry to D_NAME, D_TIP (hint text) and D_DURATION (frames,
 *      60 frames = 1 second), plus one sky color pair to SKY_TOP and SKY_BOT
 *      (these two have D_COUNT+1 entries: index 0 is the calm sky, index
 *      disaster+1 is the disaster sky).
 *   3. Write its behavior in updateDisaster(): add a  case D_MUD:  that
 *      runs every frame while it is active (change velocities, spawn
 *      projectiles, hit players...). If it needs a one-time setup / cleanup
 *      (like gravity), do it in startDisaster() and endDisaster().
 *   4. (Optional) add visuals in drawFight() where the other disasters are
 *      drawn. Disasters start randomly every 10-20 seconds (disasterCd).
 * ============================================================================
 */
public class BrawelanPrototype extends JPanel implements ActionListener, KeyListener {

    // ------------------------------------------------------------ GENERAL
    static final int SCR_W = 1000, SCR_H = 640;
    static final int PLAT_X1 = 210, PLAT_X2 = 790, PLAT_Y = 440, PLAT_H = 26; // floating island top
    static final int PW = 34, PH = 54;                 // player width / height (px)
    static final double GRAVITY = 0.6, MAX_FALL = 15;
    static final int BLAST = 140;                      // distance outside the screen that counts as KO
    static final int STOCKS = 3;
    static final int ST_SELECT = 0, ST_FIGHT = 1, ST_OVER = 2;
    static final double SYN_DMG = 1.4, SYN_KB = 1.25, SYN_CD = 0.75; // synergy bonuses
    static final int SYN_EXTRA_USES = 3;

    // -------------------------------------------------------- WEAPON IDS
    static final int W_SWORD = 0, W_BOW = 1, W_STAFF = 2, W_MEGA = 3, W_COUNT = 4;

    // ---------------------------------------------------- WEAPON DATABASE
    static final String[] W_NAME   = {"Sword", "Bow", "Mage Staff", "Megaphone"};
    static final int[]    W_TYPE   = {0, 1, 1, 1};              // 0 melee, 1 projectile
    static final int[]    W_DMG    = {11, 9, 8, 3};
    static final double[] W_KB     = {8.5, 7.0, 9.5, 17.0};     // megaphone = huge knockback, low damage
    static final int[]    W_CD     = {22, 26, 34, 42};
    static final int[]    W_USES   = {10, 8, 6, 5};
    static final int[]    W_RANGE  = {78, 0, 0, 0};
    static final double[] W_PSPEED = {0, 14, 8, 7};
    static final int[]    W_PSIZE  = {0, 12, 24, 48};
    static final int[]    W_PLIFE  = {0, 60, 80, 18};           // megaphone wave is short ranged
    static final Color[]  W_COLOR  = {new Color(200, 200, 225), new Color(170, 115, 60),
                                      new Color(255, 120, 30), new Color(70, 190, 255)};

    // ------------------------------------------------ CHARACTER DATABASE
    static final int CH_COUNT = 4;
    static final String[] CH_NAME  = {"RAKAI", "LYRA", "ZEPHYR", "GONG"};
    static final String[] CH_ROLE  = {"Iron Knight", "Swift Archer", "Storm Mage", "Hype-Man"};
    static final double[] CH_SPEED = {4.0, 5.2, 4.4, 3.6};
    static final double[] CH_JUMP  = {12.0, 13.0, 12.5, 11.5};
    static final double[] CH_WEIGHT = {1.3, 0.9, 0.8, 1.6};
    static final int[]    CH_PUNCH = {6, 4, 4, 7};
    static final int[]    CH_PUNCH_CD = {24, 16, 20, 28};
    static final int[]    CH_FAV   = {W_SWORD, W_BOW, W_STAFF, W_MEGA};
    static final Color[]  CH_COLOR = {new Color(205, 60, 60), new Color(60, 175, 95),
                                      new Color(150, 90, 225), new Color(240, 170, 30)};

    // ------------------------------------------------ DISASTER DATABASE
    static final int D_NONE = -1, D_THUNDER = 0, D_HURRICANE = 1, D_LOWGRAV = 2, D_METEOR = 3, D_COUNT = 4;
    static final String[] D_NAME = {"THUNDERSTORM", "HURRICANE", "LOW GRAVITY", "METEOR SHOWER"};
    static final String[] D_TIP  = {"Lightning strikes where you stand!", "Wind pushes everyone sideways!",
                                    "Float like a feather!", "Rocks are falling from the sky!"};
    static final int[] D_DURATION = {190, 420, 480, 300};
    // index 0 = calm sky, index (disaster id + 1) = sky during that disaster
    static final Color[] SKY_TOP = {new Color(80, 170, 245), new Color(35, 38, 60), new Color(95, 110, 105),
                                    new Color(70, 40, 120), new Color(90, 35, 30)};
    static final Color[] SKY_BOT = {new Color(215, 238, 255), new Color(85, 90, 120), new Color(170, 185, 175),
                                    new Color(200, 140, 230), new Color(240, 140, 70)};

    // ------------------------------------------------------ INPUT TABLES
    // index 0 = Player 1, index 1 = Player 2
    static final int[] K_LEFT  = {KeyEvent.VK_A, KeyEvent.VK_LEFT};
    static final int[] K_RIGHT = {KeyEvent.VK_D, KeyEvent.VK_RIGHT};
    static final int[] K_JUMP  = {KeyEvent.VK_W, KeyEvent.VK_UP};
    static final int[] K_DOWN  = {KeyEvent.VK_S, KeyEvent.VK_DOWN};
    static final int[] K_ATK   = {KeyEvent.VK_F, KeyEvent.VK_SLASH};
    boolean[] keys = new boolean[512];

    // --------------------------------------------------------- GAME STATE
    Random rand = new Random();
    int state = ST_SELECT, frame = 0, countdown = 0, winner = -1, shake = 0, flash = 0;
    int[] cursor = {0, 1};
    boolean[] ready = {false, false};

    // per-player arrays (index = player number)
    double[] px = new double[2], py = new double[2], vx = new double[2], vy = new double[2];
    double[] dmg = new double[2];
    int[] face = new int[2], jumps = new int[2], ch = new int[2], wpn = new int[2], uses = new int[2];
    int[] cd = new int[2], swing = new int[2], swingW = new int[2], stun = new int[2];
    int[] stocks = new int[2], respawn = new int[2], invul = new int[2], hitFlash = new int[2];
    boolean[] onGround = new boolean[2], alive = new boolean[2];

    // projectiles (pool of slots)
    static final int MAXP = 40;
    boolean[] prAct = new boolean[MAXP];
    double[] prX = new double[MAXP], prY = new double[MAXP], prVX = new double[MAXP], prVY = new double[MAXP];
    double[] prGrav = new double[MAXP], prKB = new double[MAXP];
    int[] prOwner = new int[MAXP], prLife = new int[MAXP], prDmg = new int[MAXP], prSize = new int[MAXP];
    int[] prType = new int[MAXP];            // weapon id, or -1 for meteors
    Color[] prCol = new Color[MAXP];

    // weapon crates falling from the sky
    static final int MAXC = 3, CRATE = 28;
    boolean[] crAct = new boolean[MAXC];
    double[] crX = new double[MAXC], crY = new double[MAXC], crVY = new double[MAXC];
    int[] crW = new int[MAXC], crLife = new int[MAXC];
    int crateCd = 200;

    // disaster state
    int disaster = D_NONE, disTimer = 0, disasterCd = 700;
    double gravScale = 1.0, wind = 0;
    int windDir = 1, boltFrames = 0;
    double thunderX = 0;
    boolean thunderArmed = false;

    // message shown in the middle top
    String ticker = "";
    int tickerTimer = 0;

    // =================================================================
    //  PROGRAM START
    // =================================================================
    public static void main(String[] args) {
        JFrame f = new JFrame("Brawelan");
        BrawelanPrototype game = new BrawelanPrototype();
        f.add(game);
        f.pack();
        f.setResizable(false);
        f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        f.setLocationRelativeTo(null);
        f.setVisible(true);
        game.requestFocusInWindow();
    }

    public BrawelanPrototype() {
        setPreferredSize(new Dimension(SCR_W, SCR_H));
        setFocusable(true);
        addKeyListener(this);
        new Timer(16, this).start();      // ~60 updates per second
    }

    // =================================================================
    //  MATCH SETUP
    // =================================================================
    void startMatch() {
        int i;
        state = ST_FIGHT;
        countdown = 180;
        winner = -1;
        for (i = 0; i < 2; i++) {
            ch[i] = cursor[i];
            stocks[i] = STOCKS;
            spawnPlayer(i, true);
        }
        for (i = 0; i < MAXP; i++) prAct[i] = false;
        for (i = 0; i < MAXC; i++) crAct[i] = false;
        disaster = D_NONE;
        gravScale = 1.0;
        wind = 0;
        thunderArmed = false;
        disasterCd = 600 + rand.nextInt(300);
        crateCd = 220;                    // fists only at the beginning!
        announce("Get ready!", 120);
    }

    void spawnPlayer(int i, boolean atStart) {
        if (atStart) {
            px[i] = (i == 0) ? 400 : 600;
            py[i] = PLAT_Y;
            face[i] = (i == 0) ? 1 : -1;
            invul[i] = 0;
        } else {
            px[i] = SCR_W / 2.0 + ((i == 0) ? -50 : 50);
            py[i] = 60;
            invul[i] = 150;               // short protection after respawn
        }
        vx[i] = 0; vy[i] = 0; dmg[i] = 0;
        wpn[i] = -1; uses[i] = 0; jumps[i] = 2;
        cd[i] = 0; swing[i] = 0; stun[i] = 0; hitFlash[i] = 0;
        alive[i] = true; onGround[i] = false;
    }

    void announce(String text, int frames) {
        ticker = text;
        tickerTimer = frames;
    }

    // =================================================================
    //  MAIN LOOP  (called ~60 times per second by the Swing timer)
    // =================================================================
    public void actionPerformed(ActionEvent e) {
        update();
        repaint();
        Toolkit.getDefaultToolkit().sync();
    }

    void update() {
        int i;
        frame++;
        if (tickerTimer > 0) tickerTimer--;
        if (shake > 0) shake--;
        if (flash > 0) flash--;
        if (boltFrames > 0) boltFrames--;
        if (state != ST_FIGHT) return;

        if (countdown > 0) {              // 3..2..1 before the fight
            countdown--;
            if (countdown == 0) announce("FIGHT!", 70);
            return;
        }
        updateCrateSpawner();
        updateDisaster();
        for (i = 0; i < 2; i++) updatePlayer(i);
        updateCrates();
        updateProjectiles();
        for (i = 0; i < 2; i++) {         // somebody lost the last stock?
            if (stocks[i] <= 0 && !alive[i]) {
                winner = 1 - i;
                state = ST_OVER;
            }
        }
    }

    // =================================================================
    //  PLAYER LOGIC
    // =================================================================
    void updatePlayer(int i) {
        if (!alive[i]) {                  // waiting to respawn
            respawn[i]--;
            if (respawn[i] <= 0 && stocks[i] > 0) spawnPlayer(i, false);
            return;
        }
        if (cd[i] > 0) cd[i]--;
        if (swing[i] > 0) swing[i]--;
        if (invul[i] > 0) invul[i]--;
        if (hitFlash[i] > 0) hitFlash[i]--;

        boolean canControl = (stun[i] <= 0);
        if (stun[i] > 0) stun[i]--;

        int dir = 0;
        if (keys[K_LEFT[i]]) dir--;
        if (keys[K_RIGHT[i]]) dir++;

        if (canControl) {
            if (dir != 0) {
                face[i] = dir;
                vx[i] = approach(vx[i], dir * CH_SPEED[ch[i]], onGround[i] ? 1.0 : 0.6);
            } else {
                vx[i] *= onGround[i] ? 0.8 : 0.95;
            }
            if (keys[K_DOWN[i]] && !onGround[i]) vy[i] += 0.5;       // fast fall
            if (keys[K_ATK[i]] && cd[i] <= 0) attack(i);
        } else {
            vx[i] *= 0.94;                // flying after being hit
        }

        vy[i] += GRAVITY * gravScale;
        if (vy[i] > MAX_FALL) vy[i] = MAX_FALL;
        vx[i] += wind / CH_WEIGHT[ch[i]]; // hurricane pushes light characters more

        px[i] += vx[i];
        double prevY = py[i];
        py[i] += vy[i];

        // land on the floating platform (solid from above only)
        onGround[i] = false;
        if (vy[i] >= 0 && prevY <= PLAT_Y + 1 && py[i] >= PLAT_Y
                && px[i] + PW / 2.0 > PLAT_X1 && px[i] - PW / 2.0 < PLAT_X2) {
            py[i] = PLAT_Y;
            vy[i] = 0;
            onGround[i] = true;
            jumps[i] = 2;
        }

        // blast zone = knocked out
        if (px[i] < -BLAST || px[i] > SCR_W + BLAST || py[i] > SCR_H + BLAST || py[i] < -BLAST - 120) {
            knockOut(i);
        }
    }

    void doJump(int i) {
        if (!alive[i] || stun[i] > 0 || jumps[i] <= 0) return;
        vy[i] = -CH_JUMP[ch[i]] * (jumps[i] == 1 ? 0.9 : 1.0);     // air jump is a bit weaker
        jumps[i]--;
        onGround[i] = false;
    }

    void knockOut(int i) {
        alive[i] = false;
        stocks[i]--;
        respawn[i] = 90;
        wpn[i] = -1;
        shake = 14;
        flash = 6;
        announce("P" + (i + 1) + " (" + CH_NAME[ch[i]] + ") was thrown out!", 100);
    }

    // ---------------------------------------------------------- ATTACK
    void attack(int i) {
        int o = 1 - i;
        int w = wpn[i];
        int dmgV, cdV, reach = 44, type = 0;
        double kbV;

        if (w < 0) {                                    // bare fists
            dmgV = CH_PUNCH[ch[i]];
            kbV = 5.5;
            cdV = CH_PUNCH_CD[ch[i]];
        } else {                                        // weapon
            type = W_TYPE[w];
            dmgV = W_DMG[w];
            kbV = W_KB[w];
            cdV = W_CD[w];
            reach = W_RANGE[w];
            if (CH_FAV[ch[i]] == w) {                   // SYNERGY bonus
                dmgV = (int) Math.round(dmgV * SYN_DMG);
                kbV *= SYN_KB;
                cdV = (int) (cdV * SYN_CD);
            }
            uses[i]--;
        }
        cd[i] = cdV;
        swing[i] = 12;
        swingW[i] = w;

        if (type == 0) {                                // melee: hit-box in front of the player
            double hx = (face[i] > 0) ? px[i] + PW / 2.0 : px[i] - PW / 2.0 - reach;
            if (alive[o] && invul[o] <= 0
                    && rectOverlap(hx, py[i] - PH - 6, reach, PH + 12, px[o] - PW / 2.0, py[o] - PH, PW, PH)) {
                hit(o, face[i], dmgV, kbV);
            }
        } else {                                        // projectile
            spawnProjectile(i, px[i] + face[i] * (PW / 2.0 + 8), py[i] - PH * 0.55,
                    face[i] * W_PSPEED[w], 0, 0, dmgV, kbV, W_PSIZE[w], W_PLIFE[w], W_COLOR[w], w);
        }
        if (w >= 0 && uses[i] <= 0) {
            wpn[i] = -1;
            announce("P" + (i + 1) + "'s " + W_NAME[w] + " broke!", 70);
        }
    }

    // damage + knockback. dirX = +1 pushes right, -1 pushes left.
    void hit(int t, int dirX, int dmgV, double kbV) {
        dmg[t] += dmgV;
        // the higher the damage %, the farther the victim flies; heavy characters resist
        double force = kbV * (1.0 + dmg[t] / 50.0) / CH_WEIGHT[ch[t]];
        if (force > 40) force = 40;
        vx[t] = dirX * force;
        vy[t] = -force * 0.55;
        stun[t] = (int) Math.min(8 + force, 40);
        onGround[t] = false;
        hitFlash[t] = 8;
        shake = Math.max(shake, (int) Math.min(12, 3 + force / 3));
    }

    // =================================================================
    //  PROJECTILES
    // =================================================================
    void spawnProjectile(int owner, double x, double y, double vxx, double vyy, double grav,
                         int dmgV, double kbV, int size, int life, Color col, int type) {
        int k = 0;
        while (k < MAXP && prAct[k]) k++;               // find a free slot
        if (k >= MAXP) return;
        prAct[k] = true;
        prOwner[k] = owner; prX[k] = x; prY[k] = y; prVX[k] = vxx; prVY[k] = vyy; prGrav[k] = grav;
        prDmg[k] = dmgV; prKB[k] = kbV; prSize[k] = size; prLife[k] = life; prCol[k] = col; prType[k] = type;
    }

    void updateProjectiles() {
        int k, t;
        for (k = 0; k < MAXP; k++) {
            if (!prAct[k]) continue;
            prVY[k] += prGrav[k];
            prX[k] += prVX[k];
            prY[k] += prVY[k];
            prLife[k]--;
            boolean dead = prLife[k] <= 0 || prX[k] < -100 || prX[k] > SCR_W + 100 || prY[k] > SCR_H + 100;
            double s = prSize[k];
            for (t = 0; t < 2 && !dead; t++) {
                if (t != prOwner[k] && alive[t] && invul[t] <= 0
                        && rectOverlap(prX[k] - s / 2, prY[k] - s / 2, s, s, px[t] - PW / 2.0, py[t] - PH, PW, PH)) {
                    int dirX;
                    if (prOwner[k] < 0) dirX = (px[t] >= prX[k]) ? 1 : -1;   // meteor: push away from rock
                    else dirX = (prVX[k] >= 0) ? 1 : -1;
                    hit(t, dirX, prDmg[k], prKB[k]);
                    dead = true;
                }
            }
            // meteors crash on the platform
            if (!dead && prGrav[k] > 0 && prVY[k] > 0 && prY[k] >= PLAT_Y - s / 2
                    && prX[k] > PLAT_X1 && prX[k] < PLAT_X2) {
                dead = true;
            }
            if (dead) prAct[k] = false;
        }
    }

    // =================================================================
    //  WEAPON CRATES
    // =================================================================
    void updateCrateSpawner() {
        crateCd--;
        if (crateCd > 0) return;
        crateCd = 240 + rand.nextInt(300);              // every 4 - 9 seconds
        int k = 0;
        while (k < MAXC && crAct[k]) k++;
        if (k >= MAXC) return;
        crAct[k] = true;
        crX[k] = PLAT_X1 + 40 + rand.nextInt(PLAT_X2 - PLAT_X1 - 80);
        crY[k] = -30;
        crVY[k] = 0;
        crW[k] = rand.nextInt(W_COUNT);                 // random weapon
        crLife[k] = 900;
        announce("A weapon crate is falling!", 80);
    }

    void updateCrates() {
        int k, i;
        double rest = PLAT_Y - CRATE / 2.0;
        for (k = 0; k < MAXC; k++) {
            if (!crAct[k]) continue;
            crLife[k]--;
            if (crLife[k] <= 0) { crAct[k] = false; continue; }
            if (crY[k] < rest) {
                crVY[k] = Math.min(crVY[k] + 0.2, 5);
                crY[k] += crVY[k];
                if (crY[k] > rest) { crY[k] = rest; crVY[k] = 0; }
            }
            for (i = 0; i < 2; i++) {
                if (alive[i] && rectOverlap(crX[k] - CRATE / 2.0, crY[k] - CRATE / 2.0, CRATE, CRATE,
                        px[i] - PW / 2.0, py[i] - PH, PW, PH)) {
                    equip(i, crW[k]);
                    crAct[k] = false;
                    break;
                }
            }
        }
    }

    void equip(int i, int w) {
        wpn[i] = w;
        uses[i] = W_USES[w];
        String msg = "P" + (i + 1) + " picked up " + W_NAME[w];
        if (CH_FAV[ch[i]] == w) {                       // character <-> weapon relation
            uses[i] += SYN_EXTRA_USES;
            msg += "  -  SYNERGY! (bonus stats)";
        }
        announce(msg, 110);
    }

    // =================================================================
    //  RANDOM DISASTERS
    // =================================================================
    void updateDisaster() {
        if (disaster == D_NONE) {
            disasterCd--;
            if (disasterCd <= 0) startDisaster(rand.nextInt(D_COUNT));
            return;
        }
        disTimer--;
        int i;
        switch (disaster) {
            case D_THUNDER:
                if (disTimer % 60 == 0) {               // choose a victim, show warning column
                    int t = rand.nextInt(2);
                    if (!alive[t]) t = 1 - t;
                    thunderX = alive[t] ? px[t] : SCR_W / 2.0;
                    thunderArmed = true;
                } else if (disTimer % 60 == 30 && thunderArmed) {   // half a second later: BOOM
                    for (i = 0; i < 2; i++) {
                        if (alive[i] && invul[i] <= 0 && Math.abs(px[i] - thunderX) < 48) {
                            hit(i, (px[i] >= thunderX) ? 1 : -1, 14, 13);
                        }
                    }
                    thunderArmed = false;
                    boltFrames = 10;
                    flash = 8;
                    shake = 10;
                }
                break;
            case D_HURRICANE:
                // the wind itself is applied in updatePlayer() through the 'wind' variable
                break;
            case D_LOWGRAV:
                // gravScale was lowered in startDisaster()
                break;
            case D_METEOR:
                if (disTimer % 18 == 0) {
                    spawnProjectile(-1, 80 + rand.nextInt(SCR_W - 160), -30, rand.nextInt(5) - 2, 4,
                            0.12, 10, 9, 22, 400, new Color(255, 110, 30), -1);
                }
                break;
            default:
                break;
        }
        if (disTimer <= 0) endDisaster();
    }

    void startDisaster(int id) {
        disaster = id;
        disTimer = D_DURATION[id];
        thunderArmed = false;
        if (id == D_HURRICANE) {
            windDir = rand.nextBoolean() ? 1 : -1;
            wind = 0.15 * windDir;
        } else if (id == D_LOWGRAV) {
            gravScale = 0.4;
        }
        announce(D_NAME[id] + "!  " + D_TIP[id], 150);
        shake = 8;
    }

    void endDisaster() {
        disaster = D_NONE;
        gravScale = 1.0;
        wind = 0;
        thunderArmed = false;
        disasterCd = 600 + rand.nextInt(600);           // next one in 10 - 20 seconds
    }

    // =================================================================
    //  SMALL HELPERS
    // =================================================================
    static boolean rectOverlap(double ax, double ay, double aw, double ah,
                               double bx, double by, double bw, double bh) {
        return ax < bx + bw && ax + aw > bx && ay < by + bh && ay + ah > by;
    }

    static double approach(double cur, double target, double step) {
        if (cur < target) return Math.min(cur + step, target);
        return Math.max(cur - step, target);
    }

    // =================================================================
    //  KEYBOARD
    // =================================================================
    public void keyPressed(KeyEvent e) {
        int c = e.getKeyCode();
        if (c < 0 || c >= keys.length || keys[c]) return;   // ignore key auto-repeat
        keys[c] = true;
        int i;
        for (i = 0; i < 2; i++) {
            if (state == ST_SELECT) {
                if (c == K_LEFT[i] && !ready[i]) cursor[i] = (cursor[i] + CH_COUNT - 1) % CH_COUNT;
                else if (c == K_RIGHT[i] && !ready[i]) cursor[i] = (cursor[i] + 1) % CH_COUNT;
                else if (c == K_ATK[i]) ready[i] = !ready[i];
            } else if (state == ST_FIGHT && countdown <= 0 && c == K_JUMP[i]) {
                doJump(i);
            }
        }
        if (state == ST_SELECT && ready[0] && ready[1]) startMatch();
        if (state == ST_OVER && c == KeyEvent.VK_ENTER) {
            state = ST_SELECT;
            ready[0] = false;
            ready[1] = false;
        }
    }

    public void keyReleased(KeyEvent e) {
        int c = e.getKeyCode();
        if (c >= 0 && c < keys.length) keys[c] = false;
    }

    public void keyTyped(KeyEvent e) { }

    // =================================================================
    //  DRAWING
    // =================================================================
    protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        Graphics2D g = (Graphics2D) g0;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        if (state == ST_SELECT) drawSelect(g);
        else drawFight(g);
    }

    void centerText(Graphics2D g, String s, int cx, int y) {
        int w = g.getFontMetrics().stringWidth(s);
        g.drawString(s, cx - w / 2, y);
    }

    void drawBar(Graphics2D g, int x, int y, String label, double frac, Color c) {
        g.setFont(new Font("SansSerif", Font.BOLD, 13));
        g.setColor(Color.WHITE);
        g.drawString(label, x, y + 11);
        g.setColor(new Color(0, 0, 0, 120));
        g.fillRoundRect(x + 80, y, 200, 13, 8, 8);
        g.setColor(c);
        g.fillRoundRect(x + 80, y, (int) (200 * Math.max(0.05, Math.min(1.0, frac))), 13, 8, 8);
    }

    // ------------------------------------------------ character select
    void drawSelect(Graphics2D g) {
        int p, c;
        g.setPaint(new GradientPaint(0, 0, SKY_TOP[4], 0, SCR_H, SKY_TOP[1]));
        g.fillRect(0, 0, SCR_W, SCR_H);
        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif", Font.BOLD, 64));
        centerText(g, "BRAWELAN", SCR_W / 2, 85);
        g.setFont(new Font("SansSerif", Font.PLAIN, 18));
        centerText(g, "Throw your rival off the floating arena!   Both players must press READY.", SCR_W / 2, 118);

        for (p = 0; p < 2; p++) {
            int x0 = 50 + p * 480, y0 = 150, w = 420;
            int sel = cursor[p];
            g.setColor(new Color(0, 0, 0, 110));
            g.fillRoundRect(x0, y0, w, 440, 28, 28);
            g.setColor(ready[p] ? new Color(90, 230, 120) : Color.WHITE);
            g.setStroke(new BasicStroke(3));
            g.drawRoundRect(x0, y0, w, 440, 28, 28);
            g.setStroke(new BasicStroke(1));

            g.setFont(new Font("SansSerif", Font.BOLD, 26));
            g.setColor(Color.WHITE);
            g.drawString("PLAYER " + (p + 1), x0 + 20, y0 + 38);

            for (c = 0; c < CH_COUNT; c++) {            // portrait row
                int bx = x0 + 20 + c * 98, by = y0 + 55;
                g.setColor(CH_COLOR[c]);
                g.fillRoundRect(bx, by, 88, 88, 18, 18);
                g.setColor(Color.WHITE);
                g.setFont(new Font("SansSerif", Font.BOLD, 30));
                centerText(g, CH_NAME[c].substring(0, 1), bx + 44, by + 57);
                if (c == sel) {
                    g.setStroke(new BasicStroke(4));
                    g.setColor(Color.YELLOW);
                    g.drawRoundRect(bx - 3, by - 3, 94, 94, 20, 20);
                    g.setStroke(new BasicStroke(1));
                }
            }
            g.setColor(CH_COLOR[sel]);
            g.setFont(new Font("SansSerif", Font.BOLD, 34));
            g.drawString(CH_NAME[sel], x0 + 20, y0 + 195);
            g.setColor(Color.WHITE);
            g.setFont(new Font("SansSerif", Font.ITALIC, 18));
            g.drawString(CH_ROLE[sel], x0 + 20, y0 + 220);

            drawBar(g, x0 + 20, y0 + 245, "Speed", CH_SPEED[sel] / 5.5, new Color(80, 200, 255));
            drawBar(g, x0 + 20, y0 + 270, "Jump", CH_JUMP[sel] / 14.0, new Color(120, 230, 120));
            drawBar(g, x0 + 20, y0 + 295, "Weight", CH_WEIGHT[sel] / 1.7, new Color(200, 160, 90));
            drawBar(g, x0 + 20, y0 + 320, "Punch", CH_PUNCH[sel] / 8.0, new Color(255, 100, 100));
            drawBar(g, x0 + 20, y0 + 345, "Atk speed", 1.0 - (CH_PUNCH_CD[sel] - 12) / 22.0, new Color(255, 210, 70));

            g.setFont(new Font("SansSerif", Font.BOLD, 16));
            g.setColor(W_COLOR[CH_FAV[sel]]);
            g.drawString("Weapon bond: " + W_NAME[CH_FAV[sel]] + " (extra stats!)", x0 + 20, y0 + 385);

            g.setFont(new Font("SansSerif", Font.BOLD, 20));
            g.setColor(ready[p] ? new Color(90, 230, 120) : Color.LIGHT_GRAY);
            g.drawString(ready[p] ? "READY!" : (p == 0 ? "A / D to choose, F to ready" : "<- / -> to choose, / to ready"),
                    x0 + 20, y0 + 420);
        }
    }

    // ------------------------------------------------------------ fight
    void drawFight(Graphics2D g) {
        int i, k, n;
        int sx = 0, sy = 0;
        if (shake > 0) {
            sx = rand.nextInt(shake * 2 + 1) - shake;
            sy = rand.nextInt(shake * 2 + 1) - shake;
        }
        // sky (color changes with the current disaster)
        g.setPaint(new GradientPaint(0, 0, SKY_TOP[disaster + 1], 0, SCR_H, SKY_BOT[disaster + 1]));
        g.fillRect(0, 0, SCR_W, SCR_H);
        g.translate(sx, sy);

        // clouds
        g.setColor(new Color(255, 255, 255, disaster == D_THUNDER ? 70 : 150));
        for (k = 0; k < 6; k++) {
            int cx = (int) ((k * 220 + frame * (0.2 + 0.12 * k)) % (SCR_W + 300)) - 150;
            int cy = 60 + (k * 83) % 220;
            g.fillOval(cx, cy, 130, 40);
            g.fillOval(cx + 30, cy - 18, 80, 44);
        }
        // hurricane streaks
        if (disaster == D_HURRICANE) {
            g.setColor(new Color(255, 255, 255, 110));
            g.setStroke(new BasicStroke(2));
            for (n = 0; n < 45; n++) {
                int x = (int) ((((n * 211L + (long) windDir * frame * (14 + n % 6)) % (SCR_W + 80)) + (SCR_W + 80)) % (SCR_W + 80)) - 40;
                int y = (n * 97) % SCR_H;
                g.drawLine(x, y, x + windDir * 38, y);
            }
            g.setStroke(new BasicStroke(1));
        }
        // floating island
        g.setColor(new Color(110, 75, 45));
        int[] ix = {PLAT_X1 + 20, PLAT_X2 - 20, SCR_W / 2 + 90, SCR_W / 2, SCR_W / 2 - 80};
        int[] iy = {PLAT_Y + PLAT_H, PLAT_Y + PLAT_H, PLAT_Y + 120, PLAT_Y + 165, PLAT_Y + 110};
        g.fillPolygon(ix, iy, 5);
        g.setColor(new Color(130, 90, 55));
        g.fillRect(PLAT_X1, PLAT_Y, PLAT_X2 - PLAT_X1, PLAT_H);
        g.setColor(new Color(80, 190, 80));
        g.fillRect(PLAT_X1, PLAT_Y, PLAT_X2 - PLAT_X1, 9);

        // crates
        for (k = 0; k < MAXC; k++) {
            if (!crAct[k]) continue;
            int cx = (int) crX[k] - CRATE / 2, cy = (int) crY[k] - CRATE / 2;
            g.setColor(W_COLOR[crW[k]]);
            g.fillRoundRect(cx, cy, CRATE, CRATE, 6, 6);
            g.setColor(Color.BLACK);
            g.drawRoundRect(cx, cy, CRATE, CRATE, 6, 6);
            g.setFont(new Font("SansSerif", Font.BOLD, 16));
            g.drawString("?", cx + 9, cy + 20);
        }
        // projectiles
        for (k = 0; k < MAXP; k++) {
            if (prAct[k]) drawProjectile(g, k);
        }
        // thunder warning + bolt
        if (thunderArmed) {
            int a = 50 + (frame % 10) * 8;
            g.setColor(new Color(255, 240, 80, a));
            g.fillRect((int) thunderX - 48, 0, 96, PLAT_Y + PLAT_H);
        }
        if (boltFrames > 0) {
            g.setColor(Color.WHITE);
            g.setStroke(new BasicStroke(7));
            int bx = (int) thunderX, by = 0;
            while (by < PLAT_Y) {
                int nx = bx + rand.nextInt(41) - 20;
                g.drawLine(bx, by, nx, by + 45);
                bx = nx;
                by += 45;
            }
            g.setStroke(new BasicStroke(1));
        }
        // players
        for (i = 0; i < 2; i++) drawPlayer(g, i);
        g.translate(-sx, -sy);

        if (flash > 0) {
            g.setColor(new Color(255, 255, 255, Math.min(200, flash * 22)));
            g.fillRect(0, 0, SCR_W, SCR_H);
        }
        drawHud(g);
    }

    void drawProjectile(Graphics2D g, int k) {
        int s = prSize[k];
        int x = (int) prX[k], y = (int) prY[k];
        int dir = (prVX[k] >= 0) ? 1 : -1;
        if (prType[k] == W_MEGA) {                      // sound waves
            g.setColor(prCol[k]);
            g.setStroke(new BasicStroke(4));
            g.drawArc(x - s / 2, y - s / 2, s, s, dir > 0 ? -55 : 125, 110);
            g.drawArc(x - s / 3, y - s / 3, s * 2 / 3, s * 2 / 3, dir > 0 ? -55 : 125, 110);
            g.setStroke(new BasicStroke(1));
        } else if (prType[k] == W_BOW) {                // arrow
            g.setColor(prCol[k]);
            g.setStroke(new BasicStroke(3));
            g.drawLine(x - dir * 14, y, x + dir * 12, y);
            g.setStroke(new BasicStroke(1));
            g.setColor(Color.LIGHT_GRAY);
            g.fillPolygon(new int[]{x + dir * 18, x + dir * 8, x + dir * 8}, new int[]{y, y - 5, y + 5}, 3);
        } else {                                        // fireball / meteor
            g.setColor(new Color(255, 200, 60, 140));
            g.fillOval(x - s / 2 - 4, y - s / 2 - 4, s + 8, s + 8);
            g.setColor(prCol[k]);
            g.fillOval(x - s / 2, y - s / 2, s, s);
            g.setColor(Color.YELLOW);
            g.fillOval(x - s / 4, y - s / 4, s / 2, s / 2);
        }
    }

    void drawWeapon(Graphics2D g, int w, int x, int y, int dir, int swingLeft) {
        g.setColor(W_COLOR[w]);
        switch (w) {
            case W_SWORD:
                int lift = (swingLeft > 0) ? 30 * (12 - swingLeft) / 12 : 0;
                g.setStroke(new BasicStroke(5));
                g.drawLine(x, y, x + dir * 42, y - 22 + lift);
                g.setColor(new Color(120, 80, 40));
                g.drawLine(x - dir * 2, y + 2, x + dir * 6, y - 3);
                g.setStroke(new BasicStroke(1));
                break;
            case W_BOW:
                g.setStroke(new BasicStroke(3));
                g.drawArc(x + dir * 4 - 9, y - 24, 18, 48, dir > 0 ? -90 : 90, 180);
                g.setStroke(new BasicStroke(1));
                g.setColor(Color.WHITE);
                g.drawLine(x + dir * 4, y - 24, x + dir * 4, y + 24);
                break;
            case W_STAFF:
                g.setStroke(new BasicStroke(4));
                g.drawLine(x, y + 24, x + dir * 8, y - 30);
                g.setStroke(new BasicStroke(1));
                g.setColor(new Color(255, 200, 60));
                g.fillOval(x + dir * 8 - 8, y - 40, 16, 16);
                break;
            case W_MEGA:
                g.fillPolygon(new int[]{x, x, x + dir * 28, x + dir * 28},
                              new int[]{y - 6, y + 6, y + 16, y - 16}, 4);
                g.setColor(Color.DARK_GRAY);
                g.fillRect(x - dir * 6 - (dir > 0 ? 0 : 6), y - 4, 6, 8);
                break;
            default:
                break;
        }
    }

    void drawPlayer(Graphics2D g, int i) {
        if (!alive[i]) return;
        if (invul[i] > 0 && (frame / 4) % 2 == 0) return;      // blink while protected
        int x = (int) (px[i] - PW / 2.0), y = (int) (py[i] - PH);
        Color c = (hitFlash[i] > 0) ? Color.WHITE : CH_COLOR[ch[i]];
        int hx = (int) px[i] + face[i] * (PW / 2), hy = (int) (py[i] - PH * 0.5);

        // slash effect for the sword
        if (swing[i] > 0 && swingW[i] == W_SWORD) {
            g.setColor(new Color(255, 255, 255, 100));
            g.fillArc(hx - 78, hy - 78, 156, 156, face[i] > 0 ? -45 : 135, 90);
        }
        g.setColor(c);
        g.fillRoundRect(x, y, PW, PH, 16, 16);
        g.setColor(Color.BLACK);
        g.drawRoundRect(x, y, PW, PH, 16, 16);
        int ex = (face[i] > 0) ? x + PW - 15 : x + 5;           // eye
        g.setColor(Color.WHITE);
        g.fillOval(ex, y + 12, 10, 10);
        g.setColor(Color.BLACK);
        g.fillOval(ex + (face[i] > 0 ? 4 : 1), y + 15, 5, 5);
        g.setFont(new Font("SansSerif", Font.BOLD, 12));
        g.setColor(Color.WHITE);
        g.drawString("P" + (i + 1), x + 8, y - 6);

        if (wpn[i] >= 0) {
            drawWeapon(g, wpn[i], hx, hy, face[i], swing[i]);
        } else {                                                // fist
            int reachAnim = (swing[i] > 0) ? 22 : 6;
            g.setColor(c.brighter());
            g.fillOval(hx + face[i] * reachAnim - 8, hy - 8, 16, 16);
            g.setColor(Color.BLACK);
            g.drawOval(hx + face[i] * reachAnim - 8, hy - 8, 16, 16);
        }
    }

    void drawHud(Graphics2D g) {
        int p, s;
        for (p = 0; p < 2; p++) {
            int x0 = (p == 0) ? 20 : SCR_W - 290, y0 = 16;
            g.setColor(new Color(0, 0, 0, 130));
            g.fillRoundRect(x0, y0, 270, 100, 18, 18);
            g.setColor(CH_COLOR[ch[p]]);
            g.setFont(new Font("SansSerif", Font.BOLD, 16));
            g.drawString("P" + (p + 1) + "  " + CH_NAME[ch[p]], x0 + 12, y0 + 22);
            // damage % goes from white to red
            int red = (int) Math.min(255, dmg[p] * 1.7);
            g.setColor(new Color(255, 255 - red, 255 - red));
            g.setFont(new Font("SansSerif", Font.BOLD, 38));
            g.drawString((int) dmg[p] + "%", x0 + 12, y0 + 64);
            for (s = 0; s < STOCKS; s++) {                      // stocks
                g.setColor(s < stocks[p] ? CH_COLOR[ch[p]] : new Color(80, 80, 80));
                g.fillOval(x0 + 150 + s * 28, y0 + 38, 20, 20);
            }
            g.setFont(new Font("SansSerif", Font.PLAIN, 14));
            g.setColor(Color.WHITE);
            if (wpn[p] >= 0) {
                g.setColor(W_COLOR[wpn[p]]);
                g.drawString(W_NAME[wpn[p]] + " x" + uses[p] + (CH_FAV[ch[p]] == wpn[p] ? "  [SYNERGY]" : ""), x0 + 12, y0 + 88);
            } else {
                g.drawString("Fists", x0 + 12, y0 + 88);
            }
        }
        if (disaster != D_NONE) {                                // disaster label
            g.setFont(new Font("SansSerif", Font.BOLD, 22));
            g.setColor(new Color(255, 230, 90));
            centerText(g, "!! " + D_NAME[disaster] + " !!", SCR_W / 2, 40);
        }
        if (tickerTimer > 0 && countdown <= 0) {
            g.setFont(new Font("SansSerif", Font.BOLD, 20));
            g.setColor(Color.WHITE);
            centerText(g, ticker, SCR_W / 2, 75);
        }
        if (countdown > 0) {
            g.setFont(new Font("SansSerif", Font.BOLD, 120));
            g.setColor(Color.WHITE);
            centerText(g, "" + ((countdown + 59) / 60), SCR_W / 2, 260);
        } else if (tickerTimer > 0 && ticker.equals("FIGHT!")) {
            g.setFont(new Font("SansSerif", Font.BOLD, 96));
            g.setColor(new Color(255, 230, 90));
            centerText(g, "FIGHT!", SCR_W / 2, 260);
        }
        g.setFont(new Font("SansSerif", Font.PLAIN, 13));
        g.setColor(new Color(255, 255, 255, 200));
        centerText(g, "P1: A D move | W jump | S fast-fall | F attack          P2: arrows move | UP jump | DOWN fast-fall | / attack",
                SCR_W / 2, SCR_H - 12);

        if (state == ST_OVER) {
            g.setColor(new Color(0, 0, 0, 160));
            g.fillRect(0, 0, SCR_W, SCR_H);
            g.setFont(new Font("SansSerif", Font.BOLD, 64));
            g.setColor(CH_COLOR[ch[winner]]);
            centerText(g, "P" + (winner + 1) + " (" + CH_NAME[ch[winner]] + ") WINS!", SCR_W / 2, 300);
            g.setFont(new Font("SansSerif", Font.PLAIN, 24));
            g.setColor(Color.WHITE);
            centerText(g, "Press ENTER to pick characters again", SCR_W / 2, 350);
        }
    }
}