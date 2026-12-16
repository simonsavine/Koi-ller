package main;

/** The three kinds of cop, with the numbers that make each one different. */
public enum EnemyType {
    //       sprites         height health speed fireDelay shots spread  bullet                 score spawnTime
    PISTOL  ("BE Pistol",     250,    3,   100,    4.0,     1,     0,    BulletType.LIONFISH,    100,   1.0),
    SHOTGUN ("BE Shotgun",    250,    4,    80,    5.0,     3,    16,    BulletType.PUFFERFISH,  100,   1.0),
    SALMON  ("BE Boss",       360,   25,    70,    3.0,     2,     7,    BulletType.SWORDFISH,   500,   2.4);

    final String sprites;     // start of the four image names: sprites + "Down.png", "Up.png", ...
    final int height;         // on-screen height in px; width keeps the sprite's proportions
    final int health;         // player shots needed to kill one
    final double speed;       // walking speed, px per second
    final double fireDelay;   // seconds between shots
    final int shots;          // bullets fired at once
    final double spread;      // degrees between those bullets
    final BulletType bullet;
    final int score;          // points for a kill
    final double spawnTime;   // seconds the entrance effect lasts; harmless and unhittable until then

    EnemyType(String sprites, int height, int health, double speed, double fireDelay, int shots,
              double spread, BulletType bullet, int score, double spawnTime) {
        this.sprites = sprites;
        this.height = height;
        this.health = health;
        this.speed = speed;
        this.fireDelay = fireDelay;
        this.shots = shots;
        this.spread = spread;
        this.bullet = bullet;
        this.score = score;
        this.spawnTime = spawnTime;
    }
}
