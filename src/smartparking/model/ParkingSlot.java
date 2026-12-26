package smartparking.model;

import java.time.Instant;

public final class ParkingSlot {
    private final String id;
    private final Vehicle.Type type;
    private Vehicle vehicle;
    private Instant parkedAt;
    public ParkingSlot(String id, Vehicle.Type type) {
        this.id = id;
        this.type = type;
    }
    public String id() { return id; }
    public Vehicle.Type type() { return type; }
    public boolean free() { return vehicle == null; }
    public Vehicle vehicle() { return vehicle; }
    public Instant parkedAt() { return parkedAt; }
    public void assign(Vehicle vehicle, Instant now) {
        if (!free() || vehicle.type() != type) {
            throw new IllegalStateException("Incompatible or occupied slot");
        }
        this.vehicle = vehicle;
        parkedAt = now;
    }
    public void release() {
        vehicle = null;
        parkedAt = null;
    }
}
