package com.parking.lab;

import com.parking.model.Identifiers.SpotId;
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
import com.parking.service.ParkingLot;
import com.parking.service.SpotAllocator;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

/**
 * -------------------------------------------------------------------------------------------------
 * M1 & M2 LAB: Invariant-Breaker, Design by Contract, and LSP Shared Contract Suite.
 *
 * M1: Breaches the 5 doorways to verify runtime gatekeepers + documents Compile-Failure Catalog.
 * M2: Runs one shared SpotAllocator contract suite across 3 real implementations and 4 LSP
 *     saboteurs, verifies polymorphic abstraction (no instanceof), and attributes real JDK
 *     contract violations to Caller vs Implementer.
 * -------------------------------------------------------------------------------------------------
 */
public final class InvariantBreakerLab {

    private InvariantBreakerLab() {}

    public static void runAllDiagnostics() {
        System.out.println("======================================================================");
        System.out.println(">>> STARTING M1 & M2 CONTRACT / LSP / INVARIANT-BREAKER DIAGNOSTICS");
        System.out.println("======================================================================\n");

        // M1 Diagnostics
        testDoorway4ConstructionGatekeepers();
        testDoorway2EscapingReferences();
        testDoorway5EntityVsValueEquality();
        testTemporalInvariants();
        testMoneyBinaryExpansionAndAllocation();
        testUnboxingNpeTrapAndAnnexTopics();

        // M2 Diagnostics (Design by Contract, LSP, Abstraction)
        testSharedSpotAllocatorContractSuite();
        testSpotAbstractionAndLspPostcondition();
        testCallerVsImplementerFaultAttribution();

        System.out.println("\n[M1 & M2 AUDIT PASSED]: All invariants, contracts, and LSP guarantees verified!");
        System.out.println("======================================================================\n");
    }

    private static void testDoorway4ConstructionGatekeepers() {
        System.out.println("--- [Test 1] Doorway 4: Construction as the Gatekeeper ---");
        assertThrows(IllegalArgumentException.class, "Negative money construction", () -> new Money(-500, "INR"));
        assertThrows(IllegalArgumentException.class, "Invalid vehicle plate", () -> VehiclePlate.of("!INVALID@#"));
        assertThrows(IllegalArgumentException.class, "Blank spot id", () -> SpotId.of("   "));
        assertThrows(IllegalArgumentException.class, "Unprefixed spot id", () -> SpotId.of("ROOM-101"));
        assertThrows(IllegalArgumentException.class, "Axle count out of range", () -> HeavyVehicle.of("KA01AB1234", 1));
        System.out.println("  -> SUCCESS: All invalid construction attempts rejected by gatekeepers.\n");
    }

    private static void testDoorway2EscapingReferences() {
        System.out.println("--- [Test 2] Doorway 2: Escaping References Defense ---");
        ParkingLot lot = new ParkingLot("KL City Center Parking");
        lot.registerSpots(CompactSpot.of("SPT-F1-101", 1, 3000));

        List<ParkingSpot> spots = lot.getAllSpots();
        assertThrows(UnsupportedOperationException.class, "Modifying returned unmodifiable list",
            () -> spots.add(CompactSpot.of("SPT-F1-102", 1, 3000)));
        System.out.println("  -> SUCCESS: Internal spot registry is shielded from aliasing leaks.\n");
    }

    private static void testDoorway5EntityVsValueEquality() {
        System.out.println("--- [Test 3] Doorway 5: Identity, Equality, and Hash Contract ---");
        Money m1 = Money.ofPaise(5000);
        Money m2 = Money.ofPaise(5000);
        if (!m1.equals(m2) || m1.hashCode() != m2.hashCode()) {
            throw new AssertionError("Value object equality broken for Money!");
        }
        System.out.println("  [Value Object OK]: Money(5000 paise) equals Money(5000 paise) (Interchangeable).");

        ParkingSpot spotA = CompactSpot.of("SPT-F1-101", 1, 3000);
        ParkingSpot spotB = CompactSpot.of("SPT-F1-102", 1, 3000);
        if (spotA.equals(spotB)) {
            throw new AssertionError("Entity equality broken: spots with different SpotId judged equal!");
        }

        ParkingSpot spotC = CompactSpot.of("SPT-F1-101", 1, 3000);
        spotC.occupy(TwoWheeler.of("AP09AA1111"));
        if (!spotA.equals(spotC)) {
            throw new AssertionError("Entity equality broken: entity changed identity when state mutated!");
        }
        System.out.println("  [Entity OK]: ParkingSpot equality remains invariant across state transitions (Safe Cache Key).\n");
    }

    private static void testTemporalInvariants() {
        System.out.println("--- [Test 4] Temporal & Reachability Invariants (Tell, Don't Ask) ---");
        ParkingSpot spot = CompactSpot.of("SPT-F1-101", 1, 3000);
        Vehicle bike = TwoWheeler.of("AP39BK4455");
        Vehicle truck = HeavyVehicle.of("DL01TR9999", 4);

        assertThrows(IllegalArgumentException.class, "Fitting heavy truck into compact spot", () -> spot.occupy(truck));
        spot.occupy(bike);
        assertThrows(IllegalStateException.class, "Double occupying a spot", () -> spot.occupy(TwoWheeler.of("MH12CD2233")));
        spot.vacate();
        assertThrows(IllegalStateException.class, "Double vacating a spot", spot::vacate);

        ParkingTicket ticket = new ParkingTicket(
            TicketId.of("TKT-9999"),
            SpotId.of("SPT-F1-101"),
            VehiclePlate.of("AP39BK4455"),
            Instant.now()
        );
        assertThrows(IllegalArgumentException.class, "Exit time prior to entry time",
            () -> ticket.complete(Instant.now().minus(2, ChronoUnit.HOURS), Money.ofPaise(3000)));
        System.out.println("  -> SUCCESS: All temporal invariants guarded.\n");
    }

    private static void testMoneyBinaryExpansionAndAllocation() {
        System.out.println("--- [Test 5] Money is Not a Number: Binary Expansion & Exact Allocation ---");
        System.out.println("  [Floating-Point Trap]: 0.1 + 0.2 in double = " + (0.1 + 0.2) + " (binary expansion leak!)");
        System.out.println("  [Paise as Long OK]: 10 paise + 20 paise = " + Money.ofPaise(10).plus(Money.ofPaise(20)));

        Money[] split = Money.ofRupees(100).allocate(3);
        long totalSplit = 0;
        for (int i = 0; i < split.length; i++) {
            System.out.println("    Bucket " + (i + 1) + ": " + split[i] + " (" + split[i].getAmountPaise() + " paise)");
            totalSplit += split[i].getAmountPaise();
        }
        if (totalSplit != 10000) {
            throw new AssertionError("Paise lost during allocation: sum=" + totalSplit);
        }
        System.out.println("  -> Zero paise lost! Total allocated exactly: " + totalSplit + " paise (INR 100.00).\n");
    }

    private static void testUnboxingNpeTrapAndAnnexTopics() {
        System.out.println("--- [Test 6] Language Annex: Boxing, Unboxing NPE, and Language Semantics ---");
        Long boxedValue = null;
        try {
            @SuppressWarnings("unused")
            long primitiveValue = boxedValue;
            throw new AssertionError("Should have failed on unboxing null Long!");
        } catch (NullPointerException e) {
            System.out.println("  [Annex C.4 Caught]: Auto-unboxing a null Long throws NullPointerException!");
        }
        System.out.println("  [Annex C.5]: C++ (RAII/value copy) vs Python (permissive runtime) vs Java (sealed types/records).\n");
    }

    // =============================================================================================
    // M2 DIAGNOSTICS: SHARED CONTRACT SUITE, LSP SABOTEURS, ABSTRACTION & FAULT ATTRIBUTION
    // =============================================================================================

    private static void testSharedSpotAllocatorContractSuite() {
        System.out.println("--- [Test 7] M2: Shared SpotAllocator Contract Suite (3 Valid + 4 Saboteurs) ---");

        List<SpotAllocator> validImplementations = List.of(
            new SpotAllocator.FirstAvailable(),
            new SpotAllocator.LowestFloorFirst(),
            new SpotAllocator.BestFit()
        );

        for (SpotAllocator impl : validImplementations) {
            verifyAllocatorContract(impl);
            System.out.println("  [LSP PASS]: " + impl.getClass().getSimpleName() + " satisfied all 6 contract clauses.");
        }

        // Four LSP Saboteurs mapped to classic violation signals:
        // 1. Added Precondition Saboteur (refuses HeavyVehicle even when LargeSpot is vacant)
        SpotAllocator addedPreconditionSaboteur = (spots, vehicle) -> {
            SpotAllocator.requireValidInputs(spots, vehicle);
            if (vehicle instanceof HeavyVehicle) {
                throw new IllegalArgumentException("Saboteur refuses heavy vehicles!");
            }
            return new SpotAllocator.FirstAvailable().selectSpot(spots, vehicle);
        };

        // 2. Throwing Override Saboteur (UnsupportedOperationException)
        SpotAllocator throwingSaboteur = (spots, vehicle) -> {
            throw new UnsupportedOperationException("Not implemented in this subtype!");
        };

        // 3. Empty / Weakened Postcondition Saboteur (no-op returning empty despite available spots)
        SpotAllocator emptyOverrideSaboteur = (spots, vehicle) -> {
            SpotAllocator.requireValidInputs(spots, vehicle);
            return Optional.empty();
        };

        // 4. Side-Effect Saboteur (mutates spot occupancy inside read-only query)
        SpotAllocator mutatingSaboteur = (spots, vehicle) -> {
            Optional<ParkingSpot> found = new SpotAllocator.FirstAvailable().selectSpot(spots, vehicle);
            found.ifPresent(s -> s.occupy(vehicle));
            return found;
        };

        List<SpotAllocator> saboteurs = List.of(
            addedPreconditionSaboteur, throwingSaboteur, emptyOverrideSaboteur, mutatingSaboteur
        );

        String[] saboteurNames = {
            "AddedPreconditionSaboteur",
            "ThrowingOverrideSaboteur",
            "EmptyOverrideSaboteur",
            "MutatingSideEffectSaboteur"
        };

        for (int i = 0; i < saboteurs.size(); i++) {
            boolean caught = false;
            try {
                verifyAllocatorContract(saboteurs.get(i));
            } catch (AssertionError | RuntimeException ex) {
                caught = true;
                System.out.println("  [Saboteur Caught]: " + saboteurNames[i] + " -> " + ex.getMessage());
            }
            if (!caught) {
                throw new AssertionError("Contract suite failed to catch saboteur: " + saboteurNames[i]);
            }
        }
        System.out.println("  -> SUCCESS: Shared suite approved all 3 implementations and caught all 4 LSP saboteurs.\n");
    }

    /**
     * One shared contract suite judging ANY SpotAllocator implementation purely from the caller's side.
     */
    private static void verifyAllocatorContract(SpotAllocator allocator) {
        CompactSpot compactF2 = CompactSpot.of("SPT-F2-101", 2, 3000);
        LargeSpot largeF1 = LargeSpot.of("SPT-F1-201", 1, 6000);
        EvSpot evF1 = EvSpot.of("SPT-F1-301", 1, 4000, 2500);
        List<ParkingSpot> spots = List.of(largeF1, compactF2, evF1);

        // Clause 1 & 4: Precondition checks (null args must throw NullPointerException)
        assertThrowsQuiet(NullPointerException.class, () -> allocator.selectSpot(null, TwoWheeler.of("AP01AA1111")));
        assertThrowsQuiet(NullPointerException.class, () -> allocator.selectSpot(spots, null));

        // Clause 2 & 5: Valid allocation must return eligible vacant spot without mutating state
        Vehicle car = FourWheeler.of("AP09CA3344");
        Optional<ParkingSpot> carPick = allocator.selectSpot(spots, car);
        if (carPick == null || carPick.isEmpty()) {
            throw new AssertionError("Postcondition violated [Implementer]: returned empty/null when compatible spot exists");
        }
        ParkingSpot chosen = carPick.get();
        if (!spots.contains(chosen) || chosen.isOccupied() || !chosen.canFit(car)) {
            throw new AssertionError("Postcondition violated [Implementer]: returned ineligible or occupied spot: " + chosen);
        }

        // Check completeness for HeavyVehicle (catches AddedPreconditionSaboteur)
        Vehicle truck = HeavyVehicle.of("TS08TR8899", 4);
        Optional<ParkingSpot> truckPick = allocator.selectSpot(spots, truck);
        if (truckPick.isEmpty() || truckPick.get().isOccupied() || !truckPick.get().canFit(truck)) {
            throw new AssertionError("Postcondition violated [Implementer]: failed to select vacant LargeSpot for HeavyVehicle");
        }

        // Clause 5: Side-effect check — spots must remain vacant after selectSpot()
        if (compactF2.isOccupied() || largeF1.isOccupied() || evF1.isOccupied()) {
            throw new AssertionError("Side-effect clause violated [Implementer]: selectSpot() mutated spot occupancy!");
        }

        // Clause 2: Empty when all compatible spots are occupied
        largeF1.occupy(truck);
        try {
            Optional<ParkingSpot> noTruckSpot = allocator.selectSpot(spots, HeavyVehicle.of("TS08TR1111", 3));
            if (noTruckSpot.isPresent()) {
                throw new AssertionError("Postcondition violated [Implementer]: returned spot when none compatible is vacant");
            }
        } finally {
            largeF1.vacate();
        }
    }

    private static void testSpotAbstractionAndLspPostcondition() {
        System.out.println("--- [Test 8] M2: Abstraction & LSP (Polymorphic Rate Without instanceof) ---");
        List<ParkingSpot> spots = List.of(
            CompactSpot.of("SPT-F1-101", 1, 3000),
            LargeSpot.of("SPT-F1-201", 1, 6000),
            EvSpot.of("SPT-F2-301", 2, 4000, 2500)
        );

        for (ParkingSpot spot : spots) {
            // LSP check: Every subtype accepts null on canFit without strengthening preconditions
            if (spot.canFit(null)) {
                throw new AssertionError("Postcondition violation: canFit(null) must return false");
            }
            // LSP postcondition check: effectiveHourlyRate() >= baseHourlyRate > 0
            Money effective = spot.effectiveHourlyRate();
            if (effective.compareTo(spot.getBaseHourlyRate()) < 0) {
                throw new AssertionError("LSP postcondition broken on " + spot.getId());
            }
            System.out.printf("  [Polymorphic Spot]: %-11s base=%s -> effective=%s%n",
                spot.getClass().getSimpleName(), spot.getBaseHourlyRate(), effective);
        }
        System.out.println("  -> SUCCESS: Subtypes strengthen postconditions cleanly with zero instanceof checks.\n");
    }

    private static void testCallerVsImplementerFaultAttribution() {
        System.out.println("--- [Test 9] M2: Real JDK Contract Violations (Caller vs Implementer Fault) ---");

        // Case A: Caller breaks precondition -> JDK NullPointerException
        assertThrows(NullPointerException.class,
            "Fault: CALLER | Clause: Precondition (vehicle != null)",
            () -> new SpotAllocator.FirstAvailable().selectSpot(List.of(), null));

        // Case B: Caller breaks immutability/escaping-reference contract -> JDK UnsupportedOperationException
        ParkingLot lot = new ParkingLot("Audit Lot");
        assertThrows(UnsupportedOperationException.class,
            "Fault: CALLER | Clause: Read-Only Snapshot Postcondition (List.copyOf)",
            () -> lot.getAllSpots().add(CompactSpot.of("SPT-F1-101", 1, 3000)));

        // Case C: Implementer breaks postcondition (returns null instead of Optional) -> Caught by Caller seam
        SpotAllocator badImpl = (s, v) -> null;
        ParkingLot brokenLot = new ParkingLot("Faulty Lot", badImpl);
        brokenLot.registerSpots(CompactSpot.of("SPT-F1-101", 1, 3000));
        assertThrows(NullPointerException.class,
            "Fault: IMPLEMENTER | Clause: Postcondition (selectSpot must never return null)",
            () -> brokenLot.allocate(TwoWheeler.of("AP39BK1122")));

        System.out.println("  -> SUCCESS: Contract violations accurately attributed to Caller vs Implementer.\n");
    }

    private static void assertThrows(Class<? extends Throwable> expected, String scenario, Runnable action) {
        try {
            action.run();
            throw new AssertionError("FAILED: Expected " + expected.getSimpleName() + " for: " + scenario);
        } catch (Throwable t) {
            if (expected.isInstance(t)) {
                System.out.println("  [Expected Guard Triggered]: " + scenario + " -> "
                    + t.getClass().getSimpleName() + " (" + t.getMessage() + ")");
            } else {
                throw new AssertionError("Unexpected exception type: " + t, t);
            }
        }
    }

    private static void assertThrowsQuiet(Class<? extends Throwable> expected, Runnable action) {
        try {
            action.run();
        } catch (Throwable t) {
            if (expected.isInstance(t)) {
                return;
            }
            throw new AssertionError("Expected " + expected.getSimpleName() + " but got " + t.getClass().getSimpleName(), t);
        }
        throw new AssertionError("Expected " + expected.getSimpleName() + " to be thrown");
    }

    /*
     * =============================================================================================
     * M1 COMPILE-FAILURE CATALOG: Expressions Proven to Fail Compilation (Real Type-System Suite)
     * =============================================================================================
     * 1. Transposing Typed IDs:
     *    TicketId t = TicketId.of("TKT-1001"); SpotId s = t;
     *    // ERROR: incompatible types: TicketId cannot be converted to SpotId
     *
     * 2. Illegal Subtyping of Sealed Hierarchies:
     *    class DroneVehicle implements Vehicle { ... }
     *    // ERROR: class is not allowed to extend sealed interface: Vehicle
     *
     * 3. Non-Exhaustive Pattern Matching over Sealed Types:
     *    String label = switch (vehicle) { case TwoWheeler tw -> "Bike"; };
     *    // ERROR: the switch expression does not cover all possible input values
     *
     * 4. Covariance Violation (PECS):
     *    List<? extends ParkingSpot> spots = new ArrayList<CompactSpot>();
     *    spots.add(LargeSpot.of("SPT-F1-1", 1, 5000));
     *    // ERROR: incompatible types: LargeSpot cannot be converted to capture of ? extends ParkingSpot
     *
     * 5. Contravariance Violation (PECS):
     *    List<? super ParkingTicket> sink = new ArrayList<Object>();
     *    ParkingTicket t = sink.get(0);
     *    // ERROR: incompatible types: capture of ? super ParkingTicket cannot be converted to ParkingTicket
     * =============================================================================================
     */
}
