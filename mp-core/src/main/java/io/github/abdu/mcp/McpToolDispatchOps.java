// McpToolRegistry dispatch mp_ tool names to tool implementations. Bodies move verbatim from McpToolRegistry.
package io.github.abdu.mcp;

import com.google.gson.JsonObject;

public final class McpToolDispatchOps {

    private McpToolDispatchOps() {}

    static JsonObject dispatch(McpToolRegistry host, String name, JsonObject args) throws McpJson.McpToolException {
        switch (name) {
            // ---------------- files ----------------
            case "mp_file_list_roots": return host.fileTools.listRoots(args);
            case "mp_file_list": return host.fileTools.list(args);
            case "mp_file_info": return host.fileTools.info(args);
            case "mp_file_read_text": return host.fileTools.readText(args);
            case "mp_file_read_bytes": return host.fileTools.readBytes(args);
            case "mp_file_write_text": return host.fileTools.writeText(args);
            case "mp_file_write_bytes": return host.fileTools.writeBytes(args);
            case "mp_file_upload": return host.fileTools.upload(args);
            case "mp_file_download": return host.fileTools.download(args);
            case "mp_file_search": return host.fileTools.search(args);
            case "mp_file_mkdir": return host.fileTools.mkdir(args);
            case "mp_file_touch": return host.fileTools.touch(args);
            case "mp_file_copy": return host.fileTools.copy(args);
            case "mp_file_move": return host.fileTools.move(args);
            case "mp_file_rename": return host.fileTools.rename(args);
            case "mp_file_delete": return host.fileTools.delete(args);
            case "mp_file_append_text": return host.fileTools.appendText(args);
            case "mp_file_append_bytes": return host.fileTools.appendBytes(args);
            case "mp_file_replace_text": return host.fileTools.replaceText(args);
            case "mp_file_patch_bytes": return host.fileTools.patchBytes(args);
            case "mp_file_truncate_bytes": return host.fileTools.truncateBytes(args);
            case "mp_file_get_access_policy": return host.fileTools.accessPolicy(args);
            // ---------------- zip ----------------
            case "mp_zip_list": return host.zipTools.list(args);
            case "mp_zip_read": return host.zipTools.read(args);
            case "mp_zip_read_bytes": return host.zipTools.readBytes(args);
            case "mp_zip_create": return host.zipTools.create(args);
            case "mp_zip_add_files": return host.zipTools.addFiles(args);
            case "mp_zip_add_entry": return host.zipTools.addEntry(args);
            case "mp_zip_delete_entries": return host.zipTools.deleteEntries(args);
            case "mp_zip_rename_entry": return host.zipTools.renameEntry(args);
            case "mp_zip_extract": return host.zipTools.extract(args);
            case "mp_zip_check": return host.zipTools.check(args);
            // ---------------- apk ----------------
            case "mp_apk_list_installed": return host.apkTools.listInstalled(args);
            case "mp_apk_install": return host.apkTools.install(args);
            case "mp_apk_open": return host.apkTools.open(args);
            case "mp_apk_sessions": return host.apkTools.sessions(args);
            case "mp_apk_close": return host.apkTools.closeSession(args);
            case "mp_apk_info": return host.apkTools.info(args);
            case "mp_apk_manifest": return host.apkTools.manifest(args);
            case "mp_apk_list_entries": return host.apkTools.listEntries(args);
            case "mp_apk_read_entry": return host.apkTools.readEntry(args);
            case "mp_apk_write_entry": return host.apkTools.writeEntry(args);
            case "mp_apk_delete_entry": return host.apkTools.deleteEntry(args);
            case "mp_apk_add_files": return host.apkTools.addFilesToApk(args);
            case "mp_apk_list_strings": return host.apkTools.listStrings(args);
            case "mp_apk_set_string": return host.apkTools.setString(args);
            case "mp_apk_list_classes": return host.apkTools.listClasses(args);
            case "mp_apk_decompile_class": return host.apkTools.decompileClass(args);
            case "mp_apk_build": return host.apkTools.build(args);
            case "mp_apk_sign": return host.apkTools.sign(args);
            case "mp_apk_jiagu_dump": return host.apkTools.jiaguDump(args);
            case "mp_apk_jiagu_unpack": return host.apkTools.jiaguUnpack(args);
            case "mp_apk_copy_entry": return host.apkTools.copyEntry(args);
            case "mp_apk_search_entries": return host.apkTools.searchEntries(args);
            case "mp_apk_read_signature": return host.apkTools.readSignature(args);
            case "mp_apk_list_available_apks": return host.apkTools.listAvailableApks(args);
            case "mp_apk_dex_outline": return host.apkTools.dexOutline(args);
            case "mp_apk_dex_xref": return host.apkTools.dexXref(args);
            case "mp_apk_extract_endpoints": return host.endpointTools.extractEndpoints(args);
            // ---------------- native libs ----------------
            case "mp_apk_native_inspect": return host.nativeTools.inspect(args);
            case "mp_apk_native_list_items": return host.nativeTools.listItems(args);
            case "mp_apk_native_disassemble": return host.nativeTools.disassemble(args);
            case "mp_apk_native_map_address": return host.nativeTools.mapAddress(args);
            case "mp_apk_native_xref": return host.nativeTools.xref(args);
            case "mp_apk_native_control_flow": return host.nativeTools.controlFlow(args);
            case "mp_apk_native_patch_string": return host.nativeTools.patchString(args);
            case "mp_apk_native_patch_bytes": return host.nativeTools.patchBytes(args);
            case "mp_apk_native_list_functions": return host.nativeTools.listFunctions(args);
            case "mp_apk_native_search_dart": return host.nativeTools.searchDart(args);
            case "mp_apk_native_decompile": return host.nativeTools.decompile(args);
            case "mp_apk_native_read_dart_object": return host.nativeTools.readDartObject(args);
            case "mp_apk_native_read_dart_string": return host.nativeTools.readDartString(args);
            default:
                return null;
        }
    }
}
