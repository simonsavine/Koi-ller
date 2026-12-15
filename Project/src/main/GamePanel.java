package main;

import javax.imageio.ImageIO;
import javax.swing.JPanel;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Image;
import java.awt.Toolkit;
import java.awt.image.BufferedImage;
import java.net.URL;
import java.io.IOException;
import java.awt.Graphics2D;
import java.awt.Color;
import java.awt.Font;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.List;
import java.awt.Rectangle;

public class GamePanel extends JPanel{

    Dimension screen = Toolkit.getDefaultToolkit().getScreenSize();
    final int WIDTH = screen.width;
    final int HEIGHT = screen.height;
    final int PLAYER_HEIGHT = 250; // on-screen height of the fish; width keeps the sprite's proportions
    Image img = Toolkit.getDefaultToolkit().createImage(GamePanel.class.getResource("/resources/Background.png"));

    Image currentFrame;
    BufferedImage down, up, left, right;
    double playerX = WIDTH / 2.0; // double so slow speeds don't round away; cast to int only when drawing
    double playerY = HEIGHT - PLAYER_HEIGHT;

    private final PlayerInputAndMovement input = new PlayerInputAndMovement(this);
    private long lastFrameTime = System.nanoTime();

    final int PISTOL_HEIGHT = 250; // on-screen height of the pistol cop
    final int ENEMY_COUNT = 6; // How many enemies will appear on screen
    int score = 0;
    int waves = 1;
    final ApiClient api;
    final Leaderboard leaderboard = new Leaderboard();
    boolean game_over = false;
    long run_start = System.nanoTime();
    final int score_addition = 100; // points per kill
    final int PISTOL_HEALTH = 3;   // player shots needed to kill one
    BufferedImage pistolDown, pistolUp, pistolLeft, pistolRight; // loaded once, shared by every pistol cop

    final List<Enemy> enemies = new ArrayList<>();
    final ExecutorService pool = Executors.newFixedThreadPool(2);

    final List<Bullet> bullets = new ArrayList<>();
    Image bulletSprite; // pre-scaled to Bullet.HEIGHT once, so it stays smooth when drawn

    public GamePanel(ApiClient api) {

        this.api = api;

        setPreferredSize(new Dimension(WIDTH, HEIGHT));
        setDoubleBuffered(true);
        getPlayerImage();
        currentFrame = up;
        getPistolImage();
        spawnWave();
        getBulletImage();

        addKeyListener(input);
        addMouseListener(input); // clicks/trackpad presses go to the same input object
        setFocusable(true);

        // Game loop: ~60 updates per second
        new javax.swing.Timer(16, e -> {
            long now = System.nanoTime();
            double dt = Math.min((now - lastFrameTime) / 1e9, 0.05); 
            lastFrameTime = now;
            if (game_over) { return; }
            input.update(dt);
            double px = playerX + playerDrawWidth() / 2.0; // fish centre, after this frame's move
            double py = playerY + PLAYER_HEIGHT / 2.0;
            for (Bullet b : bullets) b.update(dt);
            for (Enemy en : enemies) {
                en.update(dt);
                if (en.pending == null) {
                    Snapshot snap = new Snapshot(en.x, en.y, px, py);
                    en.pending = pool.submit(() -> EnemyBrain.decide(snap));
                } else if (en.pending.isDone()) {
                    try { en.applyMove(en.pending.get());}
                    catch (InterruptedException | ExecutionException ex) {
                        ex.printStackTrace();
                    }
                    en.pending = null;
                }
            }
            // Bullet hits: check every bullet against every enemy
            for (Bullet b : bullets) {
                if (b.used) continue; // already hit something: move to the next bullet
                for (Enemy enemy : enemies) {
                    if (enemy.isDead()) { continue; }
                    if (b.getBounds().intersects(enemy.getBounds())) {
                        enemy.takeDamage(1);
                        if (enemy.isDead()) { score += score_addition; }
                        b.used = true;
                        break;
                    }
                }
            }   

            bullets.removeIf(b -> b.offScreen(WIDTH, HEIGHT)|| b.used);
            enemies.removeIf(enemy -> enemy.isDead());

            if (enemies.isEmpty()) { waves += 1; spawnWave(); }
            for (Enemy enemy: enemies) {
                if (enemy.bodyBounds().intersects(playerBounds())) {
                    endRun();
                    break;
                }

            }
            repaint();
        }).start();
    }

    /** On-screen width of the fish (keeps the sprite's proportions). */
    int playerDrawWidth() {
        if (currentFrame == null) return 0; 
        return currentFrame.getWidth(this) * PLAYER_HEIGHT / currentFrame.getHeight(this);
    }

    /** The fish's body: a square in the middle of the sprite, without the gun, tail and empty corners. */
    Rectangle playerBounds() {
        int size = PLAYER_HEIGHT * 2 / 5; // the fish is 100 px wide in its 250 px sprite
        return new Rectangle((int) playerX + (playerDrawWidth() - size) / 2,
                             (int) playerY + (PLAYER_HEIGHT - size) / 2, size, size);
    }

    /** Adds one wave of pistol cops, evenly spaced, just above the screen so they walk in. */
    void spawnWave() {
        int count = ENEMY_COUNT + waves - 1; // wave 1 has ENEMY_COUNT cops, then one more each wave

        for (int i = 1; i <= count; i++) {
            double slice = WIDTH / (count + 1.0);
            enemies.add(new Enemy(
                i * slice, -PISTOL_HEIGHT / 2.0, PISTOL_HEIGHT, PISTOL_HEALTH,
                              pistolDown, pistolUp, pistolLeft, pistolRight));
        }
    }

    void endRun() {
        game_over = true;
        int seconds = (int) ((System.nanoTime() - run_start) / 1_000_000_000);
        int finalScore = score;
        int finalWave = waves;

        // On the pool, so waiting for the server doesn't freeze the window
        pool.submit(() -> {
            try {
                System.out.println("run saved: " + api.submitRun(finalScore, finalWave, seconds));
                leaderboard.load(api); // after saving, so this run is included
            } catch (Exception e) {
                System.out.println("Run not saved: " + e);
                leaderboard.showUnavailable();
            }
            repaint(); // the game loop stops repainting once the game is over
        });
    }

    @Override 
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2d = (Graphics2D) g;
        g2d.setColor(Color.BLACK);
        g2d.fillRect(0, 0, getWidth(), getHeight());
        g2d.drawImage(img, 0, 0, getWidth(), getHeight(), this);

        g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
            RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);

        if(bulletSprite != null) {
            for (Bullet b : bullets) b.draw(g2d, bulletSprite); // drawn under the fish so shots appear from its body
        }

        if(currentFrame != null) {
            g2d.drawImage(currentFrame, (int) playerX, (int) playerY, playerDrawWidth(), PLAYER_HEIGHT, this);
        }

        for (Enemy en : enemies) en.draw(g2d);

        // Thread counter: shows that 2 pool threads serve every enemy, however many there are
        int threads = ((ThreadPoolExecutor) pool).getPoolSize();
        g2d.setColor(Color.WHITE);
        g2d.setFont(new Font(Font.MONOSPACED, Font.BOLD, 28));
        g2d.drawString("enemies: " + enemies.size() + "   pool threads: " + threads, 30, 50);
        g2d.drawString("score: " + score + "   wave: " + waves, 30, 90);
        
        if (game_over) {
            g2d.setFont(new Font(Font.MONOSPACED, Font.BOLD, 72));
            String title = "GAME OVER";
            String result = "SCORE: " + score;
            // drawString can't break lines, so each line is drawn (and centred) on its own
            int titleWidth = g2d.getFontMetrics().stringWidth(title);
            int resultWidth = g2d.getFontMetrics().stringWidth(result);
            g2d.drawString(title, (WIDTH - titleWidth) / 2, HEIGHT / 4 - 20);
            g2d.drawString(result, (WIDTH - resultWidth) / 2, HEIGHT / 4 + 70);
            leaderboard.draw(g2d, WIDTH / 2, HEIGHT / 4 + 110);
        }
    }

    /** Loads an image from the resources folder on the classpath, so it works from any folder or a .jar. */
    private BufferedImage load(String name) throws IOException {
        URL url = getClass().getResource("/resources/" + name);
        if (url == null) throw new IOException("Missing image: /resources/" + name);
        return ImageIO.read(url);
    }

    public void getPlayerImage() {

            try {
                down = load("BE PlayerDown.png");
                up = load("BE PlayerUp.png");
                left = load("BE PlayerLeft.png");
                right = load("BE PlayerRight.png");
            }catch(IOException e) {
                e.printStackTrace();
            }
        }

    public void getBulletImage() {
        try {
            BufferedImage raw = load("PlayerBullet.png");
            int w = raw.getWidth() * Bullet.HEIGHT / raw.getHeight();
            BufferedImage scaled = new BufferedImage(w, Bullet.HEIGHT, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = scaled.createGraphics();
            g.drawImage(raw.getScaledInstance(w, Bullet.HEIGHT, Image.SCALE_SMOOTH), 0, 0, null);
            g.dispose();
            bulletSprite = scaled;
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public void getPistolImage() {

            try {
                pistolDown = load("BE PistolDown.png");
                pistolUp = load("BE PistolUp.png");
                pistolLeft = load("BE PistolLeft.png");
                pistolRight = load("BE PistolRight.png");
            }catch(IOException e) {
                e.printStackTrace();
            }
        }

}
