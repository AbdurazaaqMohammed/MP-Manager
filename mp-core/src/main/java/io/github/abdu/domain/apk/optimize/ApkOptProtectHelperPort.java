package io.github.abdu.domain.apk.optimize;

/** Exposes pinned protection pack metadata through a domain contract. */
public interface ApkOptProtectHelperPort {
    ApkOptPackSpec dptPackSpec() throws Exception;
}
