import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses Delfina_ParkingLot CSV and builds a ParkingLotLayout with spots
 * (including STREET and EXIT as spot types) and directional neighbors.
 * P-LOT and G-LOT are separate graphs; neighbors link valid spots including streets and exits.
 */
public class DelfinaCsvParser {

    private static final Pattern SPOT_PATTERN = Pattern.compile("^(P|G)(\\d+)(?:\\s+(.+))?$", Pattern.CASE_INSENSITIVE);

    /**
     * Reads and parses the CSV file, then returns a fully constructed layout.
     */
    public ParkingLotLayout parse(Path csvPath) throws IOException {
        List<List<String>> grid = parseCsvToGrid(csvPath);
        ParkingLotLayout layout = new ParkingLotLayout();
        Map<Cell, String> cellToSpotId = createSpotsFromGrid(grid, layout);
        linkNeighbors(grid, cellToSpotId, layout);
        return layout;
    }

    // --- CSV parsing ---

    /**
     * Reads the CSV file and returns a grid of cell values (trimmed).
     * Each row is a list of cells; rows have consistent column count by padding with empty strings.
     */
    List<List<String>> parseCsvToGrid(Path csvPath) throws IOException {
        List<String> lines = Files.readAllLines(csvPath);
        List<List<String>> grid = new ArrayList<>();
        int maxCols = 0;
        for (String line : lines) {
            String[] parts = line.split(",", -1);
            List<String> row = new ArrayList<>();
            for (String p : parts) {
                row.add(p != null ? p.trim() : "");
            }
            grid.add(row);
            maxCols = Math.max(maxCols, row.size());
        }
        for (List<String> row : grid) {
            while (row.size() < maxCols) {
                row.add("");
            }
        }
        return grid;
    }

    // --- Spot creation ---

    /**
     * Returns true if the cell value represents a parking spot (P# or G# with optional trailing type).
     */
    boolean isParkingSpotCell(String cellValue) {
        if (cellValue == null || cellValue.isEmpty()) return false;
        return SPOT_PATTERN.matcher(cellValue.trim()).matches();
    }

    /**
     * Parses a cell value into spot id and type. Returns null if not a valid spot cell.
     */
    SpotParseResult parseSpotFromCell(String cellValue) {
        if (cellValue == null || cellValue.isEmpty()) return null;
        Matcher m = SPOT_PATTERN.matcher(cellValue.trim());
        if (!m.matches()) return null;
        String prefix = m.group(1).toUpperCase();
        String num = m.group(2);
        String id = prefix + num;
        String typeText = m.group(3);
        ParkingSpot.SpotType type = parseSpotType(typeText);
        return new SpotParseResult(id, type);
    }

    private static ParkingSpot.SpotType parseSpotType(String typeText) {
        if (typeText == null || typeText.isEmpty()) return ParkingSpot.SpotType.SHORT;
        switch (typeText.trim().toUpperCase()) {
            case "SHORT": return ParkingSpot.SpotType.SHORT;
            case "TALL":  return ParkingSpot.SpotType.TALL;
            case "EXIT":  return ParkingSpot.SpotType.EXIT;
            case "STREET": return ParkingSpot.SpotType.STREET;
            default:      return ParkingSpot.SpotType.SHORT;
        }
    }

    /**
     * Creates ParkingSpot instances for every valid cell (P/G spots and STREET/EXIT cells) and adds them to the layout.
     * Returns a map from (row, col) to spot ID for neighbor linking.
     * STREET and EXIT cells get generated IDs (STREET-1, EXIT-1, ...) in row-major order.
     */
    Map<Cell, String> createSpotsFromGrid(List<List<String>> grid, ParkingLotLayout layout) {
        Map<Cell, String> cellToSpotId = new HashMap<>();
        int streetCounter = 1;
        int exitCounter = 1;
        for (int r = 0; r < grid.size(); r++) {
            List<String> row = grid.get(r);
            for (int c = 0; c < row.size(); c++) {
                String cellValue = row.get(c);
                if (cellValue == null) cellValue = "";
                cellValue = cellValue.trim();
                SpotParseResult parsed = parseSpotFromCell(cellValue);
                if (parsed != null) {
                    // Any spot whose id starts with G is large (TALL)
                    ParkingSpot.SpotType spotType = parsed.id.toUpperCase().startsWith("G")
                            ? ParkingSpot.SpotType.TALL
                            : parsed.type;
                    layout.addSpot(parsed.id, spotType);
                    layout.addSpotPosition(parsed.id, r, c);
                    cellToSpotId.put(new Cell(r, c), parsed.id);
                } else if ("STREET".equalsIgnoreCase(cellValue)) {
                    String id = "STREET-" + (streetCounter++);
                    layout.addSpot(id, ParkingSpot.SpotType.STREET);
                    layout.addSpotPosition(id, r, c);
                    cellToSpotId.put(new Cell(r, c), id);
                } else if ("EXIT".equalsIgnoreCase(cellValue)) {
                    String id = "EXIT-" + (exitCounter++);
                    layout.addSpot(id, ParkingSpot.SpotType.EXIT);
                    layout.addSpotPosition(id, r, c);
                    cellToSpotId.put(new Cell(r, c), id);
                }
            }
        }
        return cellToSpotId;
    }

    // --- Neighbor linking ---

    /**
     * Links neighbors based on grid position:
     * - Same row: cell to the left is BEHIND.
     * - Same column: cell above is LEFT.
     * Only links when both cells are valid parking spots.
     */
    void linkNeighbors(List<List<String>> grid, Map<Cell, String> cellToSpotId, ParkingLotLayout layout) {
        for (Map.Entry<Cell, String> e : cellToSpotId.entrySet()) {
            Cell cell = e.getKey();
            String spotId = e.getValue();

            // Left neighbor (same row, c-1) -> that spot is BEHIND us
            Cell left = new Cell(cell.row, cell.col - 1);
            String behindId = cellToSpotId.get(left);
            if (behindId != null) {
                layout.connectBidirectional(spotId, Direction.BEHIND, behindId);
            }

            // Above neighbor (r-1, same col) -> that spot is LEFT of us
            Cell above = new Cell(cell.row - 1, cell.col);
            String leftId = cellToSpotId.get(above);
            if (leftId != null) {
                layout.connectBidirectional(spotId, Direction.LEFT, leftId);
            }
        }
    }

    private static final class Cell {
        final int row, col;
        Cell(int row, int col) { this.row = row; this.col = col; }
        @Override public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Cell)) return false;
            Cell c = (Cell) o;
            return row == c.row && col == c.col;
        }
        @Override public int hashCode() { return 31 * row + col; }
    }

    /** Result of parsing a single cell into spot id and type. */
    public static final class SpotParseResult {
        public final String id;
        public final ParkingSpot.SpotType type;
        SpotParseResult(String id, ParkingSpot.SpotType type) {
            this.id = id;
            this.type = type;
        }
    }
}
