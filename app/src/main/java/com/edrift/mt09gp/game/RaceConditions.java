package com.edrift.mt09gp.game;

import java.util.Random;

/** Dynamic weather, tyre wear, fuel and pit stops (v1.9.23).
 *  Weather can change mid-race (unless locked); wear and fuel
 *  degrade performance until a pit stop on the start straight. */
public final class RaceConditions {
    public float tyreWear = 0f;       // 0 fresh .. 1 worn out
    public float fuelLitres = 14f;
    public static final float FUEL_CAPACITY = 14f;
    public float weatherTimer = 0f;
    public float nextWeatherChange = 75f;
    public String message = "";
    public float messageTimer = 0f;
    public boolean pitArmed = false;
    public float pitTimer = 0f;       // >0 = in the pit box
    public int pitStops = 0;
    private final Random rng = new Random();

    public void reset(GameState.Weather start, boolean locked) {
        tyreWear = 0f; fuelLitres = FUEL_CAPACITY;
        weatherTimer = 0f;
        nextWeatherChange = locked ? 1e9f : 55f + rng.nextFloat() * 70f;
        message = ""; messageTimer = 0f;
        pitArmed = false; pitTimer = 0f; pitStops = 0;
    }
    /** Advance; returns new weather if it changed this step, else null. */
    public GameState.Weather update(float dt, GameState.Weather cur,
                                    boolean locked, float speedMs,
                                    float throttle, float slip,
                                    float compoundWearRate) {
        if (messageTimer > 0) messageTimer -= dt;
        if (pitTimer > 0) {
            pitTimer -= dt;
            if (pitTimer <= 0) {
                tyreWear = 0f; fuelLitres = FUEL_CAPACITY; pitStops++;
                say("PIT DONE - fresh tyres + fuel");
            }
            return null; // no wear/fuel burn in the pit box
        }
        // Tyre wear from speed, slip and compound; ~3 hard laps on soft.
        float load = Math.abs(speedMs) / 55f + Math.abs(slip) * 1.6f;
        tyreWear = Math.min(1f, tyreWear
                + dt * 0.0016f * load * compoundWearRate
                * (cur == GameState.Weather.RAIN ? 0.55f : 1f));
        // Fuel: CP3 at full noise drinks; coast sips.
        fuelLitres = Math.max(0f, fuelLitres
                - dt * (0.004f + throttle * throttle * 0.030f));
        if (locked) return null;
        weatherTimer += dt;
        if (weatherTimer < nextWeatherChange) return null;
        weatherTimer = 0f;
        nextWeatherChange = 60f + rng.nextFloat() * 80f;
        GameState.Weather[] all = GameState.Weather.values();
        GameState.Weather next = all[(cur.ordinal()
                + 1 + rng.nextInt(2)) % all.length];
        if (next == cur) return null;
        say("WEATHER: " + next.name() + " moving in");
        return next;
    }
    public void say(String m) { message = m; messageTimer = 4f; }
    /** Grip multiplier from wear: fresh 1.0, worn 0.82. */
    public float wearGripFactor() { return 1f - tyreWear * 0.18f; }
    /** Engine factor: empty tank = limp mode. */
    public float fuelEngineFactor() {
        return fuelLitres <= 0.05f ? 0.45f
                : fuelLitres < 1.5f ? 0.88f : 1f;
    }
    public boolean needsPit() { return tyreWear > 0.72f || fuelLitres < 2.2f; }
    /** Pit entry: armed by player, triggers on start straight slow. */
    public boolean tryPit(float progressFrac, float speedMs) {
        if (!pitArmed || pitTimer > 0) return false;
        boolean onStraight = progressFrac < 0.06f || progressFrac > 0.94f;
        if (onStraight && Math.abs(speedMs) < 16f) {
            pitTimer = 6f; pitArmed = false;
            say("IN THE PIT BOX...");
            return true;
        }
        return false;
    }
}
