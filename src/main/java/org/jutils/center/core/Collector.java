package org.jutils.center.core;

public interface Collector {
    SystemSnapshot collect();

    /** Invalidates baselines after a long pause so averages from the hidden period are not published. */
    default void onResume() {
    }

    /** Recreates internal execution pools (recovery after hangs). */
    default void resetPools() {
    }

    /** Invalidates probe caches for a manual recheck. */
    default void invalidateProbes() {
    }
}
