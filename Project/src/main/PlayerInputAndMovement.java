package main;

import java.awt.event.FocusEvent;
import java.awt.event.FocusListener;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;

/** Reads the keyboard and mouse, and moves the fish. */
public class PlayerInputAndMovement extends KeyAdapter implements MouseListener, FocusListener {

    private final GamePanel panel;

    // Tuning, in pixels per second
    private static final double MAX_SPEED = 400;     // top speed
    private static final double ACCELERATION = 2500; // how fast the fish reaches top speed
    private static final double FRICTION = 0.88;     // velocity kept per 1/60 s when no key is held (lower = stops faster)
    private static final double FIRE_DELAY = 0.25;   // seconds between shots while the click is held

    // Which keys are held right now
    private boolean left, right, up, down;
    private boolean fire; // true while the mouse/trackpad button is held

    // Direction the fish last moved in (starts facing up); shots go this way
    private double faceX = 0, faceY = -1;
    private double fireCooldown = 0; // seconds until the next shot is allowed

    // Velocity
    private double vx = 0, vy = 0;

    public PlayerInputAndMovement(GamePanel panel) {
        this.panel = panel;
    }

    @Override public void keyPressed(KeyEvent e)  { setKey(e.getKeyCode(), true); }
    @Override public void keyReleased(KeyEvent e) { setKey(e.getKeyCode(), false); }

    @Override public void mousePressed(MouseEvent e) {
        if (!panel.game_over) { fire = true; }
        else if (panel.replayButton().contains(e.getPoint())) { panel.startRun(); }
    }
    @Override public void mouseReleased(MouseEvent e) { fire = false; }
    @Override public void mouseClicked(MouseEvent e)  {}
    @Override public void mouseEntered(MouseEvent e) {}
    @Override public void mouseExited(MouseEvent e) {}

    @Override public void focusGained(FocusEvent e) {}
    /** Switching to another app: we won't hear the keys being released, so let go of them all. */
    @Override public void focusLost(FocusEvent e) { left = right = up = down = fire = false; }

    private void setKey(int code, boolean pressed) {
        if (code == KeyEvent.VK_ESCAPE) System.exit(0);
        if (code == KeyEvent.VK_ENTER && pressed && panel.game_over) panel.startRun();
        if (code == KeyEvent.VK_SPACE) fire = pressed;
        if (code == KeyEvent.VK_M && pressed) panel.music.toggleMute();
        if (code == KeyEvent.VK_P && pressed) panel.saveScreenshot();
        if (code == KeyEvent.VK_LEFT  || code == KeyEvent.VK_A) left  = pressed;
        if (code == KeyEvent.VK_RIGHT || code == KeyEvent.VK_D) right = pressed;
        if (code == KeyEvent.VK_UP    || code == KeyEvent.VK_W) up    = pressed;
        if (code == KeyEvent.VK_DOWN  || code == KeyEvent.VK_S) down  = pressed;
    }

    /** For a new run: the fish stands still and faces up. Keys still held down keep working. */
    void reset() {
        vx = 0;
        vy = 0;
        faceX = 0;
        faceY = -1;
        fireCooldown = 0;
    }

    /** Called once per frame by the game loop. dt = seconds since the last frame. */
    public void update(double dt) {
        // Input direction: -1, 0 or 1 on each axis
        double dirX = (right ? 1 : 0) - (left ? 1 : 0);
        double dirY = (down  ? 1 : 0) - (up   ? 1 : 0);

        // Normalize diagonals so they aren't ~41% faster
        if (dirX != 0 && dirY != 0) {
            dirX *= Math.sqrt(0.5);
            dirY *= Math.sqrt(0.5);
        }

        // Accelerate toward the held direction
        vx += dirX * ACCELERATION * dt;
        vy += dirY * ACCELERATION * dt;

        // Friction on any axis with no input, so the fish glides to a stop
        double drag = Math.pow(FRICTION, dt * 60);
        if (dirX == 0) vx *= drag;
        if (dirY == 0) vy *= drag;

        // Cap overall speed
        double speed = Math.hypot(vx, vy);
        if (speed > MAX_SPEED) {
            vx = vx / speed * MAX_SPEED;
            vy = vy / speed * MAX_SPEED;
        }
        if (Math.abs(vx) < 1) vx = 0;
        if (Math.abs(vy) < 1) vy = 0;

        // Move
        panel.playerX += vx * dt;
        panel.playerY += vy * dt;

        // Screen boundaries: if the fish went past a wall, put it back touching
        // that wall and stop its speed on that axis.
        // (playerX, playerY) is the fish's top-left corner.

        // Right edge (right side = X + fish width)
        if (panel.playerX + panel.playerDrawWidth() > panel.WIDTH) {
            panel.playerX = panel.WIDTH - panel.playerDrawWidth();
            vx = 0;
        }

        // Left edge
        if (panel.playerX < 0) {
            panel.playerX = 0;
            vx = 0;
        }

        // Bottom edge (bottom side = Y + fish height)
        if (panel.playerY + panel.PLAYER_HEIGHT > panel.HEIGHT) {
            panel.playerY = panel.HEIGHT - panel.PLAYER_HEIGHT;
            vy = 0;
        }

        // Top edge
        if (panel.playerY < 0) {
            panel.playerY = 0;
            vy = 0;
        }

        // Shoot: while the click is held, fire every FIRE_DELAY seconds from the fish's centre
        if (dirX != 0 || dirY != 0) { faceX = dirX; faceY = dirY; } // remember last direction
        fireCooldown -= dt;
        if (fire && fireCooldown <= 0) {
            double cx = panel.playerX + panel.playerDrawWidth() / 2.0;
            double cy = panel.playerY + panel.PLAYER_HEIGHT / 2.0;
            panel.bullets.add(new Bullet(cx, cy, faceX, faceY, BulletType.KOI));
            fireCooldown = FIRE_DELAY;
        }

        // Face the direction of the last input
        if (dirX < 0)      panel.currentFrame = panel.left;
        else if (dirX > 0) panel.currentFrame = panel.right;
        else if (dirY < 0) panel.currentFrame = panel.up;
        else if (dirY > 0) panel.currentFrame = panel.down;
    }
}
