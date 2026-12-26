# ParkSmart
## Concurrent smart parking and resource allocation simulator
**Course:** 24ADC31 – Java Programming

ParkSmart is a desktop simulation of a multi-gate parking facility. It is built with Core Java and Swing with no third-party dependencies. It demonstrates the engineering problem of allocating a shared, limited resource when multiple independent threads submit requests simultaneously.

## Run (recommended)
Install a **Java 21 JDK**. Extract the ZIP, open the SmartParking project folder in a terminal and run:

    java -jar ParkSmart.jar

On Windows you can also double-click run.bat. On Linux/macOS use bash run.sh.
The program creates parking_history.csv in its working directory after the first completed exit.

## Demonstration
1. Enter TN33AB1234 and select CAR. Click Gate A. Slot C1 turns red.
2. Try the same registration at Gate B. The duplicate is rejected.
3. Click Simulate rush. Two worker threads submit 12 car requests. Eight car slots is the capacity; overflow waits.
4. Click any occupied car slot; the exit form is populated.
5. Enter 61 in demo minutes and click Calculate fee & exit. An illustrative car receipt of Rs. 60 appears. The oldest waiting car is immediately assigned the newly freed slot.
6. Try a bike or truck while the car slots are full. They use independent type-matched capacities.
7. Inspect the gate activity and parking_history.csv. Exit rows include timestamp, plate, type, slot, minutes, charge and whether duration was simulated.

Simulate rush submits real operations to two background entry threads; it is not an animation of hard-coded results. Test durations can be entered manually for classroom demonstration, or left blank to calculate real elapsed time.

## Architecture

    Swing dashboard (Event Dispatch Thread)
              |
        Request dispatcher
       /       |         \
    Gate A    Gate B    Exit Gate  (independent background threads)
       \       |         /
    ParkingManager (synchronized shared state)
       |             |             |
    Slot list    FIFO queue    Generic registries
       |
    Fee calculation via Vehicle subclass's rate
       |
    CSV receipt history

The gate workers block while awaiting operations, rather than spinning. ParkingManager holds a monitor lock while checking availability, validating duplicates, assigning/releasing slots and promoting queued vehicles. Only one thread can update allocation state at a time. Callbacks update Swing on its Event Dispatch Thread. Slots support matching vehicle types only; waiting is FIFO among vehicles of the same type.

## Java syllabus mapping
| Unit | Topic | Where it appears |
| --- | --- | --- |
| I | OOP, variables, operators, control statements and strings | Validation, rates, loop-based slot generation and lookup |
| II | Classes, objects, constructors, this, methods, static and nested classes | Vehicle, ParkingSlot, ParkingManager, Vehicle subclasses |
| III | Inheritance, abstraction, interfaces, overriding, final and packages | Abstract Vehicle, Billable interface, overridden rate(), Bike/Car/Truck and packages |
| IV | User-defined exceptions, exception handling, multithreading, synchronization, I/O | ParkingException, three gate threads, synchronized state, blocking queues, CSV output |
| V | Generics and collection classes/interfaces | Registry<T>, List, Queue, LinkedList, Map, Deque, LinkedBlockingQueue |
This is a model of the principal subject concepts, not a claim to cover every individual syllabus subtopic. It does not use deprecated Thread.stop/suspend/resume; safe interruption stops the workers.

## Pricing rules (simulation)
| Type | Slots | Charge per started hour |
| --- | --- | --- |
| Bike | 6 | Rs. 10 |
| Car | 8 | Rs. 30 |
| Truck | 2 | Rs. 50 |
Minimum one-hour charge. Waiting time before actual slot allocation is not billed. Rates are project assumptions, not real tariffs.

## Source structure
- src/smartparking/Main.java — application entry point
- src/smartparking/model/Vehicle.java — abstract class and concrete vehicle classes
- src/smartparking/model/ParkingSlot.java — slot state
- src/smartparking/core/Registry.java — generic type-safe map
- src/smartparking/core/ParkingException.java — custom checked exception
- src/smartparking/core/ParkingManager.java — concurrency, allocation, waiting queue and receipts
- src/smartparking/ui/ParkingPanel.java — Swing UI
- tests/smartparking/ParkingTest.java — headless regression tests

## Build and tests
On Linux/macOS (JDK 21):

    bash build.sh
    bash test.sh

On Windows (JDK 21), run build.bat and test.bat.

Run the JAR with: java -jar ParkSmart.jar

## Important scope
This is a simulated parking lot, not a ready-to-deploy commercial parking system. There are no sensors, number-plate cameras, real payments or database. Parking occupancy and dashboard counters are session-only and reset on restart; completed receipt history is appended to disk. The UI needs a graphical desktop. Automated tests cover allocation, FIFO, races, billing, validation, logging, and headless UI initialization. A display-based visual review is still required on the presentation computer.

## Viva questions
1. Why not check if the slot is empty outside the synchronized method? Two threads could see it as empty before either assigns it.
2. How is polymorphism used? Vehicle is abstract; Bike, Car and Truck override the rate and type methods. Fee calculation invokes the active object's rate dynamically.
3. Why queue waiting vehicles? It preserves their ordering within the correct slot category.
4. Why use a generic registry? It enforces the type of stored objects at compile time and supports reuse for both parked and waiting vehicles.
5. Why does the GUI not perform parking operations directly? Separate workers model independent gates; Swing UI updates occur on the event dispatch thread.
6. Why create custom exceptions? They turn domain validation failures into meaningful messages without terminating the application.
7. Where is permanent data stored? The CSV receipt journal. Live parking state is intentionally not persisted.
