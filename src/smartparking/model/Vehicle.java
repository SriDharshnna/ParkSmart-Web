package smartparking.model;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

interface Billable {
    long feeForMinutes(long minutes);
}

public abstract class Vehicle implements Billable {
    public enum Type { BIKE, CAR, TRUCK }
    private final String number;
    private final Instant arrival;
    protected Vehicle(String number) {
        this(number, Instant.now());
    }
    protected Vehicle(String number, Instant arrival) {
        this.number = number;
        this.arrival = arrival;
    }
    public String number() { return number; }
    public Instant arrival() { return arrival; }
    public abstract Type type();
    public abstract int rate();
    @Override public long feeForMinutes(long minutes) {
        return Math.max(1L, (Math.max(0L, minutes) + 59L) / 60L) * rate();
    }
    public long elapsedMinutes(Instant now) {
        return Math.max(0L, Duration.between(arrival, now).toMinutes());
    }
    public static String normalize(String input) {
        return input.trim().toUpperCase(Locale.ROOT).replace(" ", "").replace("-", "");
    }
    public static Vehicle create(String number, Type type) {
        switch (type) {
            case BIKE: return new Bike(number);
            case CAR: return new Car(number);
            case TRUCK: return new Truck(number);
            default: throw new IllegalArgumentException("Unknown vehicle type");
        }
    }
    public static final class Bike extends Vehicle {
        public Bike(String plate) { super(plate); }
        @Override public Type type() { return Type.BIKE; }
        @Override public int rate() { return 10; }
    }
    public static final class Car extends Vehicle {
        public Car(String plate) { super(plate); }
        @Override public Type type() { return Type.CAR; }
        @Override public int rate() { return 30; }
    }
    public static final class Truck extends Vehicle {
        public Truck(String plate) { super(plate); }
        @Override public Type type() { return Type.TRUCK; }
        @Override public int rate() { return 50; }
    }
}
