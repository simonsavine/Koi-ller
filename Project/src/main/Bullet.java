package main;

import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.geom.AffineTransform;
import java.awt.Rectangle;

/** One shot: flies in a straight line, at a fixed speed, in the direction it was fired. */
public class Bullet {

    // Speeds in pixels per SECOND (same units as the player's MAX_SPEED = 400)
    static final double PLAYER_BULLET_SPEED = 900; // faster than the fish, so shots outrun you
    static final double ENEMY_BULLET_SPEED = 600;  // slower than player shots, so the game stays fair

    static final int HEIGHT = 32; // on-screen height in px; GamePanel scales the sprite to this

    // Per-bullet state: NOT static, so every bullet has its own position and velocity
    private double x, y;         // centre of the bullet
    boolean used; // becomes true upon enemy hit
    private final double vx, vy; // velocity (px/s); never changes after firing

    /**
     * @param x, y        where the bullet starts (centre)
     * @param dirX, dirY  direction to fly, length 1 (e.g. 0,-1 = straight up)
     * @param speed       PLAYER_BULLET_SPEED or ENEMY_BULLET_SPEED
     */
    Bullet(double x, double y, double dirX, double dirY, double speed) {
        this.x = x;
        this.y = y;
        // velocity = direction * speed
        vx = dirX * speed;
        vy = dirY * speed;
    }

    /** Called every frame: position changes by velocity * time passed. */
    void update(double dt) {
        x += vx * dt;
        y += vy * dt;
    }

    /** True once the bullet is well past the screen edge, so GamePanel can delete it. */
    boolean offScreen(int width, int height) {
        int margin = 100;
        return x < -margin || y < -margin || x > width + margin || y > height + margin;
    }

    /** The square the bullet covers on screen, for hitting enemies. */
    Rectangle getBounds() {
        return new Rectangle((int) x - HEIGHT / 2, (int) y - HEIGHT / 2, HEIGHT, HEIGHT);
    }

    /** Draw the sprite centred on (x, y), rotated to face the way it flies. */
    void draw(Graphics2D g, Image sprite) {
        AffineTransform old = g.getTransform(); // remember the canvas state
        g.translate(x, y);                      // move the origin to the bullet's centre
        g.rotate(Math.atan2(vy, vx));           // angle of travel (sprite art points right)
        g.drawImage(sprite, -sprite.getWidth(null) / 2, -sprite.getHeight(null) / 2, null);
        g.setTransform(old);                    // undo, so nothing else is drawn rotated
    }
}
