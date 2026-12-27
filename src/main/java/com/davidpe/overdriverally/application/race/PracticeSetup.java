package com.davidpe.overdriverally.application.race;

import com.davidpe.overdriverally.application.garage.CarDescriptor;
import com.davidpe.overdriverally.application.track.PlayableCircuit;
import java.util.List;
import java.util.Objects;

/** Session-local choice for free practice. No storage, GL or simulation concerns. */
public final class PracticeSetup {
    public enum Row { CAR, CIRCUIT, START }
    public record Selection(CarDescriptor player, PlayableCircuit circuit) {
        public Selection {
            Objects.requireNonNull(player);
            Objects.requireNonNull(circuit);
        }
    }

    private final List<CarDescriptor> cars;
    private final List<PlayableCircuit> circuits;
    private int car, circuit;
    private Row row=Row.CAR;

    public PracticeSetup(List<CarDescriptor> cars,String defaultCarId,List<PlayableCircuit> circuits) {
        this.cars=List.copyOf(cars);
        this.circuits=List.copyOf(circuits);
        if(this.cars.isEmpty()||this.circuits.isEmpty()) throw new IllegalArgumentException("Empty practice catalog");
        for(int i=0;i<this.cars.size();i++) if(this.cars.get(i).id().equals(defaultCarId)) car=i;
    }

    public Row row() {return row;}
    public void move(int direction) {
        row=Row.values()[Math.floorMod(row.ordinal()+direction,Row.values().length)];
    }
    public boolean canChange() {
        return switch(row) {
            case CAR -> cars.size()>1;
            case CIRCUIT -> circuits.size()>1;
            case START -> false;
        };
    }
    public void change(int direction) {
        switch(row) {
            case CAR -> car=Math.floorMod(car+direction,cars.size());
            case CIRCUIT -> circuit=Math.floorMod(circuit+direction,circuits.size());
            case START -> {}
        }
    }
    public Selection selection() {return new Selection(cars.get(car),circuits.get(circuit));}
}
