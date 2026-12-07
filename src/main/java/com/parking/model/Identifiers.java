package com.parking.model;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * -------------------------------------------------------------------------------------------------
 * M1 CONCEPT: Making Illegal States Unrepresentable via Strongly Typed IDs & Value Objects.
 *
 * Groups all strongly typed domain identifiers in one place:
 * - TicketId: Entity identity for ParkingTicket.
 * - SpotId: Entity identity for ParkingSpot (safe cache/map key).
 * - VehiclePlate: Normalized license plate value object.
 *
 * All three satisfy the Value Object contract: immutable, validated at construction (Doorway 4
 * closed), and interchangeable when their underlying values match (Doorway 5 closed).
 * -------------------------------------------------------------------------------------------------
 */
public final class Identifiers {

    private Identifiers() {}

    /**
     * INVARIANTS AS SENTENCES:
     * 1. [Single-field Invariant]: Must never be null, blank, and must start with "TKT-".
     * 2. [Temporal Invariant]: Immutable after construction.
     */
    public record TicketId(String value) implements Comparable<TicketId> {
        public TicketId {
            Objects.requireNonNull(value, "TicketId value cannot be null");
            if (value.isBlank()) {
                throw new IllegalArgumentException("TicketId cannot be blank");
            }
            if (!value.startsWith("TKT-")) {
                throw new IllegalArgumentException("TicketId must start with 'TKT-', received: " + value);
            }
        }

        public static TicketId of(String raw) {
            return new TicketId(raw);
        }

        @Override
        public int compareTo(TicketId other) {
            return this.value.compareTo(other.value);
        }

        @Override
        public String toString() {
            return value;
        }
    }

    /**
     * INVARIANTS AS SENTENCES:
     * 1. [Single-field Invariant]: Must never be null, blank, and must start with "SPT-".
     * 2. [Temporal Invariant]: Immutable and safe as a Map/cache key across threads.
     */
    public record SpotId(String value) implements Comparable<SpotId> {
        public SpotId {
            Objects.requireNonNull(value, "SpotId value cannot be null");
            if (value.isBlank()) {
                throw new IllegalArgumentException("SpotId cannot be blank");
            }
            if (!value.startsWith("SPT-")) {
                throw new IllegalArgumentException("SpotId must start with 'SPT-', received: " + value);
            }
        }

        public static SpotId of(String raw) {
            return new SpotId(raw);
        }

        @Override
        public int compareTo(SpotId other) {
            return this.value.compareTo(other.value);
        }

        @Override
        public String toString() {
            return value;
        }
    }

    /**
     * INVARIANTS AS SENTENCES:
     * 1. [Single-field Invariant]: Must be non-null and 2-12 uppercase alphanumeric characters.
     * 2. [Multi-field Invariant]: Stored normalized (trimmed of whitespace, uppercased).
     */
    public record VehiclePlate(String value) implements Comparable<VehiclePlate> {
        private static final Pattern PLATE_PATTERN = Pattern.compile("^[A-Z0-9]{2,12}$");

        public VehiclePlate {
            Objects.requireNonNull(value, "VehiclePlate cannot be null");
            String normalized = value.replaceAll("\\s+", "").toUpperCase();
            if (!PLATE_PATTERN.matcher(normalized).matches()) {
                throw new IllegalArgumentException(
                    "Invalid license plate format: '" + value + "'. Must be 2-12 uppercase alphanumeric characters."
                );
            }
            value = normalized;
        }

        public static VehiclePlate of(String raw) {
            return new VehiclePlate(raw);
        }

        @Override
        public int compareTo(VehiclePlate other) {
            return this.value.compareTo(other.value);
        }

        @Override
        public String toString() {
            return value;
        }
    }
}
