package main;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Image;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.event.KeyEvent;
import java.io.IOException;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;

/** The first screen of the game: log in to an account, or register a new one, over the game's background. */
public class LoginScreen extends JPanel {

    private static final Color DARK = new Color(30, 15, 10);       // outline, like the sprites
    private static final Color KOI_ORANGE = new Color(240, 90, 20);
    private static final int FISH_HEIGHT = 250; // same size and place as at the start of a run

    private final ApiClient api;
    private final Runnable onLogin; // what to do once the player is logged in
    private final Image background = GamePanel.loadImage("Background.png");
    private final Image fish = GamePanel.loadImage("BE PlayerUp.png");

    final JTextField username = new JTextField();
    final JPasswordField password = new JPasswordField(); // shows dots instead of letters
    final JLabel message = label("Log in, or register a new account", 18, Color.WHITE);
    final JButton loginButton = button("LOG IN");
    final JButton registerButton = button("REGISTER");

    public LoginScreen(ApiClient api, Runnable onLogin) {
        this.api = api;
        this.onLogin = onLogin;

        message.setHorizontalAlignment(SwingConstants.CENTER);
        styleField(username);
        styleField(password);

        JPanel buttons = new JPanel(new GridLayout(1, 2, 16, 0));
        buttons.setOpaque(false);
        buttons.add(loginButton);
        buttons.add(registerButton);

        JPanel form = new JPanel(new GridLayout(0, 1, 0, 6)); // one column, as many rows as needed
        form.setOpaque(false);
        form.add(message);
        form.add(label("USERNAME", 20, Color.YELLOW));
        form.add(username);
        form.add(label("PASSWORD", 20, Color.YELLOW));
        form.add(password);

        JPanel box = new DarkBox();
        box.add(form, BorderLayout.CENTER);
        box.add(buttons, BorderLayout.SOUTH);

        // Title and box in the middle of the screen, near the top, so the fish fits underneath
        setLayout(new GridBagLayout());
        GridBagConstraints place = new GridBagConstraints();
        place.gridx = 0;
        place.insets = new Insets(50, 0, 0, 0);
        add(new Title(), place);
        place.insets = new Insets(10, 0, 0, 0);
        place.weighty = 1; // the box's row takes all the space left, and the box stays at its top
        place.anchor = GridBagConstraints.NORTH;
        add(box, place);

        loginButton.addActionListener(e -> send(false));
        registerButton.addActionListener(e -> send(true));
        username.addActionListener(e -> password.requestFocusInWindow()); // Enter: next box
        password.addActionListener(e -> send(false));                     // Enter: log in

        // Esc quits, as it does in the game, whichever box has the keyboard
        registerKeyboardAction(e -> System.exit(0), KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
    }

    /** Sends the form from another thread, so waiting for the server doesn't freeze the window. */
    private void send(boolean register) {
        if (!loginButton.isEnabled()) { return; } // already waiting for an answer
        setWaiting(true);
        message.setForeground(Color.WHITE);
        message.setText("Connecting...");

        String name = username.getText().trim();
        String pass = new String(password.getPassword());
        new Thread(() -> {
            String error = submit(api, register, name, pass);
            SwingUtilities.invokeLater(() -> { // back on the Swing thread to change the screen
                if (error == null) { onLogin.run(); return; }
                setWaiting(false);
                message.setForeground(new Color(255, 140, 130));
                message.setText(error); // the form keeps what was typed, so the player can just fix it
            });
        }).start();
    }

    private void setWaiting(boolean waiting) {
        loginButton.setEnabled(!waiting);
        registerButton.setEnabled(!waiting);
    }

    /** Sends the form to the server. Returns null if it worked, or the message to show the player. */
    static String submit(ApiClient api, boolean register, String username, String password) {
        if (username.isEmpty() || password.isEmpty()) { return "Fill in both fields."; }
        // ApiClient builds its JSON by hand, and these two characters would break it
        if ((username + password).matches(".*[\"\\\\].*")) { return "Don't use \" or \\."; }
        // Same limits as the backend's RegisterRequest
        if (register && (username.length() < 3 || username.length() > 20)) { return "Username must be 3 to 20 characters."; }
        if (register && password.length() < 6) { return "Password needs at least 6 characters."; }

        try {
            if (register) {
                return api.register(username, password) ? null : "Couldn't register. That username may be taken.";
            }
            return api.login(username, password) ? null : "Wrong login. New player? Click Register.";
        } catch (IOException e) {
            return "Can't reach the server. Is it running?";
        } catch (InterruptedException e) {
            return "Interrupted. Try again.";
        }
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        g.drawImage(background, 0, 0, getWidth(), getHeight(), this);
        int fishWidth = fish.getWidth(this) * FISH_HEIGHT / fish.getHeight(this);
        g.drawImage(fish, getWidth() / 2, getHeight() - FISH_HEIGHT, fishWidth, FISH_HEIGHT, this);
    }

    /** The game's name, as a picture with letters made of koi. */
    private static class Title extends JLabel {
        private final Image picture = GamePanel.loadImage("Title.png");

        Title() {
            int width = 640; // half the picture's own size, so it stays sharp on a Retina screen
            setPreferredSize(new Dimension(width, width * picture.getHeight(null) / picture.getWidth(null)));
            getAccessibleContext().setAccessibleName("KOI-LLER"); // for screen readers
        }

        @Override
        protected void paintComponent(Graphics g) {
            ((Graphics2D) g).setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(picture, 0, 0, getWidth(), getHeight(), this);
        }
    }

    private static Font font(int size) { return new Font(Font.MONOSPACED, Font.BOLD, size); }

    private static JLabel label(String text, int size, Color colour) {
        JLabel label = new JLabel(text);
        label.setFont(font(size));
        label.setForeground(colour);
        return label;
    }

    private static void styleField(JTextField field) {
        field.setFont(font(24));
        field.setForeground(DARK);
        field.setBackground(Color.WHITE);
        field.setCaretColor(DARK);
        field.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(DARK, 3), BorderFactory.createEmptyBorder(4, 10, 4, 10)));
    }

    /** An orange button that looks like Play again. */
    private static JButton button(String text) {
        JButton button = new JButton(text) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2d = (Graphics2D) g;
                g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2d.setColor(isFocusOwner() ? Color.YELLOW : DARK); // yellow outline when reached with Tab
                g2d.fillRoundRect(0, 0, getWidth(), getHeight(), 30, 30);
                g2d.setColor(isEnabled() ? KOI_ORANGE : Color.GRAY);
                g2d.fillRoundRect(4, 4, getWidth() - 8, getHeight() - 8, 24, 24);
                g2d.setColor(Color.WHITE);
                g2d.setFont(getFont());
                int textWidth = g2d.getFontMetrics().stringWidth(getText());
                int baseline = (getHeight() + g2d.getFontMetrics().getAscent() - g2d.getFontMetrics().getDescent()) / 2;
                g2d.drawString(getText(), (getWidth() - textWidth) / 2, baseline);
            }
        };
        button.setFont(font(24));
        button.setPreferredSize(new Dimension(240, 60));
        button.setContentAreaFilled(false); // no macOS button behind ours
        button.setBorderPainted(false);
        return button;
    }

    /** The see-through dark box behind the form, like the one behind the top 10. */
    private static class DarkBox extends JPanel {
        DarkBox() {
            super(new BorderLayout(0, 18));
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(20, 30, 26, 30));
            setPreferredSize(new Dimension(580, 340));
        }

        @Override
        protected void paintComponent(Graphics g) {
            g.setColor(new Color(0, 0, 0, 170));
            g.fillRoundRect(0, 0, getWidth(), getHeight(), 20, 20);
        }
    }
}
