/**
 * A vehicle in the parking system.
 * Holds identity and attributes; assignedSpotId reflects where the car is parked (null if not parked).
 */
public class Car {
    private final int id;
    private final boolean isDayParking;
    private final CarSize size;
    private String assignedSpotId;

    public Car(int id, boolean isDayParking, CarSize size) {
        this.id = id;
        this.isDayParking = isDayParking;
        this.size = size;
        this.assignedSpotId = null;
    }

    public int getId() { return id; }
    public boolean isDayParking() { return isDayParking; }
    public boolean isElectric() { 
        if (size == CarSize.ELEC) {
            return true;
        } else {
            return false;
        }
    }
    public CarSize getSize() { return size; }

    /** ID of the spot where this car is parked, or null if not parked. */
    public String getAssignedSpotId() { return assignedSpotId; }

    /** Called when the car is parked at or removed from a spot (internal use / parking logic). */
    public void setAssignedSpotId(String spotId) {
        this.assignedSpotId = spotId;
    }

    public boolean isParked() {
        return assignedSpotId != null;
    }
}
