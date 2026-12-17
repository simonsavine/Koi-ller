package main;

/** Decides where an enemy moves. Runs on the pool's threads, so it only uses the snapshot it is given. */
public class EnemyBrain {

    /** Straight towards the fish, at the enemy's speed. */
    static Move decide(Snapshot s) {
        double dx = s.playerX() - s.enemyX();
        double dy = s.playerY() - s.enemyY();
        double distance = Math.hypot(dx, dy);
        if (distance < 1) { return new Move(0, 0); } // already there; also avoids dividing by zero

        return new Move(dx / distance * s.speed(), dy / distance * s.speed());
    }
}
