package smartparking;

import smartparking.core.ParkingManager;
import smartparking.ui.ParkingPanel;
import javax.swing.*;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.nio.file.Path;

public final class Main {
    public static void main(String[] args) {
        if (GraphicsEnvironment.isHeadless()) {
            System.err.println("ParkSmart needs a graphical desktop. Run the included tests for headless verification.");
            return;
        }
        SwingUtilities.invokeLater(() -> {
            ParkingManager manager = new ParkingManager(Path.of("parking_history.csv"));
            ParkingPanel panel = new ParkingPanel(manager);
            JFrame frame = new JFrame("ParkSmart | Parking simulator");
            frame.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
            frame.setContentPane(panel);
            frame.setSize(1100, 730);
            frame.setMinimumSize(new Dimension(1000, 650));
            frame.setLocationRelativeTo(null);
            frame.addWindowListener(new WindowAdapter() {
                @Override public void windowClosed(WindowEvent e) { panel.close(); }
            });
            frame.setVisible(true);
        });
    }
}
