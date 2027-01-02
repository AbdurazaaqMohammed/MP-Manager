package io.github.abdu.domain.compare.arsc;

/** Factory for stateful ARSC comparison sessions. */
public interface ArscComparePort {

    ArscCompareSession createSession();

    ArscCompareSession createSession(ArscCompareOptions options);
}
