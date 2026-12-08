# Vehicle Parking Allocation System
**KL University — Advanced Object Oriented Programming (AOOP)**  
**Module 1 (M1): Objects that hold their shape, and types that carry the design (CO1)**  
**Module 2 (M2): Contracts before code, Liskov Substitution Principle & Abstraction (CO2)**

---

## 🎯 Architectural Overview (9 Cohesive Java Files)

This project implements a **minimal, clean, yet working** Vehicle Parking Allocation System in Java 21 LTS, applying **M1** (invariants, value objects, sealed hierarchies, PECS) and **M2** (Design by Contract, LSP, role interface abstraction, shared contract suites).

```mermaid
flowchart TD
    subgraph Domain["Domain Layer (M1 Invariants + M2 Contracts/LSP)"]
        direction TB
        V["Vehicle.java (Sealed ADT)"] --> TW[TwoWheeler]
        V --> FW[FourWheeler]
        V --> HV[HeavyVehicle]
        V --> EV[ElectricVehicle]

        SP["ParkingSpot.java (Abstract Sealed Entity + effectiveHourlyRate)"] --> CS[CompactSpot]
        SP --> LS[LargeSpot]
        SP --> ES[EvSpot]

        PT["ParkingTicket.java (Entity + DbC Lifecycle)"]
        MN["Money.java (Value Object in Paise)"]
        ID["Identifiers.java (TicketId, SpotId, VehiclePlate)"]
    end

    subgraph Service["Service Layer (M2 Role Abstraction & Aggregate)"]
        SA["SpotAllocator.java (Role Interface + 6 Contract Clauses + 3 Impl)"]
        PL["ParkingLot.java (Aggregate Root depending on SpotAllocator)"]
        PL --> SA
    end

    subgraph Lab["Verification & Diagnostics"]
        IBL["InvariantBreakerLab.java (M1 Gatekeepers + M2 Shared LSP Suite & Saboteurs)"]
    end

    PL --> SP
    PL --> PT
    PT --> MN
    SP --> ID
    PT --> ID
```

---

## 📚 M1 & M2 Concepts Implemented

### M1: Objects That Hold Their Shape
1. **Invariants as Sentences Before Any Field**: Single-field, multi-field, and temporal invariants stated in Javadoc (`Money`, `ParkingSpot`, `ParkingTicket`, `ParkingLot`).
2. **The Five Doorways Closed**: No public setters, no escaping references (`List.copyOf`), immutable value types, gatekeeper constructors, and honest `equals`/`hashCode` (Entity ID vs Value Object fields).
3. **Money is Not a Number**: Stored as integer paise (`long`) with exact Hare-Niemeyer `allocate()`—zero IEEE 754 precision leaks.
4. **Making Illegal States Unrepresentable**: Typed IDs (`TicketId`, `SpotId`, `VehiclePlate`) and sealed types (`Vehicle`, `ParkingSpot`, `AllocationResult`).
5. **Generics & PECS**: `List<? extends ParkingSpot>` (Producer Extends) in `SpotAllocator` and `Collection<? super ParkingTicket>` (Consumer Super) in `ParkingLot.exportTickets`.

### M2: Contracts Before Code, LSP & Abstraction
1. **Design by Contract (DbC)**:
   - Methods in [SpotAllocator.java](file:///c:/KL%20UNIVERSITY/2ND%20YEAR/EVENSEM/ADVANCED%20OBJECT%20ORIENTED%20PROGRAMMING/PROJECT/src/main/java/com/parking/service/SpotAllocator.java), [ParkingSpot.java](file:///c:/KL%20UNIVERSITY/2ND%20YEAR/EVENSEM/ADVANCED%20OBJECT%20ORIENTED%20PROGRAMMING/PROJECT/src/main/java/com/parking/model/ParkingSpot.java), [ParkingTicket.java](file:///c:/KL%20UNIVERSITY/2ND%20YEAR/EVENSEM/ADVANCED%20OBJECT%20ORIENTED%20PROGRAMMING/PROJECT/src/main/java/com/parking/model/ParkingTicket.java), and [ParkingLot.java](file:///c:/KL%20UNIVERSITY/2ND%20YEAR/EVENSEM/ADVANCED%20OBJECT%20ORIENTED%20PROGRAMMING/PROJECT/src/main/java/com/parking/service/ParkingLot.java) state `@pre`, `@post`, and `@inv` before the body.
   - `SpotAllocator` documents all **6 non-signature clauses**: preconditions, postconditions, invariants, exception semantics, side-effects, and thread-safety/aliasing.
2. **Abstraction Choices (By Cost in One Sentence)**:
   - **Interface** (`SpotAllocator`): Zero shared state, open for independent selection algorithms (`FirstAvailable`, `LowestFloorFirst`, `BestFit`).
   - **Abstract Class** (`ParkingSpot`): Shared state and invariants across related subtypes (`CompactSpot`, `LargeSpot`, `EvSpot`).
   - **Sealed Type** (`Vehicle`, `ParkingSpot`, `AllocationResult`): Closed variant set enabling exhaustive pattern matching.
3. **Liskov Substitution Principle (LSP) & Eliminating `instanceof`**:
   - `ParkingSpot.effectiveHourlyRate()` abstracts pricing polymorphically; `EvSpot` overrides it to add `chargingRatePerHour` (strengthening postcondition `result >= baseHourlyRate`), removing `instanceof` branching from `ParkingLot.exit()`.
   - `ParkingLot` depends on the `SpotAllocator` role interface (Interface Segregation), allowing any implementation to be substituted without changing `ParkingLot`.
4. **Shared Contract Test Suite & Saboteurs**:
   - `InvariantBreakerLab` runs one shared suite (`verifyAllocatorContract`) across all 3 implementations (`FirstAvailable`, `LowestFloorFirst`, `BestFit`) plus 4 LSP saboteurs (*AddedPreconditionSaboteur*, *ThrowingOverrideSaboteur*, *EmptyOverrideSaboteur*, *MutatingSideEffectSaboteur*), and attributes real JDK errors to **Caller vs Implementer**.

---

## 📂 Project Structure (10 Java Files)

```
├── pom.xml
├── README.md
└── src/main/java/com/parking/
    ├── Main.java                            # Entry point (CLI diagnostics or --gui)
    ├── lab/
    │   └── InvariantBreakerLab.java         # M1 doorway checks + M2 shared LSP contract suite & saboteurs
    ├── model/
    │   ├── Identifiers.java                 # TicketId, SpotId, VehiclePlate
    │   ├── Money.java                       # Paise as long, currency-aware, exact allocate()
    │   ├── ParkingSpot.java                 # Abstract sealed Entity + effectiveHourlyRate() abstraction
    │   ├── ParkingTicket.java               # Entity with DbC lifecycle & temporal invariants
    │   └── Vehicle.java                     # Sealed ADT + TwoWheeler, FourWheeler, HeavyVehicle, ElectricVehicle
    ├── service/
    │   ├── SpotAllocator.java               # Role interface + 6 contract clauses + 3 LSP implementations
    │   └── ParkingLot.java                  # Aggregate Root injected with SpotAllocator
    └── ui/
        └── ParkingGui.java                  # Basic Swing GUI adapter (entry, spot grid, checkout, LSP switcher)
```

---

## 🚀 Running the Project

```powershell
# Compile all sources into target/classes
javac -d target/classes (Get-ChildItem -Recurse -Filter *.java src | ForEach-Object { $_.FullName })

# Run CLI demo + M1/M2 diagnostic suite
java -cp target/classes com.parking.Main

# Launch the basic Swing GUI
java -cp target/classes com.parking.Main --gui
```
