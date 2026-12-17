package main;

import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;

public class Main {
    public static void main(String[] args) {
        if (Main.class.getResource("/resources/Background.png") == null) {
            System.err.println("Can't find the images. From the project folder, run: java -cp out:Project/src main.Main");
            return;
        }
        // Optional: start at a later wave, e.g. "java ... main.Main 5" goes straight to the Salmon
        int firstWave = args.length > 0 ? readWave(args[0]) : 1;
        SwingUtilities.invokeLater(() -> openWindow(firstWave)); // Swing wants its windows built on its own thread
    }

    /** The wave number typed after main.Main, or 1 if it isn't a number from 1 up. */
    private static int readWave(String text) {
        try {
            return Math.max(1, Integer.parseInt(text));
        } catch (NumberFormatException e) {
            System.err.println("\"" + text + "\" isn't a wave number, so the game starts at wave 1.");
            return 1;
        }
    }

    /** Opens the full-screen window on the login screen. */
    private static void openWindow(int firstWave) {
        JFrame window = new JFrame("Koi-ller");
        window.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        window.setUndecorated(true);

        ApiClient api = new ApiClient();
        LoginScreen login = new LoginScreen(api, () -> startGame(window, api, firstWave));
        window.setContentPane(login);
        window.setResizable(true);

        GraphicsDevice screen = GraphicsEnvironment.getLocalGraphicsEnvironment()
                .getDefaultScreenDevice();
        screen.setFullScreenWindow(window);

        login.username.requestFocusInWindow(); // ready to type
    }

    /** Swaps the login screen for the game. The run's clock and the cops start as soon as GamePanel is created. */
    private static void startGame(JFrame window, ApiClient api, int firstWave) {
        GamePanel gamePanel = new GamePanel(api, firstWave);
        // At exit (Cmd+Q, window closed, System.exit), stop the enemy thread pool
        Thread t = new Thread(() -> {
            gamePanel.pool.shutdownNow();
            System.out.println("pool shut down");
        });
        Runtime.getRuntime().addShutdownHook(t);

        window.setContentPane(gamePanel);
        window.validate(); // lays out the new content, so the game fills the window
        gamePanel.requestFocusInWindow(); // the keyboard now moves the fish
    }
}
