package com.parking.model;

import com.parking.model.Identifiers.SpotId;
import com.parking.model.Identifiers.TicketId;
import com.parking.model.Identifiers.VehiclePlate;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * -------------------------------------------------------------------------------------------------
 * M1/M2 CONCEPT: Objects that Hold Their Shape + Design by Contract + Tell, Don't Ask.
 *
 * CLASS INVARIANTS AS SENTENCES:
 * 1. [Single-field Invariant]: ticketId, spotId, vehiclePlate, and entryTime must never be null.
 * 2. [Multi-field Invariant]: status == ACTIVE <=> (exitTime == null && feePaid == null).
 * 3. [Multi-field Invariant]: status == COMPLETED <=> (exitTime != null && feePaid != null).
 * 4. [Temporal Invariant]: exitTime >= entryTime; cannot transition from COMPLETED back to ACTIVE.
 * -------------------------------------------------------------------------------------------------
 */
public final class ParkingTicket {

    public enum Status { ACTIVE, COMPLETED }

    private final TicketId ticketId;
    private final SpotId spotId;
    private final VehiclePlate vehiclePlate;
    private final Instant entryTime;

    private Status status;
    private Instant exitTime;
    private Money feePaid;

    /**
     * @pre ticketId != null && spotId != null && vehiclePlate != null && entryTime != null
     * @post isActive() && getExitTime().isEmpty() && getFeePaid().isEmpty()
     */
    public ParkingTicket(TicketId ticketId, SpotId spotId, VehiclePlate vehiclePlate, Instant entryTime) {
        this.ticketId = Objects.requireNonNull(ticketId, "Precondition violation [Caller]: TicketId cannot be null");
        this.spotId = Objects.requireNonNull(spotId, "Precondition violation [Caller]: SpotId cannot be null");
        this.vehiclePlate = Objects.requireNonNull(vehiclePlate, "Precondition violation [Caller]: VehiclePlate cannot be null");
        this.entryTime = Objects.requireNonNull(entryTime, "Precondition violation [Caller]: EntryTime cannot be null");
        this.status = Status.ACTIVE;
        this.exitTime = null;
        this.feePaid = null;
        checkInvariant();
    }

    public TicketId getTicketId() { return ticketId; }
    public SpotId getSpotId() { return spotId; }
    public VehiclePlate getVehiclePlate() { return vehiclePlate; }
    public Instant getEntryTime() { return entryTime; }

    public synchronized Status getStatus() { return status; }
    public synchronized Optional<Instant> getExitTime() { return Optional.ofNullable(exitTime); }
    public synchronized Optional<Money> getFeePaid() { return Optional.ofNullable(feePaid); }
    public synchronized boolean isActive() { return status == Status.ACTIVE; }

    /**
     * Tell, Don't Ask: Completes the session and calculates fee (minimum 1 hour, ceiling rounded).
     *
     * @pre exitInstant != null && hourlyRate != null && hourlyRate.getAmountPaise() > 0
     *      && isActive() && !exitInstant.isBefore(entryTime)
     * @post !isActive() && getExitTime().contains(exitInstant)
     *       && getFeePaid().contains(result) && result.compareTo(hourlyRate) >= 0
     * @inv (status == ACTIVE) ? (exitTime == null && feePaid == null) : (exitTime != null && feePaid != null)
     */
    public synchronized Money complete(Instant exitInstant, Money hourlyRate) {
        Objects.requireNonNull(exitInstant, "Precondition violation [Caller]: Exit instant cannot be null");
        Objects.requireNonNull(hourlyRate, "Precondition violation [Caller]: Hourly rate cannot be null");
        if (hourlyRate.getAmountPaise() <= 0) {
            throw new IllegalArgumentException("Precondition violation [Caller]: Hourly rate must be positive");
        }
        if (this.status != Status.ACTIVE) {
            throw new IllegalStateException("Temporal precondition violation [Caller]: Ticket " + ticketId + " is already completed!");
        }
        if (exitInstant.isBefore(entryTime)) {
            throw new IllegalArgumentException(
                "Temporal precondition violation [Caller]: exitTime (" + exitInstant
                + ") cannot be before entryTime (" + entryTime + ")"
            );
        }

        long secondsElapsed = Duration.between(entryTime, exitInstant).toSeconds();
        long billableHours = Math.max(1, (secondsElapsed + 3599) / 3600);
        Money calculatedFee = hourlyRate.times(billableHours);

        this.exitTime = exitInstant;
        this.feePaid = calculatedFee;
        this.status = Status.COMPLETED;

        // Postcondition & Invariant verification
        checkInvariant();
        if (calculatedFee.compareTo(hourlyRate) < 0) {
            throw new IllegalStateException("Postcondition violation [Implementer]: Fee cannot be less than 1-hour rate");
        }
        return calculatedFee;
    }

    private void checkInvariant() {
        boolean activeShape = (status == Status.ACTIVE && exitTime == null && feePaid == null);
        boolean completedShape = (status == Status.COMPLETED && exitTime != null && feePaid != null);
        if (!activeShape && !completedShape) {
            throw new IllegalStateException("Invariant violation [Implementer]: Invalid ParkingTicket lifecycle state");
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ParkingTicket other)) return false;
        return this.ticketId.equals(other.ticketId);
    }

    @Override
    public int hashCode() {
        return ticketId.hashCode();
    }

    @Override
    public synchronized String toString() {
        return String.format("Ticket[id=%s, spot=%s, vehicle=%s, status=%s, fee=%s]",
            ticketId, spotId, vehiclePlate, status, feePaid != null ? feePaid : "UNPAID");
    }
}
