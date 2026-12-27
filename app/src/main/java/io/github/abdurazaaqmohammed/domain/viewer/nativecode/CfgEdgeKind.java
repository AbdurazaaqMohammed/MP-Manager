package io.github.abdurazaaqmohammed.domain.viewer.nativecode;

/** Control-flow edge classification. */
public enum CfgEdgeKind {
    FALLTHROUGH,
    TRUE,
    FALSE,
    UNCONDITIONAL,
    SWITCH
}
