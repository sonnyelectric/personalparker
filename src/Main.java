import java.nio.file.Paths;
import java.util.Map;

/** CLI: load Delfina lot, then run commands to check neighbors and spot type/full. */
public class Main {
    private static final String USAGE =
            "Usage: ./compile-and-run.sh <command> [spotId]   (or: java -cp out Main <command> [spotId])\n"
                    + "  neighbors <spotId>   List all neighbors of the spot (by direction).\n"
                    + "  spot <spotId>        Show spot id, type (SHORT, HUGE, EXIT, STREET), and full (occupied).\n"
                    + "  help                  Show this message.\n"
                    + "Example: ./compile-and-run.sh neighbors P2\n"
                    + "         ./compile-and-run.sh spot G102";

    public static void main(String[] args) throws Exception {
        var parser = new DelfinaCsvParser();
        var layoutBuilder = parser.parse(Paths.get("Delfina_ParkingLot - Sheet1.csv"));
        Map<String, ParkingSpot> layout = layoutBuilder.build();
        var lot = new ParkingLot(layout);

        if (args.length == 0) {
            System.out.println("Loaded " + lot.size() + " spots.");
            System.out.println(USAGE);
            return;
        }

        String command = args[0].toLowerCase();
        if ("help".equals(command)) {
            System.out.println(USAGE);
            return;
        }

        if (args.length < 2) {
            System.err.println("Missing spotId for command: " + command);
            System.err.println(USAGE);
            System.exit(1);
        }
        String spotId = args[1];

        switch (command) {
            case "neighbors" -> printNeighbors(lot, spotId);
            case "spot" -> printSpotInfo(lot, spotId);
            default -> {
                System.err.println("Unknown command: " + command);
                System.err.println(USAGE);
                System.exit(1);
            }
        }
    }

    private static void printNeighbors(ParkingLot lot, String spotId) {
        var spot = lot.getSpot(spotId);
        if (spot.isEmpty()) {
            System.err.println("Spot not found: " + spotId);
            System.exit(1);
        }
        var neighbors = spot.get().getNeighbors();
        if (neighbors.isEmpty()) {
            System.out.println(spotId + " has no neighbors.");
            return;
        }
        System.out.println("Neighbors of " + spotId + ":");
        neighbors.forEach((dir, id) -> {
            String typeStr = lot.getSpot(id).map(s -> " (" + s.getType() + ")").orElse("");
            System.out.println("  " + dir + " -> " + id + typeStr);
        });
    }

    private static void printSpotInfo(ParkingLot lot, String spotId) {
        var spot = lot.getSpot(spotId);
        if (spot.isEmpty()) {
            System.err.println("Spot not found: " + spotId);
            System.exit(1);
        }
        var s = spot.get();
        System.out.println("id: " + s.getId());
        System.out.println("type: " + s.getType());
        System.out.println("full: " + s.isFull());
    }
}
