import javax.swing.*;
import java.awt.*;
import java.util.Map;
import java.util.Optional;

/**
 * Visual representation of P-LOT and G-LOT. Reads directly from ParkingLot state;
 * no duplicated state. Updates when repaint() is called (e.g. after park/remove or Refresh).
 */
public class ParkingLotVisualization extends JPanel {

    private static final int CELL_W = 52;
    private static final int CELL_H = 28;
    private static final int PAD = 2;
    private static final int LEGEND_PANEL_H = 60;

    private final ParkingLot lot;
    private final Map<String, int[]> positions;
    private int minRow, maxRow, minCol, maxCol;

    public ParkingLotVisualization(ParkingLot lot, Map<String, int[]> positions) {
        this.lot = lot;
        this.positions = positions;
        computeBounds();
        setBackground(new Color(0x1a1a1a));
        setPreferredSize(new Dimension(
                (maxCol - minCol + 1) * (CELL_W + PAD) + PAD,
                (maxRow - minRow + 1) * (CELL_H + PAD) + PAD + LEGEND_PANEL_H));
    }

    private void computeBounds() {
        minRow = minCol = Integer.MAX_VALUE;
        maxRow = maxCol = Integer.MIN_VALUE;
        for (int[] p : positions.values()) {
            if (p.length < 2) continue;
            int r = p[0], c = p[1];
            minRow = Math.min(minRow, r);
            maxRow = Math.max(maxRow, r);
            minCol = Math.min(minCol, c);
            maxCol = Math.max(maxCol, c);
        }
        if (minRow == Integer.MAX_VALUE) {
            minRow = maxRow = minCol = maxCol = 0;
        }
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        int rows = maxRow - minRow + 1;
        int cols = maxCol - minCol + 1;
        int totalH = rows * (CELL_H + PAD) + PAD;
        int totalW = cols * (CELL_W + PAD) + PAD;

        for (Map.Entry<String, int[]> e : positions.entrySet()) {
            String id = e.getKey();
            int[] p = e.getValue();
            if (p.length < 2) continue;
            int r = p[0], c = p[1];
            int x = PAD + (c - minCol) * (CELL_W + PAD);
            int y = PAD + (r - minRow) * (CELL_H + PAD);

            Color fill = colorFor(id);
            g2.setColor(fill);
            g2.fillRoundRect(x, y, CELL_W, CELL_H, 4, 4);
            g2.setColor(Color.DARK_GRAY);
            g2.drawRoundRect(x, y, CELL_W, CELL_H, 4, 4);

            g2.setColor(Color.BLACK);
            FontMetrics fm = g2.getFontMetrics();
            String label = id.length() > 8 ? id.substring(0, 7) + "…" : id;
            int tw = fm.stringWidth(label);
            g2.drawString(label, x + (CELL_W - tw) / 2, y + (CELL_H + fm.getAscent()) / 2 - 2);

            Optional<ParkingSpot> spotOpt = lot.getSpot(id);
            if (spotOpt.isPresent() && spotOpt.get().isFull()) {
                Integer carId = spotOpt.get().getParkedCarId();
                if (carId != null) {
                    g2.setFont(g2.getFont().deriveFont(9f));
                    g2.setColor(new Color(0x222222));
                    g2.drawString("C" + carId, x + 2, y + CELL_H - 3);
                    g2.setFont(g2.getFont().deriveFont(12f));
                }
            }
        }

        int legendY = totalH + 8;
        g2.setFont(g2.getFont().deriveFont(10f));
        drawLegend(g2, 10, legendY);
    }

    private Color colorFor(String spotId) {
        Optional<ParkingSpot> spotOpt = lot.getSpot(spotId);
        if (spotOpt.isEmpty()) return new Color(0xcccccc);
        ParkingSpot spot = spotOpt.get();
        ParkingSpot.SpotType type = spot.getType();
        boolean occupied = spot.isFull();

        switch (type) {
            case EXIT:
                return new Color(0xc0392b);
            case STREET:
                return new Color(0x7f8c8d);
            case ELECTRIC:
                return occupied ? new Color(0x1e8449) : new Color(0x58d68d);
            case TALL:
                return occupied ? new Color(0xd4ac0d) : new Color(0xf9e79f);
            case SHORT:
            default:
                return occupied ? new Color(0x2471a3) : new Color(0xaed6f1);
        }
    }

    private void drawLegend(Graphics2D g2, int x, int y) {
        String[] items = {
                "Empty (SHORT)", "Occupied (SHORT)", "Empty (TALL)", "Occupied (TALL)",
                "ELEC empty", "ELEC occupied", "STREET", "EXIT"
        };
        Color[] colors = {
                new Color(0xaed6f1), new Color(0x2471a3), new Color(0xf9e79f), new Color(0xd4ac0d),
                new Color(0x58d68d), new Color(0x1e8449), new Color(0x7f8c8d), new Color(0xc0392b)
        };
        g2.setColor(Color.WHITE);
        g2.drawString("Legend:", x, y);
        int dx = 80;
        for (int i = 0; i < items.length; i++) {
            int bx = x + (i % 4) * dx;
            int by = y + 14 + (i / 4) * 18;
            g2.setColor(colors[i]);
            g2.fillRect(bx, by - 10, 12, 10);
            g2.setColor(Color.DARK_GRAY);
            g2.drawRect(bx, by - 10, 12, 10);
            g2.setColor(Color.WHITE);
            g2.drawString(items[i], bx + 16, by - 1);
        }
    }

    /** Call after parking/removing cars to refresh the view. */
    public void refresh() {
        repaint();
    }

    /**
     * Runnable visualization: loads CSV, shows grid, Refresh button, optional auto-refresh timer.
     * Reads directly from the given ParkingLot (and positions); run demo parking to see updates.
     */
    public static void main(String[] args) {
        try {
            var parser = new DelfinaCsvParser();
            var path = java.nio.file.Paths.get("Delfina_ParkingLot - Sheet1.csv");
            var layoutBuilder = parser.parse(path);
            Map<String, ParkingSpot> layoutMap = layoutBuilder.build();
            Map<String, int[]> positions = layoutBuilder.getSpotPositions();
            ParkingLot lot = new ParkingLot(layoutMap);

            SwingUtilities.invokeLater(() -> {
                JFrame frame = new JFrame("P-LOT & G-LOT — Real-time");
                frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

                ParkingLotVisualization view = new ParkingLotVisualization(lot, positions);
                JScrollPane scroll = new JScrollPane(view);
                scroll.setBorder(BorderFactory.createEmptyBorder());

                JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
                top.setBackground(new Color(0x1a1a1a));
                JButton refreshBtn = new JButton("Refresh");
                refreshBtn.addActionListener(e -> view.refresh());
                top.add(refreshBtn);
                JCheckBox autoRefresh = new JCheckBox("Auto-refresh (1s)", false);
                javax.swing.Timer timer = new javax.swing.Timer(1000, e -> view.refresh());
                autoRefresh.addActionListener(e -> {
                    if (autoRefresh.isSelected()) timer.start();
                    else timer.stop();
                });
                top.add(autoRefresh);
                JButton parkOne = new JButton("Demo: Park one car");
                parkOne.addActionListener(e -> {
                    Car car = new Car(9000, true, CarSize.SHORT);
                    if (lot.assignAndParkCar(car) != null) view.refresh();
                });
                top.add(parkOne);
                JLabel hint = new JLabel("  State read from ParkingLot. Use Refresh or Auto-refresh after changes.");
                hint.setForeground(Color.LIGHT_GRAY);
                top.add(hint);

                frame.getContentPane().setLayout(new BorderLayout());
                frame.getContentPane().add(top, BorderLayout.NORTH);
                frame.getContentPane().add(scroll, BorderLayout.CENTER);
                frame.pack();
                frame.setLocationRelativeTo(null);
                frame.setVisible(true);
            });
        } catch (Exception e) {
            e.printStackTrace();
            System.err.println("Ensure Delfina_ParkingLot - Sheet1.csv is in the current directory.");
        }
    }
}
