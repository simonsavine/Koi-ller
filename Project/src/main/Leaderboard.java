package main;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.io.IOException;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The top-10 list on the game-over screen: load() fetches it, draw() paints it. */
public class Leaderboard {
    // Matches one entry of the server's answer: {"username":"simon","bestScore":300}
    private static final Pattern ENTRY = Pattern.compile("\"username\":\"([^\"]*)\",\"bestScore\":(\\d+)");
    private static final int ROW_HEIGHT = 36;
    private static final int BOX_WIDTH = 560;

    /** The lines to draw, and which one is the player's own (-1 if none). */
    private record Board(List<String> rows, int mine) {
        Board(String message) { this(List.of(message), -1); }
    }

    // volatile: a pool thread replaces the board, the Swing thread reads it
    private volatile Board board = new Board("loading...");

    /** Asks the server for the top 10. It waits for the answer, so call it from the pool, never the Swing thread. */
    void load(ApiClient api) throws IOException, InterruptedException {
        HttpResponse<String> answer = api.get("/api/leaderboard");
        if (answer.statusCode() != 200) { showUnavailable(); return; }

        List<String> loaded = new ArrayList<>();
        int mine = -1;
        Matcher m = ENTRY.matcher(answer.body());
        while (m.find()) {
            if (m.group(1).equals(api.username)) { mine = loaded.size(); }
            // rank, name padded to 20 characters, score lined up on the right
            loaded.add(String.format("%2d. %-20s %6s", loaded.size() + 1, m.group(1), m.group(2)));
        }
        board = new Board(loaded, mine);
    }

    /** Until load() has the new list. */
    void showLoading() { board = new Board("loading..."); }

    /** For when the server can't be reached. */
    void showUnavailable() { board = new Board("leaderboard unavailable"); }

    /** Draws the list in a dark box centred on centreX, with its top edge at top. The player's own row is orange. */
    void draw(Graphics2D g, int centreX, int top) {
        Board now = board; // one read, so the list can't change halfway through drawing
        List<String> current = now.rows();
        int left = centreX - BOX_WIDTH / 2;
        g.setColor(new Color(0, 0, 0, 170)); // see-through black, so the text is readable on the background
        g.fillRoundRect(left, top, BOX_WIDTH, (current.size() + 1) * ROW_HEIGHT + 24, 20, 20);

        g.setFont(new Font(Font.MONOSPACED, Font.BOLD, 26));
        g.setColor(Color.YELLOW);
        g.drawString("TOP 10", centreX - g.getFontMetrics().stringWidth("TOP 10") / 2, top + ROW_HEIGHT);
        if (now.mine() >= 0) {
            g.setColor(new Color(240, 90, 20)); // koi orange
            g.fillRoundRect(left + 14, top + (now.mine() + 2) * ROW_HEIGHT - 27, BOX_WIDTH - 28, ROW_HEIGHT, 12, 12);
        }
        g.setColor(Color.WHITE);
        for (int i = 0; i < current.size(); i++) {
            g.drawString(current.get(i), left + 30, top + (i + 2) * ROW_HEIGHT);
        }
    }
}
