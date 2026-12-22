package app.pocketlab;

/** Unit conversions and estimates; no device dependencies or stored data. */
final class Measurements {
    private Measurements() {}
    static double magnitude(double x, double y, double z) {
        return Math.hypot(Math.hypot(x,y),z);
    }
    static boolean finite(double n) { return Double.isFinite(n); }
    static double relativeHeight(double reference,double current) {
        if (!finite(reference)||!finite(current)||reference<100||current<100||reference>1200||current>1200)
            return Double.NaN;
        // Standard-atmosphere approximation; a pressure change is not proof of vertical motion.
        return 44330.0*(1-Math.pow(current/reference,0.190294957));
    }
    static double wrapHeading(double degrees) {
        if (!finite(degrees)) return Double.NaN;
        double wrapped=degrees%360;
        return wrapped<0?wrapped+360:wrapped;
    }
    static double tilt(double x,double y,double z) {
        if (!finite(x)||!finite(y)||!finite(z)||magnitude(x,y,z)<1) return Double.NaN;
        // Angle of the phone face from horizontal; face up or down has zero tilt.
        return Math.toDegrees(Math.atan2(Math.hypot(x,y),Math.abs(z)));
    }
}
