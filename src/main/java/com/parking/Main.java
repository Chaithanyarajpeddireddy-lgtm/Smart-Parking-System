package com.parking;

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
import com.parking.service.ParkingLot;
import com.parking.service.ParkingLot.AllocationResult;
import com.parking.service.SpotAllocator;
import com.parking.ui.ParkingGui;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * -------------------------------------------------------------------------------------------------
 * VEHICLE PARKING ALLOCATION SYSTEM — M1 & M2 RUNTIME DEMONSTRATION
 * KL University — Advanced Object Oriented Programming
 * -------------------------------------------------------------------------------------------------
 */
public final class Main {

    public static void main(String[] args) {
        if (args.length > 0 && "--gui".equalsIgnoreCase(args[0])) {
            ParkingGui.launch();
            return;
        }

        System.out.println("======================================================================");
        System.out.println("   VEHICLE PARKING ALLOCATION SYSTEM - M1 & M2 CORE RUNTIME DEMO      ");
        System.out.println("   Course: Advanced Object Oriented Programming (AOOP)                ");
        System.out.println("======================================================================\n");

        // M2: Injecting the BestFit SpotAllocator abstraction (swappable via LSP)
        ParkingLot lot = new ParkingLot("KL University Tech Tower Parking", new SpotAllocator.BestFit());

        // Register spots across floors:
        // LargeSpot on Floor 1, CompactSpots on Floor 1 & 2, EvSpot on Floor 2 (base INR 40 + INR 25 charging)
        lot.registerSpots(
            LargeSpot.of("SPT-F1-201", 1, 6000),
            CompactSpot.of("SPT-F1-101", 1, 3000),
            CompactSpot.of("SPT-F2-102", 2, 3000),
            EvSpot.of("SPT-F2-301", 2, 4000, 2500)
        );

        System.out.printf("Initialized '%s' with %d spots using [%s] allocator.%n%n",
            lot.getName(), lot.getAllSpots().size(), lot.getSpotAllocator().getClass().getSimpleName());

        List<Vehicle> arrivingVehicles = List.of(
            FourWheeler.of("AP09CA3344"),      // BestFit picks CompactSpot (saving LargeSpot for HeavyVehicle)
            TwoWheeler.of("AP39BK1122"),
            HeavyVehicle.of("TS08TR8899", 3),  // Still gets LargeSpot because FourWheeler did not waste it!
            ElectricVehicle.of("KA05EV9900", 60)
        );

        List<TicketId> activeTicketIds = new ArrayList<>();

        System.out.println(">>> 1. ALLOCATING SPOTS (BestFit + Polymorphic Abstraction):");
        for (Vehicle v : arrivingVehicles) {
            AllocationResult result = lot.allocate(v);

            switch (result) {
                case AllocationResult.Success(ParkingTicket ticket, ParkingSpot spot) -> {
                    activeTicketIds.add(ticket.getTicketId());
                    System.out.printf("  [ALLOCATED] Vehicle %-12s (%-14s) -> %-11s (%s) on Floor %d (Rate: %s/hr, Ticket: %s)%n",
                        v.plate(), v.type(), spot.getId(), spot.getClass().getSimpleName(),
                        spot.getFloor(), spot.effectiveHourlyRate(), ticket.getTicketId());
                }
                case AllocationResult.Failure(String reason, VehiclePlate plate) ->
                    System.out.printf("  [REJECTED]  Vehicle %-12s -> Reason: %s%n", plate, reason);
            }
        }

        System.out.println("\n>>> 2. VEHICLE DEPARTURE & POLYMORPHIC FEE CALCULATION (4 billable hrs):");
        Instant departureTime = Instant.now().plus(3, ChronoUnit.HOURS).plus(15, ChronoUnit.MINUTES);

        for (TicketId ticketId : activeTicketIds) {
            Money fee = lot.exit(ticketId, departureTime);
            System.out.printf("  [EXITED] Ticket %s settled -> Total Fee: %s (%d paise)%n",
                ticketId, fee, fee.getAmountPaise());

            Money[] revenueSplits = fee.allocate(new int[]{18, 32, 50});
            System.out.printf("           Splits -> Tax (18%%): %s | Maint (32%%): %s | Ops (50%%): %s%n",
                revenueSplits[0], revenueSplits[1], revenueSplits[2]);
        }

        System.out.println("\n>>> 3. AUDIT EXPORT USING PECS (Consumer Super):");
        List<Object> externalAuditSink = new ArrayList<>();
        ParkingLot.exportTickets(lot.getCompletedAuditLog(), externalAuditSink);
        System.out.printf("  Exported %d completed tickets into heterogeneous audit sink (? super ParkingTicket).%n%n",
            externalAuditSink.size());

        ParkingLot.LotStatistics stats = lot.getStatistics();
        System.out.println(">>> 4. FINAL PARKING LOT STATISTICS (Static Nested Class):");
        System.out.println("  " + stats + "\n");

        // Run M1 & M2 Contract, LSP, and Invariant Diagnostics
        InvariantBreakerLab.runAllDiagnostics();
    }
}
