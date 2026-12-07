package com.parking.model;

import com.parking.model.Identifiers.VehiclePlate;

import java.util.Objects;

/**
 * -------------------------------------------------------------------------------------------------
 * M1 CONCEPT: Sealed Hierarchies (Closed Algebraic Data Types).
 *
 * Sealing Vehicle and keeping its permitted subtypes together makes the closed set of vehicle
 * types immediately visible and prevents uncontrolled external subclassing. The compiler enforces
 * exhaustive pattern matching on switch expressions without a fragile 'default' branch.
 * -------------------------------------------------------------------------------------------------
 *
 * INVARIANTS AS SENTENCES:
 * 1. [Single-field Invariant]: Every vehicle has a valid non-null VehiclePlate.
 * 2. [Multi-field Invariant]: type() always corresponds to the concrete permitted record.
 * -------------------------------------------------------------------------------------------------
 */
public sealed interface Vehicle
        permits Vehicle.TwoWheeler, Vehicle.FourWheeler, Vehicle.HeavyVehicle, Vehicle.ElectricVehicle {

    VehiclePlate plate();
    VehicleType type();

    enum VehicleType {
        TWO_WHEELER,
        FOUR_WHEELER,
        HEAVY,
        ELECTRIC
    }

    record TwoWheeler(VehiclePlate plate) implements Vehicle {
        public TwoWheeler {
            Objects.requireNonNull(plate, "TwoWheeler plate cannot be null");
        }

        public static TwoWheeler of(String rawPlate) {
            return new TwoWheeler(VehiclePlate.of(rawPlate));
        }

        @Override
        public VehicleType type() {
            return VehicleType.TWO_WHEELER;
        }
    }

    record FourWheeler(VehiclePlate plate) implements Vehicle {
        public FourWheeler {
            Objects.requireNonNull(plate, "FourWheeler plate cannot be null");
        }

        public static FourWheeler of(String rawPlate) {
            return new FourWheeler(VehiclePlate.of(rawPlate));
        }

        @Override
        public VehicleType type() {
            return VehicleType.FOUR_WHEELER;
        }
    }

    /**
     * INVARIANT: Axle count must be between 2 and 10 inclusive.
     */
    record HeavyVehicle(VehiclePlate plate, int axleCount) implements Vehicle {
        public HeavyVehicle {
            Objects.requireNonNull(plate, "HeavyVehicle plate cannot be null");
            if (axleCount < 2 || axleCount > 10) {
                throw new IllegalArgumentException(
                    "HeavyVehicle axleCount must be between 2 and 10, received: " + axleCount
                );
            }
        }

        public static HeavyVehicle of(String rawPlate, int axleCount) {
            return new HeavyVehicle(VehiclePlate.of(rawPlate), axleCount);
        }

        @Override
        public VehicleType type() {
            return VehicleType.HEAVY;
        }
    }

    /**
     * INVARIANT: Battery capacity must be in range (0, 500] kWh.
     */
    record ElectricVehicle(VehiclePlate plate, int batteryCapacityKwh) implements Vehicle {
        public ElectricVehicle {
            Objects.requireNonNull(plate, "ElectricVehicle plate cannot be null");
            if (batteryCapacityKwh <= 0 || batteryCapacityKwh > 500) {
                throw new IllegalArgumentException(
                    "ElectricVehicle batteryCapacityKwh must be in range (0, 500], received: " + batteryCapacityKwh
                );
            }
        }

        public static ElectricVehicle of(String rawPlate, int batteryCapacityKwh) {
            return new ElectricVehicle(VehiclePlate.of(rawPlate), batteryCapacityKwh);
        }

        @Override
        public VehicleType type() {
            return VehicleType.ELECTRIC;
        }
    }
}
