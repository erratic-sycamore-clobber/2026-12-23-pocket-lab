package app.pocketlab;

/** Admit only prompt SensorEvent timestamps from the current live session. */
final class SampleGate {
    private SampleGate() {}
    static boolean admit(long eventSession,long currentSession,long start,long event,long now) {
        return currentSession>0 && eventSession==currentSession && start>0 &&
               now>=start && event>=start && event<=now && now-event<=1_000_000_000L;
    }
}
