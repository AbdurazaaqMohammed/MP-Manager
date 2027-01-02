package io.github.abdu.domain.viewer.nativecode;

/** Control-flow edge classification. */
public enum CfgEdgeKind {
    FALLTHROUGH,
    TRUE,
    FALSE,
    UNCONDITIONAL,
    SWITCH
}
