package io.github.abdurazaaqmohammed.ui.viewer.rive;

/**
 * Shared pieces for {@link RiveViewerActivity}.
 */
final class RiveViewerHelper {

    private RiveViewerHelper() {
    }

    /** One selectable entry: an animation or a state machine. */
    static final class Content {
        final String name;
        final boolean stateMachine;
        final String label;

        Content(String name, boolean stateMachine, String label) {
            this.name = name;
            this.stateMachine = stateMachine;
            this.label = label;
        }
    }
}