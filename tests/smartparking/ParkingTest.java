package smartparking;

import smartparking.core.ParkingException;
import smartparking.core.ParkingManager;
import smartparking.model.Vehicle;
import smartparking.ui.ParkingPanel;
import javax.swing.SwingUtilities;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public final class ParkingTest {
    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
        System.out.println("PASS: " + description);
    }
    public static void main(String[] args) throws Exception {
        Path log = Files.createTempDirectory("parking-test").resolve("history.csv");
        try (ParkingManager manager = new ParkingManager(log)) {
            check(manager.snapshot().slots().size() == 16, "16 slots created");
            // Race two gate workers to park the same registration.
            CountDownLatch samePlate = new CountDownLatch(2);
            AtomicInteger failures = new AtomicInteger();
            for (int i = 0; i < 2; i++)
                manager.submit(i, () -> manager.enter("TN33AB1234", Vehicle.Type.CAR),
                    (message, error) -> { if (error) failures.incrementAndGet(); samePlate.countDown(); });
            check(samePlate.await(5, TimeUnit.SECONDS) && failures.get() == 1,
                    "simultaneous duplicate registrations rejected exactly once");
            for (int i = 0; i < 9; i++) manager.enter("DEMO" + (200 + i), Vehicle.Type.CAR);
            var snapshot = manager.snapshot();
            check(snapshot.slots().stream().filter(s -> s.type() == Vehicle.Type.CAR && !s.free()).count() == 8,
                    "car capacity not exceeded");
            check(snapshot.waiting().size() == 2, "overflow queued");
            var receipt = manager.exit("TN33AB1234", 61L);
            check(receipt.fee() == 60, "61-minute car fee billed as two hours");
            check(manager.snapshot().waiting().size() == 1 &&
                  manager.snapshot().slots().stream().anyMatch(s -> "DEMO207".equals(s.number())),
                    "first waiting car automatically promoted");
            manager.cancelWaiting("DEMO208");
            check(manager.snapshot().waiting().isEmpty(), "waiting request cancelled");
            manager.enter("TN33BI123", Vehicle.Type.BIKE);
            check(manager.exit("TN33BI123", 0L).fee() == 10, "minimum one-hour bike fee");
            check(manager.snapshot().revenue() == 70, "session revenue calculated");
            check(Files.readAllLines(log).size() == 3, "CSV header and receipts written");
            try { manager.enter("?", Vehicle.Type.CAR); throw new AssertionError("Invalid plate accepted"); }
            catch (ParkingException expected) { check(true, "invalid registration rejected"); }
            try { manager.exit("TN33XX999", 10L); throw new AssertionError("Unknown car exited"); }
            catch (ParkingException expected) { check(true, "unknown vehicle cannot exit"); }
        }
        try (ParkingManager manager = new ParkingManager(log)) {
            for (int i = 0; i < 7; i++) manager.enter("RACE" + (100 + i), Vehicle.Type.CAR);
            CountDownLatch done = new CountDownLatch(2);
            for (int i = 0; i < 2; i++) {
                final String registration = "LAST" + (100 + i);
                manager.submit(i, () -> manager.enter(registration, Vehicle.Type.CAR),
                    (message, error) -> done.countDown());
            }
            check(done.await(5, TimeUnit.SECONDS), "two gates race for the final car slot");
            check(manager.snapshot().slots().stream().filter(s -> s.type() == Vehicle.Type.CAR && !s.free()).count() == 8 &&
                  manager.snapshot().waiting().size() == 1, "atomic allocation prevents double booking");
            manager.enter("TRUCK123", Vehicle.Type.TRUCK);
            check(manager.exit("TRUCK123", 120L).fee() == 100, "truck rate and type-specific capacity");
        }
        // Construct and update Swing panel headlessly to catch initialization errors.
        SwingUtilities.invokeAndWait(() -> {
            ParkingManager manager = new ParkingManager(log);
            ParkingPanel panel = new ParkingPanel(manager);
            panel.refresh();
            panel.close();
        });
        check(true, "Swing panel constructs and refreshes headlessly");
        System.out.println("All tests passed.");
    }
}
