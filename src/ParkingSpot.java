import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * A single physical parking spot - the node in the graph.
 * Stores static properties, neighbor relationships, and occupancy state (car id when occupied).
 */
public class ParkingSpot {
    private final String id;
    private final SpotType type;
    private final Map<Direction, String> neighbors; // direction -> neighbor spot ID
    /** Id of the car currently parked here, or null if empty. EXIT/STREET spots must never hold cars. */
    private Integer parkedCarId;

    public ParkingSpot(String id, SpotType type) {
        this(id, type, new EnumMap<>(Direction.class), null);
    }

    public ParkingSpot(String id, SpotType type, Map<Direction, String> neighbors) {
        this(id, type, neighbors, null);
    }

    public ParkingSpot(String id, SpotType type, Map<Direction, String> neighbors, Integer parkedCarId) {
        this.id = id;
        this.type = type;
        this.neighbors = new EnumMap<>(neighbors);
        this.parkedCarId = parkedCarId;
    }


    public String getId() { return id; }
    public SpotType getType() { return type; }

    /** Id of the car currently parked in this spot, or null if empty. */
    public Integer getParkedCarId() { return parkedCarId; }

    /** Whether the spot is occupied. */
    public boolean isFull() { return parkedCarId != null; }

    /**
     * Parks a car in this spot. Validates that this spot can hold a vehicle:
     * EXIT and STREET spots never hold cars; SHORT spots only accept SMALL cars; HUGE accepts all sizes.
     * @throws IllegalStateException if this spot is EXIT or STREET, or already occupied
     * @throws IllegalArgumentException if car size is not allowed for this spot type (e.g. non-SMALL in SHORT)
     */
    public void parkCar(int carId, CarSize size) {
        if (type == SpotType.EXIT || type == SpotType.STREET) {
            throw new IllegalStateException("Cannot park in " + type + " spot (id=" + id + ")");
        }
        if (parkedCarId != null) {
            throw new IllegalStateException("Spot " + id + " is already occupied by car " + parkedCarId);
        }
        if (type == SpotType.SHORT && size != CarSize.SHORT) {
            throw new IllegalArgumentException("SHORT spot " + id + " only accepts SHORT cars, got " + size);
        }
        this.parkedCarId = carId;
    }

    /**
     * Removes the car from this spot.
     * @return the id of the car that was parked here, or null if the spot was already empty
     */
    public Integer removeCar() {
        Integer removed = parkedCarId;
        parkedCarId = null;
        return removed;
    }

    /** Returns the neighbor spot ID in the given direction, or null if none. */
    public String getNeighborId(Direction direction) {
        return neighbors.get(direction);
    }

    /** Immutable view of all neighbor relationships. */
    public Map<Direction, String> getNeighbors() {
        return Collections.unmodifiableMap(neighbors);
    }

    public enum SpotType {
        TALL,
        SHORT,
        EXIT,
        STREET,
        ELECTRIC
    }
}
