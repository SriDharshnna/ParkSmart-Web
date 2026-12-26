package smartparking.core;

import smartparking.model.Vehicle;
import smartparking.model.ParkingSlot;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.LinkedBlockingQueue;

public final class ParkingManager implements AutoCloseable {
    public record SlotView(String id, Vehicle.Type type, String number) {
        public boolean free() { return number == null; }
    }
    public record QueueView(String number, Vehicle.Type type) {}
    public record Receipt(String number, String slot, long minutes, long fee) {}
    public record Snapshot(List<SlotView> slots, List<QueueView> waiting,
                           List<String> events, long revenue, int completed,
                           String lastError) {}
    private final List<ParkingSlot> slots = new ArrayList<>();
    private final Queue<Vehicle> waiting = new LinkedList<>();
    private final Registry<ParkingSlot> parked = new Registry<>();
    private final Registry<Vehicle> queued = new Registry<>();
    private final Deque<String> events = new ArrayDeque<>();
    private final List<LinkedBlockingQueue<Runnable>> gateTasks = new ArrayList<>();
    private final List<Thread> workers = new ArrayList<>();
    private final Path journal;
    private long revenue;
    private int completed;
    private String lastError = "";
    private boolean closed;

    public ParkingManager(Path journal) {
        this.journal = journal;
        for (int i = 1; i <= 6; i++) slots.add(new ParkingSlot("B" + i, Vehicle.Type.BIKE));
        for (int i = 1; i <= 8; i++) slots.add(new ParkingSlot("C" + i, Vehicle.Type.CAR));
        for (int i = 1; i <= 2; i++) slots.add(new ParkingSlot("T" + i, Vehicle.Type.TRUCK));
        for (String name : List.of("Gate A", "Gate B", "Exit Gate")) {
            LinkedBlockingQueue<Runnable> queue = new LinkedBlockingQueue<>();
            gateTasks.add(queue);
            Thread worker = new Thread(() -> {
                try {
                    while (!Thread.currentThread().isInterrupted()) queue.take().run();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
            }, name);
            workers.add(worker);
            worker.setDaemon(true);
            worker.start();
        }
        log("Parking control online. Two entry gates and one exit gate ready.");
    }

    public static String validatedPlate(String plate) throws ParkingException {
        String normalized = Vehicle.normalize(plate == null ? "" : plate);
        if (!normalized.matches("[A-Z0-9]{4,12}") ||
            !normalized.matches(".*[A-Z].*") || !normalized.matches(".*[0-9].*")) {
            throw new ParkingException("Use 4-12 letters/digits, including both (e.g. TN33AB1234).");
        }
        return normalized;
    }
    // The synchronized operation makes the availability check and assignment atomic.
    public synchronized String enter(String plate, Vehicle.Type type) throws ParkingException {
        String number = validatedPlate(plate);
        if (type == null) throw new ParkingException("Select a vehicle type.");
        if (parked.contains(number) || queued.contains(number))
            throw new ParkingException(number + " is already parked or waiting.");
        Vehicle vehicle = Vehicle.create(number, type);
        ParkingSlot slot = available(type);
        if (slot == null) {
            waiting.add(vehicle);
            queued.add(number, vehicle);
            log(number + " joined the " + type + " waiting queue.");
            return "No " + type + " slot available. Added to queue.";
        }
        allocate(vehicle, slot);
        return number + " allocated to " + slot.id() + ".";
    }
    private ParkingSlot available(Vehicle.Type type) {
        for (ParkingSlot s : slots) if (s.type() == type && s.free()) return s;
        return null;
    }
    private void allocate(Vehicle vehicle, ParkingSlot slot) {
        slot.assign(vehicle, Instant.now());
        parked.add(vehicle.number(), slot);
        log(vehicle.number() + " parked in " + slot.id() + ".");
    }
    public synchronized Receipt exit(String plate, Long simulatedMinutes) throws ParkingException {
        String number = validatedPlate(plate);
        ParkingSlot slot = parked.get(number);
        if (slot == null) throw new ParkingException(number + " is not currently parked.");
        if (simulatedMinutes != null && (simulatedMinutes < 0 || simulatedMinutes > 525600))
            throw new ParkingException("Demo minutes must be between 0 and 525600.");
        Vehicle vehicle = slot.vehicle();
        long minutes = simulatedMinutes != null ? simulatedMinutes :
                actualMinutes(slot.parkedAt(), Instant.now());
        long fee = vehicle.feeForMinutes(minutes);
        Receipt receipt = new Receipt(number, slot.id(), minutes, fee);
        parked.remove(number);
        slot.release();
        revenue += fee;
        completed++;
        log(number + " exited " + slot.id() + ". Fee: Rs. " + fee);
        save(receipt, vehicle.type(), simulatedMinutes != null);
        // First matching waiting vehicle is promoted, preserving FIFO within a type.
        Iterator<Vehicle> it = waiting.iterator();
        while (it.hasNext()) {
            Vehicle next = it.next();
            if (next.type() == slot.type()) {
                it.remove();
                queued.remove(next.number());
                allocate(next, slot);
                log("Waiting vehicle " + next.number() + " automatically promoted.");
                break;
            }
        }
        return receipt;
    }
    private static long actualMinutes(Instant start, Instant end) {
        Duration duration = Duration.between(start, end);
        if (duration.isNegative() || duration.isZero()) return 0;
        long seconds = duration.getSeconds() + (duration.getNano() > 0 ? 1 : 0);
        return (seconds + 59) / 60;
    }
    public synchronized void cancelWaiting(String plate) throws ParkingException {
        String number = validatedPlate(plate);
        Vehicle vehicle = queued.remove(number);
        if (vehicle == null) throw new ParkingException(number + " is not in the waiting queue.");
        waiting.remove(vehicle);
        log(number + " removed from waiting queue.");
    }
    private void save(Receipt r, Vehicle.Type type, boolean simulated) {
        try {
            Path parent = journal.toAbsolutePath().getParent();
            if (parent != null) Files.createDirectories(parent);
            if (!Files.exists(journal) || Files.size(journal) == 0)
                Files.writeString(journal, "time,plate,type,slot,minutes,fee_inr,demo\n",
                    StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            Files.writeString(journal, Instant.now() + "," + r.number() + "," + type + "," +
                r.slot() + "," + r.minutes() + "," + r.fee() + "," + simulated + "\n",
                StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ex) {
            lastError = "Could not write receipt history: " + ex.getMessage();
            log(lastError);
        }
    }
    private synchronized void log(String message) {
        String gate = Thread.currentThread().getName();
        if (events.size() >= 100) events.removeLast();
        events.addFirst(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")) +
                "  [" + gate + "]  " + message);
    }
    public synchronized Snapshot snapshot() {
        List<SlotView> views = new ArrayList<>();
        for (ParkingSlot s : slots) views.add(new SlotView(s.id(), s.type(),
                s.free() ? null : s.vehicle().number()));
        List<QueueView> q = new ArrayList<>();
        for (Vehicle v : waiting) q.add(new QueueView(v.number(), v.type()));
        return new Snapshot(List.copyOf(views), List.copyOf(q), List.copyOf(events),
                revenue, completed, lastError);
    }
    @FunctionalInterface public interface Operation {
        String run() throws ParkingException;
    }
    @FunctionalInterface public interface Result {
        void accept(String message, boolean error);
    }
    public synchronized boolean submit(int gate, Operation operation, Result result) {
        if (closed) return false;
        gateTasks.get(gate).add(() -> {
            try {
                result.accept(operation.run(), false);
            } catch (ParkingException ex) {
                log("Rejected: " + ex.getMessage());
                result.accept(ex.getMessage(), true);
            }
        });
        return true;
    }
    @Override public synchronized void close() {
        closed = true;
        for (Thread thread : workers) thread.interrupt();
    }
}
