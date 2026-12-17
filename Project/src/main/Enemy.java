package main;

import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.Rectangle;
import java.util.List;
import java.util.concurrent.Future;

/** One enemy (pistol cop, shotgun cop or the Salmon): its position, health and sprites. */
public class Enemy {

    final EnemyType type;

    // Per-enemy state (not static: every enemy has its own)
    double x, y;          // CENTRE of the enemy, like Bullet (makes aiming and collisions easier)
    final int height;     // on-screen height in px; width keeps the sprite's proportions
    int health;
    double vx, vy;        // velocity (px/s), set by the last decision
    double age = 0;       // seconds since it started to appear
    private double fireCooldown; // seconds until its next shot
    Future<Move> pending; // the decision a pool thread is working on, or null

    // The four facing sprites, loaded ONCE by GamePanel and shared by every enemy of this kind
    private final Image down, up, left, right;
    Image currentFrame;   // which of the four is drawn right now

    /**
     * @param frames     the facing sprites, in the order down, up, left, right
     * @param firstShot  seconds it waits before its first shot (random, so the cops don't all fire together)
     */
    Enemy(EnemyType type, double x, double y, Image[] frames, double firstShot) {
        this.type = type;
        this.x = x;
        this.y = y;
        height = type.height;
        health = type.health;
        fireCooldown = firstShot;
        down = frames[0];
        up = frames[1];
        left = frames[2];
        right = frames[3];
        currentFrame = down;
    }

    /** False while the entrance effect plays: it can't move, shoot, hurt the fish or be hit yet. */
    boolean hasSpawned() { return age >= type.spawnTime; }

    /** Called every frame: position changes by velocity * time passed. */
    void update(double dt) {
        age += dt;
        if (!hasSpawned()) { return; }
        x += vx * dt;
        y += vy * dt;
        fireCooldown -= dt;
    }

    /** Fires at the fish (targetX, targetY) if fireDelay seconds have passed since the last shot. */
    void shoot(double targetX, double targetY, List<Bullet> bullets) {
        if (!hasSpawned() || fireCooldown > 0) { return; }
        fireCooldown = type.fireDelay;

        double aim = Math.atan2(targetY - y, targetX - x); // angle from the enemy to the fish
        double muzzle = height * 0.4;                      // start at the gun, not inside the body
        double startX = x + Math.cos(aim) * muzzle;
        double startY = y + Math.sin(aim) * muzzle;
        for (int i = 0; i < type.shots; i++) {
            // Fan the bullets out around the aim: with 3 shots, i gives -1, 0, 1 times the spread
            double angle = aim + Math.toRadians((i - (type.shots - 1) / 2.0) * type.spread);
            bullets.add(new Bullet(startX, startY, Math.cos(angle), Math.sin(angle), type.bullet));
        }
    }

    /** Takes the velocity a pool thread decided, and faces that way. */
    void applyMove(Move m) {
        vx = m.vx();
        vy = m.vy();

        if (vx != 0 || vy != 0) { // standing still: keep the current facing
            if (Math.abs(vx) > Math.abs(vy)) { currentFrame = vx > 0 ? right : left; }
            else { currentFrame = vy > 0 ? down : up; }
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
