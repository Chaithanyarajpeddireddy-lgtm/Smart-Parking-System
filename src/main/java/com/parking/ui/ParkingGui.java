package com.parking.ui;

import com.parking.lab.InvariantBreakerLab;
import com.parking.model.Identifiers.TicketId;
import com.parking.model.Identifiers.VehiclePlate;
import com.parking.model.Money;
import com.parking.model.ParkingSpot;
import com.parking.model.ParkingSpot.CompactSpot;
import com.parking.model.ParkingSpot.EvSpot;
import com.parking.model.ParkingSpot.LargeSpot;
import com.parking.model.ParkingTicket;
import com.parking.model.Vehicle;
import com.parking.model.Vehicle.ElectricVehicle;
import com.parking.model.Vehicle.FourWheeler;
import com.parking.model.Vehicle.HeavyVehicle;
import com.parking.model.Vehicle.TwoWheeler;
import com.parking.model.Vehicle.VehicleType;
import com.parking.service.ParkingLot;
import com.parking.service.ParkingLot.AllocationResult;
import com.parking.service.SpotAllocator;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.TitledBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * -------------------------------------------------------------------------------------------------
 * BASIC SWING GUI ADAPTER (Thin Presentation Layer)
 *
 * Respects M1 & M2 Design Principles:
 * - Zero business logic or invariant bypassing in the UI.
 * - Delegates all commands to ParkingLot ("Tell, Don't Ask").
 * - Uses SpotAllocator abstraction via AtomicReference so strategies swap live under LSP.
 * - Displays domain invariant and contract rejections cleanly to the operator.
 * -------------------------------------------------------------------------------------------------
 */
public final class ParkingGui extends JFrame {

    private static final DateTimeFormatter TIME_FMT =
        DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());

    private static final Color VACANT_BG = new Color(225, 247, 231);
    private static final Color VACANT_BORDER = new Color(56, 142, 60);
    private static final Color OCCUPIED_BG = new Color(255, 232, 230);
    private static final Color OCCUPIED_BORDER = new Color(198, 40, 40);

    private final AtomicReference<SpotAllocator> activeAllocator;
    private final ParkingLot lot;

    private final JLabel statsLabel = new JLabel();
    private final JComboBox<String> allocatorCombo = new JComboBox<>(
        new String[]{"BestFit", "LowestFloorFirst", "FirstAvailable"}
    );

    private final JTextField plateField = new JTextField(10);
    private final JComboBox<VehicleType> typeCombo = new JComboBox<>(VehicleType.values());
    private final JLabel specLabel = new JLabel("Spec:");
    private final JSpinner specSpinner = new JSpinner(new SpinnerNumberModel(2, 1, 500, 1));

    private final JPanel spotsGridPanel = new JPanel(new GridLayout(0, 3, 10, 10));
    private final DefaultTableModel ticketsTableModel = new DefaultTableModel(
        new Object[]{"Ticket ID", "Spot ID", "Plate", "Entry Time"}, 0
    ) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable ticketsTable = new JTable(ticketsTableModel);
    private final JSpinner exitHoursSpinner = new JSpinner(new SpinnerNumberModel(2, 1, 72, 1));
    private final JTextArea logArea = new JTextArea(6, 60);

    public ParkingGui() {
        super("Vehicle Parking Allocation System - M1/M2 UI");
        this.activeAllocator = new AtomicReference<>(new SpotAllocator.BestFit());
        // Thin delegating SpotAllocator lets the UI switch LSP implementations live
        SpotAllocator switchableAllocator = (spots, vehicle) -> activeAllocator.get().selectSpot(spots, vehicle);
        this.lot = new ParkingLot("KL University Tech Tower Parking", switchableAllocator);

        seedDefaultSpots();
        buildLayout();
        refreshView();
    }

    private void seedDefaultSpots() {
        lot.registerSpots(
            CompactSpot.of("SPT-F1-101", 1, 3000),
            CompactSpot.of("SPT-F1-102", 1, 3000),
            LargeSpot.of("SPT-F1-201", 1, 6000),
            CompactSpot.of("SPT-F2-103", 2, 3000),
            LargeSpot.of("SPT-F2-202", 2, 6000),
            EvSpot.of("SPT-F2-301", 2, 4000, 2500)
        );
    }

    private void buildLayout() {
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(980, 680);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout(10, 10));
        ((JComponent) getContentPane()).setBorder(new EmptyBorder(10, 10, 10, 10));

        // 1. Top Header: Title + Stats + Allocator Switcher
        JPanel headerPanel = new JPanel(new BorderLayout(10, 6));
        JLabel titleLabel = new JLabel(lot.getName());
        titleLabel.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 17));
        statsLabel.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));

        JPanel titleBox = new JPanel(new GridLayout(2, 1));
        titleBox.add(titleLabel);
        titleBox.add(statsLabel);

        JPanel strategyPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        strategyPanel.add(new JLabel("SpotAllocator (LSP):"));
        strategyPanel.add(allocatorCombo);
        JButton auditBtn = new JButton("Run M1/M2 Audit");
        strategyPanel.add(auditBtn);

        headerPanel.add(titleBox, BorderLayout.WEST);
        headerPanel.add(strategyPanel, BorderLayout.EAST);
        add(headerPanel, BorderLayout.NORTH);

        // 2. Entry Form (Top of center area)
        JPanel entryPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 6));
        entryPanel.setBorder(new TitledBorder("Vehicle Entry (Domain Gatekeeper Protected)"));
        plateField.setText("AP09CA3344");
        entryPanel.add(new JLabel("Plate:"));
        entryPanel.add(plateField);
        entryPanel.add(new JLabel("Type:"));
        entryPanel.add(typeCombo);
        entryPanel.add(specLabel);
        entryPanel.add(specSpinner);
        JButton parkBtn = new JButton("Park Vehicle");
        entryPanel.add(parkBtn);

        // 3. Center Split: Spots Grid (Left) + Active Tickets & Exit (Right)
        spotsGridPanel.setBorder(new EmptyBorder(6, 6, 6, 6));
        JScrollPane spotsScroll = new JScrollPane(spotsGridPanel);
        spotsScroll.setBorder(new TitledBorder("Parking Spots"));

        JPanel ticketsPanel = new JPanel(new BorderLayout(6, 6));
        ticketsPanel.setBorder(new TitledBorder("Active Tickets & Checkout"));
        ticketsTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        ticketsPanel.add(new JScrollPane(ticketsTable), BorderLayout.CENTER);

        JPanel exitControls = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        exitControls.add(new JLabel("Stay (hrs):"));
        exitControls.add(exitHoursSpinner);
        JButton exitBtn = new JButton("Exit & Settle Fee");
        exitControls.add(exitBtn);
        ticketsPanel.add(exitControls, BorderLayout.SOUTH);

        JSplitPane centerSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, spotsScroll, ticketsPanel);
        centerSplit.setResizeWeight(0.55);

        JPanel centerWrapper = new JPanel(new BorderLayout(8, 8));
        centerWrapper.add(entryPanel, BorderLayout.NORTH);
        centerWrapper.add(centerSplit, BorderLayout.CENTER);
        add(centerWrapper, BorderLayout.CENTER);

        // 4. Bottom Log Console
        logArea.setEditable(false);
        logArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        JScrollPane logScroll = new JScrollPane(logArea);
        logScroll.setBorder(new TitledBorder("System & Invariant Event Log"));
        add(logScroll, BorderLayout.SOUTH);

        // Event Listeners
        updateSpecInputVisibility();
        typeCombo.addActionListener(e -> updateSpecInputVisibility());
        allocatorCombo.addActionListener(e -> switchAllocator());
        parkBtn.addActionListener(e -> handleParkVehicle());
        exitBtn.addActionListener(e -> handleExitVehicle());
        auditBtn.addActionListener(e -> handleRunAudit());
    }

    private void updateSpecInputVisibility() {
        VehicleType type = (VehicleType) typeCombo.getSelectedItem();
        if (type == VehicleType.HEAVY) {
            specLabel.setVisible(true);
            specLabel.setText("Axles (2-10):");
            specSpinner.setModel(new SpinnerNumberModel(4, 1, 12, 1));
            specSpinner.setVisible(true);
        } else if (type == VehicleType.ELECTRIC) {
            specLabel.setVisible(true);
            specLabel.setText("Battery (kWh):");
            specSpinner.setModel(new SpinnerNumberModel(60, 1, 500, 10));
            specSpinner.setVisible(true);
        } else {
            specLabel.setVisible(false);
            specSpinner.setVisible(false);
        }
        revalidate();
    }

    private void switchAllocator() {
        String selected = (String) allocatorCombo.getSelectedItem();
        SpotAllocator next = switch (selected) {
            case "LowestFloorFirst" -> new SpotAllocator.LowestFloorFirst();
            case "FirstAvailable"   -> new SpotAllocator.FirstAvailable();
            default                 -> new SpotAllocator.BestFit();
        };
        activeAllocator.set(next);
        appendLog("[LSP SWITCH] SpotAllocator changed to " + selected);
    }

    private void handleParkVehicle() {
        try {
            String rawPlate = plateField.getText();
            VehicleType type = (VehicleType) typeCombo.getSelectedItem();
            int specVal = ((Number) specSpinner.getValue()).intValue();

            Vehicle vehicle = switch (type) {
                case TWO_WHEELER  -> TwoWheeler.of(rawPlate);
                case FOUR_WHEELER -> FourWheeler.of(rawPlate);
                case HEAVY        -> HeavyVehicle.of(rawPlate, specVal);
                case ELECTRIC     -> ElectricVehicle.of(rawPlate, specVal);
            };

            AllocationResult result = lot.allocate(vehicle);
            switch (result) {
                case AllocationResult.Success(ParkingTicket ticket, ParkingSpot spot) ->
                    appendLog(String.format("[ALLOCATED] %s (%s) -> %s (Floor %d, %s/hr) | Ticket: %s",
                        vehicle.plate(), vehicle.type(), spot.getId(), spot.getFloor(),
                        spot.effectiveHourlyRate(), ticket.getTicketId()));
                case AllocationResult.Failure(String reason, VehiclePlate plate) -> {
                    appendLog("[REJECTED] " + plate + " -> " + reason);
                    JOptionPane.showMessageDialog(this, reason, "Allocation Failed", JOptionPane.WARNING_MESSAGE);
                }
            }
            refreshView();
        } catch (IllegalArgumentException | NullPointerException ex) {
            appendLog("[INVARIANT BLOCKED] " + ex.getMessage());
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Invalid Input (Invariant Guard)", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void handleExitVehicle() {
        int selectedRow = ticketsTable.getSelectedRow();
        if (selectedRow < 0) {
            JOptionPane.showMessageDialog(this, "Select an active ticket row first.", "No Ticket Selected", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        String rawTicketId = (String) ticketsTableModel.getValueAt(selectedRow, 0);
        int hours = ((Number) exitHoursSpinner.getValue()).intValue();

        try {
            TicketId ticketId = TicketId.of(rawTicketId);
            ParkingTicket ticket = lot.getActiveTickets().stream()
                .filter(t -> t.getTicketId().equals(ticketId))
                .findFirst()
                .orElseThrow();

            Instant exitInstant = ticket.getEntryTime().plus(hours, ChronoUnit.HOURS);
            Money fee = lot.exit(ticketId, exitInstant);
            Money[] splits = fee.allocate(new int[]{18, 32, 50});

            String msg = String.format(
                "[EXITED] %s settled (%dh) -> Total: %s | Tax: %s | Maint: %s | Ops: %s",
                ticketId, hours, fee, splits[0], splits[1], splits[2]
            );
            appendLog(msg);
            refreshView();
        } catch (RuntimeException ex) {
            appendLog("[CONTRACT ERROR] " + ex.getMessage());
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Exit Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void handleRunAudit() {
        try {
            InvariantBreakerLab.runAllDiagnostics();
            appendLog("[AUDIT PASSED] M1 & M2 contract, LSP, and invariant-breaker suite succeeded (details in console).");
            JOptionPane.showMessageDialog(this,
                "All 9 M1 & M2 diagnostic checks passed!", "Audit Passed", JOptionPane.INFORMATION_MESSAGE);
        } catch (Throwable t) {
            appendLog("[AUDIT FAILED] " + t.getMessage());
            JOptionPane.showMessageDialog(this, t.getMessage(), "Audit Failed", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void refreshView() {
        // Update statistics bar
        ParkingLot.LotStatistics stats = lot.getStatistics();
        statsLabel.setText(String.format(
            "Spots: %d | Occupied: %d | Active Tickets: %d | Revenue: %s",
            stats.getTotalSpots(), stats.getOccupiedSpots(),
            stats.getActiveTicketCount(), stats.getTotalRevenueCollected()
        ));

        // Rebuild spot cards sorted by floor & id
        spotsGridPanel.removeAll();
        List<ParkingSpot> spots = lot.getAllSpots().stream()
            .sorted(Comparator.comparingInt(ParkingSpot::getFloor).thenComparing(ParkingSpot::getId))
            .toList();

        for (ParkingSpot spot : spots) {
            spotsGridPanel.add(createSpotCard(spot));
        }
        spotsGridPanel.revalidate();
        spotsGridPanel.repaint();

        // Refresh active tickets table
        ticketsTableModel.setRowCount(0);
        lot.getActiveTickets().stream()
            .sorted(Comparator.comparing(ParkingTicket::getTicketId))
            .forEach(t -> ticketsTableModel.addRow(new Object[]{
                t.getTicketId().value(),
                t.getSpotId().value(),
                t.getVehiclePlate().value(),
                TIME_FMT.format(t.getEntryTime())
            }));
    }

    private JPanel createSpotCard(ParkingSpot spot) {
        boolean occupied = spot.isOccupied();
        JPanel card = new JPanel(new GridLayout(3, 1, 2, 2));
        card.setBackground(occupied ? OCCUPIED_BG : VACANT_BG);
        card.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(occupied ? OCCUPIED_BORDER : VACANT_BORDER, 2),
            new EmptyBorder(6, 8, 6, 8)
        ));

        JLabel idLbl = new JLabel(spot.getId().value() + " (F" + spot.getFloor() + ")");
        idLbl.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        JLabel kindLbl = new JLabel(spot.getClass().getSimpleName() + " | " + spot.effectiveHourlyRate() + "/hr");
        kindLbl.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));

        String statusText = spot.getCurrentVehicle()
            .map(v -> "OCCUPIED: " + v.plate())
            .orElse("VACANT");
        JLabel statusLbl = new JLabel(statusText);
        statusLbl.setFont(new Font(Font.MONOSPACED, Font.BOLD, 11));
        statusLbl.setForeground(occupied ? OCCUPIED_BORDER : VACANT_BORDER);

        card.add(idLbl);
        card.add(kindLbl);
        card.add(statusLbl);
        return card;
    }

    private void appendLog(String line) {
        logArea.append(line + "\n");
        logArea.setCaretPosition(logArea.getDocument().getLength());
    }

    public static void launch() {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
                // Fall back to default Swing L&F
            }
            new ParkingGui().setVisible(true);
        });
    }

    public static void main(String[] args) {
        launch();
    }
}
