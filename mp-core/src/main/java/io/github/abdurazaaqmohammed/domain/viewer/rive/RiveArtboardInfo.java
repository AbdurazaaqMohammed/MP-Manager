package io.github.abdurazaaqmohammed.domain.viewer.rive;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Immutable metadata for one artboard: its name plus state machine and
 * animation names in runtime declaration order.
 */
public final class RiveArtboardInfo {

    public final String name;
    public final List<String> stateMachineNames;
    public final List<String> animationNames;

    public RiveArtboardInfo(String name, List<String> stateMachineNames,
                            List<String> animationNames) {
        this.name = name == null ? "" : name;
        this.stateMachineNames = unmodifiableCopy(stateMachineNames);
        this.animationNames = unmodifiableCopy(animationNames);
    }

    private static List<String> unmodifiableCopy(List<String> source) {
        List<String> copy = new ArrayList<>();
        if (source != null) {
            for (String item : source) {
                if (item != null) copy.add(item);
            }
        }
        return Collections.unmodifiableList(copy);
    }
}
