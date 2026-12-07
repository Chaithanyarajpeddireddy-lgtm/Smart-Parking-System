package com.parking.model;

import com.parking.model.Identifiers.SpotId;

import java.util.Objects;
import java.util.Optional;

/**
 * -------------------------------------------------------------------------------------------------
 * M1/M2 CONCEPT: Entity Semantics + Sealed Abstraction + Design by Contract + LSP.
 *
 * ABSTRACTION CHOICE (Cost in One Sentence):
 * - Abstract Sealed Class: Chosen because CompactSpot, LargeSpot, and EvSpot share core state
 *   (id, floor, baseHourlyRate, currentVehicle) and invariants, while closing the subtype set.
 *
 * LSP & POLYMORPHIC ABSTRACTION:
 * - `effectiveHourlyRate()` eliminates `instanceof EvSpot` checks in callers.
 * - Subtypes may strengthen the postcondition (EvSpot returns baseHourlyRate + chargingRatePerHour
 *   >= baseHourlyRate) without ever violating caller expectations (`result >= baseHourlyRate > 0`).
 * - `canFit(null)` returns `false` across all subtypes (no subtype strengthens preconditions to throw).
 * -------------------------------------------------------------------------------------------------
 *
 * CLASS INVARIANTS AS SENTENCES:
 * 1. [Single-field Invariant]: id != null; floor >= 0; baseHourlyRate != null && baseHourlyRate > 0.
 * 2. [Multi-field Invariant]: (currentVehicle != null) == isOccupied().
 * 3. [Temporal Invariant]: Cannot occupy an occupied spot; cannot vacate a vacant spot.
 * 4. [Reachability Invariant]: Only vehicles where canFit(vehicle) is true may occupy the spot.
 * -------------------------------------------------------------------------------------------------
 */
public abstract sealed class ParkingSpot
        permits ParkingSpot.CompactSpot, ParkingSpot.LargeSpot, ParkingSpot.EvSpot {

    private final SpotId id;
    private final int floor;
    private final Money baseHourlyRate;
    private Vehicle currentVehicle;

    /**
     * @pre id != null && floor >= 0 && baseHourlyRate != null && baseHourlyRate.getAmountPaise() > 0
     * @post !isOccupied() && getId().equals(id) && getFloor() == floor
     */
    protected ParkingSpot(SpotId id, int floor, Money baseHourlyRate) {
        this.id = Objects.requireNonNull(id, "Precondition violation [Caller]: SpotId cannot be null");
        if (floor < 0) {
            throw new IllegalArgumentException("Precondition violation [Caller]: Floor cannot be negative: " + floor);
        }
        this.floor = floor;
        this.baseHourlyRate = Objects.requireNonNull(baseHourlyRate, "Precondition violation [Caller]: Base hourly rate cannot be null");
        if (baseHourlyRate.getAmountPaise() <= 0) {
            throw new IllegalArgumentException("Precondition violation [Caller]: Base hourly rate must be positive: " + baseHourlyRate);
        }
        this.currentVehicle = null;
        checkInvariant();
    }

    public SpotId getId() { return id; }
    public int getFloor() { return floor; }
    public Money getBaseHourlyRate() { return baseHourlyRate; }

    /**
     * Polymorphic rate abstraction avoiding `instanceof` LSP violations in billing callers.
     *
     * @pre true
     * @post result != null && result.compareTo(getBaseHourlyRate()) >= 0
     */
    public Money effectiveHourlyRate() {
        return baseHourlyRate;
    }

    public synchronized boolean isOccupied() {
        return currentVehicle != null;
    }

    // Doorway 2 closed: No escaping mutable reference
    public synchronized Optional<Vehicle> getCurrentVehicle() {
        return Optional.ofNullable(currentVehicle);
    }

    /**
     * Compatibility predicate.
     *
     * @pre true (null-safe: subtypes must accept null and return false, never strengthen precondition)
     * @post vehicle == null => result == false
     */
    public abstract boolean canFit(Vehicle vehicle);

    /**
     * Tell, Don't Ask: Occupies the spot while enforcing state & compatibility contracts.
     *
     * @pre vehicle != null && !isOccupied() && canFit(vehicle)
     * @post isOccupied() && getCurrentVehicle().orElseThrow().equals(vehicle)
     * @inv (currentVehicle != null) == isOccupied()
     */
    public synchronized void occupy(Vehicle vehicle) {
        Objects.requireNonNull(vehicle, "Precondition violation [Caller]: Vehicle cannot be null");
        if (isOccupied()) {
            throw new IllegalStateException("Temporal precondition violation [Caller]: Spot " + id + " is already occupied!");
        }
        if (!canFit(vehicle)) {
            throw new IllegalArgumentException(
                "Precondition violation [Caller]: Spot " + id + " (" + getClass().getSimpleName()
                + ") cannot fit vehicle " + vehicle.plate() + " of type " + vehicle.type()
            );
        }
        this.currentVehicle = vehicle;
        checkInvariant();
    }

    /**
     * Tell, Don't Ask: Vacates the spot.
     *
     * @pre isOccupied()
     * @post !isOccupied() && result != null
     * @inv (currentVehicle != null) == isOccupied()
     */
    public synchronized Vehicle vacate() {
        if (!isOccupied()) {
            throw new IllegalStateException("Temporal precondition violation [Caller]: Spot " + id + " is already vacant!");
        }
        Vehicle departing = this.currentVehicle;
        this.currentVehicle = null;
        checkInvariant();
        return departing;
    }

    private void checkInvariant() {
        if (id == null || floor < 0 || baseHourlyRate == null || baseHourlyRate.getAmountPaise() <= 0) {
            throw new IllegalStateException("Invariant violation [Implementer]: Invalid ParkingSpot core state");
        }
    }

    // Doorway 5 closed: Entity equality compares identity, NOT mutable state.
    @Override
    public final boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ParkingSpot that)) return false;
        return this.id.equals(that.id);
    }

    @Override
    public final int hashCode() {
        return id.hashCode();
    }

    @Override
    public String toString() {
        return String.format("%s[id=%s, floor=%d, rate=%s, occupied=%s]",
            getClass().getSimpleName(), id, floor, effectiveHourlyRate(), isOccupied());
    }

    /** Compact spots accommodate TwoWheeler and FourWheeler. */
    public static final class CompactSpot extends ParkingSpot {
        public CompactSpot(SpotId id, int floor, Money baseHourlyRate) {
            super(id, floor, baseHourlyRate);
        }

        public static CompactSpot of(String spotIdStr, int floor, long hourlyRatePaise) {
            return new CompactSpot(SpotId.of(spotIdStr), floor, Money.ofPaise(hourlyRatePaise));
        }

        @Override
        public boolean canFit(Vehicle vehicle) {
            return vehicle != null && (vehicle.type() == Vehicle.VehicleType.TWO_WHEELER
                || vehicle.type() == Vehicle.VehicleType.FOUR_WHEELER);
        }
    }

    /** Large spots accommodate FourWheeler and HeavyVehicle. */
    public static final class LargeSpot extends ParkingSpot {
        public LargeSpot(SpotId id, int floor, Money baseHourlyRate) {
            super(id, floor, baseHourlyRate);
        }

        public static LargeSpot of(String spotIdStr, int floor, long hourlyRatePaise) {
            return new LargeSpot(SpotId.of(spotIdStr), floor, Money.ofPaise(hourlyRatePaise));
        }

        @Override
        public boolean canFit(Vehicle vehicle) {
            return vehicle != null && (vehicle.type() == Vehicle.VehicleType.FOUR_WHEELER
                || vehicle.type() == Vehicle.VehicleType.HEAVY);
        }
    }

    /**
     * EV spots feature a dedicated charging unit with positive chargingRatePerHour.
     * Overrides effectiveHourlyRate() to strengthen postcondition cleanly without instanceof checks.
     */
    public static final class EvSpot extends ParkingSpot {
        private final Money chargingRatePerHour;

        /**
         * @pre chargingRatePerHour != null && chargingRatePerHour.getAmountPaise() > 0
         *      && chargingRatePerHour.getCurrency().equals(baseHourlyRate.getCurrency())
         */
        public EvSpot(SpotId id, int floor, Money baseHourlyRate, Money chargingRatePerHour) {
            super(id, floor, baseHourlyRate);
            this.chargingRatePerHour = Objects.requireNonNull(
                chargingRatePerHour, "Precondition violation [Caller]: Charging rate cannot be null");
            if (chargingRatePerHour.getAmountPaise() <= 0) {
                throw new IllegalArgumentException(
                    "Precondition violation [Caller]: Charging rate must be positive: " + chargingRatePerHour);
            }
            if (!chargingRatePerHour.getCurrency().equals(baseHourlyRate.getCurrency())) {
                throw new IllegalArgumentException("Precondition violation [Caller]: Currency mismatch on EvSpot rates");
            }
        }

        public static EvSpot of(String spotIdStr, int floor, long baseRatePaise, long chargingRatePaise) {
            return new EvSpot(
                SpotId.of(spotIdStr),
                floor,
                Money.ofPaise(baseRatePaise),
                Money.ofPaise(chargingRatePaise)
            );
        }

        public Money getChargingRatePerHour() {
            return chargingRatePerHour;
        }

        /**
         * LSP Strengthened Postcondition: effectiveHourlyRate > baseHourlyRate (includes charging).
         */
        @Override
        public Money effectiveHourlyRate() {
            return getBaseHourlyRate().plus(chargingRatePerHour);
        }

        @Override
        public boolean canFit(Vehicle vehicle) {
            return vehicle != null && vehicle.type() == Vehicle.VehicleType.ELECTRIC;
        }
    }
}
