package io.github.abdurazaaqmohammed.ui.viewer.elf;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.re.api.ElfStructureData;
import io.github.abdurazaaqmohammed.re.api.ElfStructureService;
import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;

/**
 * ELF structure data loaders and resource maps for SOEditorActivity structure tab.
 * Extracted from SOEditorActivity. W-13 pass 2.
 */
final class SOEditorStructureExtras {

    private SOEditorStructureExtras() {
    }

    static int categoryTitleRes(int category) {
        switch (category) {
            case ElfStructureData.CAT_SECTIONS: return R.string.so_editor_category_sections;
            case ElfStructureData.CAT_SEGMENTS: return R.string.so_editor_category_segments;
            case ElfStructureData.CAT_LIBRARIES: return R.string.so_editor_category_libraries;
            case ElfStructureData.CAT_IMPORTS: return R.string.so_editor_category_imports;
            case ElfStructureData.CAT_SYMBOLS: return R.string.so_editor_category_symbols;
            case ElfStructureData.CAT_RELOCATIONS: return R.string.so_editor_category_relocations;
            case ElfStructureData.CAT_INIT_ARRAY: return R.string.so_editor_category_init_array;
            case ElfStructureData.CAT_FINI_ARRAY: return R.string.so_editor_category_fini_array;
            default: return R.string.so_editor_structure_empty;
        }
    }

    static int categoryIconRes(int category) {
        switch (category) {
            case ElfStructureData.CAT_SECTIONS: return R.drawable.ic_web_layers_24;
            case ElfStructureData.CAT_SEGMENTS: return R.drawable.ic_so_segments;
            case ElfStructureData.CAT_LIBRARIES: return R.drawable.ic_so_library;
            case ElfStructureData.CAT_IMPORTS: return R.drawable.ic_so_import;
            case ElfStructureData.CAT_SYMBOLS: return R.drawable.ic_tag_mt;
            case ElfStructureData.CAT_RELOCATIONS: return R.drawable.ic_so_relocation;
            case ElfStructureData.CAT_INIT_ARRAY: return R.drawable.ic_so_init;
            case ElfStructureData.CAT_FINI_ARRAY: return R.drawable.ic_so_fini;
            default: return R.drawable.ic_so_segments;
        }
    }

    static int extraTitleRes(int extra) {
        switch (extra) {
            case ElfStructureData.EXTRA_DYNAMIC: return R.string.so_editor_extra_dynamic;
            case ElfStructureData.EXTRA_NOTES: return R.string.so_editor_extra_notes;
            case ElfStructureData.EXTRA_UNWIND: return R.string.so_editor_extra_unwind;
            case ElfStructureData.EXTRA_SECURITY: return R.string.so_editor_extra_security;
            case ElfStructureData.EXTRA_FLUTTER: return R.string.so_editor_extra_flutter;
            case ElfStructureData.EXTRA_PATCH: return R.string.so_editor_extra_patch;
            default: return R.string.so_editor_extra_section;
        }
    }

    static int extraIconRes(int extra) {
        switch (extra) {
            case ElfStructureData.EXTRA_DYNAMIC: return R.drawable.ic_so_dynamic;
            case ElfStructureData.EXTRA_NOTES: return R.drawable.ic_so_notes;
            case ElfStructureData.EXTRA_UNWIND: return R.drawable.ic_so_unwind;
            case ElfStructureData.EXTRA_SECURITY: return R.drawable.ic_shield_24;
            case ElfStructureData.EXTRA_FLUTTER: return R.drawable.ic_so_flutter;
            case ElfStructureData.EXTRA_PATCH: return R.drawable.baseline_compare_24;
            default: return R.drawable.ic_so_notes;
        }
    }

    static List<ElfStructureData.Entry> loadCategoryBlocking(SOEditorActivity activity, int cat) throws IOException {
        File file = new File(activity.soPath);
        return ReGatewayHolder.gateway().elfStructureService().loadCategory(file, cat);
    }

    static SOEditorStructureTab.ExtraLoadResult loadExtraEntries(SOEditorActivity activity, int extra, File file) throws IOException {
        SOEditorStructureTab.ExtraLoadResult result = new SOEditorStructureTab.ExtraLoadResult();
        ElfStructureService svc = ReGatewayHolder.gateway().elfStructureService();
        switch (extra) {
            case ElfStructureData.EXTRA_DYNAMIC: {
                List<ElfStructureData.DynamicTag> tags = svc.dynamicTags(file);
                result.dynamicTags = tags;
                List<ElfStructureData.Entry> entries = new ArrayList<>();
                for (int i = 0; i < tags.size(); i++) entries.add(tags.get(i).toEntry(i));
                result.entries = entries;
                result.trailing = String.valueOf(tags.size());
                break;
            }
            case ElfStructureData.EXTRA_NOTES: {
                List<ElfStructureData.NoteEntry> notes = svc.notes(file);
                result.notes = notes;
                List<ElfStructureData.Entry> entries = new ArrayList<>();
                for (int i = 0; i < notes.size(); i++) entries.add(notes.get(i).toEntry(i));
                result.entries = entries;
                result.trailing = String.valueOf(notes.size());
                break;
            }
            case ElfStructureData.EXTRA_UNWIND: {
                ElfStructureData.UnwindInfo u = svc.unwind(file);
                result.unwind = u;
                result.entries = buildUnwindEntries(activity, u);
                result.trailing = String.valueOf(u.fdeCount);
                break;
            }
            case ElfStructureData.EXTRA_SECURITY: {
                ElfStructureData.SecurityAudit a = svc.securityAudit(file);
                result.security = a;
                result.entries = buildSecurityEntries(activity, a);
                result.trailing = activity.getString(R.string.so_editor_score_percent, a.score);
                break;
            }
            case ElfStructureData.EXTRA_FLUTTER: {
                ElfStructureData.SnapshotInfo s = svc.flutterSnapshot(file);
                result.snapshot = s;
                result.entries = buildFlutterEntries(activity, s);
                result.trailing = activity.getString(s.detected
                        ? R.string.so_editor_detected : R.string.so_editor_not_detected);
                break;
            }
            default:
                result.entries = new ArrayList<>();
                result.trailing = "";
                break;
        }
        return result;
    }

    static List<ElfStructureData.Entry> buildUnwindEntries(SOEditorActivity activity, ElfStructureData.UnwindInfo u) {
        List<ElfStructureData.Entry> out = new ArrayList<>();
        int cat = 100 + ElfStructureData.EXTRA_UNWIND;
        if (!u.ehFramePresent && !u.ehFrameHdrPresent) {
            ElfStructureData.Entry e = new ElfStructureData.Entry();
            e.category = cat;
            e.name = activity.getString(R.string.so_editor_extra_unwind);
            e.subtitle = activity.getString(R.string.so_editor_extra_unwind_unavailable);
            e.detail(activity.getString(R.string.so_editor_field_status),
                    activity.getString(R.string.so_editor_extra_unwind_unavailable));
            out.add(e);
            return out;
        }
        if (u.ehFramePresent) {
            ElfStructureData.Entry e = new ElfStructureData.Entry();
            e.category = cat;
            e.index = 0;
            e.name = ".eh_frame";
            e.section = ".eh_frame";
            e.offset = u.ehFrameOffset;
            e.size = u.ehFrameSize;
            e.hasOffset = true;
            e.subtitle = u.summary();
            e.detail(activity.getString(R.string.so_editor_field_present), activity.getString(R.string.so_editor_yes));
            e.detail(activity.getString(R.string.so_editor_field_fde_count), String.valueOf(u.fdeCount));
            e.detail(activity.getString(R.string.so_editor_field_cie_count), String.valueOf(u.cieCount));
            e.detail(activity.getString(R.string.so_editor_field_file_offset),
                    "0x" + Long.toHexString(u.ehFrameOffset));
            e.detail(activity.getString(R.string.so_editor_field_file_size), u.ehFrameSize + " B");
            if (u.ehFrameHdrPresent) {
                e.detail(activity.getString(R.string.so_editor_field_header_version),
                        String.valueOf(u.headerVersion));
                e.detail(activity.getString(R.string.so_editor_field_eh_ptr_encoding), u.ehFramePtrEnc);
                e.detail(activity.getString(R.string.so_editor_field_fde_count_encoding), u.fdeCountEnc);
                e.detail(activity.getString(R.string.so_editor_field_table_encoding), u.tableEnc);
                if (u.tableFdeCount >= 0) {
                    e.detail(activity.getString(R.string.so_editor_field_table_fdes),
                            String.valueOf(u.tableFdeCount));
                }
            }
            out.add(e);
        }
        if (u.ehFrameHdrPresent) {
            ElfStructureData.Entry e = new ElfStructureData.Entry();
            e.category = cat;
            e.index = out.size();
            e.name = ".eh_frame_hdr";
            e.section = ".eh_frame_hdr";
            e.size = u.ehFrameHdrSize;
            e.subtitle = activity.getString(R.string.so_editor_hdr_subtitle, u.headerVersion,
                    Math.max(0L, u.tableFdeCount));
            e.detail(activity.getString(R.string.so_editor_field_header_version),
                    String.valueOf(u.headerVersion));
            e.detail(activity.getString(R.string.so_editor_field_eh_ptr_encoding), u.ehFramePtrEnc);
            e.detail(activity.getString(R.string.so_editor_field_fde_count_encoding), u.fdeCountEnc);
            e.detail(activity.getString(R.string.so_editor_field_table_encoding), u.tableEnc);
            if (u.tableFdeCount >= 0) {
                e.detail(activity.getString(R.string.so_editor_field_table_fdes),
                        String.valueOf(u.tableFdeCount));
            }
            e.detail(activity.getString(R.string.so_editor_field_fde_count), String.valueOf(u.fdeCount));
            e.detail(activity.getString(R.string.so_editor_field_cie_count), String.valueOf(u.cieCount));
            out.add(e);
        }
        return out;
    }

    static List<ElfStructureData.Entry> buildSecurityEntries(SOEditorActivity activity, ElfStructureData.SecurityAudit a) {
        List<ElfStructureData.Entry> out = new ArrayList<>();
        int cat = 100 + ElfStructureData.EXTRA_SECURITY;
        ElfStructureData.Entry summary = new ElfStructureData.Entry();
        summary.category = cat;
        summary.index = 0;
        summary.name = activity.getString(R.string.so_editor_extra_security_audit_title);
        summary.subtitle = a.summary();
        summary.detail(activity.getString(R.string.so_editor_field_score), a.score + "%");
        summary.detail(activity.getString(R.string.so_editor_field_pass_count), String.valueOf(a.passCount));
        summary.detail(activity.getString(R.string.so_editor_field_warn_count), String.valueOf(a.warnCount));
        summary.detail(activity.getString(R.string.so_editor_field_fail_count), String.valueOf(a.failCount));
        summary.detail(activity.getString(R.string.so_editor_field_overall_entropy),
                String.format(Locale.US, "%.4f", a.overallEntropy));
        summary.detail(activity.getString(R.string.so_editor_field_sections_measured),
                String.valueOf(a.entropies.size()));
        out.add(summary);
        int idx = 1;
        for (ElfStructureData.SecurityCheck c : a.checks) {
            ElfStructureData.Entry e = new ElfStructureData.Entry();
            e.category = cat;
            e.index = idx++;
            e.name = c.name;
            e.subtitle = c.status + " · " + c.detail;
            e.detail(activity.getString(R.string.so_editor_field_status), c.status);
            e.detail(activity.getString(R.string.so_editor_field_detail), c.detail);
            out.add(e);
        }
        for (ElfStructureData.EntropyRow r : a.entropies) {
            ElfStructureData.Entry e = new ElfStructureData.Entry();
            e.category = cat;
            e.index = idx++;
            e.name = r.name;
            e.subtitle = activity.getString(R.string.so_editor_entropy_subtitle, r.entropy, r.size,
                    r.flags == null ? "" : r.flags);
            e.detail(activity.getString(R.string.so_editor_field_entropy),
                    String.format(Locale.US, "%.4f", r.entropy));
            e.detail(activity.getString(R.string.so_editor_field_size), r.size + " B");
            e.detail(activity.getString(R.string.so_editor_field_flags), r.flags == null ? "" : r.flags);
            out.add(e);
        }
        return out;
    }

    static List<ElfStructureData.Entry> buildFlutterEntries(SOEditorActivity activity, ElfStructureData.SnapshotInfo s) {
        List<ElfStructureData.Entry> out = new ArrayList<>();
        int cat = 100 + ElfStructureData.EXTRA_FLUTTER;
        ElfStructureData.Entry summary = new ElfStructureData.Entry();
        summary.category = cat;
        summary.index = 0;
        summary.name = s.detected ? s.kind : activity.getString(R.string.so_editor_not_detected);
        summary.subtitle = s.sdkVersion.isEmpty()
                ? activity.getString(R.string.so_editor_extra_flutter) : s.sdkVersion;
        summary.detail(activity.getString(R.string.so_editor_field_detected),
                activity.getString(s.detected ? R.string.so_editor_yes : R.string.so_editor_no));
        summary.detail(activity.getString(R.string.so_editor_field_kind), s.kind);
        summary.detail(activity.getString(R.string.so_editor_field_sdk_version),
                s.sdkVersion.isEmpty() ? "-" : s.sdkVersion);
        summary.detail(activity.getString(R.string.so_editor_field_evidence_count),
                String.valueOf(s.evidence.size()));
        out.add(summary);
        int idx = 1;
        for (String ev : s.evidence) {
            ElfStructureData.Entry e = new ElfStructureData.Entry();
            e.category = cat;
            e.index = idx++;
            e.name = activity.getString(R.string.so_editor_field_evidence);
            e.subtitle = ev;
            e.detail(activity.getString(R.string.so_editor_field_evidence), ev);
            out.add(e);
        }
        if (s.evidence.isEmpty()) {
            ElfStructureData.Entry e = new ElfStructureData.Entry();
            e.category = cat;
            e.index = idx;
            e.name = activity.getString(R.string.so_editor_extra_no_evidence);
            e.subtitle = "";
            out.add(e);
        }
        return out;
    }
}
