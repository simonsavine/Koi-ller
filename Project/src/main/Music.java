package main;

import java.io.IOException;
import java.net.URL;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.UnsupportedAudioFileException;

/** The soundtrack: one looping track for normal waves and one for the Salmon. M turns it off and on. */
public class Music {

    private final Clip waves = load("MusicWaves.wav", 0);
    private final Clip boss = load("MusicBoss.wav", 600576); // the first 13.6 seconds are an intro that plays once
    private Clip current; // the track that should be playing, or null for silence
    private boolean muted = false;

    void playWaves() { play(waves); }
    void playBoss()  { play(boss); }
    void stop()      { play(null); }

    void toggleMute() {
        muted = !muted;
        if (current == null) { return; }
        if (muted) { current.stop(); } // a stopped Clip remembers its position, so unmuting continues
        else { current.loop(Clip.LOOP_CONTINUOUSLY); }
    }

    /** Switches to another track, from its start. Does nothing if that track is already on. */
    private void play(Clip next) {
        if (next == current) { return; }
        if (current != null) { current.stop(); }
        current = next;
        if (next == null) { return; }
        next.setFramePosition(0);
        if (!muted) { next.loop(Clip.LOOP_CONTINUOUSLY); }
    }

    /**
     * Reads a track from the resources folder. At its end, it starts again from the frame loopStart.
     * Returns null if it can't be played: the game then runs silently.
     */
    private static Clip load(String name, int loopStart) {
        URL url = Music.class.getResource("/resources/" + name);
        if (url == null) {
            System.out.println("Missing music: " + name);
            return null;
        }
        try (AudioInputStream in = AudioSystem.getAudioInputStream(url)) {
            Clip clip = AudioSystem.getClip();
            clip.open(in);
            clip.setLoopPoints(loopStart, -1); // -1 means the last frame
            return clip;
        } catch (IOException | UnsupportedAudioFileException | LineUnavailableException | IllegalArgumentException e) {
            System.out.println("No music: " + e);
            return null;
        }
    }
}
