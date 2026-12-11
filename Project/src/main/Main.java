package main;
import java.awt.BorderLayout;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;

import javax.swing.JFrame;

public class Main {
    public static void main(String[] Args) {
        
        JFrame window = new JFrame("Koi-ller");
        window.setDefaultCloseOperation((JFrame.EXIT_ON_CLOSE));
        window.setUndecorated(true);

        GamePanel gamePanel = new GamePanel();
        window.add(gamePanel);
        window.setResizable(true);

        GraphicsDevice screen = GraphicsEnvironment.getLocalGraphicsEnvironment()
        .getDefaultScreenDevice();
        screen.setFullScreenWindow(window);

        gamePanel.requestFocusInWindow();


        // Blitting enemies (later, need to deal with the enemy AI first)

    }
}
