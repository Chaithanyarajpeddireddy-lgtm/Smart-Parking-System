package com.parking.service;

import com.parking.model.Identifiers.SpotId;
import com.parking.model.Identifiers.TicketId;
import com.parking.model.Identifiers.VehiclePlate;
import com.parking.model.Money;
import com.parking.model.ParkingSpot;
import com.parking.model.ParkingTicket;
import com.parking.model.Vehicle;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

/**
 * -------------------------------------------------------------------------------------------------
 * M1/M2 CONCEPT: Aggregate Root + Design by Contract + Dependency Abstraction (SpotAllocator).
 *
 * ABSTRACTION & LSP:
 * ParkingLot depends on the `SpotAllocator` role interface rather than a concrete strategy.
 * Any LSP-compliant SpotAllocator (FirstAvailable, LowestFloorFirst, BestFit) can be substituted
 * seamlessly without modifying ParkingLot.
 *
 * Billing uses `spot.effectiveHourlyRate()` polymorphically—zero `instanceof` checks!
 * -------------------------------------------------------------------------------------------------
 *
 * CLASS INVARIANTS AS SENTENCES:
 * 1. [Single-field Invariant]: Lot name != null && !name.isBlank(); spotAllocator != null.
 * 2. [Multi-field Invariant]: A vehicle holds at most one active ticket at any time.
 * 3. [Multi-field Invariant]: activeTickets.size() == vehicleToActiveTicket.size().
 * 4. [Temporal Invariant]: Occupied spots cannot be re-allocated; exit requires an active ticket.
 * -------------------------------------------------------------------------------------------------
 */
public final class ParkingLot {

    private final String name;
    private final SpotAllocator spotAllocator;
    private final Map<SpotId, ParkingSpot> spotRegistry;
    private final Map<TicketId, ParkingTicket> activeTickets;
    private final Map<VehiclePlate, TicketId> vehicleToActiveTicket;
    private final List<ParkingTicket> completedTicketsAudit;
    private final AtomicLong ticketSequence;

    public ParkingLot(String name) {
        this(name, new SpotAllocator.BestFit());
    }

    /**
     * @pre name != null && !name.isBlank() && spotAllocator != null
     * @post getName().equals(name) && getAllSpots().isEmpty() && getActiveTickets().isEmpty()
     */
    public ParkingLot(String name, SpotAllocator spotAllocator) {
        Objects.requireNonNull(name, "Precondition violation [Caller]: ParkingLot name cannot be null");
        if (name.isBlank()) {
            throw new IllegalArgumentException("Precondition violation [Caller]: ParkingLot name cannot be blank");
        }
        this.name = name;
        this.spotAllocator = Objects.requireNonNull(
            spotAllocator, "Precondition violation [Caller]: SpotAllocator cannot be null");
        this.spotRegistry = new ConcurrentHashMap<>();
        this.activeTickets = new ConcurrentHashMap<>();
        this.vehicleToActiveTicket = new ConcurrentHashMap<>();
        this.completedTicketsAudit = new CopyOnWriteArrayList<>();
        this.ticketSequence = new AtomicLong(1000);
    }

    /**
     * M1 Language Annex: Safe Varargs with defensive null checks.
     *
     * @pre spots != null && all elements non-null
     */
    @SafeVarargs
    public final void registerSpots(ParkingSpot... spots) {
        Objects.requireNonNull(spots, "Precondition violation [Caller]: Spots array cannot be null");
        for (ParkingSpot s : spots) {
            Objects.requireNonNull(s, "Precondition violation [Caller]: Cannot register a null spot");
            spotRegistry.put(s.getId(), s);
        }
    }

    public String getName() { return name; }
    public SpotAllocator getSpotAllocator() { return spotAllocator; }
    public List<ParkingSpot> getAllSpots() { return List.copyOf(spotRegistry.values()); }
    public List<ParkingTicket> getActiveTickets() { return List.copyOf(activeTickets.values()); }
    public List<ParkingTicket> getCompletedAuditLog() { return List.copyOf(completedTicketsAudit); }

    /**
     * Allocates a spot using the injected {@link SpotAllocator} abstraction.
     *
     * @pre vehicle != null
     * @post result instanceof Success(t, s) => s.isOccupied() && t.isActive()
     *       && getActiveTickets().contains(t)
     * @post result instanceof Failure => parking lot occupancy unchanged
     */
    public synchronized AllocationResult allocate(Vehicle vehicle) {
        Objects.requireNonNull(vehicle, "Precondition violation [Caller]: Vehicle cannot be null");

        if (vehicleToActiveTicket.containsKey(vehicle.plate())) {
            return new AllocationResult.Failure(
                "Vehicle " + vehicle.plate() + " is already parked with active ticket: "
                + vehicleToActiveTicket.get(vehicle.plate()),
                vehicle.plate()
            );
        }

        List<ParkingSpot> snapshot = List.copyOf(spotRegistry.values());
        Optional<ParkingSpot> availableSpotOpt = Objects.requireNonNull(
            spotAllocator.selectSpot(snapshot, vehicle),
            "Postcondition violation [Implementer]: SpotAllocator returned null instead of Optional"
        );

        if (availableSpotOpt.isEmpty()) {
            return new AllocationResult.Failure(
                "No compatible vacant spot available for vehicle type " + vehicle.type(),
                vehicle.plate()
            );
        }

        ParkingSpot spot = availableSpotOpt.get();
        spot.occupy(vehicle);

        TicketId ticketId = TicketId.of("TKT-" + ticketSequence.incrementAndGet());
        ParkingTicket ticket = new ParkingTicket(ticketId, spot.getId(), vehicle.plate(), Instant.now());

        activeTickets.put(ticketId, ticket);
        vehicleToActiveTicket.put(vehicle.plate(), ticketId);

        return new AllocationResult.Success(ticket, spot);
    }

    /**
     * Exits a vehicle and computes its fee polymorphically via {@code spot.effectiveHourlyRate()}.
     *
     * @pre ticketId != null && exitInstant != null && ticketId is currently active
     * @post !getActiveTickets().stream().anyMatch(t -> t.getTicketId().equals(ticketId))
     *       && result.getAmountPaise() > 0
     */
    public synchronized Money exit(TicketId ticketId, Instant exitInstant) {
        Objects.requireNonNull(ticketId, "Precondition violation [Caller]: TicketId cannot be null");
        Objects.requireNonNull(exitInstant, "Precondition violation [Caller]: Exit instant cannot be null");

        ParkingTicket ticket = activeTickets.get(ticketId);
        if (ticket == null) {
            throw new IllegalArgumentException("Precondition violation [Caller]: No active ticket found for id: " + ticketId);
        }

        ParkingSpot spot = spotRegistry.get(ticket.getSpotId());
        if (spot == null) {
            throw new IllegalStateException("Invariant violation [Implementer]: Spot " + ticket.getSpotId() + " missing");
        }

        spot.vacate();
        // Polymorphic Abstraction (No instanceof EvSpot!): effectiveHourlyRate() handles EV charging transparently
        Money feePaid = ticket.complete(exitInstant, spot.effectiveHourlyRate());

        activeTickets.remove(ticketId);
        vehicleToActiveTicket.remove(ticket.getVehiclePlate());
        completedTicketsAudit.add(ticket);

        return feePaid;
    }

    /** Consumer Super (? super ParkingTicket): writes tickets into any supertype sink. */
    public static void exportTickets(
            Collection<ParkingTicket> sourceTickets,
            Collection<? super ParkingTicket> sink) {
        Objects.requireNonNull(sourceTickets, "Precondition violation [Caller]: Source tickets cannot be null");
        Objects.requireNonNull(sink, "Precondition violation [Caller]: Sink collection cannot be null");
        sink.addAll(sourceTickets);
    }

    /**
     * M1 CONCEPT: Sealed Result Type (makes null-ticket returns unrepresentable).
     */
    public sealed interface AllocationResult
            permits AllocationResult.Success, AllocationResult.Failure {

        record Success(ParkingTicket ticket, ParkingSpot spot) implements AllocationResult {
            public Success {
                Objects.requireNonNull(ticket, "Ticket cannot be null in Success");
                Objects.requireNonNull(spot, "Spot cannot be null in Success");
            }
        }

        record Failure(String reason, VehiclePlate vehiclePlate) implements AllocationResult {
            public Failure {
                Objects.requireNonNull(reason, "Reason cannot be null in Failure");
                Objects.requireNonNull(vehiclePlate, "VehiclePlate cannot be null in Failure");
            }
        }
    }

    /** M1 Language Annex: Static nested class by default to avoid the inner-class leak (this$0). */
    public static final class LotStatistics {
        private final int totalSpots;
        private final int occupiedSpots;
        private final int activeTicketCount;
        private final Money totalRevenueCollected;

        public LotStatistics(int totalSpots, int occupiedSpots, int activeTicketCount, Money totalRevenueCollected) {
            this.totalSpots = totalSpots;
            this.occupiedSpots = occupiedSpots;
            this.activeTicketCount = activeTicketCount;
            this.totalRevenueCollected = Objects.requireNonNull(totalRevenueCollected);
        }

        public int getTotalSpots() { return totalSpots; }
        public int getOccupiedSpots() { return occupiedSpots; }
        public int getActiveTicketCount() { return activeTicketCount; }
        public Money getTotalRevenueCollected() { return totalRevenueCollected; }

        @Override
        public String toString() {
            return String.format("LotStats[total=%d, occupied=%d, activeTickets=%d, revenue=%s]",
                totalSpots, occupiedSpots, activeTicketCount, totalRevenueCollected);
        }
    }

    public synchronized LotStatistics getStatistics() {
        int occupied = 0;
        for (ParkingSpot s : spotRegistry.values()) {
            if (s.isOccupied()) occupied++;
        }

        Money totalRev = Money.ZERO;
        for (ParkingTicket t : completedTicketsAudit) {
            if (t.getFeePaid().isPresent()) {
                totalRev = totalRev.plus(t.getFeePaid().get());
            }
        }

        return new LotStatistics(spotRegistry.size(), occupied, activeTickets.size(), totalRev);
    }
}
