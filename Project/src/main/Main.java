package main;
import java.awt.BorderLayout;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;

import javax.swing.JFrame;

public class Main {
    public static void main(String[] Args) {

        // Log in first: the run's clock and the cops start as soon as GamePanel is created
        ApiClient api = new ApiClient();
        if (!LoginDialog.show(api)) { return; }

        JFrame window = new JFrame("Koi-ller");
        window.setDefaultCloseOperation((JFrame.EXIT_ON_CLOSE));
        window.setUndecorated(true);

        GamePanel gamePanel = new GamePanel(api);
        // At exit (Cmd+Q, window closed, System.exit), stop the enemy thread pool
        Thread t = new Thread(() -> {
            gamePanel.pool.shutdownNow();
            System.out.println("pool shut down");
        });

        Runtime.getRuntime().addShutdownHook(t);
        window.add(gamePanel);
        window.setResizable(true);

        GraphicsDevice screen = GraphicsEnvironment.getLocalGraphicsEnvironment()
        .getDefaultScreenDevice();
        screen.setFullScreenWindow(window);

        gamePanel.requestFocusInWindow();

    } 
}
