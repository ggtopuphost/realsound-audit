package com.realsound.ultimate;

public final class AudioMath {
    private AudioMath() {}
    public static double clamp(double v, double lo, double hi) { return Double.isNaN(v) ? lo : Math.max(lo, Math.min(hi, v)); }
    /** Linear falloff to zero at range. */
    public static double attenuation(double distance, double range) { return range <= 0 ? 0 : clamp(1 - distance / range, 0, 1); }
    /** Speaker coverage: full level in front, 35% behind. dot is the cosine of the off-axis angle. */
    public static double directivity(double dot) { return 0.35 + 0.65 * (clamp(dot, -1, 1) + 1) / 2; }
    /** Equal-power crossfader, x from 0 (deck A) to 1 (deck B). */
    public static double[] crossfade(double x) { double a = clamp(x, 0, 1) * Math.PI / 2; return new double[]{Math.cos(a), Math.sin(a)}; }
    /** One second of simulated amplifier heat. Ambient is 25 C. */
    public static double temperature(double current, double load) { double target = 25 + 75 * clamp(load, 0, 1.5); return current + (target - current) * 0.03; }
    public static final double TRIP_C = 95, RESET_C = 60;
    /** Arraying more cabinets extends range with diminishing returns. */
    public static double range(double base, int cabinets) { return cabinets <= 0 ? 0 : base * (1 + 0.25 * (Math.sqrt(Math.min(cabinets, 16)) - 1)); }
}
