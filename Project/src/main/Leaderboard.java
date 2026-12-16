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

    // volatile: a pool thread replaces the list, the Swing thread reads it
    private volatile List<String> rows = List.of("loading...");

    /** Asks the server for the top 10. It waits for the answer, so call it from the pool, never the Swing thread. */
    void load(ApiClient api) throws IOException, InterruptedException {
        HttpResponse<String> answer = api.get("/api/leaderboard");
        if (answer.statusCode() != 200) { rows = List.of("leaderboard unavailable"); return; }

        List<String> loaded = new ArrayList<>();
        Matcher m = ENTRY.matcher(answer.body());
        while (m.find()) {
            // rank, name padded to 20 characters, score lined up on the right
            loaded.add(String.format("%2d. %-20s %6s", loaded.size() + 1, m.group(1), m.group(2)));
        }
        rows = loaded;
    }

    /** Until load() has the new list. */
    void showLoading() { rows = List.of("loading..."); }

    /** For when the server can't be reached. */
    void showUnavailable() { rows = List.of("leaderboard unavailable"); }

    /** Draws the list in a dark box centred on centreX, with its top edge at top. */
    void draw(Graphics2D g, int centreX, int top) {
        List<String> current = rows; // one read, so the list can't change halfway through drawing
        int left = centreX - BOX_WIDTH / 2;
        g.setColor(new Color(0, 0, 0, 170)); // see-through black, so the text is readable on the background
        g.fillRoundRect(left, top, BOX_WIDTH, (current.size() + 1) * ROW_HEIGHT + 24, 20, 20);

        g.setFont(new Font(Font.MONOSPACED, Font.BOLD, 26));
        g.setColor(Color.YELLOW);
        g.drawString("TOP 10", centreX - g.getFontMetrics().stringWidth("TOP 10") / 2, top + ROW_HEIGHT);
        g.setColor(Color.WHITE);
        for (int i = 0; i < current.size(); i++) {
            g.drawString(current.get(i), left + 30, top + (i + 2) * ROW_HEIGHT);
        }
    }
}
