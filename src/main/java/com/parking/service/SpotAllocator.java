package com.parking.service;

import com.parking.model.ParkingSpot;
import com.parking.model.ParkingSpot.CompactSpot;
import com.parking.model.ParkingSpot.EvSpot;
import com.parking.model.ParkingSpot.LargeSpot;
import com.parking.model.Vehicle;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * -------------------------------------------------------------------------------------------------
 * M2 CONCEPT: Design by Contract (Contract Before Code) & Interface Segregation (Role Interface).
 *
 * ABSTRACTION CHOICE (Cost in One Sentence):
 * - Interface (used here): Zero shared state, open for multiple independent allocation strategies
 *   without forcing an inheritance hierarchy.
 * - Abstract Class (used in ParkingSpot): Shared fields/invariants across tightly related entities.
 * - Sealed Type (used in Vehicle / ParkingSpot / AllocationResult): Closed set of variants for
 *   compiler-checked exhaustiveness.
 *
 * ROLE INTERFACE (ISP):
 * Callers like ParkingLot only need spot selection; they do not depend on billing, spot mutation,
 * or telemetry. Narrowing the seam to a single method makes every implementation trivially testable
 * with one shared contract suite.
 *
 * =================================================================================================
 * THE SIX CONTRACT CLAUSES OF SpotAllocator.selectSpot (Non-Signature Clauses)
 * =================================================================================================
 * 1. PRECONDITIONS (Caller's Obligation):
 *    - `spots` must be non-null and contain no null elements.
 *    - `vehicle` must be non-null.
 *
 * 2. POSTCONDITIONS (Implementer's Guarantee):
 *    - Return value is never null.
 *    - If present, returned spot `s` MUST belong to `spots`, MUST satisfy `!s.isOccupied()`,
 *      and MUST satisfy `s.canFit(vehicle) == true`.
 *    - Completeness: If at least one spot `s` in `spots` satisfies `!s.isOccupied() && s.canFit(vehicle)`,
 *      the returned Optional MUST be non-empty (implementations choose *which* eligible spot, never
 *      refusing an eligible vehicle).
 *    - If no spot in `spots` is vacant and compatible, returns `Optional.empty()`.
 *
 * 3. CLASS INVARIANT:
 *    - Implementations hold no mutable per-allocation state; selection behavior depends solely on
 *      the arguments passed to `selectSpot`.
 *
 * 4. EXCEPTION / FAILURE SEMANTICS:
 *    - Throws `NullPointerException` (via `Objects.requireNonNull`) if `spots == null`,
 *      `vehicle == null`, or any element of `spots` is null (caller contract violation).
 *    - Never throws `UnsupportedOperationException` or domain exceptions for valid inputs.
 *
 * 5. SIDE-EFFECTS & MUTABILITY:
 *    - Pure read-only query: MUST NOT mutate the `spots` list and MUST NOT call `occupy()` or
 *      `vacate()` on any `ParkingSpot`.
 *
 * 6. THREAD-SAFETY & ALIASING:
 *    - Stateless and thread-safe for concurrent calls; MUST NOT retain references to `spots`.
 *
 * LISKOV SUBSTITUTION PRINCIPLE (LSP) DIRECTION RULE:
 * Any implementation of SpotAllocator may WEAKEN preconditions (accept broader inputs) and
 * STRENGTHEN postconditions (e.g., guarantee lowest floor or tightest fit), but MUST NEVER
 * strengthen preconditions (e.g., reject HeavyVehicle), weaken postconditions (return empty when
 * a valid spot exists), throw unexpected exceptions, or mutate inputs.
 * =================================================================================================
 */
@FunctionalInterface
public interface SpotAllocator {

    /**
     * Selects a vacant, compatible {@link ParkingSpot} for the given {@link Vehicle}.
     *
     * @pre spots != null && !spots.contains(null) && vehicle != null
     * @post result != null
     * @post result.isPresent() => (spots.contains(result.get()) && !result.get().isOccupied()
     *                              && result.get().canFit(vehicle))
     * @post (exists s in spots : !s.isOccupied() && s.canFit(vehicle)) => result.isPresent()
     * @param availableSpots candidate parking spots (read-only)
     * @param vehicle arriving vehicle requiring a spot
     * @return an Optional containing the chosen spot, or empty if no compatible spot is vacant
     */
    Optional<ParkingSpot> selectSpot(List<? extends ParkingSpot> availableSpots, Vehicle vehicle);

    /** Shared precondition validator enforcing the caller's obligation uniformly. */
    static void requireValidInputs(List<? extends ParkingSpot> availableSpots, Vehicle vehicle) {
        Objects.requireNonNull(availableSpots, "Precondition violation [Caller]: availableSpots cannot be null");
        Objects.requireNonNull(vehicle, "Precondition violation [Caller]: vehicle cannot be null");
        for (ParkingSpot spot : availableSpots) {
            Objects.requireNonNull(spot, "Precondition violation [Caller]: availableSpots cannot contain null elements");
        }
    }

    /**
     * Implementation 1: Selects the first vacant compatible spot in iteration order.
     * Strengthens postcondition: deterministic first-match order.
     */
    final class FirstAvailable implements SpotAllocator {
        @Override
        public Optional<ParkingSpot> selectSpot(List<? extends ParkingSpot> availableSpots, Vehicle vehicle) {
            requireValidInputs(availableSpots, vehicle);
            for (ParkingSpot spot : availableSpots) {
                if (!spot.isOccupied() && spot.canFit(vehicle)) {
                    return Optional.of(spot);
                }
            }
            return Optional.empty();
        }
    }

    /**
     * Implementation 2: Selects the lowest-floor compatible vacant spot, breaking ties by lowest rate.
     * Strengthens postcondition: minimizes floor number (and rate on same floor).
     */
    final class LowestFloorFirst implements SpotAllocator {
        @Override
        public Optional<ParkingSpot> selectSpot(List<? extends ParkingSpot> availableSpots, Vehicle vehicle) {
            requireValidInputs(availableSpots, vehicle);
            return availableSpots.stream()
                .filter(spot -> !spot.isOccupied() && spot.canFit(vehicle))
                .min(Comparator.comparingInt(ParkingSpot::getFloor)
                    .thenComparing(ParkingSpot::effectiveHourlyRate)
                    .thenComparing(ParkingSpot::getId))
                .map(ParkingSpot.class::cast);
        }
    }

    /**
     * Implementation 3: Best-Fit allocator preserving scarce spots (Compact < Ev < Large),
     * then choosing lowest floor and lowest rate.
     * Strengthens postcondition: avoids wasting LargeSpot on FourWheeler when CompactSpot is free.
     */
    final class BestFit implements SpotAllocator {
        @Override
        public Optional<ParkingSpot> selectSpot(List<? extends ParkingSpot> availableSpots, Vehicle vehicle) {
            requireValidInputs(availableSpots, vehicle);
            return availableSpots.stream()
                .filter(spot -> !spot.isOccupied() && spot.canFit(vehicle))
                .min(Comparator.comparingInt(BestFit::fitPriority)
                    .thenComparingInt(ParkingSpot::getFloor)
                    .thenComparing(ParkingSpot::effectiveHourlyRate))
                .map(ParkingSpot.class::cast);
        }

        // Uses sealed exhaustive pattern matching (no default branch, no fragile instanceof chain)
        private static int fitPriority(ParkingSpot spot) {
            return switch (spot) {
                case CompactSpot c -> 1;
                case EvSpot e      -> 2;
                case LargeSpot l   -> 3;
            };
        }
    }
}
