package main;

public class EnemyBrain {
    static final double SPEED = 120;
    static Move decide(Snapshot s) {
        double dx = s.playerX() - s.enemyX();
        double dy = s.playerY() - s.enemyY();
        double len = Math.hypot(dx, dy);
        if (len < 1) { return new Move(0,0); }
        
        return new Move(dx / len * SPEED, dy / len * SPEED);
    }
}
