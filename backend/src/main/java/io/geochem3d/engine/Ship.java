package io.geochem3d.engine;

/** Navio graneleiro em trânsito numa rota. */
public final class Ship {

    public enum Status { SAILING, HELD }

    private final String id;
    private final Route route;
    private final double cargoKt;
    private final long departedTick;
    private double progress;
    private Status status = Status.SAILING;
    private int heldTicks;

    Ship(String id, Route route, double cargoKt, long departedTick) {
        this.id = id; this.route = route; this.cargoKt = cargoKt; this.departedTick = departedTick;
    }

    public String id()          { return id; }
    public Route route()        { return route; }
    public double cargoKt()     { return cargoKt; }
    public double progress()    { return progress; }
    public Status status()      { return status; }
    public long departedTick()  { return departedTick; }
    public int heldTicks()      { return heldTicks; }

    void advance(double dt) { progress = Math.min(1.0, progress + dt); status = Status.SAILING; }
    void hold()             { status = Status.HELD; heldTicks++; }
    boolean arrived()       { return progress >= 1.0; }
}
