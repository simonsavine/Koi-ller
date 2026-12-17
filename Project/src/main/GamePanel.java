package main;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Random;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadPoolExecutor;
import javax.imageio.ImageIO;
import javax.swing.JPanel;

/** The game itself: holds everything on the screen, moves it 60 times a second and draws it. */
public class GamePanel extends JPanel {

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

    final int ENEMY_COUNT = 6; // cops in wave 1
    final int BOSS_EVERY = 5;  // the Salmon comes in waves 5, 10, 15...
    final int BOSS_ESCORT = 2; // cops that come with it
    final double SPAWN_GAP = 1.5; // seconds between two cops appearing
    final int MAX_HEALTH = 5; // hearts
    final double SAFE_TIME = 1.5; // after a hit, the fish blinks and can't be hurt for this many seconds
    final int HEART_SIZE = 62;

    private final int firstWave; // where every run starts
    int score = 0;
    int waves;
    int health = MAX_HEALTH;
    double safeFor = 0; // seconds of safety left after the last hit
    final ApiClient api;
    final Leaderboard leaderboard = new Leaderboard();
    boolean game_over = false;
    long run_start = System.nanoTime();

    // Java has no "no cursor" setting, so this is a cursor made from an empty, see-through image
    private final Cursor hiddenCursor = Toolkit.getDefaultToolkit().createCustomCursor(
            new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB), new Point(0, 0), "hidden");

    private final Random random = new Random();
    final Queue<EnemyType> toSpawn = new ArrayDeque<>(); // the rest of this wave, still to appear
    private double spawnCooldown = 0; // seconds until the next one appears

    final List<Enemy> enemies = new ArrayList<>();
    final ExecutorService pool = Executors.newFixedThreadPool(2);

    final List<Bullet> bullets = new ArrayList<>();      // the fish's shots
    final List<Bullet> enemyBullets = new ArrayList<>(); // the cops' shots

    // Every image is loaded once and shared by all the enemies or bullets of that kind
    private final Map<EnemyType, Image[]> enemySprites = new EnumMap<>(EnemyType.class);
    private final Map<BulletType, Image> bulletSprites = new EnumMap<>(BulletType.class);
    private Image heart, heartEmpty;
    private final SpawnEffect spawnEffect = new SpawnEffect();
    final Music music = new Music();

    public GamePanel(ApiClient api, int firstWave) {

        this.api = api;
        this.firstWave = firstWave;

        setPreferredSize(new Dimension(WIDTH, HEIGHT));
        setDoubleBuffered(true);
        getPlayerImage();
        getGameImages();
        startRun();

        addKeyListener(input);
        addMouseListener(input); // clicks/trackpad presses go to the same input object
        addFocusListener(input);
        setFocusable(true);

        // Game loop: ~60 updates per second
        new javax.swing.Timer(16, e -> {
            long now = System.nanoTime();
            double dt = Math.min((now - lastFrameTime) / 1e9, 0.05); // after a hiccup, move at most 0.05 s
            lastFrameTime = now;
            if (game_over) { return; }
            update(dt);
            repaint();
        }).start();
    }

    /** Puts everything back to the start: used for the first run and by the Play again button. */
    void startRun() {
        enemies.clear();
        toSpawn.clear();
        bullets.clear();
        enemyBullets.clear();

        score = 0;
        waves = firstWave;
        health = MAX_HEALTH;
        safeFor = 0;
        spawnCooldown = 0;

        playerX = WIDTH / 2.0;
        playerY = HEIGHT - PLAYER_HEIGHT;
        currentFrame = up;
        input.reset();

        run_start = System.nanoTime();
        game_over = false;
        setCursor(hiddenCursor);
        startWave();
    }

    /** Where the Play again button is, on the game-over screen: under the top 10. */
    Rectangle replayButton() {
        int width = 420, height = 84;
        int top = Math.min(HEIGHT / 4 + 560, HEIGHT - height - 20); // stays on the screen if it is small
        return new Rectangle((WIDTH - width) / 2, top, width, height);
    }

    /** Moves the whole game forward by dt seconds. */
    void update(double dt) {
        if (bossEntering()) { enemies.get(0).update(dt); return; } // everything else stands still

        input.update(dt);
        double px = playerX + playerDrawWidth() / 2.0; // fish centre, after this frame's move
        double py = playerY + PLAYER_HEIGHT / 2.0;
        spawnNext(dt, px, py);

        for (Bullet b : bullets) b.update(dt);
        for (Bullet b : enemyBullets) b.update(dt);
        for (Enemy en : enemies) {
            en.update(dt);
            en.shoot(px, py, enemyBullets);
            // The pool decides where it goes. At most one question per enemy is waiting, so the queue stays short
            if (en.pending == null) {
                Snapshot snap = new Snapshot(en.x, en.y, en.type.speed, px, py);
                en.pending = pool.submit(() -> EnemyBrain.decide(snap));
            } else if (en.pending.isDone()) {
                try { en.applyMove(en.pending.get()); }
                catch (InterruptedException | ExecutionException ex) {
                    ex.printStackTrace();
                }
                en.pending = null;
            }
        }

        // Bullet hits: check every bullet against every enemy
        for (Bullet b : bullets) {
            for (Enemy enemy : enemies) {
                if (enemy.isDead() || !enemy.hasSpawned()) { continue; }
                if (b.getBounds().intersects(enemy.getBounds())) {
                    enemy.takeDamage(b.type.damage);
                    if (enemy.isDead()) { score += enemy.type.score; }
                    b.used = true;
                    break;
                }
            }
        }

        // What hurts the fish: the cops' bullets, and touching a cop
        safeFor -= dt;
        for (Bullet b : enemyBullets) {
            if (b.getBounds().intersects(playerBounds())) {
                b.used = true;
                hurtPlayer(b.type.damage);
            }
        }
        for (Enemy enemy : enemies) {
            if (enemy.isDead() || !enemy.hasSpawned()) { continue; }
            if (enemy.bodyBounds().intersects(playerBounds())) { hurtPlayer(1); }
        }

        bullets.removeIf(b -> b.offScreen(WIDTH, HEIGHT) || b.used);
        enemyBullets.removeIf(b -> b.offScreen(WIDTH, HEIGHT) || b.used);
        enemies.removeIf(enemy -> enemy.isDead());

        if (health <= 0) { endRun(); }
        else if (enemies.isEmpty() && toSpawn.isEmpty()) { waves += 1; startWave(); }
    }

    /** True while the Salmon makes his entrance. He comes first in his wave, so he is the only enemy then. */
    boolean bossEntering() {
        return !enemies.isEmpty() && enemies.get(0).type == EnemyType.SALMON && !enemies.get(0).hasSpawned();
    }

    /** Takes hearts from the fish, unless it was hit a moment ago. */
    void hurtPlayer(int hearts) {
        if (safeFor > 0) { return; }
        health = Math.max(0, health - hearts);
        safeFor = SAFE_TIME;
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

    /** Decides who comes in this wave. They appear one by one in spawnNext. */
    void startWave() {
        boolean bossWave = waves % BOSS_EVERY == 0;
        int cops = bossWave ? BOSS_ESCORT : ENEMY_COUNT + waves - 1; // one more cop each wave

        if (bossWave) { toSpawn.add(EnemyType.SALMON); }
        for (int i = 0; i < cops; i++) {
            toSpawn.add(random.nextBoolean() ? EnemyType.PISTOL : EnemyType.SHOTGUN);
        }
        if (bossWave) { music.playBoss(); } else { music.playWaves(); }
    }

    /** Every SPAWN_GAP seconds, the next enemy of the wave appears at a random spot away from the fish. */
    void spawnNext(double dt, double fishX, double fishY) {
        spawnCooldown -= dt;
        if (toSpawn.isEmpty() || spawnCooldown > 0) { return; }
        EnemyType type = toSpawn.remove();
        spawnCooldown = SPAWN_GAP;

        // Keeps the whole sprite on the screen, and the Salmon clear of the black film bars
        int margin = (int) (type.height * (type == EnemyType.SALMON ? 0.85 : 0.5));
        double x, y;
        int tries = 0; // on a crowded screen, give up looking after 50 spots
        do {
            x = margin + random.nextDouble() * (WIDTH - 2 * margin);
            y = margin + random.nextDouble() * (HEIGHT - 2 * margin);
            tries++;
        } while (tries < 50 && tooClose(x, y, fishX, fishY));

        // At least a second of warning, then random so the cops don't all fire together
        double firstShot = 1 + random.nextDouble() * type.fireDelay;
        enemies.add(new Enemy(type, x, y, enemySprites.get(type), firstShot));
    }

    /** True if an enemy appearing at (x, y) would be near the fish or on top of another enemy. */
    boolean tooClose(double x, double y, double fishX, double fishY) {
        if (Math.hypot(x - fishX, y - fishY) < WIDTH / 4.0) { return true; }
        for (Enemy enemy : enemies) {
            if (Math.hypot(x - enemy.x, y - enemy.y) < enemy.height) { return true; }
        }
        return false;
    }

    void endRun() {
        game_over = true;
        setCursor(Cursor.getDefaultCursor()); // visible again, to click Play again
        music.stop();
        leaderboard.showLoading(); // the old list would miss this run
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

    /** Saves a picture of the game to the Desktop. macOS's own screenshot keys can't draw over a full-screen game. */
    void saveScreenshot() {
        BufferedImage picture = new BufferedImage(getWidth(), getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics g = picture.getGraphics();
        paint(g);
        g.dispose();
        String time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH.mm.ss"));
        File file = new File(System.getProperty("user.home") + "/Desktop/Koi-ller " + time + ".png");
        try {
            ImageIO.write(picture, "png", file);
            System.out.println("Screenshot saved: " + file);
        } catch (IOException e) {
            System.out.println("Screenshot not saved: " + e);
        }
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

        if (!game_over) {
            for (Bullet b : bullets) b.draw(g2d, bulletSprites.get(b.type)); // drawn under the fish so shots appear from its body
        }

        // After a hit the fish blinks: it is skipped for half of every fifth of a second
        boolean hidden = safeFor > 0 && !game_over && !bossEntering() && safeFor % 0.2 < 0.1;
        if (currentFrame != null && !hidden) {
            g2d.drawImage(currentFrame, (int) playerX, (int) playerY, playerDrawWidth(), PLAYER_HEIGHT, this);
        }

        // Once the run is over, the cops and bullets leave, so nothing sits behind the score and the top 10
        if (!game_over) {
            for (Enemy en : enemies) {
                if (en.hasSpawned()) { en.draw(g2d); }
            }
            // After every enemy, so a cop can't cover the bar
            for (Enemy en : enemies) {
                if (en.type == EnemyType.SALMON && en.hasSpawned()) { drawHealthBar(g2d, en); }
            }
            for (Bullet b : enemyBullets) b.draw(g2d, bulletSprites.get(b.type));

            // Entrances go on top, so the Salmon's spotlight and film bars cover the frozen game
            for (Enemy en : enemies) {
                if (!en.hasSpawned()) { spawnEffect.draw(g2d, en, WIDTH, HEIGHT); }
            }
        }

        // Dark box, like the leaderboard's, so the hearts and numbers are readable on the bright water
        g2d.setColor(new Color(0, 0, 0, 150));
        g2d.fillRoundRect(14, 12, 590, 172, 20, 20);

        // Hearts: full ones first, then the ones already lost
        for (int i = 0; i < MAX_HEALTH; i++) {
            g2d.drawImage(i < health ? heart : heartEmpty, 30 + i * (HEART_SIZE + 8), 24, HEART_SIZE, HEART_SIZE, this);
        }

        // Thread counter: shows that 2 pool threads serve every enemy, however many there are
        int threads = ((ThreadPoolExecutor) pool).getPoolSize();
        g2d.setColor(Color.WHITE);
        g2d.setFont(new Font(Font.MONOSPACED, Font.BOLD, 28));
        g2d.drawString("enemies: " + enemies.size() + "   threads: " + threads + " in total", 30, 125);
        g2d.drawString("score: " + score + "   wave: " + waves, 30, 165);

        if (game_over) {
            g2d.setFont(new Font(Font.MONOSPACED, Font.BOLD, 72));
            String title = "GAME OVER";
            String result = "SCORE: " + score + "   WAVE: " + waves;
            // drawString can't break lines, so each line is drawn (and centred) on its own
            int titleWidth = g2d.getFontMetrics().stringWidth(title);
            int resultWidth = g2d.getFontMetrics().stringWidth(result);
            g2d.drawString(title, (WIDTH - titleWidth) / 2, HEIGHT / 4 - 20);
            g2d.drawString(result, (WIDTH - resultWidth) / 2, HEIGHT / 4 + 70);
            leaderboard.draw(g2d, WIDTH / 2, HEIGHT / 4 + 110);
            drawReplayButton(g2d);
        }
    }

    private void drawReplayButton(Graphics2D g2d) {
        Rectangle b = replayButton();
        g2d.setColor(new Color(30, 15, 10)); // dark outline, like the sprites
        g2d.fillRoundRect(b.x, b.y, b.width, b.height, 40, 40);
        g2d.setColor(new Color(240, 90, 20)); // koi orange
        g2d.fillRoundRect(b.x + 5, b.y + 5, b.width - 10, b.height - 10, 32, 32);

        g2d.setColor(Color.WHITE);
        g2d.setFont(new Font(Font.MONOSPACED, Font.BOLD, 34));
        String text = "PLAY AGAIN";
        g2d.drawString(text, b.x + (b.width - g2d.getFontMetrics().stringWidth(text)) / 2, b.y + 43);
        g2d.setFont(new Font(Font.MONOSPACED, Font.BOLD, 18));
        String hint = "click or press Enter";
        g2d.drawString(hint, b.x + (b.width - g2d.getFontMetrics().stringWidth(hint)) / 2, b.y + 67);
    }

    /** The Salmon takes many shots, so its name and a bar above it show how much health it has left. */
    private void drawHealthBar(Graphics2D g2d, Enemy boss) {
        int width = 220;
        int left = (int) boss.x - width / 2;
        int top = Math.max(50, (int) boss.y - boss.height / 2 - 24);
        g2d.setColor(new Color(0, 0, 0, 170));
        g2d.fillRoundRect(left - 3, top - 3, width + 6, 18, 10, 10);
        g2d.setColor(new Color(230, 40, 30));
        g2d.fillRoundRect(left, top, width * boss.health / boss.type.health, 12, 8, 8);

        g2d.setFont(new Font(Font.MONOSPACED, Font.BOLD, 28));
        String name = "THE SALMON";
        int nameLeft = (int) boss.x - g2d.getFontMetrics().stringWidth(name) / 2;
        g2d.setColor(new Color(30, 15, 10)); // dark copies around the white one make an outline
        for (int dx = -2; dx <= 2; dx += 2) {
            for (int dy = -2; dy <= 2; dy += 2) { g2d.drawString(name, nameLeft + dx, top - 14 + dy); }
        }
        g2d.setColor(Color.WHITE);
        g2d.drawString(name, nameLeft, top - 14);
    }

    /** Loads an image from the resources folder on the classpath, so it works from any folder or a .jar. */
    private static BufferedImage load(String name) throws IOException {
        URL url = GamePanel.class.getResource("/resources/" + name);
        if (url == null) throw new IOException("Missing image: /resources/" + name);
        return ImageIO.read(url);
    }

    /** Same as load, but prints the problem and returns null instead of throwing. */
    static BufferedImage loadImage(String name) {
        try {
            return load(name);
        } catch (IOException e) {
            e.printStackTrace();
            return null;
        }
    }

    /** Loads the four facing sprites of the fish. */
    private void getPlayerImage() {
        down = loadImage("BE PlayerDown.png");
        up = loadImage("BE PlayerUp.png");
        left = loadImage("BE PlayerLeft.png");
        right = loadImage("BE PlayerRight.png");
    }

    /** Loads the sprites of every enemy and bullet type, and the hearts. */
    private void getGameImages() {
        for (EnemyType type : EnemyType.values()) {
            enemySprites.put(type, new Image[] {
                loadImage(type.sprites + "Down.png"), loadImage(type.sprites + "Up.png"),
                loadImage(type.sprites + "Left.png"), loadImage(type.sprites + "Right.png") });
        }
        for (BulletType type : BulletType.values()) { bulletSprites.put(type, loadImage(type.image)); }
        heart = loadImage("Heart.png");
        heartEmpty = loadImage("HeartEmpty.png");
    }
}
