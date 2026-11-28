import javax.imageio.ImageIO;
import javax.sound.sampled.*;
import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/*
 * =====================================================================================
 *  ASAP DAN ARANG  -  satu file, satu class (Java 8+, Swing, tanpa library luar)
 * =====================================================================================
 *  Compile : javac -encoding UTF-8 AsapDanArang.java
 *  Run     : java AsapDanArang        (jalankan dari folder yang berisi folder "assets")
 *
 *  Catatan: nama class Java tidak boleh mengandung spasi, jadi "Asap dan Arang" ditulis
 *  AsapDanArang (judul di jendela & menu tetap "Asap dan Arang").
 *
 *  GAYA PEMROGRAMAN: structured programming. Semua data adalah variabel/array static,
 *  semua logika adalah method static, tanpa class buatan sendiri. Satu-satunya "unsur OOP"
 *  adalah `extends JPanel implements ...` yang WAJIB agar Swing bisa menggambar & menerima
 *  input. Satu-satunya fitur non-dasar yang dipakai selain itu: lambda (di main) dan
 *  `switch` pada String/int. Pola "immediate mode UI": tombol digambar & didaftarkan ke
 *  array registry tiap frame (lihat button()), lalu mousePressed mencocokkan klik ke array itu.
 *
 *  KONTROL
 *    Menu      : mouse                 VN        : klik kiri / SPASI = lanjut
 *    Top-down  : WASD/Panah gerak, E = ambil/pakai/interaksi, SPASI = skill check (Stage 1)
 *    Platformer: A/D gerak, W/SPASI lompat, tahan klik kiri atau J = semprot ke arah mouse,
 *                E = pegang/lepas APAB (Stage 5)
 *    ESC saat bermain = keluar stage ke pemilihan stage (progres stage itu tidak disimpan)
 *
 * =====================================================================================
 *  A. CARA MENGGANTI VISUAL (semua PNG opsional; kalau tidak ada, dipakai placeholder)
 * =====================================================================================
 *  Semua gambar dimuat lewat img(nama) dari  assets/images/<nama>.png  (cache otomatis).
 *  Taruh file PNG (boleh transparan) dengan NAMA persis seperti di bawah, game otomatis
 *  memakainya. Tidak perlu mengubah kode.
 *
 *  1) Karakter Visual Novel (potret)  -> assets/images/char_<key>.png
 *     key: raka, sari, joko, ani, dewi, haryo, warga     (ukuran disarankan 360x540, PNG transparan)
 *     Ingin menambah karakter baru? (a) pakai key baru di dialog, mis. "budi",
 *     (b) tambahkan nama tampilan di charName(), (c) tambahkan warna placeholder di charColor(),
 *     (d) simpan char_budi.png.
 *  2) Foto/frame latar Visual Novel   -> assets/images/bg_<nama>.png   (1280x720)
 *     nama: jalan, padang, rumah, dapur, kantor, luarkantor, balai, desa, hutanapi, posko, gelap, menu
 *     Nama latar dipilih di method initScenes() lewat set("nama", kiri, kanan).
 *  3) Model 2D Top-Down (Stage 1-3)   -> td_player, td_npc, td_apar, td_bucket, td_well, td_crate
 *     (player ~32x36, NPC ~32x36, apar ~24x36, dst. Ukuran digambar dari konstanta di method draw*.)
 *  4) Model 2D Platformer (Stage 4-5) -> pf_player (60x110), pf_boss4, pf_boss5 (300x360), pf_apab (50x95)
 *  5) Teks dialog: semuanya ada di initScenes(). Satu baris dialog =
 *        S("key_pembicara", "teks dialog");        // key "" = narasi
 *        Sx("raka", "teks", "sfx_fire");            // sama + efek suara saat baris muncul
 *     set("latar", "key_kiri", "key_kanan") mengubah latar/karakter untuk baris-baris SETELAHNYA
 *     (pakai "-" jika tidak ada karakter). Pembicara yang sama dengan karakter kiri/kanan akan
 *     "pop out" (warna asli, sedikit membesar); yang lain mundur & digelapkan (lihat drawVN()).
 *     Scene id = (stage-1)*3 + jenis (0 intro, 1 good ending, 2 bad ending/game over).
 *
 * =====================================================================================
 *  B. CARA MENAMBAH SUARA  (format .wav PCM, folder assets/audio/<nama>.wav)
 * =====================================================================================
 *  Musik (loop)  : bgm_menu, bgm_vn, bgm_vn_sad, bgm_stage1 ... bgm_stage5
 *                  (dipilih di playBgm(); scene -> sceneBgm(); gameplay -> beginGameplay())
 *  SFX UI        : sfx_click (tombol), sfx_dialog (bunyi ketik tiap huruf dialog)
 *  SFX player    : sfx_pickup, sfx_step (dipanggil saat berjalan), sfx_jump, sfx_hit, sfx_spray
 *  SFX lingkungan: sfx_fire, sfx_water, sfx_explosion, sfx_alarm, sfx_warning, sfx_erupt
 *  SFX skill chk : sfx_great, sfx_good, sfx_fail
 *  SFX hasil     : sfx_win, sfx_gameover
 *  SFX VN        : bgm_vn per scene + parameter sfx di Sx(...) (nama bebas, mis. "sfx_alarm")
 *  Cara pakai    : cukup taruh file. Memanggil bunyi di kode: playSfx("nama") ; musik: playBgm("nama").
 *  Jika file tidak ada: sfx_click/dialog/pickup/great/good/fail/win/gameover/explosion/water/hit
 *  memakai bunyi "beep" sintetis otomatis, lainnya senyap. Volume diatur slider di Settings
 *  (master x sfx, master x bgm) lewat applyVolumes().
 *
 * =====================================================================================
 *  C. PENGATURAN MEKANISME (konstanta di bagian "KONFIGURASI" di bawah)
 * =====================================================================================
 *  Stage 1: S1_TIME_LIMIT (batas waktu), QTE_GAP_MIN/MAX (jeda muncul skill check),
 *   BUCKET_SPEED (kecepatan ember naik, m/detik), NEEDLE_SPEED (kecepatan jarum, bagian-bar/detik),
 *   NEEDLE_W (besar jarum, bagian-bar), ZONE_GOOD_W / ZONE_GREAT_W (lebar area Baik/Sangat Baik),
 *   GAIN_GREAT / GAIN_GOOD (skor meter), FAIL_PAUSE (jeda tali saat Gagal), FIRE_STAGES (tahap api),
 *   WELL_DEPTH (kedalaman sumur).
 *  Stage 2: S2_TIME_LIMIT (batas waktu), S2_LAST_CHANCE_TIME (sisa waktu setelah salah pakai kain kering).
 *  Stage 3: S3_TIME_LIMIT, jumlah NPC di initS3().
 *  Stage 4/5: array P_* (HP boss, HP player, kecepatan peluru, lama warning, dsb).
 *  Durasi stage = VN intro + gameplay + VN ending. Untuk memperpanjang, tambah baris S(...) di
 *  initScenes() atau naikkan time limit; lihat catatan di bawah initScenes().
 */
public class AsapDanArang extends JPanel implements java.awt.event.ActionListener, KeyListener, MouseListener, MouseMotionListener {

    // ============================== KONFIGURASI ==============================
    static final int W = 1280, H = 720; // resolusi
    // --- Stage 1 ---
    static final double S1_TIME_LIMIT = 90;   // detik, batas waktu gameplay stage 1. Default: 150 (detik)
    static final double QTE_GAP_MIN = 2.0;     // jeda minimal antar skill check (detik)
    static final double QTE_GAP_MAX = 4.0;     // jeda maksimal (acak antara min-max)
    static final double QTE_TIMEOUT = 4.0;     // skill check yang dibiarkan = Gagal
    static final double WELL_DEPTH = 12.0;     // meter
    static final double BUCKET_SPEED = 0.3;    // meter / detik (ember naik pelan)
    static final double NEEDLE_SPEED = 0.85;   // 1.0 = menyeberangi seluruh bar dalam 1 detik
    static final double NEEDLE_W = 0.02;       // lebar jarum (bagian dari panjang bar)
    static final double ZONE_GOOD_W = 0.30;    // lebar area Baik (cerah) total, termasuk area Sangat Baik
    static final double ZONE_GREAT_W = 0.10;   // lebar area Sangat Baik (gelap), di tengah area Baik
    static final double GAIN_GREAT = 2.0;      // meter tambahan jika Sangat Baik
    static final double GAIN_GOOD = 1.0;       // meter tambahan jika Baik
    static final double FAIL_PAUSE = 1.0;      // detik tali terjeda jika Gagal
    static final int FIRE_STAGES = 3;          // tahap api = berapa kali air harus dibawa
    // --- Stage 2 ---
    static final double S2_TIME_LIMIT = 60; // Default: 60 (detik)
    static final double S2_LAST_CHANCE_TIME = 15; // Default: 15 (detik)
    // --- Stage 3 ---
    static final double S3_TIME_LIMIT = 300; // Default: 100 (detik)
    // --- Stage 4 & 5 (indeks = nomor stage) ---
    static final double PLAT_TIME_LIMIT = 120; // Default: 120 (detik)
    static final double[] P_BOSS_HP = {0, 0, 0, 0, 380, 950};
    static final int[] P_PLAYER_HP = {0, 0, 0, 0, 100, 150};
    static final double[] P_ATK_CD = {0, 0, 0, 0, 2.4, 1.5};      // jeda antar serangan boss
    static final double[] P_FB_SPEED = {0, 0, 0, 0, 230, 330};    // kecepatan bola api
    static final int[] P_MULTI_N = {0, 0, 0, 0, 3, 5};
    static final double[] P_MULTI_GAP = {0, 0, 0, 0, 0.7, 0.4};
    static final double[] P_ERU_WARN = {0, 0, 0, 0, 4.5, 3.0};    // lama lingkaran warning merah
    static final double[] P_ERU_R = {0, 0, 0, 0, 80, 90};
    static final int[] P_ERU_N = {0, 0, 0, 0, 1, 2};
    static final double[] P_RAIN_TIME = {0, 0, 0, 0, 4.0, 4.5};
    static final double[] P_RAIN_GAP = {0, 0, 0, 0, 0.45, 0.30};
    static final double[] P_DROP_SPEED = {0, 0, 0, 0, 150, 235};  // hujan api turun
    static final int[] P_DMG_FB = {0, 0, 0, 0, 10, 14};  // Damage Tembakan Api
    static final int[] P_DMG_DROP = {0, 0, 0, 0, 8, 10}; // Damage Hujan Api
    static final int[] P_DMG_ERU = {0, 0, 0, 0, 20, 24}; // Damage Hemburan Api dari Tanah
    static final double APAR_FIRE_RATE = 0.07;   // detik antar peluru air Stage 4
    static final double APAB_DPS = 28;           // damage/detik APAB ke boss
    static final double APAB_RECOIL = 95;        // px/detik terdorong saat menyiram
    static final double WALL_SPEED = 30, WALL_HP = 240, WALL_FIRST = 20, WALL_EVERY = 40; //Serangan Tembok Api
    static final int GY = 600;                   // tinggi tanah platformer

    static double player_spriteFps=0.12;
    static int player_spriteNum=1;
    static String player_direction = "kanan";

    // ============================== STATE & INPUT ==============================
    static final int ST_MENU = 0, ST_SELECT = 1, ST_SETTINGS = 2, ST_VN = 3, ST_PLAY = 4, ST_RESULT = 5, ST_STATS = 6, ST_DELETE = 7;
    static final int B_PLAY = 1, B_SETTINGS = 2, B_EXIT = 3, B_DELETE = 4, B_STATS = 5, B_BACK = 6, B_CANCEL = 7, B_CONFIRM = 8,
            B_SKIP = 9, B_NEXT = 20, B_RETRY = 21, B_MENU = 22, B_SELECT = 23, B_STAGE = 100;
    static int state = ST_MENU;
    static Random rng = new Random();
    static double globalT; // time is waktu bro
    static boolean[] keys = new boolean[256], jp = new boolean[256];
    static int mx, my; // lokasi kursor
    static boolean mouseDown; 
    static long lastNano; // waktu sistem dlm nano sekon

    // registry tombol (immediate-mode UI)
    static int[] bx = new int[40], by = new int[40], bw = new int[40], bh = new int[40], bid = new int[40];
    static boolean[] ben = new boolean[40];
    static int bn;

    // ============================== DATA SAVE (JSON) ==============================
    static final String SAVE_FILE = "asap_dan_arang_save.json";
    static int unlocked = 1;
    static boolean[] scenePlayed = new boolean[15];
    static int[] highScore = new int[6];
    static double[] bestTime = new double[6];
    static int[] deaths = new int[6];
    static float volMaster = 0.8f, volSfx = 0.8f, volBgm = 0.6f;

    // ============================== STATE GAMEPLAY UMUM ==============================
    static int stage;
    static double stageTime, timeLeft;
    static double endTimer = -1;
    static boolean endGood;
    static String endReason = "", badReason = "";
    static int score;
    static int lastScore;
    static double lastTime;
    static boolean lastGood, newScoreRec, newTimeRec;
    static String msg = "";
    static double msgT, shake; // waktu dialog
    static double delT = 5; // cooldown timer tombol delete
    static int dragSlider = -1;

    // ============================== VISUAL NOVEL ==============================
    static String[][][] SCENES = new String[15][][];
    static ArrayList<String[]> cur = new ArrayList<String[]>();
    static String dBg = "", dL = "-", dR = "-";
    static String[][] vnLines;
    static int vnIdx, vnScene, vnLastShown;
    static double vnChars;

    // ============================== TOP-DOWN ============================== TODO
    static final int PS = 26;
    static double px, py;
    static int[][] walls = new int[0][];
    // stage 1
    static boolean s1HasBucket, s1HasWater, s1Drawing, s1Qte;
    static boolean[] s1Checked = new boolean[3];
    static int s1BucketCrate, s1Fire, s1Greats, s1Goods, s1Fails, s1QteScore;
    static double s1Depth, s1Pause, s1Gap, s1Needle, s1Dir, s1Center, s1Timeout, s1Fb;
    static String s1FbText = "";
    static final int[][] S1_CRATES = {{120, 213}, {440, 160}, {290, 190}};
    static final int[][] S1_WALLS = {{58, 445, 323, 224}, {0, 280, 115, 170},
                                    {820, 410, 458, 310}, {1180, 240, 1253, 392}, {838, 370, 133, 101}, {717, 440, 105, 39}, {717, 604, 1115, 102},
                                    {883, 24, 177, 162}, {756, 0, 137, 139}, {1130, 0, 150, 193}, 
                                    {1 , 0, 425, 190}, {442 , 206, 56, 48}};
    static final int[][] S1_FIREPOS = {{141, 546}, {211, 540}, {288, 556}, {162, 583}, {238, 573}, {116, 613}, {180, 615}, {250, 619}, {322, 596}};
    // stage 2
    static int s2Held, s2Fire;
    static boolean s2ClothBurned, s2Last, s2ClothClosed, s2LidClosed;
    static final int[][] S2_WALLS = {
            {150, 17, 977, 32}, {150, 540, 977, 32}, {150, 17, 32, 631}, 
            {1102, 17, 32, 631}, {699, 290, 428, 35}, {150, 290, 498, 35}, 
            {609, 61, 34, 151}, {702, 49, 34, 151}, {886, 313, 23, 150}, 
            {223, 302, 228, 81}, {278, 426, 71, 140},{182, 413, 41, 140},
            {503, 432, 122, 66}, {908, 304, 200, 128}, {1033, 432, 68, 124}, 
            {728, -18, 374, 141}, {182, -18, 432, 141},{349, 201, 185, 70}, {300, 94, 248, 70},{193, 94, 74, 70},{728, 94, 74, 70},{1005, 94, 84, 70},{785, 130, 130, 70},{634, 44, 130, 70},};
    // stage 3
    static final int[][] S3_APAR = {{200, 150}, {1120, 150}, {620, 140}, {90, 520}, {1170, 520}, {760, 430}};
    static final int[][] S3_ZONE = {{70, 290, 1100, 240}, {70, 70, 260, 170}, {390, 70, 440, 170}, {910, 70, 270, 170}};
    static int[][] S3_WALLS, S3_WALLS_1;
    static double aparX, aparY;
    static boolean s3Has, npcOn, s3_restArea, s3_fire;
    static int npcN, aparZone;
    static final int NX = 0, NY = 1, NTX = 2, NTY = 3, NSP = 4, NWAIT = 5, NZ = 6, NCOL = 7, NSTK = 8;
    static double[][] npc = new double[14][9];
    static final Color[] NPC_COL = {new Color(200, 120, 60), new Color(90, 150, 200), new Color(160, 90, 170), new Color(100, 170, 110), new Color(210, 190, 80), new Color(180, 80, 80)};

    // ============================== PLATFORMER ==============================
    static double ppx, ppy, pvy, pInv, camX, shootCd, aimX, aimY;
    static boolean pGround, tookDamage;
    static int pHp, pMaxHp, hits, facing = 1;
    static double bossHp, bossMax, bossX, bossCd, multiT, rainT, rainLeft, wallTimer, wallX, wallHp, sayT;
    static int multiLeft, lastAtk;
    static boolean wallOn;
    static double[][] proj = new double[50][7];   // x,y,vx,vy,r,type,active // projectile
    static double[][] eru = new double[6][6];     // x,timer,phase,radius,active,flag // eruption
    static double[][] haz = new double[10][4];    // x,w,timer,active // jejak api
    static double[][] wb = new double[90][5];     // x,y,vx,vy,active // water bullet
    static double apabX, apabY, apabVy, apabKnock, sprayLen;
    static boolean apabGrab, spraying;
    static double wallDmg;
    static double sprayDir = 1;

    // ============================== ASET ==============================
    static HashMap<String, BufferedImage> imgs = new HashMap<String, BufferedImage>();
    static HashMap<String, Clip> clips = new HashMap<String, Clip>();
    static Clip bgmClip;
    static String bgmName = "";

    // =====================================================================
    //  MAIN & LOOP
    // =====================================================================
    public AsapDanArang() {
        setPreferredSize(new Dimension(W, H));
        setFocusable(true);
        addKeyListener(this);
        addMouseListener(this);
        addMouseMotionListener(this);
        lastNano = System.nanoTime();
        new javax.swing.Timer(16, this).start();
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            loadGame();
            initScenes();
            JFrame f = new JFrame("Asap dan Arang");
            AsapDanArang p = new AsapDanArang();
            f.setContentPane(p);
            f.pack();
            f.setResizable(false);
            f.setLocationRelativeTo(null);
            f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            f.setVisible(true);
            p.requestFocusInWindow();
            playBgm("bgm_menu");
        });
    }

    public void actionPerformed(ActionEvent e) {
        long n = System.nanoTime();
        double dt = Math.min(0.05, (n - lastNano) / 1e9);
        lastNano = n;
        update(dt);
        Arrays.fill(jp, false);
        repaint();
    }

    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        bn = 0;
        render(g);
    }

    public void keyPressed(KeyEvent e) {
        int c = e.getKeyCode();
        if (c < 256) {
            if (!keys[c]) jp[c] = true;
            keys[c] = true;
        }
    }

    public void keyReleased(KeyEvent e) {
        int c = e.getKeyCode();
        if (c < 256) keys[c] = false;
    }

    public void keyTyped(KeyEvent e) { }

    public void mousePressed(MouseEvent e) {
        mx = e.getX();
        my = e.getY();
        if (e.getButton() != MouseEvent.BUTTON1) return;
        mouseDown = true;
        for (int i = bn - 1; i >= 0; i--) {
            if (ben[i] && mx >= bx[i] && mx <= bx[i] + bw[i] && my >= by[i] && my <= by[i] + bh[i]) {
                playSfx("sfx_click");
                onButton(bid[i]);
                return;
            }
        }
        if (state == ST_VN) vnAdvance();
        else if (state == ST_SETTINGS) sliderAt(true);
    }

    public void mouseReleased(MouseEvent e) {
        mouseDown = false;
        if (dragSlider >= 0) {
            dragSlider = -1;
            saveGame();
        }
    }

    public void mouseDragged(MouseEvent e) {
        mx = e.getX();
        my = e.getY();
        if (state == ST_SETTINGS && dragSlider >= 0) sliderAt(false);
    }

    public void mouseMoved(MouseEvent e) {
        mx = e.getX();
        my = e.getY();
    }

    public void mouseClicked(MouseEvent e) { }

    public void mouseEntered(MouseEvent e) { }

    public void mouseExited(MouseEvent e) { }

    // =====================================================================
    //  UTIL
    // =====================================================================
    static boolean key(int k) { return keys[k]; }

    static double rnd(double a, double b) { return a + rng.nextDouble() * (b - a); }

    static double clamp(double v, double a, double b) { return v < a ? a : (v > b ? b : v); }

    static String fmt(double t) {
        int s = (int) Math.ceil(Math.max(0, t));
        return String.format("%02d:%02d", s / 60, s % 60);
    }

    static boolean rectHit(double ax, double ay, double aw, double ah, double bx, double by, double bw, double bh) {
        return ax < bx + bw && ax + aw > bx && ay < by + bh && ay + ah > by;
    }

    static void say(String m, double t) { msg = m; msgT = t; }

    static boolean hasProgress() {
        for (int i = 0; i < 15; i++) if (scenePlayed[i]) return true;
        for (int i = 1; i <= 5; i++) if (deaths[i] > 0 || highScore[i] > 0) return true;
        return false;
    }

    static int totalScore() {
        int s = 0;
        for (int i = 1; i <= 5; i++) s += highScore[i];
        return s;
    }

    static int totalDeaths() {
        int s = 0;
        for (int i = 1; i <= 5; i++) s += deaths[i];
        return s;
    }

    static double fastestRun() {
        double s = 0;
        for (int i = 1; i <= 5; i++) {
            if (bestTime[i] <= 0) return 0;
            s += bestTime[i];
        }
        return s;
    }

    // =====================================================================
    //  SAVE / LOAD (JSON tulis tangan)
    // =====================================================================
    static String arrB(boolean[] a) {
        StringBuilder s = new StringBuilder("[");
        for (int i = 0; i < a.length; i++) s.append(i > 0 ? "," : "").append(a[i]);
        return s.append("]").toString();
    }

    static String arrI(int[] a) {
        StringBuilder s = new StringBuilder("[");
        for (int i = 0; i < a.length; i++) s.append(i > 0 ? "," : "").append(a[i]);
        return s.append("]").toString();
    }

    static String arrD(double[] a) {
        StringBuilder s = new StringBuilder("[");
        for (int i = 0; i < a.length; i++) s.append(i > 0 ? "," : "").append(a[i]);
        return s.append("]").toString();
    }

    static void saveGame() {
        try {
            StringBuilder sb = new StringBuilder("{\n");
            sb.append("  \"unlocked\": ").append(unlocked).append(",\n");
            sb.append("  \"scenePlayed\": ").append(arrB(scenePlayed)).append(",\n");
            sb.append("  \"highScore\": ").append(arrI(highScore)).append(",\n");
            sb.append("  \"bestTime\": ").append(arrD(bestTime)).append(",\n");
            sb.append("  \"deaths\": ").append(arrI(deaths)).append(",\n");
            sb.append("  \"volMaster\": ").append(volMaster).append(",\n");
            sb.append("  \"volSfx\": ").append(volSfx).append(",\n");
            sb.append("  \"volBgm\": ").append(volBgm).append("\n}\n");
            Files.write(new File(SAVE_FILE).toPath(), sb.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            System.err.println("Gagal menyimpan: " + e);
        }
    }

    static String[] jsonArr(String s, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*\\[(.*?)\\]", Pattern.DOTALL).matcher(s);
        if (!m.find() || m.group(1).trim().isEmpty()) return new String[0];
        String[] p = m.group(1).split(",");
        for (int i = 0; i < p.length; i++) p[i] = p[i].trim();
        return p;
    }

    static double jsonNum(String s, String key, double def) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*(-?[0-9.eE+-]+)").matcher(s);
        return m.find() ? Double.parseDouble(m.group(1)) : def;
    }

    // true,true,true,true,true,true,true,true,true,true,true,true,true,true,true
    static void loadGame() {
        try {
            File f = new File(SAVE_FILE);
            if (!f.exists()) return;
            String s = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
            unlocked = (int) clamp(jsonNum(s, "unlocked", 1), 1, 5);
            String[] a = jsonArr(s, "scenePlayed");
            for (int i = 0; i < a.length && i < 15; i++) scenePlayed[i] = a[i].equals("true");
            a = jsonArr(s, "highScore");
            for (int i = 0; i < a.length && i < 6; i++) highScore[i] = Integer.parseInt(a[i]);
            a = jsonArr(s, "bestTime");
            for (int i = 0; i < a.length && i < 6; i++) bestTime[i] = Double.parseDouble(a[i]);
            a = jsonArr(s, "deaths");
            for (int i = 0; i < a.length && i < 6; i++) deaths[i] = Integer.parseInt(a[i]);
            volMaster = (float) jsonNum(s, "volMaster", 0.8);
            volSfx = (float) jsonNum(s, "volSfx", 0.8);
            volBgm = (float) jsonNum(s, "volBgm", 0.6);
        } catch (Exception e) {
            System.err.println("Save rusak, diabaikan: " + e);
        }
    }

    static void deleteSave() {
        unlocked = 1;
        Arrays.fill(scenePlayed, false);
        Arrays.fill(highScore, 0);
        Arrays.fill(bestTime, 0);
        Arrays.fill(deaths, 0);
        try {
            new File(SAVE_FILE).delete();
        } catch (Exception e) { }
    }

    // =====================================================================
    //  GAMBAR & SUARA
    // =====================================================================
    static BufferedImage img(String name) {
        if (imgs.containsKey(name)) return imgs.get(name);
        BufferedImage b = null;
        File f = new File("assets/images/" + name + ".png");
        if (f.exists()) {
            try {
                b = ImageIO.read(f);
            } catch (Exception e) { }
        }
        imgs.put(name, b);
        return b;
    }

    static void sprite(Graphics2D g, String name, double x, double y, double w, double h) {
        BufferedImage im = img(name);
        if (im != null) {
            g.drawImage(im, (int) x, (int) y, (int) w, (int) h, null);
            return;
        }
        else {
            System.err.println("Cannot find sprite for" + name);
        }
    }

    static Clip synth(String name) {
        double f = 0, sweep = 0;
        int ms = 80;
        boolean noise = false;
        switch (name) {
            case "sfx_click": f = 900; ms = 40; break;
            case "sfx_dialog": f = 380; ms = 16; break;
            case "sfx_pickup": f = 500; ms = 150; sweep = 600; break;
            case "sfx_great": f = 700; ms = 220; sweep = 700; break;
            case "sfx_good": f = 600; ms = 160; sweep = 300; break;
            case "sfx_fail": f = 200; ms = 260; sweep = -90; break;
            case "sfx_win": f = 500; ms = 600; sweep = 500; break;
            case "sfx_gameover": f = 320; ms = 700; sweep = -230; break;
            case "sfx_explosion": noise = true; ms = 500; break;
            case "sfx_water": noise = true; ms = 140; break;
            case "sfx_hit": f = 150; ms = 120; sweep = -60; break;
            default: return null;
        }
        try {
            float rate = 22050f;
            int n = (int) (rate * ms / 1000);
            byte[] d = new byte[n];
            for (int i = 0; i < n; i++) {
                double t = i / (double) rate;
                double fr = f + sweep * (t / (ms / 1000.0));
                double v = noise ? (Math.random() * 2 - 1) : Math.sin(2 * Math.PI * fr * t);
                d[i] = (byte) (v * (1 - (double) i / n) * 55);
            }
            Clip c = AudioSystem.getClip();
            c.open(new AudioFormat(rate, 8, 1, true, false), d, 0, n);
            return c;
        } catch (Throwable t) {
            return null;
        }
    }

    static Clip loadClip(String name, boolean bgm) {
        if (clips.containsKey(name)) return clips.get(name);
        Clip c = null;
        File f = new File("assets/audio/" + name + ".WAV");
        try {
            if (f.exists()) {
                AudioInputStream in = AudioSystem.getAudioInputStream(f);
                c = AudioSystem.getClip();
                c.open(in);
                System.out.println("Has found audio for " + name);
            } else if (!bgm) {
                c = synth(name);
                System.err.println("Cannot find audio for " + name);
            }
        } catch (Throwable t) {
            c = null;
        }
        clips.put(name, c);
        return c;
    }

    static void setGain(Clip c, float vol) {
        try {
            FloatControl fc = (FloatControl) c.getControl(FloatControl.Type.MASTER_GAIN);
            float db = vol <= 0.001f ? fc.getMinimum() : (float) (20 * Math.log10(vol));
            fc.setValue(Math.max(fc.getMinimum(), Math.min(fc.getMaximum(), db)));
        } catch (Throwable t) { }
    }

    static void playSfx(String name) {
        if (name == null || name.isEmpty()) return;
        Clip c = loadClip(name, false);
        if (c == null) return;
        setGain(c, volMaster * volSfx);
        c.stop();
        c.setFramePosition(0);
        c.start();
        if(name.equals("sfx_fire") || name.equals("sfx_alarm")) c.loop(Clip.LOOP_CONTINUOUSLY);
    }

    static void stopSfx(String name) {
        if (name == null || name.isEmpty()) return;
        Clip c = loadClip(name, false);
        if (c == null) return;
        if (c.isActive() == false) return;
        c.stop();
    }

    static void playBgm(String name) {
        if (name.equals(bgmName)) return;
        if (bgmClip != null) bgmClip.stop();
        bgmName = name;
        bgmClip = loadClip("bgm/"+name, true);
        if (bgmClip != null) {
            setGain(bgmClip, volMaster * volBgm);
            bgmClip.setFramePosition(0);
            bgmClip.loop(Clip.LOOP_CONTINUOUSLY);
        }
    }

    static void applyVolumes() {
        if (bgmClip != null) setGain(bgmClip, volMaster * volBgm);
    }

    // =====================================================================
    //  DIALOG (VISUAL NOVEL) - DATA
    // =====================================================================
    static void set(String bg, String l, String r) { dBg = bg; dL = l; dR = r; }

    static void S(String spk, String text) { cur.add(new String[]{spk, text, dBg, dL, dR, ""}); }

    static void Sx(String spk, String text, String sfx) { cur.add(new String[]{spk, text, dBg, dL, dR, sfx}); }

    static void done(int id) {
        SCENES[id] = cur.toArray(new String[0][]);
        cur = new ArrayList<String[]>();
    }

    static String charName(String k) {
        switch (k) {
            case "raka": return "Raka";
            case "raka_pemadam": return "Raka";
            case "sari": return "Bu Sari";
            case "joko": return "Pak Joko";
            case "ani": return "Bu Ani";
            case "dewi": return "Komandan Dewi";
            case "haryo": return "Pak Bupati Haryo";
            case "warga": return "Warga";
            default: return k;
        }
    }

    static Color charColor(String k) {
        switch (k) {
            case "raka": return new Color(60, 120, 200);
            case "raka_pemadam": return new Color(60, 120, 200);
            case "sari": return new Color(200, 90, 120);
            case "joko": return new Color(140, 110, 60);
            case "ani": return new Color(150, 90, 180);
            case "dewi": return new Color(200, 60, 50);
            case "haryo": return new Color(40, 130, 90);
            case "warga": return new Color(120, 120, 120);
            default: return new Color(100, 100, 100);
        }
    }

    /*
     * CATATAN DURASI: tiap stage targetnya 10-15 menit (VN + gameplay). Dengan kecepatan baca
     * rata-rata 6-8 detik/baris, dialog di bawah memberi sekitar 3-5 menit per stage, ditambah
     * gameplay (1-2,5 menit per percobaan) dan pengulangan setelah Game Over. Untuk mencapai
     * 10+ menit penuh tanpa mengandalkan pengulangan, tambah lebih banyak baris S(...) di scene
     * yang diinginkan (struktur datanya sudah mendukung jumlah baris berapa pun).
     */
    static void initScenes() {
        // ---------------- STAGE 1 ----------------
        set("scene_stage-1", "raka", "-");
        S("", "Sore hari di sebuah desa di pedalaman. Musim kemarau sudah berjalan tiga bulan. Rumput kering membentang di mana-mana.");
        S("raka", "Hah... panas sekali hari ini. Untung toko kelontong Bu Sari masih buka. Aku bisa beli bumbu dapur dan minyak goreng titipan Ibu.");
        set("scene_stage1-1", "raka", "sari");
        S("sari", "Ini belanjaannya, Raka. Hati-hati di jalan ya. Kemarau begini, apa saja gampang terbakar.");
        S("raka", "Iya, Bu. Terima kasih banyak!");
        set("scene_stage2-1", "raka", "-");
        S("", "Raka berjalan pulang melewati padang rumput kering di pinggir desa. Langit mulai jingga.");
        S("raka", "Tenang sekali. Hanya suara jangkrik dan angin sore...");
        Sx("", "Seorang pria melintas di kejauhan, lalu melempar sesuatu ke arah rumput tanpa menoleh sedikit pun.", "sfx_pickup");
        S("raka", "Eh? Itu... puntung rokok? Dia membuangnya begitu saja!");
        Sx("", "Percikan oranye kecil muncul di antara rumput kering. Lalu menjalar.", "sfx_fire");
        S("raka", "Api! Rumputnya mulai terbakar! Tenang, tenang... jangan panik.");
        S("raka", "Tadi di sekitar toko ada ember kecil. Dan sumur itu... aku bisa menimba air dari sana!");
        S("raka", "Cepat, sebelum apinya membesar!");
        S("", "[Cari ember di sekitar toko (tekan E dekat peti). Di sumur tekan E, lalu tekan SPASI saat jarum ada di area hijau untuk menimba. Bawa air ke api sebanyak 3 kali!]");
        done(0);

        set("scene_stage3-1", "raka", "-");
        S("", "Api terakhir padam. Asap tipis naik dari rumput yang menghitam.");
        S("raka", "Hhh... hampir saja. Padahal sumbernya hanya satu puntung rokok kecil.");
        set("scene_stage3-1", "raka", "sari");
        S("sari", "Raka! Ada apa? Aku lihat asap dari warung!");
        S("raka", "Ada yang membuang rokok yang masih menyala ke rumput, Bu. Sudah padam sekarang.");
        S("sari", "Ya ampun... untung kamu cepat.");
        set("scene_stage3-1", "raka", "-");
        S("raka", "Jangan pernah membuang sampah sembarangan, apalagi puntung rokok yang masih menyala ke rumput kering.");
        S("raka", "Satu percikan kecil bisa jadi kebakaran besar yang menghabiskan kebun, rumah, bahkan hutan.");
        S("raka", "Kalau melihat orang melakukannya, tegur dengan sopan. Dan kalau melihat api, pastikan padam sebelum membesar.");
        S("", "Raka melanjutkan perjalanan pulang. Tapi hari ini belum selesai...");
        done(1);

        set("scene_stage4-1", "raka", "-");
        S("", "Api melahap rumput dalam sekejap, merambat ke arah toko dan pepohonan.");
        S("raka", "Tidak... aku terlalu lambat...");
        S("raka", "Tenang dulu. Panik hanya membuat tangan gemetar dan pikiran kacau. Tarik napas dalam, hitung sampai tiga.");
        S("raka", "Lihat sekitar: cari sumber air dan wadah. Api kecil masih bisa dipadamkan kalau kita bergerak cepat dan terarah.");
        S("raka", "Kalau apinya sudah terlalu besar, jangan nekat. Menjauh, teriak minta bantuan warga, dan hubungi 112 atau pemadam kebakaran.");
        S("raka", "Aku harus mencoba lagi, dan kali ini lebih tenang.");
        done(2);

        // ---------------- STAGE 2 ----------------
        set("scene_stage-2", "raka", "-");
        S("", "Malam mulai turun. Raka akhirnya sampai di rumah.");
        S("raka", "Assalamualaikum... Ibu belum pulang, ya? Rumah sepi sekali.");
        S("raka", "Aku taruh belanjaan di ruang tamu dulu.");
        S("raka", "Hmm? Bau apa ini... seperti ada yang gosong.");
        Sx("", "Bau itu semakin tajam ketika Raka mendekati dapur.", "");
        set("scene_stage1-2", "raka", "-");
        S("raka", "Panci di atas kompor! Ibu lupa mematikan kompor sebelum pergi!");
        S("raka", "Minyaknya terbakar! Apinya lumayan besar!");
        S("raka", "Jangan disiram air! Minyak panas bisa menyembur dan meledak kalau kena air.");
        S("raka", "Aku harus mencari sesuatu di rumah untuk memadamkannya. Cepat, waktuku tidak banyak!");
        S("", "[Jelajahi rumah dengan WASD. Tekan E untuk mengambil benda dan memakainya di panci. Pikirkan baik-baik pilihanmu!]");
        done(3);

        set("scene_stage2-2", "raka", "-");
        S("", "Api padam. Dapur dipenuhi bau gosong dan sedikit asap.");
        S("raka", "Fiuh... berhasil. Menutup api dari oksigennya memang cara paling aman untuk api minyak.");
        S("raka", "Bayangkan kalau tadi dibiarkan. Rumah ini dikelilingi rerumputan kering. Api sedikit saja bisa merambat keluar.");
        S("raka", "Aku tinggal di pedalaman. Tetangga jauh, dan pemadam kebakaran tidak datang dalam lima menit.");
        S("raka", "Kompor yang ditinggal menyala bisa menjadi awal kebakaran besar. Mulai hari ini, cek kompor setiap kali mau keluar rumah.");
        S("", "Raka mematikan kompor, membuka jendela, dan menarik napas panjang.");
        S("raka", "Besok aku harus ke kantor. Semoga hari esok lebih tenang...");
        done(4);

        set("scene_stage4-2", "raka", "-");
        S("", "Api menjalar ke dinding dapur, lalu ke seluruh rumah.");
        S("raka", "Rumahku... Ibu...");
        S("raka", "Aku harus ingat tips ini: kalau panci minyak terbakar, JANGAN disiram air.");
        S("raka", "Matikan kompor jika aman dijangkau. Tutup panci dengan tutup logam, atau kain yang sudah dibasahi dan diperas, lalu biarkan sampai dingin.");
        S("raka", "Tidak punya APAR bukan berarti tidak ada pilihan. Alat rumah tangga di sekitar kita bisa menjadi penyelamat kalau dipakai dengan benar.");
        S("raka", "Kain kering justru ikut terbakar. Lain kali aku harus lebih teliti.");
        done(5);

        // ---------------- STAGE 3 ---------------- TODO change ts
        set("scene_stage1-3", "raka", "-");
        S("", "Keesokan harinya. Raka akhirnya selesai bekerja.");
        S("raka", "Akhirnya, pekerjaanku sudah selesai.");
        S("raka", "Saatnya untuk pulang.");
        S("raka", "Semoga aku tidak bertemu dengan api yang membara saat aku sedang menuju rumah.");
        S("raka", "Ah sudahlah, pikiranku sepatutnya tidak boleh negatif seperti itu.");
        S("raka", "Setidaknya aku bisa pulang setelah mengerjakan pekerjaan yang panjang ini.");
        S("raka", "Sebelum itu, aku harus mengambil barang-barangku di loker.");
        S("", "[Jalan ke loker lalu tekan E untuk mengambil barang kamu, lalu kamu boleh keluar untuk pulang.]");
        done(6);

        set("scene_stage3-3", "raka", "-");
        S("", "Raka menyemprotkan APAR ke arah api. Dengan teknik PASS, api pun padam.");
        S("raka", "Pull: tarik pin pengaman. Aim: arahkan ke pangkal api. Squeeze: tekan tuas. Sweep: sapukan dari sisi ke sisi.");
        set("scene_stage3-3", "raka", "warga");
        S("warga", "Waduh... maafkan saya. Suasana hati saya lagi buruk.");
        S("warga", "Jadinya, saya tidak mendengar omongan kamu.");
        S("raka", "Tidak apa-apa, Pak. Tapi mari kita bicara soal ini.");
        S("raka", "Bapak sepatutnya tidak boleh merokok. Tapi jika bapak tetap ingin merokok, bapak seharus memilih tempat yang tepat.");
        S("raka", "Jangan merokok di dekat benda yang mudah terbakar, kan rokok harus dinyalakan dengan api.");
        S("warga", "Begitu ya... saya tidak tahu bahayanya sebesar itu. Saya terlalu stres untuk berpikir jernih.");
        S("warga", "Terima kasih sudah mengingatkan dan juga sudah menyelamatkan nyawa saya. Minta maaf sekali lagi karena sudah memarahi adik.");
        S("raka", "Terima kasih, Pak. Semoga Bapak pulang dengan selamat dan sehat selalu.");
        S("", "Raka akhirnya bisa pulang dengan tenang. Namun di luar pengetahuan Raka, akan terjadinya kebakaran di tempat lain saat perjalanan pulang...");
        done(7);

        set("scene_stage4-3", "raka", "-");
        S("", "Api membesar. Bapak itu terlalu panik sehingga tak sempat melarikan diri.");
        S("raka", "Bapak!");
        set("scene_stage4-3", "raka", "warga");
        S("warga", "ADIK! TOLONG!! TOLONG SAYA!!");
        S("raka", "PAK, JANGAN PANIK PAK!.");
        set("scene_stage4-3", "raka", "-");
        S("raka", "Tips: JANGAN PERNAH merokok, apalagi di dekat benda yang mudah terbakar.");
        S("raka", "Jika sudah terlalu terjadinya kebakaran, JANGAN PANIK.");
        S("raka", "Aku harus menelepon ambulan dan juga damkar!.");
        S("-", "Raka pun menelepon ambulan dan damkar.");
        S("-", "Tetapi Raka melihat bapak itu sudah dilahap oleh si jago merah.");
        S("-", "Tubuh Raka tiba-tiba merasa lemas dan tak bisa bergerak, ponsel Raka terjatuh ke tanah.");
        S("Telepon Raka", "Halo? Ada yang bisa kami bantu?");
        S("Telepon Raka", "Halo? Apakah baik-baik saja di sana?");
        S("-", "Raka akan mengingat kejadian itu seumur hidup...");
        done(8);

        // ---------------- STAGE 4 ----------------
        set("scene_stage2-4", "haryo", "dewi");
        S("", "Di kabupaten sebelah. Pak Bupati Haryo sedang bekerja di ruang kantornya ketika telepon darurat masuk.");
        S("dewi", "Pak Bupati! Laporan titik api di hutan lindung meluas. Kabut asap sudah masuk ke pemukiman!");
        S("haryo", "Berapa titik api?");
        S("dewi", "Lebih dari dua puluh, Pak. Angin kencang. Kalau tidak segera ditangani, bisa meluas ke ribuan hektare.");
        S("haryo", "Kerahkan semua tim pemadam, helikopter water bombing, dan relawan. Sekarang juga!");
        S("dewi", "Siap, Pak!");
        S("haryo", "Saya tidak akan duduk di kantor. Siapkan perlengkapan, saya ikut ke lapangan.");
        S("dewi", "Tapi, Pak, itu berbahaya...");
        S("haryo", "Rakyat saya sedang menghirup asap dan takut kehilangan rumah. Pemimpin harus ada di sana, bukan hanya memberi perintah.");
        
        set("scene_stage3-4", "-", "raka");
        S("-", "Di tempat Raka, Raka sedang menonton berita tentang kebakaran hutan, dan ia sadar bahwa hanya sedikit petugas damkar yang berada di TKP.");
        S("raka", "Tunggu, kenapa hanya sedikit yang membantu? Bukannya mereka memiliki personel yang lebih bany-");
        S("Televisi", "Diduga karena kapasitas personel Dinas Damkar Daerah yang sangat terbatas dan skala kebakarannya yang masif, di sini mereka sangat kewalahan.");
        S("raka", "Ah sudah! Aku muak di rumah terus sambil menonton berita seperti ini, saat aku beraksi!");
        
        set("scene_stage-5", "haryo", "dewi");
        S("", "Akhirnya, Pak Bupati tiba di lokasi. Hutan terbakar, langit oranye, dan api raksasa menjulang di depan mereka.");
        S("haryo", "Itu... api sebesar itu?");
        S("dewi", "Kita punya waktu dua menit sebelum api melompati sekat bakar, Pak!");
        S("haryo", "Kalau begitu kita padamkan sekarang. Berikan APAR itu pada sa-");
        set("scene_stage-5", "raka", "haryo");
        S("raka", "Hey! Biarkan saja yang memadam api nya!");
        S("", "Raka segera mengambil perlengkapan di truk damkar dan pergi ke tengah hutan.");
        S("haryo", "Hey, bocah! Jangan tidak sembrono!");
        set("scene_stage4-1", "raka_pemadam", "-");
        S("", "Raka tiba di tengah hutan dan bertemu monster api.");
        S("raka", "Bersiaplah kau!");
        S("", "[A/D gerak, W atau SPASI lompat, tahan klik kiri / J untuk menyemprot APAR. Arah tembakan mengikuti arah mouse. Habiskan darah api sebelum 2 menit habis!]");
        done(9);

        set("scene_stage4-1", "raka_pemadam", "haryo");
        S("", "Monster api mengecil, mendesis, lalu padam.");
        S("raka_pemadam", "Berhasil! Aku menang!");
        S("haryo", "Bocah! Apa yang kau lakukan?!");
        S("haryo", "Apakah kau tahu kalau berlari ke dalam hutan dengan pengalaman yang minin itu sangat berbahaya?!");
        S("haryo", "Kau hampir bunuh diri, kau tahu?!");
        S("raka_pemadam", "Pak bupati?! Maafkan aku, pak! Tapi aku berhasil memadam api nya...");
        S("haryo", "Ya, saya tahu itu. Saya tak menyangka kau berhasil mengalahkan monster api itu.");
        S("haryo", "Sebaiknya kau harus memadam api di sekit-");
        S("haryo", "Tunggu, apakah itu...?");
        S("raka_pemadam", "Hah, kenapa pak?");
        S("", "Raka memutar badannya lalu melihat...");
        done(10);

        set("scene_stage4-1", "raka_pemadam", "haryo");
        S("", "Monster api mengamuk. Raka tumbang di tengah kobaran. Kebakaran besar meluas ke arah pemukiman.");
        S("haryo", "Bocah! Mundur! Evakuasi!");
        S("raka_pemadam", "Maafkan saya... saya terlalu lambat...");
        S("", "Kabut asap menyelimuti seluruh wilayah kabupaten.");
        S("raka_pemadam", "Aku tidak boleh menyerah. Aku harus bangkit dan mencoba lagi.");
        done(11);

        // ---------------- STAGE 5 ----------------
        set("scene_stage4-1", "raka_pemadam", "haryo");
        S("", "Raka berhasil mengalahkan monster api, tetapi Raka dan Pak Bupati melihat sesuatu yang lebih mengerikan.");
        S("raka_pemadam", "P-Pak...");
        S("haryo", "Bocah, lari! Kau tidak bisa melawan monster api sebesar itu!");
        S("raka_pemadam", "Saya tidak akan menyerah!.");
        S("haryo", "Hey, bocah! Apakah kau yakin dengan apa yang kau katakan?!");
        S("raka_pemadam", "Aku tidak akan melarikan diri!");
        S("haryo", "Jangan bertindak sembron- *uhuk* *uhuk* ");
        S("haryo", "Dada saya...");
        S("", "Pak Bupati jatuh ke tanah, tak berdaya.");
        S("raka_pemadam", "Pak Bupati!");
        S("", "Helikopter melintas di atas Raka dan tiba-tiba menjatuhkan APAB.");
        S("raka_pemadam", "APAB! Aku harus menggunakan ini!");
        S("", "[E dekat APAB = pegang/lepas. A/D mendorong atau menarik. Tahan klik kiri / J untuk menyemprot ke arah mouse. Padamkan dinding api dengan menyemprot ke kiri. Waktu 2 menit!]");
        S("", "[Kamu bisa menggunakan APAB sebagai perisai! Semangat berjuang!]");
        done(12);

        set("scene_stage1-4", "raka_pemadam", "dewi");
        S("", "Setelah pertarungan panjang, kobaran api raksasa itu perlahan padam. Hujan abu berhenti.");
        S("dewi", "Pak Bupati!");
        S("", "Petugas medis membawa Pak Bupati ke mobil ambulan.");
        S("dewi", "Kau... Kau berhasil memadamkan api nya...");
        S("raka_pemadam", "Ya... Aku tak menyangka juga...");
        S("dewi", "Apakah kau baik-baik saja? Ada petugas medis yang bisa mengecek kesehatan mu sekarang juga.");
        S("raka_pemadam", "Terima kasih... Aku mengapresiasi bantuan medis.");
        S("dewi", "Tidak, saya yang sepatutnya untuk berterima kasih. Kau menyelamatkan desa dari kebakaran.");
        S("", "Raka melihat sekitar. Semua nya merasa bahagia dan menyoraki Raka.");
        S("dewi", "Lain kali, kau tidak boleh bertindak sendirian. Kau hampir kehilangan nyawa sendiri, dan kau masih muda untuk mati.");
        S("raka_pemadam", "Maaf...");
        S("dewi", "Sudahlah, setidaknya kau masih bisa berdiri dengan dua kaki dan bernapas. Nikmatilah suasana yang sudah damai ini.");
        S("", "Semua selamat dan bahagia. Desa kembali damai, hutan mulai menghijau lagi.");
        S("", "Dari satu puntung rokok hingga kobaran hutan, kita semua bisa mencegahnya. - TAMAT (Good Ending) -");
        done(13);

        set("scene_stage4-1", "raka_pemadam", "-");
        S("", "Api raksasa terlalu kuat. Kobaran meluas ke desa, hutan, dan ladang.");
        S("raka_pemadam", "Tidak... aku... belum selesai...");
        S("", "Raka tumbang di tengah asap bersama Pak Bupati. Desa terbakar. Para relawan terpaksa mundur.");
        S("", "Abu menutup langit. Satu per satu rumah hilang ditelan api.");
        S("raka_pemadam", "Seandainya semua orang menjaga api kecil sejak awal...");
        S("", "- TAMAT (Bad Ending) - Kamu bisa mengulang Stage 5 untuk mendapatkan Good Ending.");
        done(14);
    }

    static String sceneBgm(int id) { return id % 3 == 2 ? "bgm_vn_sad" : "bgm_vn"; }

    // =====================================================================
    //  ALUR SCENE / STAGE
    // =====================================================================
    static void startStage(int n) {
        stage = n;
        stageTime = 0;
        badReason = "";
        startScene((n - 1) * 3);
    }

    static void startScene(int id) {
        vnScene = id;
        String[][] base = SCENES[id];
        if (id % 3 == 2 && badReason.length() > 0) {
            vnLines = new String[base.length + 1][];
            vnLines[0] = new String[]{"", badReason, base[0][2], base[0][3], base[0][4], "sfx_gameover"};
            System.arraycopy(base, 0, vnLines, 1, base.length);
        } else {
            vnLines = base;
        }
        vnIdx = 0;
        vnChars = 0;
        vnLastShown = 0;
        state = ST_VN;
        playBgm(sceneBgm(id));
        playSfx(vnLines[0][5]);
    }

    static void vnAdvance() {
        int len = vnLines[vnIdx][1].length();
        if (vnChars < len) {
            vnChars = len;
            return;
        }
        vnIdx++;
        if (vnIdx >= vnLines.length) {
            endScene();
            return;
        }
        vnChars = 0;
        vnLastShown = 0;
        playSfx(vnLines[vnIdx][5]);
    }

    static void endScene() {
        scenePlayed[vnScene] = true;
        saveGame();
        int kind = vnScene % 3, stg = vnScene / 3 + 1;
        if (kind == 0) {
            beginGameplay(stg);
        } else {
            state = ST_RESULT;
            playBgm(kind == 1 ? "bgm_vn" : "bgm_vn_sad");
        }
    }

    static void beginGameplay(int stg) {
        stage = stg;
        stageTime = 0;
        score = 0;
        endTimer = -1;
        msg = "";
        msgT = 0;
        shake = 0;
        switch (stg) {
            case 1: initS1(); break;
            case 2: initS2(); break;
            case 3: initS3(); break;
            default: initPlat(stg); break;
        }
        state = ST_PLAY;
        playBgm("bgm_stage" + stg);
    }

    static void startEnd(boolean good, String reason, String sfx) {
        if (endTimer >= 0) return;
        endTimer = 1.4;
        endGood = good;
        endReason = reason;
        stopSfx("sfx_fire");
        stopSfx("sfx_alarm");
        playSfx(sfx);
    }

    static void finishStage(boolean good, String reason) {
        stopSfx("sfx_fire");
        stopSfx("sfx_alarm");
        lastGood = good;
        lastTime = stageTime;
        lastScore = good ? score : 0;
        newScoreRec = false;
        newTimeRec = false;
        if (good) {
            if (score > highScore[stage]) {
                highScore[stage] = score;
                newScoreRec = true;
            }
            if (bestTime[stage] <= 0 || stageTime < bestTime[stage]) {
                bestTime[stage] = stageTime;
                newTimeRec = true;
            }
            if (stage < 5 && unlocked < stage + 1) unlocked = stage + 1;
        } else {
            deaths[stage]++;
        }
        badReason = reason;
        saveGame();
        startScene((stage - 1) * 3 + (good ? 1 : 2));
    }

    static void onButton(int id) {
        if (id >= B_STAGE && id < B_STAGE + 5) {
            startStage(id - B_STAGE + 1);
            return;
        }
        switch (id) {
            case B_PLAY: state = ST_SELECT; break;
            case B_SETTINGS: state = ST_SETTINGS; break;
            case B_EXIT: saveGame(); System.exit(0); break;
            case B_DELETE: state = ST_DELETE; delT = 5; break;
            case B_STATS: state = ST_STATS; break;
            case B_BACK: state = ST_MENU; saveGame(); break;
            case B_CANCEL: state = ST_MENU; break;
            case B_CONFIRM: deleteSave(); state = ST_MENU; playSfx("sfx_explosion"); break;
            case B_SKIP: endScene(); break;
            case B_NEXT: startStage(stage + 1); break;
            case B_RETRY: startStage(stage); break;
            case B_MENU: state = ST_MENU; playBgm("bgm_menu"); break;
            case B_SELECT: state = ST_SELECT; playBgm("bgm_menu"); break;
            default: break;
        }
    }

    static void sliderAt(boolean press) {
        for (int i = 0; i < 3; i++) {
            int sy = 250 + i * 90;
            if (press && my >= sy - 22 && my <= sy + 22 && mx >= 420 && mx <= 860) dragSlider = i;
            if (dragSlider == i) {
                float v = (float) clamp((mx - 440) / 400.0, 0, 1);
                if (i == 0) volMaster = v;
                else if (i == 1) volSfx = v;
                else volBgm = v;
                applyVolumes();
            }
        }
    }

    // =====================================================================
    //  UPDATE
    // =====================================================================
    static void update(double dt) {
        globalT += dt;
        if (state == ST_VN) updVN(dt);
        else if (state == ST_PLAY) updPlay(dt);
        else if (state == ST_DELETE) delT = Math.max(0, delT - dt);
    }

    static void updVN(double dt) {
        vnChars += dt * 45;
        int len = vnLines[vnIdx][1].length();
        int shown = (int) Math.min(vnChars, len);
        if (shown > vnLastShown) {
            if (shown % 2 == 0 && vnLines[vnIdx][1].charAt(shown - 1) != ' ') playSfx("sfx_dialog");
            vnLastShown = shown;
        }
        if (jp[KeyEvent.VK_SPACE]) vnAdvance();
    }

    static void updPlay(double dt) {
        if (jp[KeyEvent.VK_ESCAPE]) {
            state = ST_SELECT;
            playBgm("bgm_menu");
            stopSfx("sfx_fire");
            stopSfx("sfx_alarm");
            return;
        }
        if (jp[KeyEvent.VK_P]) {
            System.out.println("Player Position -> X: " + (int)px + ", Y: " + (int)py);
            System.out.println("Cursor Position -> X: " + MouseInfo.getPointerInfo().getLocation().x + " Y: " + MouseInfo.getPointerInfo().getLocation().y);
        }
        if (msgT > 0) msgT -= dt;
        if (shake > 0) shake -= dt;
        if (endTimer >= 0) {
            endTimer -= dt;
            if (endTimer < 0) finishStage(endGood, endReason);
            return;
        }
        switch (stage) {
            case 1: updS1(dt); break;
            case 2: updS2(dt); break;
            case 3: updS3(dt); break;
            default: updPlat(dt); break;
        }
    }

    // ---------------- top-down helpers ----------------
    static boolean wallBlocked(double x, double y) {
        for (int i = 0; i < walls.length; i++)
            if (rectHit(x, y, PS, PS, walls[i][0], walls[i][1], walls[i][2], walls[i][3])) return true;
        return false;
    }

    /** self = -1 untuk player, atau indeks NPC. */
    static boolean blocked(double x, double y, int self) {
        if (x < 0 || y < 0 || x + PS > W || y + PS > H) return true;
        if (wallBlocked(x, y)) return true;
        if (npcOn) {
            if (self >= 0 && rectHit(x, y, PS, PS, px, py, PS, PS)) return true;
            for (int i = 0; i < npcN; i++)
                if (i != self && rectHit(x, y, PS, PS, npc[i][NX], npc[i][NY], PS, PS)) return true;
        }
        return false;
    }

    static double stepT;

    static void moveTD(double dt, double speed) {
        double dx = 0, dy = 0;
        if (key(KeyEvent.VK_A) || key(KeyEvent.VK_LEFT)) {dx -= 1; player_direction = "kiri";}
        if (key(KeyEvent.VK_D) || key(KeyEvent.VK_RIGHT)) {dx += 1; player_direction = "kanan";}
        if (key(KeyEvent.VK_W) || key(KeyEvent.VK_UP)) {dy -= 1; player_direction = "atas";}
        if (key(KeyEvent.VK_S) || key(KeyEvent.VK_DOWN)) {dy += 1; player_direction = "bawah";}
        if (dx == 0 && dy == 0) player_spriteNum = 0;
        if (dx == 0 && dy == 0) return;
        double l = Math.hypot(dx, dy);
        double nx = px + dx / l * speed * dt, ny = py + dy / l * speed * dt;
        if (!blocked(nx, py, -1)) px = nx;
        if (!blocked(px, ny, -1)) py = ny;
        stepT -= dt;
        if (player_spriteNum == 0) player_spriteNum = 1;
        if(dx != 0 || dy != 0) player_spriteFps -= dt;
        if (player_spriteFps <= 0) {
            if (player_spriteNum == 4) player_spriteNum = 1;
            else player_spriteNum++;
            player_spriteFps = 0.12;
        }
        
        if (stepT <= 0) {
            stepT = 0.22;
            playSfx("sfx_step");
        }
    }

    static boolean nearPt(double cx, double cy, double rx, double ry) {
        return Math.hypot((px + PS / 2.0 - cx) / rx, (py + PS / 2.0 - cy) / ry) < 1.0;
    }

    // ---------------- STAGE 1 ----------------
    static void initS1() {
        stopSfx("sfx_fire");
        walls = S1_WALLS;
        npcOn = false;
        px = 520;
        py = 560;
        s1HasBucket = false;
        s1HasWater = false;
        s1Drawing = false;
        s1Qte = false;
        Arrays.fill(s1Checked, false);
        s1BucketCrate = rng.nextInt(3);
        s1Fire = FIRE_STAGES;
        s1Greats = 0;
        s1Goods = 0;
        s1Fails = 0;
        s1QteScore = 0;
        s1Depth = 0;
        s1Pause = 0;
        s1Fb = 0;
        timeLeft = S1_TIME_LIMIT;
        say("Cari ember kecil di sekitar toko (E dekat kotak, tong, atau konter dekat Toko Kelontong).", 5);
        playSfx("sfx_fire");
    }

    static void s1StartQte() {
        s1Qte = true;
        s1Needle = 0;
        s1Dir = 1;
        s1Center = rnd(ZONE_GOOD_W / 2 + 0.05, 1 - ZONE_GOOD_W / 2 - 0.05);
        s1Timeout = QTE_TIMEOUT;
    }

    static void s1Resolve(boolean pressed) {
        double d = Math.abs(s1Needle - s1Center) - NEEDLE_W / 2;
        s1Qte = false;
        s1Gap = rnd(QTE_GAP_MIN, QTE_GAP_MAX);
        s1Fb = 0.9;
        if (pressed && d <= ZONE_GREAT_W / 2) {
            s1Depth += GAIN_GREAT;
            s1Greats++;
            s1QteScore += 100;
            s1FbText = "SANGAT BAIK +" + (int) GAIN_GREAT + "m";
            playSfx("sfx_great");
        } else if (pressed && d <= ZONE_GOOD_W / 2) {
            s1Depth += GAIN_GOOD;
            s1Goods++;
            s1QteScore += 50;
            s1FbText = "BAIK +" + (int) GAIN_GOOD + "m";
            playSfx("sfx_good");
        } else {
            s1Pause = FAIL_PAUSE;
            s1Fails++;
            s1FbText = "GAGAL! Tali terjeda " + FAIL_PAUSE + "s";
            playSfx("sfx_fail");
        }
    }

    static void updS1(double dt) {
        timeLeft -= dt;
        stageTime += dt;
        if (s1Fb > 0) s1Fb -= dt;
        if (s1Drawing) {
            if (s1Pause > 0) s1Pause -= dt;
            else s1Depth += BUCKET_SPEED * dt;
            if (s1Qte) {
                s1Needle += s1Dir * NEEDLE_SPEED * dt;
                if (s1Needle >= 1) { s1Needle = 1; s1Dir = -1; }
                if (s1Needle <= 0) { s1Needle = 0; s1Dir = 1; }
                s1Timeout -= dt;
                if (jp[KeyEvent.VK_SPACE]) s1Resolve(true);
                else if (s1Timeout <= 0) s1Resolve(false);
            } else {
                s1Gap -= dt;
                if (s1Gap <= 0) s1StartQte();
            }
            if (s1Depth >= WELL_DEPTH) {
                s1Depth = WELL_DEPTH;
                s1Drawing = false;
                s1Qte = false;
                s1HasWater = true;
                say("Ember penuh air! Bawa ke api lalu tekan E.", 4);
                playSfx("sfx_pickup");
            }
        } else {
            moveTD(dt, s1HasWater ? 140 : 200);
            if (jp[KeyEvent.VK_E]) {
                boolean acted = false;
                if (!s1HasBucket) {
                    for (int i = 0; i < 3 && !acted; i++) {
                        if (!s1Checked[i] && nearPt(S1_CRATES[i][0] + 18, S1_CRATES[i][1] + 18, 55, 55)) {
                            s1Checked[i] = true;
                            acted = true;
                            if (i == s1BucketCrate) {
                                s1HasBucket = true;
                                say("Ember kecil ditemukan! Bawa ke sumur.", 4);
                                playSfx("sfx_pickup");
                            } else {
                                say("Peti ini kosong...", 2);
                            }
                        }
                    }
                }
                if (!acted && nearPt(950, 148, 132, 129)) {
                    acted = true;
                    if (!s1HasBucket) say("Aku butuh ember dulu!", 2);
                    else if (s1HasWater) say("Ember sudah penuh. Bawa ke api!", 2);
                    else {
                        s1Drawing = true;
                        s1Depth = 0;
                        s1Qte = false;
                        s1Gap = 1.2;
                        s1Pause = 0;
                        say("Tarik tali! Tekan SPASI saat jarum di area hijau.", 4);
                    }
                }
                if (!acted && nearPt(236, 557, 222, 162)) {
                    if (s1HasWater && s1Fire > 0) {
                        s1HasWater = false;
                        s1Fire--;
                        s1QteScore += 250;
                        playSfx("sfx_water");
                        say(s1Fire > 0 ? "Api mengecil! Ambil air lagi (" + s1Fire + " tahap tersisa)." : "Api padam!", 3);
                        if (s1Fire == 0) {
                            score = s1QteScore + (int) (timeLeft * 5);
                            startEnd(true, "", "sfx_win");
                        }
                    } else if (!s1HasWater) {
                        say("Butuh air untuk memadamkan!", 2);
                    }
                }
            }
        }
        if (timeLeft <= 0) startEnd(false, "Waktu habis! Api membesar dan melahap padang rumput.", "sfx_explosion");
    }

    // ---------------- STAGE 2 ----------------
    static void initS2() {
        stopSfx("sfx_fire");
        walls = S2_WALLS;
        npcOn = false;
        px = 670;
        py = 500;
        s2Held = 0;
        s2ClothBurned = false;
        s2ClothClosed = false;
        s2LidClosed = false;
        s2Last = false;
        s2Fire = 1;
        timeLeft = S2_TIME_LIMIT;
        say("Panci terbakar! Cari cara memadamkannya. Jangan siram air!", 5);
        playSfx("sfx_fire");
    }

    static void updS2(double dt) {
        timeLeft -= dt;
        stageTime += dt;
        moveTD(dt, 200);
        if (jp[KeyEvent.VK_E]) {
            if (nearPt(342, 184, 65, 69)) {
                if (s2Held == 0) say("Api terlalu besar untuk ditiup! Ambil sesuatu dulu.", 3);
                else if (s2Held == 1) {
                    shake = 0.8;
                    startEnd(false, "Air menyiram minyak panas. Api meledak dan membakar seluruh dapur!", "sfx_explosion");
                } else if (s2Held == 2) {
                    s2Held = 0;
                    s2ClothBurned = true;
                    s2Last = true;
                    s2Fire = 2;
                    timeLeft = Math.min(timeLeft, S2_LAST_CHANCE_TIME);
                    shake = 0.4;
                    say("Kain kering ikut terbakar! Api makin besar. Ini kesempatan terakhir!", 5);
                    playSfx("sfx_warning");
                    playSfx("sfx_fire");
                } else if (s2Held == 3) {
                    score = Math.max(0, 800 + (int) (timeLeft * 10) - (s2Last ? 300 : 0));
                    s2Fire = 0;
                    s2ClothClosed = true;
                    stopSfx("sfx_fire");
                    say("Kain basah menutup panci. Api padam!", 3);
                    startEnd(true, "", "sfx_win");
                } else {
                    score = Math.max(0, 1000 + (int) (timeLeft * 10) - (s2Last ? 300 : 0));
                    s2Fire = 0;
                    s2LidClosed = true;
                    stopSfx("sfx_fire");
                    say("Tutup logam menutup panci. Api langsung padam!", 3);
                    startEnd(true, "", "sfx_win");
                }
            } else if (nearPt(525, 475, 60, 63)) {
                if (s2ClothBurned) say("Kainnya sudah terbakar.", 2);
                else {
                    s2Held = 2;
                    say("Mengambil kain (masih kering).", 2);
                    playSfx("sfx_pickup");
                }
            } else if (nearPt(518, 193, 47, 50)) {
                if (s2Held == 2) {
                    s2Held = 3;
                    say("Kain dibasahi dan diperas. Sekarang tutup panci!", 3);
                    playSfx("sfx_water");
                } else say("Wastafel dapur. Bisa untuk membasahi kain.", 2);
            } else if (nearPt(950, 452, 47, 50)) {
                if (s2Held == 2) {
                    s2Held = 3;
                    say("Kain dibasahi dan diperas. Sekarang tutup panci!", 3);
                    playSfx("sfx_water");
                } else say("Wastafel kamar mandi. Bisa untuk membasahi kain.", 2);
            } else if (nearPt(371, 223, 70, 70)) {
                s2Held = 4;
                say("Mengambil penutup panci logam.", 2);
                playSfx("sfx_pickup");
            } else if (nearPt(1044, 517, 47, 50)) {
                s2Held = 1;
                say("Mengambil gayung berisi air dari bak mandi.", 2);
                playSfx("sfx_pickup");
            }
        }
        if (timeLeft <= 0) startEnd(false, "Waktu habis! Api merambat ke seluruh rumah.", "sfx_explosion");
    }

    // ---------------- STAGE 3 ---------------- TODO
    static void buildRestAreaS3Walls() {
        ArrayList<int[]> w = new ArrayList<int[]>();
        int[][] base = {{308, 108, 715, 114}, {308, 108, 34, 528}, {981, 108, 42, 528}, {308, 532, 582, 105}, {353, 425, 67, 133},
                {506, 317, 266, 109}, {872, 603, 95, 49}, {353, 157, 187, 89}, {735, 157, 97, 90}, {891, 157, 97, 98}, 
                {547, 282, 72, 78}, {660, 282, 73, 78}, {545, 438, 72, 31}, {660, 438, 72, 31}, {955, 532, 65, 105}};
        for (int i = 0; i < base.length; i++) w.add(base[i]);
        S3_WALLS = w.toArray(new int[0][]);
    }

    static void buildOutsideS3Walls() {
        ArrayList<int[]> w = new ArrayList<int[]>();
        int[][] base = {{203, 112, 34, 486}, {1115, 112, 34, 486}, {204, 76, 927, 58}, {204, 502, 365, 98}, {735, 502, 396, 98},
                        {839, 157, 123, 74}, {955, 157, 50, 51}, {1033, 190, 58, 55}, {804, 194, 35, 37}, {865, 286, 45, 35}, 
                        {902, 462, 73, 33}, {1023, 314, 45, 41}, {1074, 327, 35, 53}, {1009, 413, 73, 67}, {1085, 413, 35, 48},
                        {249, 155, 40, 79}, {303, 155, 85, 66}, {402, 170, 113, 44}, {306, 277, 71, 44}, {324, 354, 140, 77},
                        {267, 436, 22, 44}, {550, 170, 38, 36}, {599, 157, 38, 36}, {229, 284, 68, 80}, {538, 603, 201, 50}};
        for (int i = 0; i < base.length; i++) w.add(base[i]);
        S3_WALLS_1 = w.toArray(new int[0][]);
    }

    static boolean s3_first, s3_ambil_barang, s3_tegur;

    static void initS3() {
        toRestAreaS3();
        s3_restArea = true;
        s3_tegur = false;
        s3_fire = false;
        s3_first = false;
        s3_ambil_barang = false;
        px = 619;
        py = 290;
        player_direction = "bawah";
        aparX = 829;
        aparY = 186;
        s3Has = false;
        timeLeft = S3_TIME_LIMIT;
        // say("Cari APAR! Api di luar kantor makin besar.", 5);
        // playSfx("sfx_fire");
        // playSfx("sfx_alarm");
    }

    static void toRestAreaS3() {
        buildRestAreaS3Walls();
        s3_restArea = true;
        walls = S3_WALLS;
        px = 908;
        py = 496;
        player_direction = "atas";

    }
    static void toOutsideS3() {
        buildOutsideS3Walls();
        s3_restArea = false;
        walls = S3_WALLS_1;
        px = 968;
        py = 263;
        player_direction = "bawah";
        if (!s3_first) say("Tunggu, apakah bapak itu sedang merokok terlalu dekat dengan tong yang mudah terbakar?! Sebaiknya aku tegur dia.", 4); s3_first = true;
    }

    static void updS3(double dt) {
        timeLeft -= dt;
        stageTime += dt;
        if (s3_restArea) moveTD(dt, 200);
        else moveTD(dt, 150);
        // if (!s3Has && py > 540) py = 540;
        if (jp[KeyEvent.VK_E] && s3_restArea && !s3Has && nearPt(aparX + 33, aparY + 84, 47, 51)) {
            if (s3_fire) {
                s3Has = true;
                say("APAR didapat! Keluar lewat pintu!", 4);
                playSfx("sfx_pickup");
            }
            else {
                say("Sebuah APAR. Aku tidak boleh menggunakannya untuk bermain.", 2);
            }
        }
        if (jp[KeyEvent.VK_E] && s3_restArea && nearPt(439.95, 256.8, 47.25, 50.7)) {
            s3_ambil_barang = true;
            playSfx("sfx_pickup");
            say("Barang sudah kuambil, aku bisa pulang sekarang.", 3);
        }
        if (jp[KeyEvent.VK_E] && s3_restArea && py > 520) {
            if (s3_ambil_barang) toOutsideS3();
            else if (!s3_ambil_barang) say("Aku harus ambil barangku terlebih dahulu sebelum pulang.", 3);
            
        }
        else if (!s3_restArea) {
            if (jp[KeyEvent.VK_E])
                if (nearPt(980.95, 241.85, 33.75, 33.75)) toRestAreaS3();
                else if (!s3_tegur && nearPt(262.05, 369.25, 41, 41)) {
                    say("Bapaknya terlalu keras kepala, terpaksa aku harus tinggalkan dia. Aku sudah mulai kelelahan.", 4); 
                    s3_tegur = true; 
                }
                else if (s3_fire && s3Has && nearPt(402.6, 406.65, 123.3, 91.55)) {
                    s3_fire = false; 
                    stopSfx("sfx_fire");
                    score = 1000 + (int) (timeLeft * 20);
                    startEnd(true, "", "sfx_win");
                }
            if (!s3_fire && s3_tegur && py > 550) {
                s3_fire = true; 
                timeLeft = 20;
                playSfx("sfx_explosion");
                playSfx("sfx_fire");
                say("Kebakaran! Aku harus memadamkan api itu! Aku ingat ada APAR di dalam rest area.", 4);
            }
            else if (!s3_fire && !s3_tegur && py > 550) {
                say("Aku harus tegur bapak itu terlebih dahulu.", 3);
            }
            
        }
        
        if (timeLeft <= 0) startEnd(false, "Waktu habis! Api membesar.", "sfx_explosion");
    }

    // =====================================================================
    //  PLATFORMER (STAGE 4 & 5)
    // =====================================================================
    static void initPlat(int stg) {
        npcOn = false;
        ppx = 160;
        ppy = GY;
        pvy = 0;
        pGround = true;
        pMaxHp = P_PLAYER_HP[stg];
        pHp = pMaxHp;
        pInv = 0;
        hits = 0;
        tookDamage = false;
        bossMax = P_BOSS_HP[stg];
        bossHp = bossMax;
        bossX = stg == 4 ? 1040 : 1090;
        bossCd = 2.5;
        multiLeft = 0;
        rainLeft = 0;
        lastAtk = -1;
        wallOn = false;
        wallTimer = WALL_FIRST;
        apabX = 300;
        apabY = GY;
        apabVy = 0;
        apabKnock = 0;
        apabGrab = false;
        spraying = false;
        timeLeft = PLAT_TIME_LIMIT;
        for (int i = 0; i < proj.length; i++) proj[i][6] = 0;
        for (int i = 0; i < eru.length; i++) eru[i][4] = 0;
        for (int i = 0; i < haz.length; i++) haz[i][3] = 0;
        for (int i = 0; i < wb.length; i++) wb[i][4] = 0;
        say(stg == 4 ? "Padamkan api raksasa! Hindari serangannya." : "Dorong APAB mendekati api. Tahan klik kiri untuk menyemprot!", 5);
    }

    static void spawnProj(double x, double y, double vx, double vy, double r, int type) {
        for (int i = 0; i < proj.length; i++) {
            if (proj[i][6] == 0) {
                proj[i][0] = x; proj[i][1] = y; proj[i][2] = vx; proj[i][3] = vy; proj[i][4] = r; proj[i][5] = type; proj[i][6] = 1;
                return;
            }
        }
    }

    static void fireAtPlayer() {
        double sx = bossX - 100, sy = GY - 210;
        double ang = Math.atan2(ppy - 45 - sy, ppx - sx);
        double sp = P_FB_SPEED[stage];
        spawnProj(sx, sy, Math.cos(ang) * sp, Math.sin(ang) * sp, 16, 0);
        playSfx("sfx_erupt");
    }

    static void hurt(int dmg) {
        if (pInv > 0 || endTimer >= 0) return;
        pHp -= dmg;
        pInv = 0.9;
        hits++;
        tookDamage = true;
        shake = 0.25;
        playSfx("sfx_hit");
        if (pHp <= 0) {
            pHp = 0;
            startEnd(false, stage == 4 ? "Darah habis! Pak Bupati tumbang di tengah kobaran api." : "Darah habis! Raka tumbang dan api meluas.", "sfx_gameover");
        }
    }

    static void chooseAttack() {
        int kinds = stage == 4 ? 4 : 5;
        int a = rng.nextInt(kinds);
        if (a == lastAtk) a = (a + 1) % kinds;
        lastAtk = a;
        bossCd = P_ATK_CD[stage];
        if (a == 0) fireAtPlayer();
        else if (a == 1) { multiLeft = P_MULTI_N[stage]; multiT = 0; }
        else if (a == 2) {
            int placed = 0;
            for (int i = 0; i < eru.length && placed < P_ERU_N[stage]; i++) {
                if (eru[i][4] == 0) {
                    double ex = clamp(ppx + (placed == 0 ? 0 : rnd(-260, 260)), 100, stage == 4 ? 780 : 920);
                    eru[i][0] = ex; eru[i][1] = P_ERU_WARN[stage]; eru[i][2] = 0; eru[i][3] = P_ERU_R[stage]; eru[i][4] = 1; eru[i][5] = 0;
                    placed++;
                }
            }
            playSfx("sfx_warning");
        } else if (a == 3) {
            rainLeft = P_RAIN_TIME[stage];
            rainT = 0.6;
            spawnProj(bossX, GY - 330, 0, -650, 12, 3);
            playSfx("sfx_erupt");
        } else {
            double sx = bossX - 100, sy = GY - 200;
            double dx = ppx - sx, t = 1.2;
            spawnProj(sx, sy, dx / t, (GY - sy) / t - 500 * t / 2, 14, 2);
            playSfx("sfx_erupt");
        }
    }

    static boolean circleRect(double cx, double cy, double r, double rx, double ry, double rw, double rh) {
        double nx = clamp(cx, rx, rx + rw), ny = clamp(cy, ry, ry + rh);
        return Math.hypot(cx - nx, cy - ny) < r;
    }

    static void updPlat(double dt) {
        timeLeft -= dt;
        stageTime += dt;
        // ---- gerak player ----
        double dir = 0;
        if (key(KeyEvent.VK_A) || key(KeyEvent.VK_LEFT)) dir -= 1; player_direction = "kiri";
        if (key(KeyEvent.VK_D) || key(KeyEvent.VK_RIGHT)) dir += 1; player_direction = "kanan";
        if (dir == 0) player_spriteNum = 0;
        else {
            if (player_spriteNum == 0) player_spriteNum = 1;
            if(dir != 0) player_spriteFps -= dt;
            if (player_spriteFps <= 0) {
                if (player_spriteNum == 4) player_spriteNum = 1;
                else player_spriteNum++;
                player_spriteFps = 0.12;
            }
        }
        double sp = (stage == 5 && apabGrab) ? 130 : 240;
        ppx += dir * sp * dt;
        if (dir != 0) facing = dir > 0 ? 1 : -1;
        if ((jp[KeyEvent.VK_W] || jp[KeyEvent.VK_UP] || jp[KeyEvent.VK_SPACE]) && pGround) {
            pvy = -680;
            pGround = false;
            playSfx("sfx_jump");
        }
        pvy += 1800 * dt;
        ppy += pvy * dt;
        if (ppy >= GY) { ppy = GY; pvy = 0; pGround = true; }
        double maxX = stage == 4 ? 780 : 900;
        if (apabGrab) maxX -= 70;
        ppx = clamp(ppx, 50, maxX);
        camX = clamp((ppx - 250) * 0.15, 0, 60);
        aimX = mx + camX;
        aimY = my;
        if (pInv > 0) pInv -= dt;
        boolean fire = mouseDown || key(KeyEvent.VK_J);

        // ---- senjata ----
        if (stage == 4) {
            shootCd -= dt;
            if (fire && shootCd <= 0) {
                shootCd = APAR_FIRE_RATE;
                double ang = Math.atan2(aimY - (ppy - 60), aimX - ppx) + rnd(-0.04, 0.04);
                for (int i = 0; i < wb.length; i++) {
                    if (wb[i][4] == 0) {
                        wb[i][0] = ppx + Math.cos(ang) * 30; wb[i][1] = ppy - 60 + Math.sin(ang) * 30;
                        wb[i][2] = Math.cos(ang) * 720; wb[i][3] = Math.sin(ang) * 720; wb[i][4] = 1;
                        break;
                    }
                }
                if (rng.nextInt(4) == 0) playSfx("sfx_spray");
            }
            for (int i = 0; i < wb.length; i++) {
                if (wb[i][4] == 0) continue;
                wb[i][0] += wb[i][2] * dt;
                wb[i][1] += wb[i][3] * dt;
                wb[i][3] += 250 * dt;
                if (wb[i][1] > GY || wb[i][0] > W + 50 || wb[i][0] < -50 || wb[i][1] < -50) wb[i][4] = 0;
                else if (Math.abs(wb[i][0] - bossX) < 105 && wb[i][1] > GY - 320 && wb[i][1] < GY) {
                    wb[i][4] = 0;
                    bossHp -= 1;
                }
            }
        } else {
            if (jp[KeyEvent.VK_E]) {
                if (apabGrab) apabGrab = false;
                else if (Math.abs(ppx + 70 - apabX) < 120 && apabY >= GY - 2) {
                    apabGrab = true;
                    ppx = clamp(apabX - 70, 50, 830);
                    playSfx("sfx_pickup");
                }
            }
            apabVy += 1800 * dt;
            apabY += apabVy * dt;
            if (apabY >= GY) { apabY = GY; apabVy = 0; }
            if (apabGrab) apabX = ppx + 70;
            if (Math.abs(apabKnock) > 1) {
                if (apabGrab) ppx += apabKnock * dt;
                else apabX += apabKnock * dt;
                apabKnock -= Math.signum(apabKnock) * Math.min(Math.abs(apabKnock), 900 * dt);
            } else apabKnock = 0;
            apabX = clamp(apabX, 40, 960);
            spraying = apabGrab && fire && apabY >= GY - 2;
            if (spraying) {
                sprayDir = aimX >= apabX ? 1 : -1;
                ppx -= sprayDir * APAB_RECOIL * dt;
                sprayLen = 600;
                if (sprayDir > 0 && bossX > apabX && bossX - apabX < 750) {
                    bossHp -= APAB_DPS * dt;
                    sprayLen = Math.min(600, bossX - 90 - apabX);
                } else if (sprayDir < 0 && wallOn && wallX < apabX && apabX - wallX < 600) {
                    wallHp -= 40 * dt;
                    sprayLen = apabX - wallX;
                    if (wallHp <= 0) { wallOn = false; wallTimer = WALL_EVERY; say("Dinding api padam!", 2); playSfx("sfx_win"); }
                }
                if (rng.nextInt(10) == 0) playSfx("sfx_spray");
            }
            // dinding api
            if (!wallOn) {
                wallTimer -= dt;
                if (wallTimer <= 0) { wallOn = true; wallX = 0; wallHp = WALL_HP; say("Dinding api! Semprot ke KIRI dengan APAB!", 3); playSfx("sfx_warning"); }
            } else {
                wallX += WALL_SPEED * dt;
                if (wallX + 30 >= ppx - 18) {
                    wallDmg += 18 * dt;
                    if (wallDmg >= 1) { pHp -= (int) wallDmg; wallDmg -= (int) wallDmg; }
                    tookDamage = true;
                    if (pHp <= 0) { pHp = 0; startEnd(false, "Dinding api menelan Raka. Kobaran meluas.", "sfx_gameover"); }
                }
            }
        }

        // ---- AI boss ----
        bossCd -= dt;
        if (multiLeft > 0) {
            multiT -= dt;
            if (multiT <= 0) { fireAtPlayer(); multiLeft--; multiT = P_MULTI_GAP[stage]; }
        }
        if (rainLeft > 0) {
            rainLeft -= dt;
            rainT -= dt;
            if (rainT <= 0) {
                rainT = P_RAIN_GAP[stage];
                spawnProj(clamp(ppx + rnd(-260, 260), 40, W - 40), -20, 0, P_DROP_SPEED[stage], 13, 1);
            }
        }
        if (bossCd <= 0 && multiLeft == 0 && rainLeft <= 0) chooseAttack();

        // ---- proyektil ----
        for (int i = 0; i < proj.length; i++) {
            double[] p = proj[i];
            if (p[6] == 0) continue;
            int type = (int) p[5];
            if (type == 2) p[3] += 500 * dt;
            p[0] += p[2] * dt;
            p[1] += p[3] * dt;
            if (type == 3) { if (p[1] < -30) p[6] = 0; continue; }
            if (p[0] < -60 || p[0] > W + 60) { p[6] = 0; continue; }
            if (type == 1 && p[1] >= GY) { p[6] = 0; continue; }
            if (type == 2 && p[1] >= GY) {
                p[6] = 0;
                for (int h = 0; h < haz.length; h++)
                    if (haz[h][3] == 0) { haz[h][0] = p[0]; haz[h][1] = 220; haz[h][2] = 4; haz[h][3] = 1; break; }
                continue;
            }
            if (stage == 5 && circleRect(p[0], p[1], p[4], apabX - 22, apabY - 90, 44, 90)) {
                p[6] = 0;
                if (type != 1) apabKnock = -340;
                // playSfx("sfx_hit");
                continue;
            }
            if (circleRect(p[0], p[1], p[4], ppx - 18, ppy - 84, 36, 84)) {
                p[6] = 0;
                hurt(type == 0 ? P_DMG_FB[stage] : (type == 1 ? P_DMG_DROP[stage] : 8));
            }
        }
        // ---- hamburan tanah ----
        for (int i = 0; i < eru.length; i++) {
            double[] e = eru[i];
            if (e[4] == 0) continue;
            e[1] -= dt;
            if (e[2] == 0 && e[1] <= 0) {
                e[2] = 1;
                e[1] = 0.7;
                shake = 0.3;
                playSfx("sfx_erupt");
                if (stage == 5 && Math.abs(apabX - e[0]) < e[3] + 20 && apabY >= GY - 5) apabVy = -700;
            } else if (e[2] == 1) {
                if (e[5] == 0 && Math.abs(ppx - e[0]) < e[3] + 12 && ppy > GY - 45) {
                    e[5] = 1;
                    hurt(P_DMG_ERU[stage]);
                }
                if (e[1] <= 0) e[4] = 0;
            }
        }
        // ---- jejak api (spit) ----
        for (int i = 0; i < haz.length; i++) {
            if (haz[i][3] == 0) continue;
            haz[i][2] -= dt;
            if (haz[i][2] <= 0) haz[i][3] = 0;
            else if (Math.abs(ppx - haz[i][0]) < haz[i][1] / 2 && ppy > GY - 30) hurt(8);
        }

        if (bossHp <= 0 && endTimer < 0) {
            bossHp = 0;
            score = (int) ((1000 + timeLeft * 10 + pHp * 5 + (tookDamage ? 0 : 1500)) * (stage == 5 ? 1.5 : 1));
            startEnd(true, "", "sfx_win");
        } else if (timeLeft <= 0) {
            startEnd(false, "Waktu habis! Api besar meluas tak terkendali.", "sfx_gameover");
        }
    }

    // =====================================================================
    //  RENDER
    // =====================================================================
    static Font fnt(int size, boolean bold) { return new Font("SansSerif", bold ? Font.BOLD : Font.PLAIN, size); }

    static void text(Graphics2D g, String s, int x, int y, int size, boolean bold, Color c) {
        g.setFont(fnt(size, bold));
        g.setColor(new Color(0, 0, 0, 160));
        g.drawString(s, x + 2, y + 2);
        g.setColor(c);
        g.drawString(s, x, y);
    }

    static void textC(Graphics2D g, String s, int cx, int y, int size, boolean bold, Color c) {
        g.setFont(fnt(size, bold));
        int w = g.getFontMetrics().stringWidth(s);
        text(g, s, cx - w / 2, y, size, bold, c);
    }

    static int wrap(Graphics2D g, String t, int x, int y, int maxW, int lh) {
        FontMetrics fm = g.getFontMetrics();
        String[] words = t.split(" ");
        String line = "";
        for (int i = 0; i < words.length; i++) {
            String test = line.isEmpty() ? words[i] : line + " " + words[i];
            if (fm.stringWidth(test) > maxW && !line.isEmpty()) {
                g.drawString(line, x, y);
                y += lh;
                line = words[i];
            } else line = test;
        }
        g.drawString(line, x, y);
        return y;
    }

    static boolean button(Graphics2D g, int id, String label, int x, int y, int w, int h, boolean en) {
        boolean hov = en && mx >= x && mx <= x + w && my >= y && my <= y + h;
        if (bn < bid.length) {
            bx[bn] = x; by[bn] = y; bw[bn] = w; bh[bn] = h; bid[bn] = id; ben[bn] = en; bn++;
        }
        g.setColor(!en ? new Color(60, 60, 60, 220) : (hov ? new Color(230, 120, 30) : new Color(150, 60, 20, 230)));
        g.fillRoundRect(x, y, w, h, 16, 16);
        g.setColor(en ? new Color(255, 210, 140) : new Color(110, 110, 110));
        g.drawRoundRect(x, y, w, h, 16, 16);
        g.setFont(fnt(Math.min(24, h - 10), true));
        FontMetrics fm = g.getFontMetrics();
        g.setColor(en ? Color.WHITE : new Color(140, 140, 140));
        g.drawString(label, x + (w - fm.stringWidth(label)) / 2, y + (h + fm.getAscent() - fm.getDescent()) / 2);
        return hov;
    }

    static void flame(Graphics2D g, double x, double y, double s) {
        BufferedImage im = img("vfx/fx_fire");
        if (im != null) {
            double fl = 1 + Math.sin(globalT * 12 + x * 0.1) * 0.1;   // flicker
            int w = (int) (s * 0.7 * fl), h = (int) (s * fl);
            g.drawImage(im, (int) (x - w / 2.0), (int) (y - h), w, h, null);
            return;
        }
        double fl = 1 + Math.sin(globalT * 12 + x * 0.1) * 0.1;
        g.setColor(new Color(255, 90, 20, 210));
        g.fillOval((int) (x - s * 0.35 * fl), (int) (y - s * fl), (int) (s * 0.7 * fl), (int) (s * fl));
        g.setColor(new Color(255, 180, 40, 225));
        g.fillOval((int) (x - s * 0.24 * fl), (int) (y - s * 0.75 * fl), (int) (s * 0.48 * fl), (int) (s * 0.75 * fl));
        g.setColor(new Color(255, 240, 160, 235));
        g.fillOval((int) (x - s * 0.12 * fl), (int) (y - s * 0.45 * fl), (int) (s * 0.24 * fl), (int) (s * 0.45 * fl));
    }

    static void flamePanci(Graphics2D g, double x, double y, double s) {
        BufferedImage im = img("vfx/panci/panci_terbakar");
        double fl = 1 + Math.sin(globalT * 12 + x * 0.1) * 0.1;   // flicker
        int w = (int) (s * 0.7 * fl), h = (int) (s * fl);
        g.drawImage(im, (int) (x - w / 2.0), (int) (y - h), w, h, null);
        return;
    }

    static void drawBg(Graphics2D g, String name) {
        BufferedImage im = img("scenes/" + name);
        if (im != null) {
            g.drawImage(im, 0, 0, W, H, null);
            return;
        }
        Color c1, c2;
        switch (name) {
            case "jalan": c1 = new Color(130, 190, 235); c2 = new Color(110, 170, 90); break;
            case "padang": c1 = new Color(255, 190, 120); c2 = new Color(150, 170, 70); break;
            case "rumah": c1 = new Color(240, 220, 190); c2 = new Color(170, 130, 90); break;
            case "dapur": c1 = new Color(230, 225, 210); c2 = new Color(150, 150, 140); break;
            case "kantor": c1 = new Color(200, 215, 230); c2 = new Color(150, 160, 175); break;
            case "luarkantor": c1 = new Color(140, 190, 230); c2 = new Color(120, 120, 125); break;
            case "balai": c1 = new Color(230, 225, 200); c2 = new Color(170, 150, 110); break;
            case "desa": c1 = new Color(255, 200, 150); c2 = new Color(110, 150, 80); break;
            case "hutanapi": c1 = new Color(60, 20, 10); c2 = new Color(200, 70, 20); break;
            case "posko": c1 = new Color(90, 120, 150); c2 = new Color(60, 80, 60); break;
            case "menu": c1 = new Color(30, 10, 10); c2 = new Color(150, 50, 15); break;
            default: c1 = new Color(15, 15, 25); c2 = new Color(40, 20, 20); break;
        }
        g.setPaint(new GradientPaint(0, 0, c1, 0, H, c2));
        g.fillRect(0, 0, W, H);
        g.setPaint(null);
        g.setFont(fnt(12, false));
        g.setColor(new Color(255, 255, 255, 80));
        g.drawString("placeholder: assets/images/bg_" + name + ".png", 12, H - 8);
    }

    static void render(Graphics2D g) {
        switch (state) {
            case ST_MENU: drawMenu(g); break;
            case ST_SELECT: drawSelect(g); break;
            case ST_SETTINGS: drawSettings(g); break;
            case ST_VN: drawVN(g); break;
            case ST_PLAY: drawPlay(g); break;
            case ST_RESULT: drawResult(g); break;
            case ST_STATS: drawStats(g); break;
            case ST_DELETE: drawDelete(g); break;
            default: break;
        }
    }

    static void drawMenuBg(Graphics2D g) {
        drawBg(g, "menu");
        for (int i = 0; i < 16; i++) flame(g, 40 + i * 80 + Math.sin(i * 3.1) * 20, H + 10, 130 + 60 * Math.abs(Math.sin(i * 1.7 + globalT)));
    }

    static void drawMenu(Graphics2D g) {
        drawMenuBg(g);
        textC(g, "ASAP DAN ARANG", W / 2, 190, 78, true, new Color(255, 200, 90));
        textC(g, "Dari percikan kecil hingga kobaran hutan", W / 2, 235, 22, false, Color.WHITE);
        button(g, B_PLAY, "MAIN", W / 2 - 130, 300, 260, 60, true);
        button(g, B_SETTINGS, "PENGATURAN", W / 2 - 130, 380, 260, 60, true);
        button(g, B_EXIT, "KELUAR", W / 2 - 130, 460, 260, 60, true);
        if (hasProgress()) button(g, B_DELETE, "Hapus Save", 20, 20, 170, 40, true);
        if (hasProgress()) button(g, B_STATS, "Statistik", W - 190, 20, 170, 40, true);
    }

    static void drawSelect(Graphics2D g) {
        drawMenuBg(g);
        textC(g, "PILIH STAGE", W / 2, 90, 50, true, Color.WHITE);
        String[] nm = {"Api di Padang Rumput", "Panci di Dapur", "Kebakaran Kantor", "Bupati vs Api Raksasa", "Relawan Melawan Api"};
        for (int i = 0; i < 5; i++) {
            int x = 40 + i * 245, y = 150, w = 220, h = 380;
            boolean open = i + 1 <= unlocked;
            g.setColor(open ? new Color(40, 20, 15, 220) : new Color(30, 30, 30, 220));
            g.fillRoundRect(x, y, w, h, 20, 20);
            g.setColor(open ? new Color(255, 170, 60) : new Color(90, 90, 90));
            g.drawRoundRect(x, y, w, h, 20, 20);
            textC(g, "STAGE " + (i + 1), x + w / 2, y + 50, 30, true, open ? Color.WHITE : Color.GRAY);
            g.setFont(fnt(16, false));
            g.setColor(open ? new Color(255, 220, 170) : Color.GRAY);
            wrap(g, nm[i], x + 16, y + 90, w - 32, 22);
            if (open) {
                textC(g, "Skor: " + highScore[i + 1], x + w / 2, y + 190, 20, false, Color.WHITE);
                textC(g, "Tercepat: " + (bestTime[i + 1] > 0 ? fmt(bestTime[i + 1]) : "-"), x + w / 2, y + 220, 20, false, Color.WHITE);
                textC(g, "Game over: " + deaths[i + 1], x + w / 2, y + 250, 18, false, new Color(255, 150, 130));
                button(g, B_STAGE + i, "MULAI", x + 30, y + h - 70, w - 60, 46, true);
            } else {
                textC(g, "TERKUNCI", x + w / 2, y + 210, 26, true, Color.GRAY);
                textC(g, "Selesaikan Stage " + i, x + w / 2, y + 245, 16, false, Color.GRAY);
                button(g, B_STAGE + i, "TERKUNCI", x + 30, y + h - 70, w - 60, 46, false);
            }
        }
        button(g, B_BACK, "KEMBALI", 20, H - 70, 160, 46, true);
    }

    static void drawSettings(Graphics2D g) {
        drawMenuBg(g);
        textC(g, "PENGATURAN", W / 2, 120, 50, true, Color.WHITE);
        String[] nm = {"Volume Utama", "Volume Efek Suara (SFX)", "Volume Musik (BGM)"};
        float[] v = {volMaster, volSfx, volBgm};
        for (int i = 0; i < 3; i++) {
            int sy = 250 + i * 90;
            text(g, nm[i] + "  " + Math.round(v[i] * 100) + "%", 440, sy - 22, 22, false, Color.WHITE);
            g.setColor(new Color(60, 40, 30));
            g.fillRoundRect(440, sy - 6, 400, 12, 12, 12);
            g.setColor(new Color(255, 150, 40));
            g.fillRoundRect(440, sy - 6, (int) (400 * v[i]), 12, 12, 12);
            g.setColor(Color.WHITE);
            g.fillOval(440 + (int) (400 * v[i]) - 12, sy - 12, 24, 24);
        }
        button(g, B_BACK, "KEMBALI", W / 2 - 100, 560, 200, 54, true);
    }

    static void drawStats(Graphics2D g) {
        drawMenuBg(g);
        g.setColor(new Color(0, 0, 0, 170));
        g.fillRoundRect(340, 90, 600, 520, 24, 24);
        textC(g, "STATISTIK", W / 2, 150, 44, true, Color.WHITE);
        int y = 210;
        text(g, "Total Game Over : " + totalDeaths(), 380, y, 24, false, Color.WHITE); y += 40;
        double fr = fastestRun();
        text(g, "Tercepat tamatkan game (jumlah waktu terbaik Stage 1-5): " + (fr > 0 ? fmt(fr) : "belum tamat"), 380, y, 16, false, Color.WHITE); y += 40;
        text(g, "Total Highscore : " + totalScore(), 380, y, 24, false, Color.WHITE); y += 50;
        for (int i = 1; i <= 5; i++) {
            text(g, "Stage " + i + ":  skor " + highScore[i] + "   waktu " + (bestTime[i] > 0 ? fmt(bestTime[i]) : "-") + "   game over " + deaths[i], 380, y, 18, false, new Color(255, 220, 170));
            y += 34;
        }
        button(g, B_BACK, "KEMBALI", W / 2 - 100, 540, 200, 50, true);
    }

    static void drawDelete(Graphics2D g) {
        drawMenuBg(g);
        g.setColor(new Color(0, 0, 0, 190));
        g.fillRoundRect(340, 200, 600, 300, 24, 24);
        textC(g, "HAPUS SAVE FILE?", W / 2, 270, 38, true, new Color(255, 120, 100));
        textC(g, "Semua progres, skor, dan statistik akan hilang permanen.", W / 2, 320, 20, false, Color.WHITE);
        boolean ok = delT <= 0;
        button(g, B_CONFIRM, ok ? "HAPUS" : "HAPUS (" + (int) Math.ceil(delT) + ")", W / 2 - 230, 390, 200, 54, ok);
        button(g, B_CANCEL, "BATAL", W / 2 + 30, 390, 200, 54, true);
    }

    // ---------------- VISUAL NOVEL ----------------
    static final int PW = 360, PH = 540;

    static void drawPortrait(Graphics2D g, String key, int x, int y, boolean active) {
        BufferedImage tmp = new BufferedImage(PW, PH, BufferedImage.TYPE_INT_ARGB);
        Graphics2D t = tmp.createGraphics();
        t.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        BufferedImage im = img("chars/char_" + key);
        if (im != null) t.drawImage(im, 0, 0, PW, PH, null);
        else {
            System.err.println("Cannot find asset for " + key + "!");
        }
        if (!active) {
            t.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_ATOP, 0.62f));
            t.setColor(Color.BLACK);
            t.fillRect(0, 0, PW, PH);
        }
        t.dispose();
        double s = active ? 1.05 : 0.94;
        int w = (int) (PW * s), h = (int) (PH * s);
        g.drawImage(tmp, x + (PW - w) / 2, y + (active ? -12 : 26) + (PH - h) / 2, w, h, null);
    }

    static void drawVN(Graphics2D g) {
        String[] ln = vnLines[vnIdx];
        drawBg(g, ln[2]);
        g.setColor(new Color(0, 0, 0, 50));
        g.fillRect(0, 0, W, H);
        String spk = ln[0], l = ln[3], r = ln[4];
        if (!l.equals("-")) drawPortrait(g, l, 90, 90, spk.equals(l));
        if (!r.equals("-")) drawPortrait(g, r, W - 90 - PW, 90, spk.equals(r));
        g.setColor(new Color(0, 0, 0, 200));
        g.fillRoundRect(50, 500, 1180, 190, 24, 24);
        g.setColor(new Color(255, 190, 90));
        g.drawRoundRect(50, 500, 1180, 190, 24, 24);
        if (!spk.isEmpty()) {
            g.setColor(charColor(spk));
            g.fillRoundRect(70, 466, 280, 40, 14, 14);
            g.setColor(Color.WHITE);
            g.setFont(fnt(22, true));
            g.drawString(charName(spk), 86, 495);
        }
        g.setFont(fnt(25, false));
        g.setColor(spk.isEmpty() ? new Color(220, 220, 235) : Color.WHITE);
        int n = (int) Math.min(vnChars, ln[1].length());
        wrap(g, ln[1].substring(0, n), 80, 550, 1120, 36);
        if (n >= ln[1].length() && ((int) (globalT * 2)) % 2 == 0) {
            g.setColor(new Color(255, 200, 100));
            g.fillPolygon(new int[]{1190, 1210, 1200}, new int[]{660, 660, 675}, 3);
        }
        text(g, "Klik / SPASI untuk lanjut   (" + (vnIdx + 1) + "/" + vnLines.length + ")", 24, 32, 16, false, new Color(255, 255, 255, 200));
        if (scenePlayed[vnScene]) button(g, B_SKIP, "SKIP >>", W - 170, 20, 150, 40, true);
    }

    // ---------------- RESULT ----------------
    static void drawResult(Graphics2D g) {
        drawBg(g, lastGood ? "desa" : "hutanapi");
        g.setColor(new Color(0, 0, 0, 190));
        g.fillRoundRect(340, 130, 600, 460, 24, 24);
        String title;
        if (stage == 5) title = lastGood ? "TAMAT - GOOD ENDING" : "TAMAT - BAD ENDING";
        else title = lastGood ? "STAGE " + stage + " SELESAI!" : "GAME OVER";
        textC(g, title, W / 2, 200, 44, true, lastGood ? new Color(140, 255, 160) : new Color(255, 120, 100));
        int y = 270;
        if (lastGood) {
            textC(g, "Skor: " + lastScore + (newScoreRec ? "   (REKOR BARU!)" : ""), W / 2, y, 26, false, Color.WHITE); y += 42;
            textC(g, "Waktu gameplay: " + fmt(lastTime) + (newTimeRec ? "   (TERCEPAT!)" : ""), W / 2, y, 26, false, Color.WHITE); y += 42;
            textC(g, "Highscore stage: " + highScore[stage], W / 2, y, 22, false, new Color(255, 220, 170)); y += 36;
            if (stage < 5) textC(g, "Stage " + (stage + 1) + " terbuka!", W / 2, y, 22, true, new Color(255, 220, 120));
            else textC(g, "Terima kasih sudah bermain!", W / 2, y, 22, true, new Color(255, 220, 120));
        } else {
            textC(g, "Kamu harus mendapat Good Ending untuk lanjut.", W / 2, y, 22, false, Color.WHITE); y += 40;
            textC(g, "Total game over stage ini: " + deaths[stage], W / 2, y, 22, false, new Color(255, 170, 150));
        }
        int by0 = 470;
        if (lastGood && stage < 5) {
            button(g, B_NEXT, "STAGE " + (stage + 1), 380, by0, 230, 56, true);
            button(g, B_MENU, "MENU UTAMA", 670, by0, 230, 56, true);
        } else if (lastGood) {
            button(g, B_MENU, "MENU UTAMA", W / 2 - 115, by0, 230, 56, true);
        } else {
            button(g, B_RETRY, "ULANGI STAGE " + stage, 380, by0, 230, 56, true);
            button(g, B_SELECT, "PILIH STAGE", 670, by0, 230, 56, true);
        }
    }

    // ---------------- GAMEPLAY ----------------
    static void hud(Graphics2D g, String objective) {
        g.setColor(new Color(0, 0, 0, 150));
        g.fillRect(0, 0, W, 40);
        text(g, "STAGE " + stage, 16, 28, 22, true, Color.WHITE);
        text(g, objective, 140, 28, 18, false, new Color(255, 220, 160));
        text(g, "Waktu " + fmt(timeLeft), W - 150, 28, 22, true, timeLeft < 15 ? new Color(255, 90, 80) : Color.WHITE);
        if (msgT > 0) {
            g.setFont(fnt(20, true));
            int w = g.getFontMetrics().stringWidth(msg) + 40;
            g.setColor(new Color(0, 0, 0, 190));
            g.fillRoundRect(W / 2 - w / 2, 56, w, 40, 14, 14);
            textC(g, msg, W / 2, 83, 20, true, Color.WHITE);
        }
    }

    static void drawPlayerTD(Graphics2D g) { // TODO
        BufferedImage im = img("chars/Raka/raka_" + player_direction + "_frame_" + player_spriteNum);
        if (im != null) {
            if (stage == 3)
                if (s3_restArea) g.drawImage(im, (int)px - 30, (int)py - 50, PS + 62, PS + 102, null);
                else g.drawImage(im, (int)px - 30, (int)py - 50, PS + 32, PS + 72, null);
            else g.drawImage(im, (int)px - 30, (int)py - 50, PS + 62, PS + 102, null);
            
        }
        else {
            System.err.println("Cannot find asset for TD Raka!");
        }
    }

    static void drawPlay(Graphics2D g) {
        applyShake(g);
        switch (stage) {
            case 1: drawS1(g); break;
            case 2: drawS2(g); break;
            case 3: drawS3(g); break;
            default: drawPlat(g); break;
        }
    }

    static void applyShake(Graphics2D g) {
        if (shake > 0 && stage < 4) g.translate(rnd(-4, 4), rnd(-4, 4));
    }

    static void drawS1(Graphics2D g) {
        BufferedImage im = img("stages/bg_stage-1");
        g.drawImage(im, 0, 0, W, H, null);

        // api
        int vis = s1Fire * 3;
        for (int i = 0; i < vis; i++) flame(g, S1_FIREPOS[i][0], S1_FIREPOS[i][1] + 40, 80 + (s1Fire - 1) * 20);
        if (s1Fire > 0) textC(g, "Tahap api: " + s1Fire + "/" + FIRE_STAGES, 215, 700, 18, true, Color.WHITE);
        drawPlayerTD(g);
        
        if (s1HasBucket) {
            sprite(g,"items/fx_ember_kosong", (int)px + 6, (int)py - 20, 16*3, 14*5);
        }

        if (s1HasWater) {
            sprite(g,"items/fx_ember_isi", (int)px + 6, (int)py - 20, 16*3, 14*5);
        }

        hud(g, s1HasBucket ? (s1HasWater ? "Bawa air ke api (E)!" : "Ke sumur (E) lalu tarik air") : "Cari ember di sekitar toko (E)");
        text(g, "Skor " + s1QteScore, 16, 70, 18, false, Color.WHITE);
        if (s1Drawing) drawQte(g);
        if (s1Fb > 0) textC(g, s1FbText, W / 2, 570, 30, true, new Color(255, 240, 120));
    }

    static void drawQte(Graphics2D g) {
        int x = 390, y = 610, w = 500, h = 34;
        g.setColor(new Color(0, 0, 0, 170));
        g.fillRoundRect(x - 20, y - 50, w + 40, h + 80, 18, 18);
        g.setColor(Color.WHITE);
        g.fillRect(x, y, w, h);
        if (s1Qte || true) {
            g.setColor(new Color(140, 235, 140));
            g.fillRect(x + (int) ((s1Center - ZONE_GOOD_W / 2) * w), y, (int) (ZONE_GOOD_W * w), h);
            g.setColor(new Color(15, 100, 45));
            g.fillRect(x + (int) ((s1Center - ZONE_GREAT_W / 2) * w), y, (int) (ZONE_GREAT_W * w), h);
        }
        if (s1Qte) {
            g.setColor(Color.BLACK);
            g.fillRect(x + (int) ((s1Needle - NEEDLE_W / 2) * w), y - 6, Math.max(3, (int) (NEEDLE_W * w)), h + 12);
            textC(g, "TEKAN SPASI!", W / 2, y - 14, 20, true, Color.WHITE);
        } else {
            textC(g, "Bersiap... " + (s1Pause > 0 ? "(tali terjeda)" : ""), W / 2, y - 14, 18, false, new Color(220, 220, 220));
        }
        textC(g, "Putih = Gagal   Hijau muda = Baik   Hijau tua = Sangat Baik", W / 2, y + h + 22, 14, false, Color.WHITE);
        // gauge sumur
        int gx = 1180, gy = 130, gh = 420;
        g.setColor(new Color(0, 0, 0, 170));
        g.fillRoundRect(gx - 20, gy - 40, 80, gh + 90, 14, 14);
        g.setColor(new Color(40, 70, 120));
        g.fillRect(gx, gy, 36, gh);
        g.setColor(new Color(100, 170, 255));
        g.fillRect(gx, gy + gh - (int) (s1Depth / WELL_DEPTH * gh), 36, (int) (s1Depth / WELL_DEPTH * gh));
        sprite(g,"items/fx_ember_isi", gx - 6, gy + gh - (int) (s1Depth / WELL_DEPTH * gh) - 40, 16*3, 14*5);
        textC(g, String.format("%.1f / %.0f m", s1Depth, WELL_DEPTH), gx + 18, gy + gh + 26, 16, true, Color.WHITE);
    }

    static void drawS2(Graphics2D g) { 
        BufferedImage im = img("stages/bg_stage-2");
        g.drawImage(im, 0, 0, W, H, null);

        // for (int i = 0; i < walls.length; i++) g.fillRect(walls[i][0], walls[i][1], walls[i][2], walls[i][3]);

        // Kain
        if (!s2ClothBurned && s2Held != 2 && s2Held != 3) sprite(g,"items/fx_kain_kering", 495, 462, 60, 54);
        if (s2Held == 2) sprite(g,"items/fx_kain_kering", (int)px + 6, (int)py, 60, 54);
        if (!s2ClothClosed && s2Held == 3) sprite(g,"items/fx_kain_basah", (int)px + 6, (int)py, 60, 54);

        //
        if (!s2LidClosed && s2Held != 4) sprite(g,"items/fx_tutup_panci", 370, 256, 70, 64);
        if (!s2LidClosed && s2Held == 4) sprite(g,"items/fx_tutup_panci", (int)px + 6, (int)py, 70, 64);

        // Panci
        if (s2Fire > 0) {
            flamePanci(g, 340, 185, 90 + s2Fire * 60);
        }
        if (s2ClothClosed) {
            sprite(g,"vfx/panci/panci_kain", 280, 75, 120, 100);
        }
        if (s2LidClosed) {
            sprite(g,"vfx/panci/panci_tutup", 280, 75, 120, 100);
        }

        // Gayung
        if (s2Held != 1) sprite(g,"items/fx_gayung_berisi", 1035, 477, 70, 70);
        if (s2Held == 1) sprite(g,"items/fx_gayung_berisi", (int)px + 6, (int)py, 70, 70);

        drawPlayerTD(g);
        String[] hn = {"-", "Gayung berair", "Kain (kering)", "Kain (basah)", "Tutup panci logam"};
        hud(g, "Padamkan api di panci!   Memegang: " + hn[s2Held]);
        if (s2Fire > 0 && endTimer >= 0 && !endGood) {
            g.setColor(new Color(255, 120, 20, 170));
            g.fillRect(0, 0, W, H);
        }
    }

    static void drawS3(Graphics2D g) { // TODO
        BufferedImage im;
        if (s3_restArea) im = img("stages/bg_stage1-3");
        else im = img("stages/bg_stage-3");
        g.drawImage(im, 0, 0, W, H, null);

        // wall (untuk developing)
        // g.setColor(new Color(0, 0, 0, 128));
        // for (int i = 0; i < walls.length; i++) g.fillRect(walls[i][0], walls[i][1], walls[i][2], walls[i][3]);

        // api luar
        if (!s3_restArea && s3_fire) {
            double fs = 70 + 190 * Math.min(1, stageTime / S3_TIME_LIMIT);
            flame(g, 385, 418, fs * 1.5);
            flame(g, 343, 431, fs);
            flame(g, 435, 431, fs * 1.2);
        }
        // APAR
        if (!s3Has && s3_restArea) {
            sprite(g,"items/fx_APAR", (int)aparX, (int)aparY, 66, 96);
        }
        if (s3Has && s3_restArea) sprite(g,"items/fx_APAR", (int)px, (int)py - 20, 66, 96);
        else if (s3Has && !s3_restArea) sprite(g,"items/fx_APAR", (int)px, (int)py - 20, 36, 66);

        // char warga
        double bob = Math.sin(globalT * 12) * 8;
        if(!s3_restArea) 
            if (!s3_fire) sprite(g, "chars/char_warga_rokok", 229, 284, PS + 62, PS + 82);
            else sprite(g, "chars/char_warga_panik", 229, 284 - bob, PS + 62, PS + 82 + bob);

        drawPlayerTD(g);
        if (!s3_ambil_barang && !s3_fire && s3_restArea) hud(g, "Ambil barangmu di loker tengah (Tekan E untuk ambil)");
        else if (s3_ambil_barang && !s3_fire && s3_restArea) hud(g, "Keluar lewat pintu (Tekan E jika sudah mendekati pintu keluar)");
        else if (s3_ambil_barang && !s3_fire && !s3_restArea) hud(g, !s3_tegur ? "Tegur bapak itu! (Tekan E untuk menegur bapak secara empat mata(saling berhadapan))" : "Tinggalkan bapak itu dan pulang lewat gerbang");
        else if (s3_fire) hud(g, s3Has ? "Keluar dan Padamkan Api! (Tekan E untuk padamkan api)" : "Cari APAR di Rest Area! (E untuk ambil)");
        else if (!s3_fire && s3Has) hud(g, "Api telah dipadamkan!");
    }

    // ---------------- PLATFORMER DRAW ----------------
    static void drawPlat(Graphics2D g) { // TODO input miniboss asset
        BufferedImage im = img("stages/bg_stage-4");
        g.drawImage(im, 0, 0, W, H, null);

        // double sx = shake > 0 ? rnd(-5, 5) : 0, sy = shake > 0 ? rnd(-5, 5) : 0;
        
        // hamburan
        for (int i = 0; i < eru.length; i++) {
            if (eru[i][4] == 0) continue;
            double ex = eru[i][0], r = eru[i][3];
            if (eru[i][2] == 0) {
                double prog = 1 - eru[i][1] / P_ERU_WARN[stage];
                int a = (int) (80 + 120 * Math.abs(Math.sin(globalT * 8)));
                g.setColor(new Color(255, 0, 0, 40 + (int) (prog * 90)));
                g.fillOval((int) (ex - r), GY - 14, (int) (2 * r), 28);
                g.setColor(new Color(255, 40, 40, a));
                g.setStroke(new BasicStroke(4));
                g.drawOval((int) (ex - r), GY - 14, (int) (2 * r), 28);
                g.setStroke(new BasicStroke(1));
                g.setColor(new Color(255, 70, 50, 120));
                g.fillOval((int) (ex - r * prog), GY - 10, (int) (2 * r * prog), 20);
            } else {
                for (int k = -1; k <= 1; k++) flame(g, ex + k * r * 0.6, GY + 6, 280 - Math.abs(k) * 50);
            }
        }
        for (int i = 0; i < haz.length; i++) {
            if (haz[i][3] == 0) continue;
            for (int k = -2; k <= 2; k++) flame(g, haz[i][0] + k * haz[i][1] / 5, GY + 4, 55);
        }
        // boss
        double bob = Math.sin(globalT * 3) * 8;
        BufferedImage bi = img("boss/pf_boss" + stage);
        if (bi != null) {
            if (stage == 4) sprite(g, "boss/pf_boss" + stage, (int) bossX - 210, (int) (GY - 390 + bob), 480, 440);
            else sprite(g, "boss/pf_boss" + stage, (int) bossX - 150, (int) (GY - 560 + bob), 800, 800);
        }
        else {
            double sc = stage == 5 ? 1.15 : 1.0;
            flame(g, bossX, GY + 10 + bob, 360 * sc);
            flame(g, bossX - 70 * sc, GY + 10 + bob, 250 * sc);
            flame(g, bossX + 70 * sc, GY + 10 + bob, 250 * sc);
            g.setColor(Color.BLACK);
            g.fillOval((int) bossX - 55, (int) (GY - 230 + bob), 24, 34);
            g.fillOval((int) bossX + 5, (int) (GY - 230 + bob), 24, 34);
            g.setColor(new Color(255, 255, 200));
            g.fillOval((int) bossX - 48, (int) (GY - 222 + bob), 8, 12);
            g.fillOval((int) bossX + 12, (int) (GY - 222 + bob), 8, 12);
        }
        // proyektil
        for (int i = 0; i < proj.length; i++) {
            double[] p = proj[i];
            if (p[6] == 0) continue;
            int t = (int) p[5];
            if (t == 3) flame(g, p[0], p[1] + 20, 50);
            else if (t == 1) flame(g, p[0], p[1] + 14, 36);
            else {
                g.setColor(t == 2 ? new Color(220, 60, 20) : new Color(255, 120, 20));
                g.fillOval((int) (p[0] - p[4]), (int) (p[1] - p[4]), (int) (2 * p[4]), (int) (2 * p[4]));
                g.setColor(new Color(255, 230, 120));
                g.fillOval((int) (p[0] - p[4] / 2), (int) (p[1] - p[4] / 2), (int) p[4], (int) p[4]);
            }
        }
        // dinding api
        if (wallOn) {
            for (int k = 0; k < 6; k++) flame(g, wallX - 10 + (k % 2) * 8, GY + 4 - k * 42, 90);
            g.setColor(new Color(255, 120, 40));
            g.fillRect((int) wallX - 14, GY - 250, 8, 250);
        }
        // APAB
        if (stage == 5) {
            if (img("items/fx_apab") != null) sprite(g, "items/fx_apab", (int) apabX - 65, (int) apabY - 115, 135, 135);
            else {
                System.err.println("Cannot find asset for APAR!");
            }
            if (spraying) {
                g.setColor(new Color(120, 190, 255, 150));
                double x0 = apabX + sprayDir * 28, x1 = x0 + sprayDir * sprayLen;
                g.fillPolygon(new int[]{(int) x0, (int) x1, (int) x1}, new int[]{(int) apabY - 62, (int) apabY - 90, (int) apabY - 40}, 3);
                for (int k = 0; k < 14; k++) {
                    g.setColor(new Color(220, 240, 255, 200));
                    double tt = (globalT * 3 + k * 0.137) % 1;
                    g.fillOval((int) (x0 + sprayDir * sprayLen * tt), (int) (apabY - 62 + rnd(-18, 18) * tt), 6, 6);
                }
            }
        }
        // player
        boolean blink = pInv > 0 && ((int) (globalT * 20)) % 2 == 0;
        if (!blink) {
            BufferedImage imPlayer = img("chars/Raka_Pemadam/raka_frame_" + player_spriteNum);
            if (imPlayer != null) {
                g.drawImage(imPlayer,(int)ppx - 22, (int)ppy - 160, 94, 190, null);
            }
            else {
                System.err.println("Cannot find asset for Platf Raka!");
            }

            if (stage == 4) {
                BufferedImage imApar = img("items/fx_APAR");
                if (imApar != null) {
                    sprite(g, "items/fx_APAR", (int) ppx + 10, (int) ppy - 100, 64, 100);
                }
                else {
                    System.err.println("Cannot find asset for APAR!");
                }
            }
        }
        for (int i = 0; i < wb.length; i++) {
            if (wb[i][4] == 0) continue;
            g.setColor(new Color(170, 215, 255, 220));
            g.fillOval((int) wb[i][0] + 20, (int) wb[i][1], 8, 8);
        }
        // g.translate(camX - sx, -sy);
        // HUD
        hud(g, stage == 4 ? "Padamkan api raksasa!" : "Dorong APAB, semprot boss. Dinding api: semprot ke kiri!");
        int bwid = 700, bxp = (W - bwid) / 2;
        g.setColor(new Color(0, 0, 0, 170));
        g.fillRoundRect(bxp - 4, 46, bwid + 8, 28, 10, 10);
        g.setColor(new Color(220, 60, 30));
        g.fillRoundRect(bxp, 50, (int) (bwid * Math.max(0, bossHp) / bossMax), 20, 8, 8);
        textC(g, "API RAKSASA", W / 2, 66, 14, true, Color.WHITE);
        g.setColor(new Color(0, 0, 0, 170));
        g.fillRoundRect(26, H - 52, 328, 30, 10, 10);
        g.setColor(new Color(60, 200, 90));
        g.fillRoundRect(30, H - 48, (int) (320.0 * pHp / pMaxHp), 22, 8, 8);
        text(g, "HP " + pHp + "/" + pMaxHp + (tookDamage ? "" : "   (tanpa terkena!)"), 36, H - 31, 14, true, Color.WHITE);
        if (stage == 5 && wallOn) {
            g.setColor(new Color(255, 140, 60));
            g.fillRect(W / 2 - 150, 82, (int) (300 * Math.max(0, wallHp) / WALL_HP), 8);
            textC(g, "DINDING API", W / 2, 106, 12, true, Color.WHITE);
        }
        if (endTimer >= 0) {
            g.setColor(new Color(255, 255, 255, (int) (120 * (1 - endTimer / 1.4))));
            g.fillRect(0, 0, W, H);
        }
    }
}