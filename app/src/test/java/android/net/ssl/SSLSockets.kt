package android.net.ssl

import javax.net.ssl.SSLSocket

/**
 * Test-only shadow of the platform API class okhttp probes on the JVM.
 * The stub android jar throws "Stub!" from every method here.
 * okhttp 5 Android platform then crashes every MockWebServer TLS
 * connection and the RuntimeLib tests time out at 2x60s.
 * This shadow wins the unit-test classpath race and reports no
 * support, so okhttp picks its JDK platform instead.
 */
object SSLSockets {
    @JvmStatic
    fun isSupportedSocket(socket: SSLSocket?): Boolean = false

    @JvmStatic
    fun setUseSessionTickets(socket: SSLSocket?, useSessionTickets: Boolean) {
        // No-op on the JVM test classpath.
    }

    @JvmStatic
    fun setHostname(socket: SSLSocket?, hostname: String?) {
        // No-op on the JVM test classpath.
    }
}
