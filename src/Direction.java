/**
 * Represents the edge relationship between adjacent parking spots.
 * ParkingSpot = node, Direction = edges, ParkingLot = graph
 */
public enum Direction {
    LEFT,
    RIGHT,
    BEHIND,
    FRONT;

    /** Opposite direction for bidirectional navigation */
    public Direction opposite() {
        return switch (this) {
            case LEFT -> RIGHT;
            case RIGHT -> LEFT;
            case BEHIND -> FRONT;
            case FRONT -> BEHIND;
        };
    }
}
