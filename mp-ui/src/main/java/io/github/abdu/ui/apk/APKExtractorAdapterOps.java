// APKExtractorActivity current adapter lookup. Bodies move verbatim from APKExtractorActivity.
package io.github.abdu.ui.apk;


public final class APKExtractorAdapterOps {
    static AppRecyclerViewAdapter getCurrentAdapter(APKExtractorActivity host) {
        return host.appAdapter[host.system ? 1 : 0];
    }
}
