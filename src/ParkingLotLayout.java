import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.util.*;

/**
 * Creates and wires parking spots together.
 * Handles export/import of layout to/from a persistent format.
 */
public class ParkingLotLayout {
    private final Map<String, ParkingSpot> spots = new LinkedHashMap<>();
    private final Map<String, Map<Direction, String>> connections = new LinkedHashMap<>();
    private final Map<String, int[]> spotPositions = new LinkedHashMap<>();

    /** Add a spot with given id and type. */
    public ParkingLotLayout addSpot(String id, ParkingSpot.SpotType type) {
        spots.put(id, new ParkingSpot(id, type));
        connections.putIfAbsent(id, new EnumMap<>(Direction.class));
        return this;
    }

    /** Record grid position (row, col) for a spot. Used for visualization. */
    public ParkingLotLayout addSpotPosition(String id, int row, int col) {
        spotPositions.put(id, new int[]{row, col});
        return this;
    }

    /** Positions as spot id -> [row, col]. Empty if not set (e.g. imported layout). */
    public Map<String, int[]> getSpotPositions() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(spotPositions));
    }

    /** Connect spot fromId in direction to spot toId. Optionally wires the reverse edge. */
    public ParkingLotLayout connect(String fromId, Direction direction, String toId) {
        connections.get(fromId).put(direction, toId);
        return this;
    }

    /** Connect bidirectionally: fromId --direction--> toId and toId --opposite--> fromId. */
    public ParkingLotLayout connectBidirectional(String fromId, Direction direction, String toId) {
        connect(fromId, direction, toId);
        connect(toId, direction.opposite(), fromId);
        return this;
    }

    /** Build and return the layout as a map of spots with neighbor relationships filled in. */
    public Map<String, ParkingSpot> build() {
        Map<String, ParkingSpot> result = new LinkedHashMap<>();
        for (Map.Entry<String, ParkingSpot> e : spots.entrySet()) {
            String id = e.getKey();
            ParkingSpot spot = e.getValue();
            Map<Direction, String> neighbors = connections.getOrDefault(id, Map.of());
            result.put(id, new ParkingSpot(spot.getId(), spot.getType(), neighbors, spot.getParkedCarId()));
        }
        return result;
    }

    /**
     * Export layout to a simple text format.
     * Format: SPOT id type / EDGE fromId direction toId
     */
    public void exportTo(Writer out) throws IOException {
        Map<String, ParkingSpot> built = build();
        for (ParkingSpot spot : built.values()) {
            out.write("SPOT " + spot.getId() + " " + spot.getType().name() + "\n");
        }
        for (ParkingSpot spot : built.values()) {
            for (Map.Entry<Direction, String> e : spot.getNeighbors().entrySet()) {
                out.write("EDGE " + spot.getId() + " " + e.getKey().name() + " " + e.getValue() + "\n");
            }
        }
    }

    /**
     * Import layout from exported format.
     * Returns a map ready for ParkingLot to load.
     */
    public static Map<String, ParkingSpot> importFrom(Reader in) throws IOException {
        Map<String, ParkingSpot> spots = new LinkedHashMap<>();
        Map<String, Map<Direction, String>> connections = new LinkedHashMap<>();

        try (var scanner = new Scanner(in)) {
            while (scanner.hasNextLine()) {
                String line = scanner.nextLine().trim();
                if (line.isEmpty()) continue;
                String[] parts = line.split("\\s+");
                if (parts.length < 2) continue;

                if ("SPOT".equals(parts[0]) && parts.length >= 3) {
                    String id = parts[1];
                    ParkingSpot.SpotType type = ParkingSpot.SpotType.valueOf(parts[2]);
                    spots.put(id, new ParkingSpot(id, type));
                    connections.put(id, new EnumMap<>(Direction.class));
                } else if ("EDGE".equals(parts[0]) && parts.length >= 4) {
                    String fromId = parts[1];
                    Direction dir = Direction.valueOf(parts[2]);
                    String toId = parts[3];
                    connections.get(fromId).put(dir, toId);
                }
            }
        }

        Map<String, ParkingSpot> result = new LinkedHashMap<>();
        for (ParkingSpot spot : spots.values()) {
            Map<Direction, String> neighbors = connections.getOrDefault(spot.getId(), Map.of());
            result.put(spot.getId(), new ParkingSpot(spot.getId(), spot.getType(), neighbors));
        }
        return result;
    }
}
