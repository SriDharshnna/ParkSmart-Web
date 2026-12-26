package smartparking.ui;

import smartparking.core.ParkingManager;
import smartparking.model.Vehicle;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

public final class ParkingPanel extends JPanel implements AutoCloseable {
    private static final Color PAPER = new Color(242, 246, 245);
    private static final Color INK = new Color(23, 43, 45);
    private static final Color GREEN = new Color(33, 111, 87);
    private static final Color RED = new Color(159, 58, 54);
    private static final Color MUTED = new Color(97, 116, 116);
    private final ParkingManager manager;
    private final JLabel available = new JLabel("16"), occupied = new JLabel("0"),
            waitingCount = new JLabel("0"), revenue = new JLabel("Rs. 0");
    private final JLabel notice = new JLabel("Ready — enter a vehicle or run the demo.");
    private final JTextField plate = new JTextField(13), exitPlate = new JTextField(13);
    private final JTextField minutes = new JTextField(7);
    private final JComboBox<Vehicle.Type> type = new JComboBox<>(Vehicle.Type.values());
    private final DefaultListModel<String> queueModel = new DefaultListModel<>();
    private final JList<String> queueList = new JList<>(queueModel);
    private final JTextArea activity = new JTextArea();
    private final Map<String, JButton> slotButtons = new HashMap<>();
    private final AtomicInteger simulationNumber = new AtomicInteger(1000);
    private final Timer refreshTimer;
    private boolean disposed;

    public ParkingPanel(ParkingManager manager) {
        this.manager = manager;
        setLayout(new BorderLayout(14, 14));
        setBackground(PAPER);
        setBorder(new EmptyBorder(16, 20, 16, 20));
        add(header(), BorderLayout.NORTH);
        JPanel content = new JPanel(new BorderLayout(14, 14));
        content.setOpaque(false);
        JPanel main = new JPanel(new BorderLayout(0, 12));
        main.setOpaque(false);
        main.add(metrics(), BorderLayout.NORTH);
        main.add(slotMap(), BorderLayout.CENTER);
        main.add(history(), BorderLayout.SOUTH);
        content.add(main, BorderLayout.CENTER);
        content.add(controls(), BorderLayout.EAST);
        add(content, BorderLayout.CENTER);
        notice.setFont(new Font("SansSerif", Font.BOLD, 13));
        notice.setForeground(GREEN);
        notice.setBorder(new EmptyBorder(7, 10, 7, 10));
        add(notice, BorderLayout.SOUTH);
        refresh();
        refreshTimer = new Timer(250, e -> refresh());
        refreshTimer.start();
    }
    private JPanel header() {
        JPanel p = new JPanel(new BorderLayout());
        p.setOpaque(false);
        JPanel words = new JPanel(new GridLayout(2, 1));
        words.setOpaque(false);
        JLabel title = new JLabel("ParkSmart");
        title.setFont(new Font("SansSerif", Font.BOLD, 29));
        title.setForeground(INK);
        words.add(title);
        JLabel subtitle = new JLabel("Live parking control • Two entry gates / one exit gate");
        subtitle.setForeground(MUTED);
        words.add(subtitle);
        p.add(words, BorderLayout.CENTER);
        JButton demo = button("Simulate rush", GREEN);
        demo.addActionListener(e -> runRush());
        p.add(demo, BorderLayout.EAST);
        return p;
    }
    private JPanel whitePanel(LayoutManager layout) {
        JPanel panel = new JPanel(layout);
        panel.setBackground(Color.WHITE);
        panel.setBorder(new EmptyBorder(12, 12, 12, 12));
        return panel;
    }
    private JPanel metrics() {
        JPanel p = new JPanel(new GridLayout(1, 4, 10, 0));
        p.setOpaque(false);
        p.add(metric("AVAILABLE", available, GREEN));
        p.add(metric("OCCUPIED", occupied, RED));
        p.add(metric("WAITING", waitingCount, INK));
        p.add(metric("SESSION REVENUE", revenue, GREEN));
        return p;
    }
    private JPanel metric(String label, JLabel value, Color accent) {
        JPanel p = whitePanel(new GridLayout(2, 1, 4, 4));
        JLabel l = new JLabel(label);
        l.setForeground(MUTED);
        l.setFont(new Font("SansSerif", Font.BOLD, 10));
        value.setFont(new Font("SansSerif", Font.BOLD, 22));
        value.setForeground(accent);
        p.add(l); p.add(value);
        return p;
    }
    private JPanel slotMap() {
        JPanel p = whitePanel(new BorderLayout(0, 8));
        p.add(heading("Parking layout"), BorderLayout.NORTH);
        JPanel lanes = new JPanel(new GridLayout(3, 1, 0, 10));
        lanes.setOpaque(false);
        lanes.add(lane("Car · Rs. 30 / hour", "C", 8));
        lanes.add(lane("Bike · Rs. 10 / hour", "B", 6));
        lanes.add(lane("Truck · Rs. 50 / hour", "T", 2));
        p.add(lanes, BorderLayout.CENTER);
        JLabel legend = new JLabel("Green = available     Red = occupied     Click an occupied slot to select for exit");
        legend.setForeground(MUTED);
        legend.setFont(new Font("SansSerif", Font.PLAIN, 11));
        p.add(legend, BorderLayout.SOUTH);
        return p;
    }
    private JPanel lane(String label, String prefix, int count) {
        JPanel p = new JPanel(new BorderLayout(0, 5));
        p.setOpaque(false);
        JLabel labelView = new JLabel(label);
        labelView.setForeground(INK);
        labelView.setFont(new Font("SansSerif", Font.BOLD, 12));
        p.add(labelView, BorderLayout.NORTH);
        JPanel row = new JPanel(new GridLayout(1, 8, 5, 0));
        row.setOpaque(false);
        for (int i = 1; i <= 8; i++) {
            if (i > count) { row.add(new JPanel()); continue; }
            String id = prefix + i;
            JButton b = new JButton();
            b.setMargin(new Insets(2, 1, 2, 1));
            b.setFont(new Font("SansSerif", Font.BOLD, 10));
            b.setOpaque(true);
            b.setBorderPainted(false);
            b.setFocusPainted(false);
            b.setContentAreaFilled(true);
            b.setPreferredSize(new Dimension(75, 59));
            b.addActionListener(e -> {
                Object number = b.getClientProperty("plate");
                if (number != null) exitPlate.setText(number.toString());
            });
            slotButtons.put(id, b);
            row.add(b);
        }
        p.add(row, BorderLayout.CENTER);
        return p;
    }
    private JPanel controls() {
        JPanel p = whitePanel(new BorderLayout(0, 12));
        p.setPreferredSize(new Dimension(278, 520));
        JPanel form = new JPanel();
        form.setOpaque(false);
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        form.add(heading("Vehicle entry"));
        form.add(Box.createVerticalStrut(10));
        field(form, "Registration number", plate);
        field(form, "Vehicle type", type);
        JPanel gates = new JPanel(new GridLayout(1, 2, 8, 0));
        gates.setOpaque(false);
        for (int i = 0; i < 2; i++) {
            int gate = i;
            JButton b = button(i == 0 ? "Gate A" : "Gate B", GREEN);
            b.addActionListener(e -> submitEntry(gate));
            gates.add(b);
        }
        form.add(gates);
        form.add(Box.createVerticalStrut(20));
        form.add(new JSeparator());
        form.add(Box.createVerticalStrut(15));
        form.add(heading("Vehicle exit"));
        form.add(Box.createVerticalStrut(10));
        field(form, "Registration / click a slot", exitPlate);
        field(form, "Demo minutes (optional)", minutes);
        JLabel note = new JLabel("Blank = actual parking duration");
        note.setFont(new Font("SansSerif", Font.PLAIN, 11));
        note.setForeground(MUTED);
        note.setAlignmentX(Component.LEFT_ALIGNMENT);
        form.add(note);
        form.add(Box.createVerticalStrut(7));
        JButton checkout = button("Calculate fee & exit", INK);
        checkout.setAlignmentX(Component.LEFT_ALIGNMENT);
        checkout.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
        checkout.addActionListener(e -> submitExit());
        form.add(checkout);
        p.add(form, BorderLayout.NORTH);
        JPanel q = new JPanel(new BorderLayout(0, 6));
        q.setOpaque(false);
        q.add(heading("Waiting queue"), BorderLayout.NORTH);
        queueList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        q.add(new JScrollPane(queueList), BorderLayout.CENTER);
        JButton cancel = button("Cancel selected request", INK);
        cancel.addActionListener(e -> {
            String selected = queueList.getSelectedValue();
            if (selected != null) {
                String number = selected.split(" ")[0];
                dispatch(2, () -> { manager.cancelWaiting(number); return number + " cancelled."; }, false);
            } else notice("Select a waiting vehicle first.", true);
        });
        q.add(cancel, BorderLayout.SOUTH);
        p.add(q, BorderLayout.CENTER);
        return p;
    }
    private void field(JPanel p, String label, JComponent component) {
        JLabel l = new JLabel(label);
        l.setForeground(MUTED);
        l.setFont(new Font("SansSerif", Font.PLAIN, 12));
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        component.setAlignmentX(Component.LEFT_ALIGNMENT);
        component.setMaximumSize(new Dimension(Integer.MAX_VALUE, 31));
        p.add(l);
        p.add(Box.createVerticalStrut(4));
        p.add(component);
        p.add(Box.createVerticalStrut(9));
    }
    private JPanel history() {
        JPanel p = whitePanel(new BorderLayout(0, 7));
        p.add(heading("Live gate activity"), BorderLayout.NORTH);
        activity.setEditable(false);
        activity.setFont(new Font("Monospaced", Font.PLAIN, 11));
        activity.setForeground(INK);
        activity.setRows(6);
        p.add(new JScrollPane(activity), BorderLayout.CENTER);
        return p;
    }
    private JLabel heading(String text) {
        JLabel l = new JLabel(text);
        l.setFont(new Font("SansSerif", Font.BOLD, 16));
        l.setForeground(INK);
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        return l;
    }
    private JButton button(String text, Color bg) {
        JButton b = new JButton(text);
        b.setBackground(bg);
        b.setForeground(Color.WHITE);
        b.setFont(new Font("SansSerif", Font.BOLD, 12));
        b.setFocusPainted(false);
        b.setBorder(new EmptyBorder(9, 9, 9, 9));
        b.setOpaque(true);
        return b;
    }
    private void submitEntry(int gate) {
        final String number = plate.getText();
        final Vehicle.Type selected = (Vehicle.Type) type.getSelectedItem();
        dispatch(gate, () -> manager.enter(number, selected), false);
    }
    private void submitExit() {
        final String number = exitPlate.getText();
        Long duration = null;
        try {
            if (!minutes.getText().isBlank()) duration = Long.parseLong(minutes.getText().trim());
        } catch (NumberFormatException ex) {
            notice("Enter a valid number of demo minutes.", true); return;
        }
        final Long elapsed = duration;
        dispatch(2, () -> {
            ParkingManager.Receipt r = manager.exit(number, elapsed);
            return "Receipt: " + r.number() + " | Slot " + r.slot() + " | " + r.minutes() +
                    " min | Fee Rs. " + r.fee();
        }, true);
    }
    private void dispatch(int gate, ParkingManager.Operation op, boolean receipt) {
        boolean accepted = manager.submit(gate, op, (message, error) ->
            SwingUtilities.invokeLater(() -> {
                if (!disposed) {
                    notice(message, error);
                    refresh();
                    if (receipt && !error) JOptionPane.showMessageDialog(this, message,
                            "Parking receipt", JOptionPane.INFORMATION_MESSAGE);
                }
            }));
        if (!accepted) notice("Parking controller stopped.", true);
    }
    private void runRush() {
        // Concurrent worker queues receive 12 car requests; only 8 car slots exist.
        for (int i = 0; i < 12; i++) {
            final String number = "DEMO" + simulationNumber.incrementAndGet();
            dispatch(i % 2, () -> manager.enter(number, Vehicle.Type.CAR), false);
        }
    }
    private void notice(String text, boolean error) {
        notice.setText(text);
        notice.setForeground(error ? RED : GREEN);
    }
    public void refresh() {
        ParkingManager.Snapshot s = manager.snapshot();
        int free = 0;
        for (ParkingManager.SlotView slot : s.slots()) {
            JButton b = slotButtons.get(slot.id());
            if (slot.free()) free++;
            b.setBackground(slot.free() ? new Color(220, 243, 229) : new Color(249, 220, 219));
            b.setForeground(slot.free() ? GREEN : RED);
            b.setText("<html><center>" + slot.id() + "<br>" +
                    (slot.free() ? "FREE" : slot.number()) + "</center></html>");
            b.putClientProperty("plate", slot.number());
            b.setToolTipText(slot.free() ? "Available " + slot.type() + " slot" : "Click to select " + slot.number());
        }
        available.setText(String.valueOf(free));
        occupied.setText(String.valueOf(s.slots().size() - free));
        waitingCount.setText(String.valueOf(s.waiting().size()));
        revenue.setText("Rs. " + s.revenue());
        String selection = queueList.getSelectedValue();
        java.util.List<String> items = s.waiting().stream()
                .map(v -> v.number() + "  " + v.type()).toList();
        boolean same = items.size() == queueModel.size();
        if (same) for (int i = 0; i < items.size(); i++) {
            if (!items.get(i).equals(queueModel.get(i))) { same = false; break; }
        }
        if (!same) {
            queueModel.clear();
            items.forEach(queueModel::addElement);
            if (selection != null) queueList.setSelectedValue(selection, true);
        }
        String log = String.join("\n", s.events());
        if (!activity.getText().equals(log)) { activity.setText(log); activity.setCaretPosition(0); }
        if (!s.lastError().isEmpty()) notice(s.lastError(), true);
    }
    @Override public void close() {
        disposed = true;
        refreshTimer.stop();
        manager.close();
    }
}
