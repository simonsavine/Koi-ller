package main;

/** The four kinds of bullet, with the numbers that make each one different. */
public enum BulletType {
    //         image                  height  hitSize  speed  damage  spins
    KOI       ("PlayerBullet.png",     46,     32,     900,    1,    false), // faster than the fish, so shots outrun you
    LIONFISH  ("LionfishBullet.png",   46,     22,     340,    1,    false), // pistol cop: enemy shots are slow enough to dodge
    PUFFERFISH("PufferfishBullet.png", 50,     22,     310,    1,    true),  // shotgun cop: three at once
    SWORDFISH ("SwordfishBullet.png",  54,     36,     330,    2,    false); // the Salmon: takes two hearts

    final String image;
    final int height;     // on-screen height in px; width keeps the sprite's proportions
    final int hitSize;    // side of the square that counts as a hit (smaller than the art, so it feels fair)
    final double speed;   // pixels per SECOND (the fish's top speed is 400)
    final int damage;     // hearts taken from the fish, or health taken from a cop
    final boolean spins;

    BulletType(String image, int height, int hitSize, double speed, int damage, boolean spins) {
        this.image = image;
        this.height = height;
        this.hitSize = hitSize;
        this.speed = speed;
        this.damage = damage;
        this.spins = spins;
    }
}
