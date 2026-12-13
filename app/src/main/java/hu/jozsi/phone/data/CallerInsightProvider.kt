package hu.jozsi.phone.data

/**
 * HOOK: extra context about a caller from an external source.
 *
 * Planned: a "Marveen memory" lookup against the owner's own backend reachable over Tailscale.
 * Not implemented in 0.1.0. Implementations must not embed tokens or credentials in the APK;
 * configuration has to come from the device at runtime.
 */
interface CallerInsightProvider {
    /** Short lines to show on the call screen, or empty. Called off the main thread. */
    suspend fun insightsFor(number: String, contactName: String?): List<String>
}

/** Default: no external lookup. */
object NoopCallerInsightProvider : CallerInsightProvider {
    override suspend fun insightsFor(number: String, contactName: String?): List<String> = emptyList()
}
