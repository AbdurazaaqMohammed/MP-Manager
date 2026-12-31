package io.github.abdurazaaqmohammed.domain.apk.endpoints;

/** Where an endpoint or URL was found inside an APK. */
public record EndpointEvidence(String source, String className, String methodName) {

    public EndpointEvidence {
        source = source == null ? "" : source;
        className = className == null ? "" : className;
        methodName = methodName == null ? "" : methodName;
    }

    public boolean hasLocation() {
        return !className.isEmpty() || !methodName.isEmpty();
    }

    public String display() {
        StringBuilder out = new StringBuilder(source);
        if (!className.isEmpty() || !methodName.isEmpty()) {
            if (out.length() > 0) out.append(": ");
            out.append(className);
            if (!methodName.isEmpty()) out.append('#').append(methodName);
        }
        return out.toString();
    }
}
