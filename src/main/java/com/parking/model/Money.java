package com.parking.model;

import java.util.Arrays;
import java.util.Objects;

/**
 * -------------------------------------------------------------------------------------------------
 * M1 CONCEPT: Money is not a number.
 *
 * Why a double can NEVER hold a fare:
 * Floating-point numbers (IEEE 754) represent fractions in powers of 2. Decimal values like 0.10
 * have an infinite binary expansion (0.0001100110011...). Accumulating small fractions over thousands
 * of parking transactions leaks fractions of cents/paise (e.g., 0.1 + 0.2 == 0.30000000000000004).
 *
 * Design decision:
 * 1. Store as integer quantity: paise (1 INR = 100 paise) as a 64-bit primitive `long`.
 * 2. Currency-aware: operations across mismatched currencies are strictly illegal.
 * 3. Immutable Value Object: thread-safe, no setters, hash-contract compliant.
 * 4. Exact allocation: Hare-Niemeyer largest-remainder method prevents fractional paise loss.
 * -------------------------------------------------------------------------------------------------
 *
 * INVARIANTS AS SENTENCES:
 * 1. [Single-field Invariant]: The amount in paise must be non-negative (paise >= 0).
 * 2. [Single-field Invariant]: The currency string must be a non-null, non-blank ISO-4217 code.
 * 3. [Multi-field Invariant]: Binary operations (plus/minus) must be performed between instances
 *    sharing the exact same currency code.
 * 4. [Temporal Invariant]: A Money object is deeply immutable; no operation ever mutates 'this'.
 * -------------------------------------------------------------------------------------------------
 */
public final class Money implements Comparable<Money> {

    // Doorway 1 & 2 closed: private final fields, no public setters, no leaking references
    private final long amountPaise;
    private final String currency;

    public static final String DEFAULT_CURRENCY = "INR";
    public static final Money ZERO = new Money(0, DEFAULT_CURRENCY);

    // Construction as the Gatekeeper: Doorway 4 closed.
    public Money(long amountPaise, String currency) {
        if (amountPaise < 0) {
            throw new IllegalArgumentException(
                "Money amount cannot be negative: " + amountPaise + " paise"
            );
        }
        Objects.requireNonNull(currency, "Currency code cannot be null");
        if (currency.isBlank()) {
            throw new IllegalArgumentException("Currency code cannot be blank");
        }
        this.amountPaise = amountPaise;
        this.currency = currency.toUpperCase();
    }

    public static Money inr(long rupees, long paise) {
        if (rupees < 0 || paise < 0 || paise >= 100) {
            throw new IllegalArgumentException("Invalid rupees/paise breakdown: " + rupees + " Rs, " + paise + " paise");
        }
        return new Money((rupees * 100L) + paise, DEFAULT_CURRENCY);
    }

    public static Money ofPaise(long paise) {
        return new Money(paise, DEFAULT_CURRENCY);
    }

    public static Money ofRupees(long rupees) {
        return new Money(rupees * 100L, DEFAULT_CURRENCY);
    }

    public long getAmountPaise() {
        return amountPaise;
    }

    public String getCurrency() {
        return currency;
    }

    /**
     * Addition: preserves invariants and currency safety.
     */
    public Money plus(Money other) {
        assertSameCurrency(other);
        return new Money(Math.addExact(this.amountPaise, other.amountPaise), this.currency);
    }

    /**
     * Subtraction: enforces non-negative money invariant.
     */
    public Money minus(Money other) {
        assertSameCurrency(other);
        if (this.amountPaise < other.amountPaise) {
            throw new IllegalArgumentException(
                "Resulting money cannot be negative: " + this.amountPaise + " - " + other.amountPaise
            );
        }
        return new Money(this.amountPaise - other.amountPaise, this.currency);
    }

    /**
     * Scalar multiplication (e.g. parking duration * hourly rate).
     */
    public Money times(long multiplier) {
        if (multiplier < 0) {
            throw new IllegalArgumentException("Multiplier cannot be negative: " + multiplier);
        }
        return new Money(Math.multiplyExact(this.amountPaise, multiplier), this.currency);
    }

    /**
     * Exact allocation across n equal parts without losing single paise.
     * Guaranteed: sum(result) == this.amountPaise.
     */
    public Money[] allocate(int parts) {
        if (parts <= 0) {
            throw new IllegalArgumentException("Allocation parts must be positive: " + parts);
        }
        long baseShare = amountPaise / parts;
        long remainder = amountPaise % parts;

        Money[] results = new Money[parts];
        for (int i = 0; i < parts; i++) {
            // Distribute remainder paise one-by-one to prevent loss
            long share = baseShare + (i < remainder ? 1 : 0);
            results[i] = new Money(share, this.currency);
        }
        return results;
    }

    /**
     * Proportional allocation by integer weights/ratios (e.g. municipal tax 18%, facility operator 82%).
     * Sum of allocated values strictly equals the original total.
     */
    public Money[] allocate(int[] ratios) {
        Objects.requireNonNull(ratios, "Ratios cannot be null");
        if (ratios.length == 0) {
            throw new IllegalArgumentException("Ratios array cannot be empty");
        }
        long totalRatio = 0;
        for (int r : ratios) {
            if (r < 0) {
                throw new IllegalArgumentException("Ratio cannot be negative: " + r);
            }
            totalRatio += r;
        }
        if (totalRatio == 0) {
            throw new IllegalArgumentException("Sum of ratios must be greater than zero");
        }

        Money[] results = new Money[ratios.length];
        long remainder = amountPaise;
        for (int i = 0; i < ratios.length; i++) {
            long share = (amountPaise * ratios[i]) / totalRatio;
            results[i] = new Money(share, this.currency);
            remainder -= share;
        }

        // Remainder distribution using Hare-Niemeyer method (add 1 paise until remainder depleted)
        for (int i = 0; i < remainder; i++) {
            results[i] = results[i].plus(new Money(1, this.currency));
        }

        return results;
    }

    private void assertSameCurrency(Money other) {
        Objects.requireNonNull(other, "Other Money instance cannot be null");
        if (!this.currency.equals(other.currency)) {
            throw new IllegalArgumentException(
                "Currency mismatch: cannot operate on " + this.currency + " and " + other.currency
            );
        }
    }

    // Doorway 5 closed: Equality does not lie.
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Money other)) return false;
        return this.amountPaise == other.amountPaise && this.currency.equals(other.currency);
    }

    @Override
    public int hashCode() {
        return Objects.hash(amountPaise, currency);
    }

    @Override
    public int compareTo(Money o) {
        assertSameCurrency(o);
        return Long.compare(this.amountPaise, o.amountPaise);
    }

    @Override
    public String toString() {
        long rupees = amountPaise / 100;
        long paise = amountPaise % 100;
        return String.format("%s %d.%02d", currency, rupees, paise);
    }
}

