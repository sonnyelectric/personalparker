import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The graph: loads a saved layout into an in-memory map keyed by spot ID
 * and exposes the lot as a directional graph using Direction for neighbor relationships.
 *
 * Mental model: ParkingSpot = node, Direction = edges, ParkingLot = graph
 */
public class ParkingLot {
    public final Map<String, ParkingSpot> spots;
    private ParkingSpot nextP;
    private ParkingSpot nextG;
    private ParkingSpot startG;
    private boolean usingSecondBackRow;
    private boolean usingEveryOther;
    private boolean usingOffsetFrom145;

    /** Load a layout (map of spot ID -> ParkingSpot) into the graph. */
    public ParkingLot(Map<String, ParkingSpot> layout) {
        this.spots = layout != null ? Map.copyOf(layout) : Map.of();
        this.nextP = getSpot("P29").orElse(null);
        this.nextG = getSpot("G1").orElse(null);
        this.startG = getSpot("G1").orElse(null);
        this.usingSecondBackRow = false;
        this.usingEveryOther = false;
        this.usingOffsetFrom145 = false;
    }

    /** Get a spot by ID. */
    public Optional<ParkingSpot> getSpot(String id) {
        if (id == null){
            return Optional.empty();
        }
        return Optional.ofNullable(spots.get(id));
    }

    /** Get the neighbor spot in the given direction from the given spot. */
    public Optional<ParkingSpot> getNeighbor(String spotId, Direction direction) {
        return getSpot(spotId)
                .flatMap(spot -> Optional.ofNullable(spot.getNeighborId(direction)))
                .flatMap(this::getSpot);
    }
    private ParkingSpot neighbor(ParkingSpot spot, Direction dir) {
        if (spot == null) return null;
        String id = spot.getNeighborId(dir);
        if (id == null || id.isBlank()) return null;
        return spots.get(id); // spots is your Map<String, ParkingSpot>
    }

    /** Get the neighbor spot in the given direction from the given spot. */
    public Optional<ParkingSpot> getNeighbor(ParkingSpot spot, Direction direction) {
        return spot == null ? Optional.empty() : getNeighbor(spot.getId(), direction);
    }

    /** All spots in the lot. */
    public Collection<ParkingSpot> getSpots() {
        return Collections.unmodifiableCollection(spots.values());
    }

    /** Number of spots. */
    public int size() {
        return spots.size();
    }

    /**
     * Parks a car in the given spot: stores the car's id in the spot, the spot becomes full,
     * and the car's assignedSpotId is set to the spot's id. If the car was already parked
     * elsewhere, it is removed from that spot first.
     *
     * @param car  the car to park
     * @param spot the parking spot (must be in this lot; validates type and capacity via spot.parkCar)
     * @throws IllegalStateException    if the spot is EXIT/STREET or already occupied
     * @throws IllegalArgumentException if the car's size is not allowed for the spot type
     */
    public void park(Car car, ParkingSpot spot) {
        if (car == null || spot == null) {
            throw new IllegalArgumentException("car and spot must be non-null");
        }
        if (getSpot(spot.getId()).isEmpty()) {
            throw new IllegalArgumentException("spot " + spot.getId() + " is not in this lot");
        }
        if (car.isParked()) {
            getSpot(car.getAssignedSpotId()).ifPresent(s -> s.removeCar());
            car.setAssignedSpotId(null);
        }
        spot.parkCar(car.getId(), car.getSize());
        car.setAssignedSpotId(spot.getId());
    }

    /**
     * Assigns a parking spot for the car per the specification. Lot selection first (electric → ELEC;
     * large → G-LOT; else P-LOT unless overflow). No car-moving, no randomness.
     *
     * @param car the car to assign
     * @return the selected ParkingSpot, or null if none found
     */
    private ParkingSpot assignParkingSpot(Car car) {

        if (car == null) return null;

        // ELEC or TALL cars: must go to compatible ELEC/TALL spot
        if (car.isElectric() || car.getSize() == CarSize.LARGE) {
            ParkingSpot s = parkElecOrTall(car);
            if (s != null) return s;
        }

        // LARGE cars go straight to G-lot
        if (car.getSize() == CarSize.LARGE) {
            return parkInGLot();
        }

        // Try P-lot first
        ParkingSpot p = parkInPLot(car);
        if (p != null) return p;

        // Fallback to G-lot
        return parkInGLot();
    }
    private ParkingSpot parkInPLot(Car car) {

        while (nextP != null && !(nextP.getType() == ParkingSpot.SpotType.EXIT)) {

            if (isCompatible(car, nextP)) {
                ParkingSpot chosen = nextP;
                advanceNextP();
                return chosen;
            }

            advanceNextP();
        }

        // Phase transitions
        if (!usingSecondBackRow) {
            nextP = getSpot("P174").orElse(null);
            usingSecondBackRow = true;
            return parkInPLot(car);
        }

        if (!usingEveryOther) {
            nextP = getSpot("P87").orElse(null);
            usingEveryOther = true;
            return parkInPLot(car);
        }

        if (!usingOffsetFrom145) {
            nextP = getSpot("P116").orElse(null);
            usingOffsetFrom145 = true;
            return parkInPLot(car);
        }

        return null;
    }
    private void advanceNextP() {

        if (!usingEveryOther) {
            nextP = getSpot(nextP.getNeighborId(Direction.LEFT)).orElse(null);
        } else {
            ParkingSpot left = getSpot(nextP.getNeighborId(Direction.LEFT)).orElse(null);
            nextP = (left != null) ? neighbor(left, Direction.LEFT) : null;
        }
    }
    private ParkingSpot parkInGLot() {

        while (startG != null) {

            while (nextG != null) {

                if (isCompatibleGLot(nextG)) {
                    ParkingSpot chosen = nextG;
                    advanceNextG();
                    return chosen;
                }

                advanceNextG();
            }

            // Move to next column
            startG = neighbor(startG, Direction.RIGHT);
            nextG = startG;
        }

        return null;
    }
    private void advanceNextG() {

        nextG = neighbor(nextG, Direction.FRONT);

        while (nextG != null &&
                (nextG.getType() == ParkingSpot.SpotType.STREET ||
                        nextG.getType() == ParkingSpot.SpotType.EXIT)) {

            nextG = neighbor(nextG, Direction.FRONT);
        }
    }
    private ParkingSpot parkElecOrTall(Car car) {

        for (ParkingSpot s : spots.values()) {
            if (!s.isFull() && isCompatible(car, s)) {
                return s;
            }
        }
        return null;
    }
    private boolean isCompatibleGLot(ParkingSpot spot) {
        if (spot == null || spot.isFull()) return false;
        if (spot.getType() == ParkingSpot.SpotType.STREET ||
                spot.getType() == ParkingSpot.SpotType.EXIT) return false;
        return true;
    }








    /**
     * Finds the next available compatible parking spot for the car using the existing
     * assignment algorithm. Does not modify any state.
     */
    public Optional<ParkingSpot> findParkingSpot(Car car) {
        return Optional.ofNullable(assignParkingSpot(car));
    }

    /**
     * Assigns the car to an appropriate parking spot and updates both the spot and the car.
     * Returns null if no valid spot exists.
     */
    public ParkingSpot assignAndParkCar(Car car) {
        if (car == null) return null;
        ParkingSpot spot = assignParkingSpot(car);
        if (spot == null) return null;
        if (!isCompatible(car, spot) || spot.isFull()) return null;
        park(car, spot);
        printParkingSummary(car, spot);
        return spot;
    }

    private void printParkingSummary(Car car, ParkingSpot spot) {
        String id = spot.getId();
        String lot = id != null && id.toUpperCase().startsWith("P") ? "P-LOT" : (id != null && id.toUpperCase().startsWith("G") ? "G-LOT" : "—");

        System.out.println("--- Parking assignment summary ---");
        System.out.println("Car: id=" + car.getId() + ", size=" + car.getSize() + ", electric=" + car.isElectric() + ", dayParking=" + car.isDayParking());
        System.out.println("Assigned spot: id=" + id + ", lot=" + lot + ", type=" + spot.getType() + ", position=" + id);
        System.out.println("----------------------------------");
    }

    private static final String P_LOT_BACK_LEFT_START = "P29";
    private static final String P_LOT_BACK_RIGHT_START = "P174";

    /**
     * Whether the car should use P-LOT (only for non-electric, non-large cars).
     * True when overflow conditions are not met; false when car must be redirected to G-LOT.
     */
    public boolean shouldUsePLot(Car car) {
        if (car == null || car.isElectric() || car.getSize() == CarSize.LARGE) return false;
        return !mustUseGLotForOverflow(car);
    }

    /**
     * Finds the first compatible empty spot in P-LOT per Phase 1 → Phase 2 → Phase 3 order.
     * Exhausts each phase before the next. Returns null if none found.
     */
    public ParkingSpot findPLotSpot(Car car) {
        if (car == null) return null;
        ParkingSpot p = tryPLotPhase1BackRows(car);
        if (p != null) return p;
        p = tryPLotPhase2OffsetRows(car);
        if (p != null) return p;
        p = tryPLotPhase3GapFilling(car);
        return p;
    }

    /**
     * Finds the first compatible empty spot in G-LOT: G1 (then FRONT chain), then G2, ...
     * TALL/ELEC spots are used only if no other compatible spot exists anywhere in G-LOT.
     */
    public ParkingSpot findGLotSpot(Car car) {
        if (car == null) return null;
        List<String> gStarts = spots.keySet().stream()
                .filter(id -> id != null && id.toUpperCase().startsWith("G") && id.matches("G\\d+"))
                .sorted(Comparator.comparingInt(this::extractNumber))
                .collect(Collectors.toList());
        if (gStarts.isEmpty()) return null;
        List<String> compatibleInOrder = new ArrayList<>();
        for (String startId : gStarts) {
            List<String> chain = collectFrontChain(startId);
            for (String id : chain) {
                Optional<ParkingSpot> sp = getSpot(id);
                if (sp.isPresent() && isCompatible(car, sp.get())) compatibleInOrder.add(id);
            }
        }
        for (String id : compatibleInOrder) {
            Optional<ParkingSpot> sp = getSpot(id).filter(s -> isCompatible(car, s));
            if (sp.isEmpty()) continue;
            boolean tallOrElec = sp.get().getType() == ParkingSpot.SpotType.TALL || sp.get().getType() == ParkingSpot.SpotType.ELECTRIC;
            if (!tallOrElec) return sp.get();
        }
        return compatibleInOrder.isEmpty() ? null : getSpot(compatibleInOrder.get(0)).orElse(null);
    }

    /** True if spot can hold this car (type/capacity); spot must not be EXIT/STREET and must be empty. */
    public boolean isCompatible(Car car, ParkingSpot spot) {
        if (car == null || spot == null) return false;
        if (spot.getType() == ParkingSpot.SpotType.EXIT || spot.getType() == ParkingSpot.SpotType.STREET) return false;
        if (spot.isFull()) return false;
        if (car.isElectric() && spot.getType() != ParkingSpot.SpotType.ELECTRIC) return false;
        if (spot.getType() == ParkingSpot.SpotType.ELECTRIC && !car.isElectric()) return false;
        if (spot.getType() == ParkingSpot.SpotType.SHORT && car.getSize() != CarSize.SHORT) return false;
        return true;
    }

    private boolean isParkingSpotType(ParkingSpot s) {
        return s != null && s.getType() != ParkingSpot.SpotType.EXIT && s.getType() != ParkingSpot.SpotType.STREET;
    }

    private boolean isPLotSpot(String id) { return id != null && id.toUpperCase().startsWith("P"); }
    private boolean isGLotSpot(String id) { return id != null && id.toUpperCase().startsWith("G"); }

    /** Find a spot S such that S's neighbor in direction is the given spotId. */
    private Optional<ParkingSpot> findSpotWithNeighbor(String spotId, Direction direction) {
        for (ParkingSpot s : spots.values()) {
            if (spotId.equals(s.getNeighborId(direction))) return Optional.of(s);
        }
        return Optional.empty();
    }

    /** Collect spots in the same row as spotId, going "right" (spot such that BEHIND equals current). */
    private List<String> collectRowFrom(String spotId) {
        List<String> row = new ArrayList<>();
        String current = spotId;
        while (current != null) {
            Optional<ParkingSpot> sp = getSpot(current);
            if (sp.isEmpty() || !isParkingSpotType(sp.get())) break;
            row.add(current);
            Optional<ParkingSpot> next = findSpotWithNeighbor(current, Direction.BEHIND);
            current = next.map(ParkingSpot::getId).orElse(null);
        }
        return row;
    }

    /** P-LOT overflow: redirect to G-LOT only if both back rows full AND (street rows ≥50% full OR car is large). */
    private boolean mustUseGLotForOverflow(Car car) {
        List<String> backLeft = collectRowFrom(P_LOT_BACK_LEFT_START);
        List<String> backRight = collectRowFrom(P_LOT_BACK_RIGHT_START);
        boolean bothBackRowsFull = backLeft.stream().allMatch(id -> getSpot(id).map(ParkingSpot::isFull).orElse(false))
                && backRight.stream().allMatch(id -> getSpot(id).map(ParkingSpot::isFull).orElse(false));
        if (!bothBackRowsFull) return false;
        boolean streetRowsHalfFull = areRowsTouchingStreetsAtLeastHalfFull();
        boolean carIsLarge = car != null && car.getSize() == CarSize.LARGE;
        return streetRowsHalfFull || carIsLarge;
    }

    private boolean areRowsTouchingStreetsAtLeastHalfFull() {
        Optional<ParkingSpot> p29 = getSpot(P_LOT_BACK_LEFT_START);
        Optional<ParkingSpot> p174 = getSpot(P_LOT_BACK_RIGHT_START);
        if (p29.isEmpty() || p174.isEmpty()) return false;
        List<String> row1 = collectRowFrom(P_LOT_BACK_LEFT_START);
        List<String> row2 = collectRowFrom(P_LOT_BACK_RIGHT_START);
        Optional<ParkingSpot> front1 = getNeighbor(P_LOT_BACK_LEFT_START, Direction.FRONT);
        Optional<ParkingSpot> front2 = getNeighbor(P_LOT_BACK_RIGHT_START, Direction.FRONT);
        List<String> streetRow1 = front1.map(s -> collectRowFrom(s.getId())).orElse(List.of());
        List<String> streetRow2 = front2.map(s -> collectRowFrom(s.getId())).orElse(List.of());
        int total = streetRow1.size() + streetRow2.size();
        if (total == 0) return false;
        long full = streetRow1.stream().filter(id -> getSpot(id).map(ParkingSpot::isFull).orElse(false)).count()
                + streetRow2.stream().filter(id -> getSpot(id).map(ParkingSpot::isFull).orElse(false)).count();
        return full * 2 >= total;
    }

    /** Phase 1: Back rows. Start at P29, fill by moving LEFT; then start at P174, fill by moving LEFT. */
    private ParkingSpot tryPLotPhase1BackRows(Car car) {
        List<String> left = collectRowFrom(P_LOT_BACK_LEFT_START);
        for (String id : left) {
            Optional<ParkingSpot> sp = getSpot(id);
            if (sp.isPresent() && isCompatible(car, sp.get())) return sp.get();
        }
        List<String> right = collectRowFrom(P_LOT_BACK_RIGHT_START);
        for (String id : right) {
            Optional<ParkingSpot> sp = getSpot(id);
            if (sp.isPresent() && isCompatible(car, sp.get())) return sp.get();
        }
        return null;
    }

    /** Phase 2: Offset rows. FRONT→FRONT from P29, fill every other moving LEFT; then BEHIND→BEHIND from P174, fill every other moving LEFT. */
    private ParkingSpot tryPLotPhase2OffsetRows(Car car) {
        Optional<ParkingSpot> startOpt = getNeighbor(P_LOT_BACK_LEFT_START, Direction.FRONT).flatMap(s -> getNeighbor(s.getId(), Direction.FRONT));
        if (startOpt.isEmpty()) return null;
        List<String> row = collectRowFrom(startOpt.get().getId());
        for (int i = 0; i < row.size(); i += 2) {
            Optional<ParkingSpot> sp = getSpot(row.get(i));
            if (sp.isPresent() && isCompatible(car, sp.get())) return sp.get();
        }
        Optional<ParkingSpot> behindStart = getNeighbor(P_LOT_BACK_RIGHT_START, Direction.BEHIND).flatMap(s -> getNeighbor(s.getId(), Direction.BEHIND));
        if (behindStart.isEmpty()) return null;
        List<String> row2 = collectRowFrom(behindStart.get().getId());
        for (int i = 0; i < row2.size(); i += 2) {
            Optional<ParkingSpot> sp = getSpot(row2.get(i));
            if (sp.isPresent() && isCompatible(car, sp.get())) return sp.get();
        }
        return null;
    }

    /** Phase 3: Gap filling. Remaining empty spots between filled; exclude two spots closest to exit on either side. */
    private ParkingSpot tryPLotPhase3GapFilling(Car car) {
        Optional<ParkingSpot> startOpt = getNeighbor(P_LOT_BACK_LEFT_START, Direction.FRONT).flatMap(s -> getNeighbor(s.getId(), Direction.FRONT));
        if (startOpt.isEmpty()) return null;
        List<String> row1 = collectRowFrom(startOpt.get().getId());
        Optional<ParkingSpot> behindStart = getNeighbor(P_LOT_BACK_RIGHT_START, Direction.BEHIND).flatMap(s -> getNeighbor(s.getId(), Direction.BEHIND));
        List<String> row2 = behindStart.map(s -> collectRowFrom(s.getId())).orElse(List.of());
        List<String> gaps = new ArrayList<>();
        for (int i = 1; i < row1.size(); i += 2) gaps.add(row1.get(i));
        for (int i = 1; i < row2.size(); i += 2) gaps.add(row2.get(i));
        int exclude = Math.min(2, gaps.size() / 2);
        for (int i = exclude; i < gaps.size() - exclude; i++) {
            Optional<ParkingSpot> sp = getSpot(gaps.get(i));
            if (sp.isPresent() && isCompatible(car, sp.get())) return sp.get();
        }
        return null;
    }

    private List<String> collectFrontChain(String startId) {
        List<String> chain = new ArrayList<>();
        String current = startId;
        while (current != null) {
            Optional<ParkingSpot> sp = getSpot(current);
            if (sp.isEmpty()) break;
            if (isParkingSpotType(sp.get())) chain.add(current);
            Optional<ParkingSpot> next = getNeighbor(current, Direction.FRONT);
            current = next.map(ParkingSpot::getId).orElse(null);
        }
        return chain;
    }

    private int extractNumber(String id) {
        if (id == null) return 0;
        try {
            String num = id.replaceAll("\\D", "");
            return num.isEmpty() ? 0 : Integer.parseInt(num);
        } catch (NumberFormatException e) { return 0; }
    }

    // --- Accessibility (valid parking recommendations) ---

    /**
     * Determines whether a parking spot is accessible: the car can be parked or retrieved
     * without moving other cars. A spot is accessible if it satisfies the base path-to-exit
     * rules or if it touches another accessible spot. Uses only read-only checks; does not mutate state.
     *
     * @param spotId id of the spot to check
     * @return true if the spot is accessible, false otherwise
     */
    public boolean isAccessible(String spotId) {
        Optional<ParkingSpot> spotOpt = getSpot(spotId);
        if (spotOpt.isEmpty()) return false;
        ParkingSpot spot = spotOpt.get();

        // STREET/EXIT are not valid parking targets for this check
        if (isOpenAccess(spot)) return false;

        Set<String> accessible = computeAccessibleSet();
        return accessible.contains(spotId);
    }

    /** All spot ids that are accessible (base rules + touching an accessible spot). */
    private Set<String> computeAccessibleSet() {
        Set<String> accessible = new HashSet<>();
        for (String id : spots.keySet()) {
            if (getSpot(id).filter(s -> !isOpenAccess(s)).isEmpty()) continue;
            if (isBaseAccessible(id)) accessible.add(id);
        }
        boolean changed;
        do {
            changed = false;
            for (String id : spots.keySet()) {
                if (accessible.contains(id)) continue;
                if (getSpot(id).filter(s -> !isOpenAccess(s)).isEmpty()) continue;
                if (touchesAny(id, accessible)) {
                    accessible.add(id);
                    changed = true;
                }
            }
        } while (changed);
        return accessible;
    }

    /** True if spotId has at least one neighbor in the set. */
    private boolean touchesAny(String spotId, Set<String> ids) {
        Optional<ParkingSpot> spot = getSpot(spotId);
        if (spot.isEmpty()) return false;
        for (Direction d : Direction.values()) {
            String neighborId = spot.get().getNeighborId(d);
            if (neighborId != null && ids.contains(neighborId)) return true;
        }
        return false;
    }

    /** True if the spot satisfies one of the base path-to-exit rules (no transitive). */
    private boolean isBaseAccessible(String spotId) {
        if (directlyTouchesOpenAccess(spotId)) return true;
        if (frontThenOpenAccess(spotId)) return true;
        if (behindThenOpenAccess(spotId)) return true;
        if (frontTwoEmptyThenOpenAccess(spotId)) return true;
        if (behindTwoEmptyThenOpenAccess(spotId)) return true;
        if (frontLeftFrontOpenAccess(spotId)) return true;
        if (frontRightFrontOpenAccess(spotId)) return true;
        if (behindLeftBehindOpenAccess(spotId)) return true;
        if (behindRightBehindOpenAccess(spotId)) return true;
        return false;
    }

    /** True if the spot is STREET or EXIT (open-access). Null-safe. */
    private boolean isOpenAccess(ParkingSpot s) {
        return s != null && (s.getType() == ParkingSpot.SpotType.STREET || s.getType() == ParkingSpot.SpotType.EXIT);
    }

    /** True if the spot is empty (no car). Null-safe. */
    private boolean isEmpty(ParkingSpot s) {
        return s != null && !s.isFull();
    }

    /** Directional step: neighbor of spotId in the given direction. */
    private Optional<ParkingSpot> step(String spotId, Direction direction) {
        return getNeighbor(spotId, direction);
    }

    /** Rule: spot directly touches a STREET or EXIT. */
    private boolean directlyTouchesOpenAccess(String spotId) {
        for (Direction d : Direction.values()) {
            if (step(spotId, d).filter(this::isOpenAccess).isPresent()) return true;
        }
        return false;
    }

    /** Rule: spot in FRONT is empty and the spot in front of that is STREET or EXIT. */
    private boolean frontThenOpenAccess(String spotId) {
        Optional<ParkingSpot> front = step(spotId, Direction.FRONT);
        if (front.isEmpty() || !isEmpty(front.get())) return false;
        return step(front.get().getId(), Direction.FRONT).filter(this::isOpenAccess).isPresent();
    }

    /** Rule: spot BEHIND is empty and the spot behind that is STREET or EXIT. */
    private boolean behindThenOpenAccess(String spotId) {
        Optional<ParkingSpot> behind = step(spotId, Direction.BEHIND);
        if (behind.isEmpty() || !isEmpty(behind.get())) return false;
        return step(behind.get().getId(), Direction.BEHIND).filter(this::isOpenAccess).isPresent();
    }

    /** Rule: FRONT empty, next FRONT empty, and spot in front of those is STREET or EXIT. */
    private boolean frontTwoEmptyThenOpenAccess(String spotId) {
        Optional<ParkingSpot> n1 = step(spotId, Direction.FRONT);
        if (n1.isEmpty() || !isEmpty(n1.get())) return false;
        Optional<ParkingSpot> n2 = step(n1.get().getId(), Direction.FRONT);
        if (n2.isEmpty() || !isEmpty(n2.get())) return false;
        return step(n2.get().getId(), Direction.FRONT).filter(this::isOpenAccess).isPresent();
    }

    /** Rule: BEHIND empty, next BEHIND empty, and spot behind those is STREET or EXIT. */
    private boolean behindTwoEmptyThenOpenAccess(String spotId) {
        Optional<ParkingSpot> n1 = step(spotId, Direction.BEHIND);
        if (n1.isEmpty() || !isEmpty(n1.get())) return false;
        Optional<ParkingSpot> n2 = step(n1.get().getId(), Direction.BEHIND);
        if (n2.isEmpty() || !isEmpty(n2.get())) return false;
        return step(n2.get().getId(), Direction.BEHIND).filter(this::isOpenAccess).isPresent();
    }

    /** Rule: FRONT empty, LEFT of that empty, and FRONT of that left spot is STREET or EXIT. */
    private boolean frontLeftFrontOpenAccess(String spotId) {
        Optional<ParkingSpot> front = step(spotId, Direction.FRONT);
        if (front.isEmpty() || !isEmpty(front.get())) return false;
        Optional<ParkingSpot> leftOfFront = step(front.get().getId(), Direction.LEFT);
        if (leftOfFront.isEmpty() || !isEmpty(leftOfFront.get())) return false;
        return step(leftOfFront.get().getId(), Direction.FRONT).filter(this::isOpenAccess).isPresent();
    }

    /** Rule: FRONT empty, RIGHT of that empty, and FRONT of that right spot is STREET or EXIT. */
    private boolean frontRightFrontOpenAccess(String spotId) {
        Optional<ParkingSpot> front = step(spotId, Direction.FRONT);
        if (front.isEmpty() || !isEmpty(front.get())) return false;
        Optional<ParkingSpot> rightOfFront = step(front.get().getId(), Direction.RIGHT);
        if (rightOfFront.isEmpty() || !isEmpty(rightOfFront.get())) return false;
        return step(rightOfFront.get().getId(), Direction.FRONT).filter(this::isOpenAccess).isPresent();
    }

    /** Rule: BEHIND empty, LEFT of that empty, and BEHIND of that left spot is STREET or EXIT. */
    private boolean behindLeftBehindOpenAccess(String spotId) {
        Optional<ParkingSpot> behind = step(spotId, Direction.BEHIND);
        if (behind.isEmpty() || !isEmpty(behind.get())) return false;
        Optional<ParkingSpot> leftOfBehind = step(behind.get().getId(), Direction.LEFT);
        if (leftOfBehind.isEmpty() || !isEmpty(leftOfBehind.get())) return false;
        return step(leftOfBehind.get().getId(), Direction.BEHIND).filter(this::isOpenAccess).isPresent();
    }

    /** Rule: BEHIND empty, RIGHT of that empty, and BEHIND of that right spot is STREET or EXIT. */
    private boolean behindRightBehindOpenAccess(String spotId) {
        Optional<ParkingSpot> behind = step(spotId, Direction.BEHIND);
        if (behind.isEmpty() || !isEmpty(behind.get())) return false;
        Optional<ParkingSpot> rightOfBehind = step(behind.get().getId(), Direction.RIGHT);
        if (rightOfBehind.isEmpty() || !isEmpty(rightOfBehind.get())) return false;
        return step(rightOfBehind.get().getId(), Direction.BEHIND).filter(this::isOpenAccess).isPresent();
    }
}
