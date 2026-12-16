package main;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RadialGradientPaint;
import java.awt.geom.AffineTransform;

/**
 * The entrance animations: a whirlpool for the cops, a western stand-off for the Salmon.
 * Everything is worked out from the enemy's age, so nothing has to be stored or updated.
 */
public class SpawnEffect {

    private static final int BAR_HEIGHT = 120; // the black film bars, in px

    private final Image portal = GamePanel.loadImage("SpawnPortal.png");

    /** Draws an enemy that is still appearing, with the effect for its type. */
    void draw(Graphics2D g, Enemy enemy, int screenWidth, int screenHeight) {
        double progress = enemy.age / enemy.type.spawnTime; // 0 = just started, 1 = fully here
        if (enemy.type == EnemyType.SALMON) { drawBoss(g, enemy, progress, screenWidth, screenHeight); }
        else { drawCop(g, enemy, progress); }
    }

    /** A whirlpool opens, the cop grows out of its centre, and the whirlpool closes. */
    private void drawCop(Graphics2D g, Enemy enemy, double progress) {
        double open = Math.sin(Math.PI * Math.min(1, progress * 1.05)); // 0 -> 1 -> 0
        drawSpinning(g, portal, enemy.x, enemy.y, enemy.height * 1.25 * open, progress * 9, Math.min(1, open * 1.6));

        double arrive = ramp(progress, 0.35, 0.9);
        drawGrowing(g, enemy, 0.25 + 0.75 * arrive, arrive);

        // Bubbles burst outwards from the whirlpool
        Composite old = g.getComposite();
        g.setComposite(alpha(1 - progress));
        g.setColor(Color.WHITE);
        for (int i = 0; i < 14; i++) {
            double angle = i * 2.4; // 2.4 radians apart never lines up, so it looks random
            double distance = enemy.height * (0.2 + 0.6 * progress * (1 + i % 3 * 0.25));
            int size = 5 + i % 4 * 4;
            g.drawOval((int) (enemy.x + Math.cos(angle) * distance) - size / 2,
                       (int) (enemy.y + Math.sin(angle) * distance) - size / 2, size, size);
        }
        g.setComposite(old);
    }

    /** Like a western gunfight: the lights go down, a spotlight closes in and the Salmon's name appears. */
    private void drawBoss(Graphics2D g, Enemy enemy, double progress, int screenWidth, int screenHeight) {
        double open = ramp(progress, 0, 0.25);
        double fade = 1 - ramp(progress, 0.85, 1); // everything but the Salmon fades away at the end
        Composite old = g.getComposite();

        // One gradient makes the spotlight: warm light up to 97% of the radius, then darkness. The radius shrinks.
        double radius = enemy.height * (2.6 - 1.75 * open);
        Color light = new Color(255, 190, 90, 55); // the last number is the opacity, out of 255
        Color dark = new Color(0, 0, 0, 185);
        g.setComposite(alpha(open * fade));
        g.setPaint(new RadialGradientPaint((float) enemy.x, (float) enemy.y, (float) radius,
                new float[] {0, 0.97f, 1}, new Color[] {light, light, dark}));
        g.fillRect(0, 0, screenWidth, screenHeight);

        // Black bars slide in, as in a film, with his name in the bottom one
        g.setComposite(old);
        int bar = (int) (BAR_HEIGHT * Math.min(open, fade));
        g.setColor(Color.BLACK);
        g.fillRect(0, 0, screenWidth, bar);
        g.fillRect(0, screenHeight - bar, screenWidth, bar);

        g.setComposite(alpha(ramp(progress, 0.45, 0.6) * fade));
        g.setColor(new Color(255, 140, 130)); // salmon pink
        g.setFont(new Font(Font.MONOSPACED, Font.BOLD, 84));
        String name = "THE SALMON";
        g.drawString(name, (screenWidth - g.getFontMetrics().stringWidth(name)) / 2, screenHeight - 32);
        g.setComposite(old);

        double arrive = ramp(progress, 0.2, 0.45);
        drawGrowing(g, enemy, 0.9 + 0.1 * arrive, arrive);
    }

    /** Draws an image centred on (x, y), turned by some radians. */
    private static void drawSpinning(Graphics2D g, Image image, double x, double y, double size, double turn, double opacity) {
        if (image == null || size < 2) { return; }
        AffineTransform oldTransform = g.getTransform();
        Composite oldComposite = g.getComposite();
        g.setComposite(alpha(opacity));
        g.translate(x, y);
        g.rotate(turn);
        g.drawImage(image, (int) (-size / 2), (int) (-size / 2), (int) size, (int) size, null);
        g.setTransform(oldTransform);
        g.setComposite(oldComposite);
    }

    /** Draws the enemy itself, smaller and see-through while it arrives. */
    private static void drawGrowing(Graphics2D g, Enemy enemy, double scale, double opacity) {
        if (opacity == 0) { return; }
        AffineTransform oldTransform = g.getTransform();
        Composite oldComposite = g.getComposite();
        g.setComposite(alpha(opacity));
        g.translate(enemy.x, enemy.y);
        g.scale(scale, scale);
        g.translate(-enemy.x, -enemy.y);
        enemy.draw(g);
        g.setTransform(oldTransform);
        g.setComposite(oldComposite);
    }

    /** 0 before start, 1 after end, and a straight line in between. */
    private static double ramp(double value, double start, double end) {
        return Math.max(0, Math.min(1, (value - start) / (end - start)));
    }

    private static AlphaComposite alpha(double opacity) {
        return AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.max(0, Math.min(1, opacity)));
    }
}
