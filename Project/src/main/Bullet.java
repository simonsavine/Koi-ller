package main;

import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.geom.AffineTransform;
import java.awt.Rectangle;

/** One shot: flies in a straight line, at a fixed speed, in the direction it was fired. */
public class Bullet {

    private static final double SPIN = 9; // radians per second, for the bullets that spin

    final BulletType type;

    // Per-bullet state: NOT static, so every bullet has its own position and velocity
    private double x, y;         // centre of the bullet
    private double age;          // seconds since it was fired
    boolean used; // becomes true upon hit
    private final double vx, vy; // velocity (px/s); never changes after firing

    /**
     * @param x, y        where the bullet starts (centre)
     * @param dirX, dirY  direction to fly, length 1 (e.g. 0,-1 = straight up)
     * @param type        which bullet: sets its image, speed and damage
     */
    Bullet(double x, double y, double dirX, double dirY, BulletType type) {
        this.x = x;
        this.y = y;
        this.type = type;
        // velocity = direction * speed
        vx = dirX * type.speed;
        vy = dirY * type.speed;
    }

    /** Called every frame: position changes by velocity * time passed. */
    void update(double dt) {
        x += vx * dt;
        y += vy * dt;
        age += dt;
    }

    /** True once the bullet is well past the screen edge, so GamePanel can delete it. */
    boolean offScreen(int width, int height) {
        int margin = 100;
        return x < -margin || y < -margin || x > width + margin || y > height + margin;
    }

    /** The square in the middle of the bullet that counts as a hit. */
    Rectangle getBounds() {
        int size = type.hitSize;
        return new Rectangle((int) x - size / 2, (int) y - size / 2, size, size);
    }

    /** Draw the sprite centred on (x, y), rotated to face the way it flies (or spinning). */
    void draw(Graphics2D g, Image sprite) {
        int h = type.height;
        int w = sprite.getWidth(null) * h / sprite.getHeight(null);
        AffineTransform old = g.getTransform(); // remember the canvas state
        g.translate(x, y);                      // move the origin to the bullet's centre
        g.rotate(type.spins ? age * SPIN : Math.atan2(vy, vx)); // angle of travel (sprite art points right)
        if (vx < 0 && !type.spins) { g.scale(1, -1); }          // flying left: flip it, or it would be upside down
        g.drawImage(sprite, -w / 2, -h / 2, w, h, null);
        g.setTransform(old);                    // undo, so nothing else is drawn rotated
    }
}
