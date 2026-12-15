package main;

import java.awt.GridLayout;
import java.io.IOException;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;

/** The window shown before the game starts: log in to an account, or register a new one. */
public class LoginDialog {

    /** Keeps asking until the player is logged in (true) or closes the window (false). */
    static boolean show(ApiClient api) {
        JTextField username = new JTextField(15);
        JPasswordField password = new JPasswordField(15); // shows dots instead of letters
        JLabel message = new JLabel("Log in, or register a new account.");

        JPanel form = new JPanel(new GridLayout(0, 1, 0, 4)); // one column, as many rows as needed
        form.add(message);
        form.add(new JLabel("Username"));
        form.add(username);
        form.add(new JLabel("Password"));
        form.add(password);

        String[] buttons = { "Log in", "Register" };
        while (true) {
            // Returns the index of the clicked button, or -1 if the window was closed
            int choice = JOptionPane.showOptionDialog(null, form, "Koi-ller",
                    JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, buttons, buttons[0]);
            if (choice == JOptionPane.CLOSED_OPTION) { return false; }

            String error = submit(api, choice == 1, username.getText().trim(), new String(password.getPassword()));
            if (error == null) { return true; }
            message.setText(error); // the form keeps what was typed, so the player can just fix it
        }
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
            return api.login(username, password) ? null : "Wrong username or password.";
        } catch (IOException e) {
            return "Can't reach the server. Is it running?";
        } catch (InterruptedException e) {
            return "Interrupted. Try again.";
        }
    }
}
