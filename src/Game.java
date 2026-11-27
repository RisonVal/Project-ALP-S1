import javax.swing.*;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;

/**
 * Game platformer ala "Cat Mario" (Syobon Action) - TANPA OOP.
 * Semua data disimpan di variabel static dan array paralel,
 * semua logika berupa fungsi static (pemrograman prosedural).
 * Tidak ada class buatan sendiri, tidak ada inheritance, tidak ada anonymous class.
 *
 * Kontrol : Panah Kiri/Kanan atau A/D = jalan
 *           Panah Atas / W / Spasi    = lompat
 *           R                         = mulai ulang
 *
 * Jebakan : - Blok tersembunyi (muncul saat kepala menyentuhnya)
 *           - Lantai palsu yang runtuh saat didekati
 *           - Duri yang jatuh dari langit
 *
 * Kompilasi : javac mario.java
 * Jalankan  : java mario
 */
public class Game {

    // ===================== KONSTANTA =====================
    static final int W = 800, H = 480;      // ukuran layar
    static final int T = 32;                // ukuran 1 tile
    static final int COLS = 130, ROWS = 15; // ukuran level
    static final int PW = 24, PH = 28;      // ukuran pemain
    static final double GRAVITY = 0.6, JUMP = -11.5, SPEED = 3.5;

    // ===================== DATA LEVEL =====================
    static char[][] map = new char[ROWS][COLS];

    // ===================== DATA PEMAIN =====================
    static double px, py, vx, vy;
    static boolean onGround, keyLeft, keyRight, keyJump;
    static int camX, lives = 3, coins;
    static int state;        // 0 = main, 1 = mati, 2 = menang
    static int stateTimer;
    static boolean facingRight = true;

    // ===================== DATA MUSUH (array paralel) =====================
    static final int NE = 8;
    static double[] ex = new double[NE];
    static double[] ey = new double[NE];
    static double[] evx = new double[NE];
    static double[] evy = new double[NE];
    static boolean[] eAlive = new boolean[NE];

    // ===================== DATA DURI JATUH (array paralel) =====================
    static final int NS = 3;
    static double[] spx = new double[NS];
    static double[] spy = new double[NS];
    static double[] spTrigger = new double[NS];
    static boolean[] spOn = new boolean[NS];

    // ===================== GRAFIK =====================
    static BufferedImage frame = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
    static JLabel screen = new JLabel(new ImageIcon(frame));

    // =====================================================
    //                       MAIN
    // =====================================================
    public static void main(String[] args) {
        initLevel();

        JFrame win = new JFrame("Cat Mario (Can I understand ts? NO)");
        win.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        win.add(screen);
        win.pack();
        win.setResizable(false);
        win.setLocationRelativeTo(null);
        win.setVisible(true);
        
        // Input keyboard (lambda, bukan class)
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(e -> {
            boolean down = e.getID() == KeyEvent.KEY_PRESSED;
            boolean up = e.getID() == KeyEvent.KEY_RELEASED;
            if (!down && !up) return false;
            int k = e.getKeyCode();
            if (k == KeyEvent.VK_LEFT || k == KeyEvent.VK_A) keyLeft = down;
            if (k == KeyEvent.VK_RIGHT || k == KeyEvent.VK_D) keyRight = down;
            if (k == KeyEvent.VK_UP || k == KeyEvent.VK_W || k == KeyEvent.VK_SPACE) keyJump = down;
            if (k == KeyEvent.VK_R && down) { lives = 3; initLevel(); }
            return false;
        });

        // Game loop ~60 FPS
        Timer loop = new Timer(16, e -> {
            update();
            draw();
            screen.repaint();
        });
        loop.start();
    }

    // =====================================================
    //                   INISIALISASI LEVEL
    // =====================================================
    static void put(int x, int y, char c) { map[y][x] = c; }

    static void initLevel() {
        for (int y = 0; y < ROWS; y++)
            for (int x = 0; x < COLS; x++) map[y][x] = ' ';

        // Tanah dasar (baris 13 & 14)
        for (int x = 0; x < COLS; x++) { put(x, 13, '#'); put(x, 14, '#'); }

        // Jurang
        int[][] pits = {{28, 30}, {60, 63}, {90, 92}};
        for (int i = 0; i < pits.length; i++)
            for (int x = pits[i][0]; x <= pits[i][1]; x++) { put(x, 13, ' '); put(x, 14, ' '); }

        // Lantai palsu (kelihatan seperti tanah, tapi runtuh)
        for (int x = 45; x <= 47; x++) { put(x, 13, 'F'); put(x, 14, 'F'); }

        // Blok awal
        put(12, 9, '?'); put(14, 9, 'B'); put(15, 9, '?'); put(16, 9, 'B');
        put(22, 9, 'h');                      // blok tersembunyi (jebakan: jadi pijakan)
        put(33, 10, 'B'); put(34, 10, 'B'); put(35, 10, 'B'); put(36, 10, 'B');
        put(26, 7, 'h');                      // blok tersembunyi di atas
        put(52, 9, '?'); put(53, 9, 'B'); put(54, 9, '?');

        // Pipa
        for (int y = 11; y <= 12; y++) { put(70, y, 'P'); put(71, y, 'P'); }
        for (int y = 10; y <= 12; y++) { put(80, y, 'P'); put(81, y, 'P'); }

        // Tangga menuju bendera
        for (int i = 0; i < 8; i++)
            for (int h = 0; h <= i; h++) put(105 + i, 12 - h, 'B');

        // Musuh
        int[] enemyCols = {18, 40, 55, 75, 95, 110, 0, 0};
        for (int i = 0; i < NE; i++) {
            eAlive[i] = enemyCols[i] != 0;
            ex[i] = enemyCols[i] * T;
            ey[i] = 12 * T;
            evx[i] = -1.0;
            evy[i] = 0;
        }

        // Duri jatuh dari langit
        spx[0] = 50 * T; spTrigger[0] = 47 * T; spy[0] = -40;
        spx[1] = 84 * T; spTrigger[1] = 80 * T; spy[1] = -40;
        spx[2] = 98 * T; spTrigger[2] = 94 * T; spy[2] = -40;
        for (int i = 0; i < NS; i++) spOn[i] = false;

        // Pemain
        px = 2 * T; py = 11 * T;
        vx = 0; vy = 0;
        onGround = false;
        camX = 0;
        coins = 0;
        state = 0;
        stateTimer = 0;
    }

    // =====================================================
    //                   FUNGSI BANTU
    // =====================================================
    static boolean solid(int tx, int ty) {
        if (tx < 0) return true;              // dinding kiri
        if (tx >= COLS || ty < 0 || ty >= ROWS) return false;
        char c = map[ty][tx];
        return c == '#' || c == 'B' || c == '?' || c == 'U' || c == 'P' || c == 'F';
    }

    static boolean hitsSolid(double x, double y, int w, int h) {
        int x0 = (int) Math.floor(x / T), x1 = (int) Math.floor((x + w - 1) / T);
        int y0 = (int) Math.floor(y / T), y1 = (int) Math.floor((y + h - 1) / T);
        for (int ty = y0; ty <= y1; ty++)
            for (int tx = x0; tx <= x1; tx++)
                if (solid(tx, ty)) return true;
        return false;
    }

    static boolean overlap(double ax, double ay, int aw, int ah,
                           double bx, double by, int bw, int bh) {
        return ax < bx + bw && ax + aw > bx && ay < by + bh && ay + ah > by;
    }

    static void die() {
        if (state != 0) return;
        state = 1;
        stateTimer = 90;
        vy = -9;
    }

    // =====================================================
    //                      UPDATE
    // =====================================================
    static void update() {
        if (state == 1) {                     // animasi mati
            vy += GRAVITY;
            py += vy;
            stateTimer--;
            if (stateTimer <= 0) {
                lives--;
                if (lives <= 0) lives = 3;
                initLevel();
            }
            return;
        }
        if (state == 2) {                     // menang
            stateTimer--;
            return;
        }

        updatePlayer();
        updateTraps();
        updateEnemies();
        updateCamera();

        if (py > H + 60) die();                       // jatuh ke jurang
        if (px > 125 * T) { state = 2; stateTimer = 999; }  // mencapai bendera
    }

    static void updatePlayer() {
        // Gerak horizontal
        vx = 0;
        if (keyLeft)  { vx -= SPEED; facingRight = false; }
        if (keyRight) { vx += SPEED; facingRight = true; }

        // Lompat
        if (keyJump && onGround) { vy = JUMP; onGround = false; }

        // Gravitasi
        vy += GRAVITY;
        if (vy > 14) vy = 14;

        // --- sumbu X ---
        px += vx;
        if (hitsSolid(px, py, PW, PH)) {
            if (vx > 0) px = Math.floor((px + PW) / T) * T - PW;
            else if (vx < 0) px = (Math.floor(px / T) + 1) * T;
        }

        // --- sumbu Y ---
        py += vy;
        onGround = false;
        if (vy < 0) {
            // Kepala membentur blok: '?' dan blok tersembunyi 'h' berubah jadi 'U'
            int ty = (int) Math.floor(py / T);
            int tx0 = (int) Math.floor(px / T), tx1 = (int) Math.floor((px + PW - 1) / T);
            if (ty >= 0 && ty < ROWS) {
                for (int tx = tx0; tx <= tx1; tx++) {
                    if (tx < 0 || tx >= COLS) continue;
                    if (map[ty][tx] == '?' || map[ty][tx] == 'h') {
                        map[ty][tx] = 'U';
                        coins++;
                    }
                }
            }
            if (hitsSolid(px, py, PW, PH)) {
                py = (Math.floor(py / T) + 1) * T;
                vy = 0;
            }
        } else if (hitsSolid(px, py, PW, PH)) {
            py = Math.floor((py + PH) / T) * T - PH;
            vy = 0;
            onGround = true;
        }
    }

    static void updateTraps() {
        // Lantai palsu runtuh saat pemain mendekat
        int pc = (int) (px / T);
        for (int x = Math.max(0, pc - 3); x <= Math.min(COLS - 1, pc + 3); x++) {
            for (int y = 0; y < ROWS; y++) {
                if (map[y][x] == 'F' && Math.abs(px - x * T) < 70) map[y][x] = ' ';
            }
        }

        // Duri jatuh
        for (int i = 0; i < NS; i++) {
            if (!spOn[i] && px > spTrigger[i] && px < spx[i] + 100) spOn[i] = true;
            if (spOn[i] && spy[i] < H) {
                spy[i] += 9;
                if (overlap(px, py, PW, PH, spx[i], spy[i], T, T)) die();
            }
        }
    }

    static void updateEnemies() {
        for (int i = 0; i < NE; i++) {
            if (!eAlive[i]) continue;

            // Gerak horizontal, balik arah saat menabrak
            ex[i] += evx[i];
            if (hitsSolid(ex[i], ey[i], 28, 28)) {
                ex[i] -= evx[i];
                evx[i] = -evx[i];
            }

            // Gravitasi musuh
            evy[i] += GRAVITY;
            ey[i] += evy[i];
            if (hitsSolid(ex[i], ey[i], 28, 28)) {
                ey[i] = Math.floor((ey[i] + 28) / T) * T - 28;
                evy[i] = 0;
            }
            if (ey[i] > H + 100) eAlive[i] = false;

            // Tabrakan dengan pemain
            if (overlap(px, py, PW, PH, ex[i], ey[i], 28, 28)) {
                if (vy > 0 && py + PH - ey[i] < 18) {   // diinjak
                    eAlive[i] = false;
                    vy = -8;
                } else {
                    die();
                }
            }
        }
    }

    static void updateCamera() {
        camX = (int) px - W / 2;
        if (camX < 0) camX = 0;
        if (camX > COLS * T - W) camX = COLS * T - W;
    }

    // =====================================================
    //                       GAMBAR
    // =====================================================
    static void draw() {
        Graphics2D g = frame.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        // Langit
        g.setColor(new Color(110, 190, 255));
        g.fillRect(0, 0, W, H);

        // Awan sederhana (paralaks)
        g.setColor(Color.WHITE);
        for (int i = 0; i < 12; i++) {
            int cx = i * 330 - camX / 3;
            g.fillOval(cx, 60 + (i % 3) * 40, 90, 34);
            g.fillOval(cx + 25, 45 + (i % 3) * 40, 60, 34);
        }

        // Tile
        int startCol = camX / T, endCol = Math.min(COLS - 1, (camX + W) / T + 1);
        for (int y = 0; y < ROWS; y++) {
            for (int x = startCol; x <= endCol; x++) {
                char c = map[y][x];
                int sx = x * T - camX, sy = y * T;
                if (c == '#' || c == 'F') {
                    g.setColor(new Color(150, 90, 40));
                    g.fillRect(sx, sy, T, T);
                    if (y == 13 || (y > 0 && map[y - 1][x] == ' ')) {
                        g.setColor(new Color(60, 170, 60));
                        g.fillRect(sx, sy, T, 8);
                    }
                    g.setColor(new Color(110, 60, 20));
                    g.drawRect(sx, sy, T, T);
                } else if (c == 'B') {
                    g.setColor(new Color(200, 100, 50));
                    g.fillRect(sx, sy, T, T);
                    g.setColor(new Color(120, 50, 20));
                    g.drawRect(sx, sy, T, T);
                    g.drawLine(sx, sy + 16, sx + T, sy + 16);
                    g.drawLine(sx + 16, sy, sx + 16, sy + 16);
                } else if (c == '?') {
                    g.setColor(new Color(250, 200, 40));
                    g.fillRect(sx, sy, T, T);
                    g.setColor(Color.BLACK);
                    g.drawRect(sx, sy, T, T);
                    g.setFont(new Font("SansSerif", Font.BOLD, 22));
                    g.drawString("?", sx + 10, sy + 24);
                } else if (c == 'U') {
                    g.setColor(new Color(130, 110, 90));
                    g.fillRect(sx, sy, T, T);
                    g.setColor(Color.BLACK);
                    g.drawRect(sx, sy, T, T);
                } else if (c == 'P') {
                    g.setColor(new Color(40, 170, 70));
                    g.fillRect(sx, sy, T, T);
                    g.setColor(new Color(20, 100, 40));
                    g.drawRect(sx, sy, T, T);
                }
                // 'h' (blok tersembunyi) sengaja tidak digambar
            }
        }

        // Bendera tujuan
        int fx = 125 * T - camX;
        g.setColor(Color.DARK_GRAY);
        g.fillRect(fx, 5 * T, 6, 8 * T);
        g.setColor(Color.RED);
        g.fillPolygon(new int[]{fx + 6, fx + 50, fx + 6}, new int[]{5 * T, 5 * T + 15, 5 * T + 30}, 3);

        // Duri jatuh
        g.setColor(new Color(90, 90, 100));
        for (int i = 0; i < NS; i++) {
            if (!spOn[i] || spy[i] >= H) continue;
            int sx = (int) spx[i] - camX, sy = (int) spy[i];
            g.fillPolygon(new int[]{sx, sx + T / 2, sx + T}, new int[]{sy, sy + T, sy}, 3);
        }

        // Musuh
        for (int i = 0; i < NE; i++) {
            if (!eAlive[i]) continue;
            int sx = (int) ex[i] - camX, sy = (int) ey[i];
            g.setColor(new Color(140, 80, 40));
            g.fillOval(sx, sy, 28, 28);
            g.setColor(Color.WHITE);
            g.fillOval(sx + 5, sy + 7, 7, 8);
            g.fillOval(sx + 16, sy + 7, 7, 8);
            g.setColor(Color.BLACK);
            g.fillOval(sx + 7, sy + 10, 3, 4);
            g.fillOval(sx + 18, sy + 10, 3, 4);
        }

        // Pemain (kucing)
        int sx = (int) px - camX, sy = (int) py;
        g.setColor(new Color(255, 170, 60));
        g.fillRoundRect(sx, sy + 4, PW, PH - 4, 10, 10);
        g.fillPolygon(new int[]{sx, sx + 7, sx + 13}, new int[]{sy + 8, sy - 4, sy + 6}, 3);       // telinga kiri
        g.fillPolygon(new int[]{sx + 11, sx + 17, sx + PW}, new int[]{sy + 6, sy - 4, sy + 8}, 3); // telinga kanan
        g.setColor(Color.WHITE);
        g.fillOval(sx + 4, sy + 9, 7, 8);
        g.fillOval(sx + 13, sy + 9, 7, 8);
        g.setColor(Color.BLACK);
        int look = facingRight ? 2 : 0;
        g.fillOval(sx + 5 + look, sy + 12, 3, 4);
        g.fillOval(sx + 14 + look, sy + 12, 3, 4);
        g.drawLine(sx + 9, sy + 21, sx + 12, sy + 23);
        g.drawLine(sx + 12, sy + 23, sx + 15, sy + 21);

        // HUD
        g.setColor(Color.BLACK);
        g.setFont(new Font("SansSerif", Font.BOLD, 18));
        g.drawString("Nyawa: " + lives + "   Koin: " + coins + "   [R] Ulang", 12, 24);

        if (state == 1) {
            g.setFont(new Font("SansSerif", Font.BOLD, 40));
            g.setColor(Color.RED);
            g.drawString("Nyaaan~! Kamu mati!", 200, 220);
        } else if (state == 2) {
            g.setFont(new Font("SansSerif", Font.BOLD, 40));
            g.setColor(new Color(0, 120, 0));
            g.drawString("MENANG! Koin: " + coins, 230, 200);
            g.setFont(new Font("SansSerif", Font.PLAIN, 20));
            g.drawString("Tekan R untuk main lagi", 290, 240);
        }

        g.dispose();
    }
}