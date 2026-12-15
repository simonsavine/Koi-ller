package main;

import java.awt.Graphics2D;
import java.util.concurrent.Future;
import java.awt.Image;
import java.awt.Rectangle;

/** One enemy (e.g. the pistol cop): its position, health and sprites. */
public class Enemy {

    // Per-enemy state (not static: every enemy has its own)
    double x, y;          // CENTRE of the enemy, like Bullet (makes aiming and collisions easier)
    final int height;     // on-screen height in px; width keeps the sprite's proportions
    int health;
    double vx, vy;
    Future<Move> pending;

    // The four facing sprites, loaded ONCE by GamePanel and shared by every enemy of this kind
    private final Image down, up, left, right;
    Image currentFrame;   // which of the four is drawn right now

    Enemy(double x, double y, int height, int health,
          Image down, Image up, Image left, Image right) {
        this.x = x;
        this.y = y;
        this.height = height;
        this.health = health;
        this.down = down;
        this.up = up;
        this.left = left;
        this.right = right;
        currentFrame = down; // start facing the player, who begins at the bottom
    }

    /** Called every frame: position changes by velocity * time passed. */
    void update(double dt) {
        x += vx * dt;
        y += vy * dt;
    }

    void applyMove( Move m) {
        vx = m.vx();
        vy = m.vy();

        if (vx != 0 || vy != 0) { // standing still: keep the current facing
            if (Math.abs(vx) > Math.abs(vy)) { currentFrame = vx > 0 ? right:left; }
            else { currentFrame = vy > 0 ? down:up; }
        }
    }

    /** On-screen width, scaled from the sprite so it isn't stretched. */
    int drawWidth() {
        if (currentFrame == null) return 0;
        return currentFrame.getWidth(null) * height / currentFrame.getHeight(null);
    }

    /** The whole sprite, for bullet hits (generous, so aiming feels good). */
    Rectangle getBounds() {
        int w = drawWidth();
        return new Rectangle((int) x - w / 2, (int) y - height / 2, w, height);
    }

    /** Just the body in the middle of the sprite, for touching the fish (fair, so near misses survive). */
    Rectangle bodyBounds() {
        int size = height * 14 / 25; // the cop is about 140 px wide in its 250 px sprite
        return new Rectangle((int) x - size / 2, (int) y - size / 2, size, size);
    }

    void takeDamage(int amount) { health -= amount; }

    boolean isDead() { return health <= 0; }

    /** Draw the sprite centred on (x, y). */
    void draw(Graphics2D g) {
        if (currentFrame == null) return;
        int w = drawWidth();
        g.drawImage(currentFrame, (int) x - w / 2, (int) y - height / 2, w, height, null);
    }
}
