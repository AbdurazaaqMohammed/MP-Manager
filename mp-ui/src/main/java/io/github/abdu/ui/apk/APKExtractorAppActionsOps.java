// APKExtractorActivity per-app action menu. Bodies move verbatim from APKExtractorActivity.
package io.github.abdu.ui.apk;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.app.UiPortsApkExtract;
import io.github.abdu.domain.apk.extract.PackageDetails;
import java.util.List;

public final class APKExtractorAppActionsOps {
    public static void showAppDetails(APKExtractorActivity host, PackageDetails ai, AppRecyclerViewAdapter adapter) {
        AppDetailsDialog.show(host, ai, adapter);
    }
    public static APKExtractorActivity.AppActions buildAppActions(APKExtractorActivity host, PackageDetails ai) {
        APKExtractorActivity.AppActions out = new APKExtractorActivity.AppActions();
        List<String> displayList = out.displayList;
        List<Integer> iconList = out.iconList;
        List<Integer> actionIds = out.actionIds;

        displayList.add(host.getString(R.string.extract_apk));
        iconList.add(ai.isSplit && !host.antisplit ? R.drawable.archive_24px : R.drawable.save_24px);
        actionIds.add(0);

        displayList.add(host.getString(R.string.share_apk));
        iconList.add(R.drawable.baseline_share_24);
        actionIds.add(1);

        displayList.add(host.getString(R.string.open_in_play_store));
        iconList.add(R.drawable.baseline_open_in_new_24);
        actionIds.add(111);

        displayList.add(host.getString(R.string.launch));
        iconList.add(R.drawable.baseline_open_in_new_24);
        actionIds.add(100);

        displayList.add(host.getString(R.string.app_info));
        iconList.add(R.drawable.baseline_info_24);
        actionIds.add(101);

        displayList.add(host.getString(R.string.uninstall));
        iconList.add(R.drawable.baseline_delete_24);
        actionIds.add(102);

        if (host.showExtractRes) {
            displayList.add(host.getString(R.string.extract_resources));
            iconList.add(R.drawable.inventory_2_24px);
            actionIds.add(2);
        }
        if (host.showExtractDex) {
            displayList.add(host.getString(R.string.extract_dex));
            iconList.add(R.drawable.baseline_folder_zip_24);
            actionIds.add(3);
        }
        if (host.showExtractManifest) {
            displayList.add(host.getString(R.string.extract_manifest));
            iconList.add(R.drawable.baseline_text_snippet_24);
            actionIds.add(4);
        }
        if (host.showExtractBase) {
            displayList.add(host.getString(R.string.extract_base_apk));
            iconList.add(R.drawable.apk_document_24px);
            actionIds.add(5);
        }
        if (host.showExtractLibs) {
            displayList.add(host.getString(R.string.extract_libs));
            iconList.add(R.drawable.baseline_folder_zip_24);
            actionIds.add(6);
        }
        if (host.showExtractIcon) {
            displayList.add(host.getString(R.string.extract_icon));
            iconList.add(R.drawable.image_24px);
            actionIds.add(7);
        }

        if(host.showLaunchActivities) {
            displayList.add(host.getString(R.string.launch_activity));
            iconList.add(R.drawable.baseline_open_in_new_24);
            actionIds.add(107);
        }
        if (ai.isSplit) {
            if (host.showExtractSplit) {
                displayList.add(host.getString(R.string.choose_split_apk));
                iconList.add(R.drawable.baseline_arrow_drop_down_24);
                actionIds.add(103);
            }
            if(host.antisplit) {
                displayList.add(host.getString(R.string.save_split_apks));
                iconList.add(R.drawable.archive_24px);
                actionIds.add(106);
            } else {
                displayList.add(host.getString(R.string.antisplit_merge_and_save));
                iconList.add(R.drawable.baseline_compress_24);
                actionIds.add(104);
            }

            displayList.add(host.getString(R.string.antisplit_merge_and_share));
            iconList.add(R.drawable.baseline_share_24);
            actionIds.add(105);
        }

        if (ai.apkDir != null && !ai.apkDir.isEmpty()) {
            displayList.add(host.getString(R.string.open_apk_dir));
            iconList.add(R.drawable.folder_24px);
            actionIds.add(108);
        }
        if (ai.dataDir != null && !ai.dataDir.isEmpty()) {
            displayList.add(host.getString(R.string.open_data_dir));
            iconList.add(R.drawable.folder_24px);
            actionIds.add(109);
        }
        if (ai.extDataDir != null && !ai.extDataDir.isEmpty()) {
            displayList.add(host.getString(R.string.open_ext_data_dir));
            iconList.add(R.drawable.folder_24px);
            actionIds.add(110);
        }

        if (UiPortsApkExtract.apkExtractPackageInstallQuery().isRootExtractorAvailable()) {
            displayList.add(host.getString(R.string.clear_app_data));
            iconList.add(R.drawable.baseline_delete_24);
            actionIds.add(200);

            displayList.add(host.getString(R.string.force_stop));
            iconList.add(R.drawable.stop_circle_24px);
            actionIds.add(201);

            displayList.add(host.getString(R.string.enable_app));
            iconList.add(R.drawable.baseline_check_circle_24);
            actionIds.add(202);

            displayList.add(host.getString(R.string.disable_app));
            iconList.add(R.drawable.visibility_off_24px);
            actionIds.add(203);

            displayList.add(host.getString(R.string.uninstall_roots));
            iconList.add(R.drawable.baseline_delete_24);
            actionIds.add(204);
        }

        return out;
    }
}
