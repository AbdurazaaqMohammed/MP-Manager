package io.github.abdurazaaqmohammed.ui.editor.symbols

import android.content.Context
import androidx.preference.PreferenceManager
import com.zerostudio.idea.widget.editor.symbolinput.v2.data.LegacySymbolDataMigration
import com.zerostudio.idea.widget.editor.symbolinput.v2.data.SharedPreferencesSymbolGroupRepository
import com.zerostudio.idea.widget.editor.symbolinput.v2.data.SymbolDrawerDefaults
import com.zerostudio.idea.widget.editor.symbolinput.v2.model.SymbolGroup
import com.zerostudio.idea.widget.editor.symbolinput.v2.settings.GroupIndicatorStyle
import com.zerostudio.idea.widget.editor.symbolinput.v2.settings.SharedPreferencesSymbolDrawerSettingsRepository
import com.zerostudio.idea.widget.editor.symbolinput.v2.settings.SymbolDrawerSettings

import org.json.JSONArray
import org.json.JSONObject

/** Run before inflating the V2 view so defaults cannot preempt older app data. */
object SymbolDrawerMigration {
    @JvmStatic
    fun migrate(context: Context) {
        migrateLegacyBottomBar(context)
        val groupRepo = SharedPreferencesSymbolGroupRepository(context)
        LegacySymbolDataMigration.importIfV2Empty(context, groupRepo)

        val currentGroups = groupRepo.loadGroups()
        if (currentGroups.isEmpty()) {
            groupRepo.saveGroups(SymbolDrawerDefaults.createDefaultGroups(context))
        } else {
            val updatedGroups = ensureDefaultGroups(
                currentGroups = currentGroups,
                createCustomGroup = { SymbolDrawerDefaults.createCustomGroup(context) },
                createSymbolsGroup = { SymbolDrawerDefaults.createSymbolsGroup(context) }
            )
            if (updatedGroups !== currentGroups) {
                groupRepo.saveGroups(updatedGroups)
            }
        }
        val repository = SharedPreferencesSymbolDrawerSettingsRepository(context)
        if (repository.hasStoredSettings()) return
        val old = context.getSharedPreferences("advanced_symbol_prefs", Context.MODE_PRIVATE)
        if (old.all.keys.none { it.startsWith("symbol_") && it != "symbol_json_data" }) return
        val indicator = when (old.getInt("symbol_indicator_style", 0)) {
            1 -> GroupIndicatorStyle.DOTS
            2 -> GroupIndicatorStyle.TEXT_TABS
            3 -> GroupIndicatorStyle.UNDERLINE
            4 -> GroupIndicatorStyle.SQUARE_TICKS
            else -> GroupIndicatorStyle.TEXT_TABS
        }
        repository.save(SymbolDrawerSettings(
            columns = old.getInt("symbol_per_row", 10).coerceIn(1, 20),
            collapsedRows = old.getInt("symbol_collapsed_rows", 2).coerceIn(1, 10),
            symbolLabelTextSizeSp = old.getInt("symbol_text_size_sp", 18).coerceIn(8, 32),
            rememberExpandedState = old.getBoolean("symbol_remember_expanded", false),
            indicatorStyle = indicator,
            indicatorHeightDp = if (old.getInt("symbol_indicator_style", 0) == 2) 0 else 26,
            showFullSymbolLabels = old.getInt("symbol_max_label_chars", 0) == 0
        ))
        if (old.getBoolean("symbol_remember_expanded", false)) {
            context.getSharedPreferences("symbol_drawer_v2_settings", Context.MODE_PRIVATE).edit()
                .putBoolean("remembered_expanded_state", old.getBoolean("symbol_last_expanded", false)).apply()
        }
    }

    // --- Legacy bottom-bar migration -------------------------------------
    // Ported from the deleted v1 module's BottomBarMigration (zero-symbol-
    // input-view): convert the pre-symbol-drawer `pref_bottom_bar_buttons`
    // config into the compact V1 JSON stored under `advanced_symbol_prefs`,
    // ahead of any existing legacy groups. LegacySymbolDataMigration below
    // then imports that JSON into V2, so storage formats are unchanged.
    // Action ids 100/101/102 are persisted data and must not change.

    private const val LEGACY_BOTTOM_BAR_KEY = "pref_bottom_bar_buttons"
    private const val BOTTOM_BAR_FLAG_KEY = "bottom_bar_migrated_to_symbol_input"
    private const val LEGACY_PREFS = "advanced_symbol_prefs"
    private const val LEGACY_DATA_KEY = "symbol_json_data"
    private const val LEGACY_GROUP_NAME = "Custom"

    private data class LegacyItem(val action: Int, val text: String? = null,
                                  val second: String? = null, val options: String? = null)

    private fun migrateLegacyBottomBar(context: Context) {
        val defaultPrefs = PreferenceManager.getDefaultSharedPreferences(context)
        if (defaultPrefs.getBoolean(BOTTOM_BAR_FLAG_KEY, false)) return

        val raw = defaultPrefs.getString(LEGACY_BOTTOM_BAR_KEY, null)
        if (raw.isNullOrEmpty() || raw == "[]") {
            defaultPrefs.edit().putBoolean(BOTTOM_BAR_FLAG_KEY, true).apply()
            return
        }

        val items = buildLegacyBottomBarItems(raw)
        defaultPrefs.edit().putBoolean(BOTTOM_BAR_FLAG_KEY, true).apply()
        if (items.length() == 0) return

        val legacyPrefs = context.getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE)
        val merged = JSONArray()
        merged.put(JSONObject().put("n", LEGACY_GROUP_NAME).put("d", items))
        val names = mutableSetOf(LEGACY_GROUP_NAME)
        val existingRaw = legacyPrefs.getString(LEGACY_DATA_KEY, null)
        if (!existingRaw.isNullOrEmpty()) {
            try {
                val existing = JSONArray(existingRaw)
                for (i in 0 until existing.length()) {
                    val group = existing.optJSONObject(i) ?: continue
                    val name = group.optString("n")
                    if (name.isNotEmpty() && names.add(name)) merged.put(group)
                }
            } catch (e: Exception) {
                // Keep only the migrated group; the old value stays readable
                // by the V2 importer only when it parses, which it did not.
            }
        }
        legacyPrefs.edit().putString(LEGACY_DATA_KEY, merged.toString()).apply()
    }

    private fun buildLegacyBottomBarItems(raw: String): JSONArray {
        val array: JSONArray = try {
            JSONArray(raw)
        } catch (e: Exception) {
            // Compat with "Search,Copy,Cut,Paste" comma formats.
            val rebuilt = JSONArray()
            raw.split(",").forEach { name ->
                rebuilt.put(JSONObject().put("action", name.trim()).put("label", name.trim()))
            }
            rebuilt
        }

        val items = JSONArray()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val action = obj.optString("action")
            if (action.isEmpty() || action == "None") continue
            val label = obj.optString("label").ifEmpty { action }
            val short = legacyItem(action, obj.optString("data1"), obj.optString("data2")) ?: continue

            val item = JSONObject()
            item.put("a", short.action)
            item.put("b", label)
            short.text?.let { item.put("c", it) }
            val longActionRaw = obj.optString("longAction")
            if (longActionRaw.isNotEmpty() && longActionRaw != "None") {
                legacyItem(longActionRaw, obj.optString("longData1"), obj.optString("longData2"))?.let { long ->
                    item.put("d", long.action)
                    long.text?.let { item.put("e", it) }
                    long.second?.let { item.put("g", it) }
                    long.options?.let { item.put("i", it) }
                }
            }
            short.second?.let { item.put("f", it) }
            short.options?.let { item.put("h", it) }
            items.put(item)
        }
        return items
    }

    private fun legacyItem(action: String, data1: String?, data2: String?): LegacyItem? {
        return when (action) {
            "Search" -> LegacyItem(100)
            "Insert text" -> LegacyItem(0, text = data1 ?: "")
            // Old buttons were regex + match case; keep that behavior.
            "Regex find and replace" -> LegacyItem(101, text = data1 ?: "", second = data2, options = "rc")
            "Copy selection" -> LegacyItem(28)
            "Cut selection" -> LegacyItem(29)
            "Paste selection" -> LegacyItem(30)
            "Copy line" -> LegacyItem(33)
            "Cut line" -> LegacyItem(34)
            "Delete line" -> LegacyItem(3)
            "Empty line" -> LegacyItem(4)
            "Replace line" -> LegacyItem(102)
            else -> null
        }
    }

    internal fun ensureDefaultGroups(
        currentGroups: List<SymbolGroup>,
        createCustomGroup: () -> SymbolGroup = { SymbolDrawerDefaults.createCustomGroup() },
        createSymbolsGroup: () -> SymbolGroup = { SymbolDrawerDefaults.createSymbolsGroup() }
    ): List<SymbolGroup> {
        if (currentGroups.isEmpty()) return currentGroups

        val hasCustomByIdOrDefault = currentGroups.any {
            it.id.equals("custom", ignoreCase = true) || it.title.equals("Custom", ignoreCase = true)
        }
        val hasSymbolsByIdOrDefault = currentGroups.any {
            it.id.equals("symbols", ignoreCase = true) || it.title.equals("Symbols", ignoreCase = true)
        }

        val missing = mutableListOf<SymbolGroup>()
        if (!hasCustomByIdOrDefault) {
            val customGroup = createCustomGroup()
            if (currentGroups.none { it.title.equals(customGroup.title, ignoreCase = true) }) {
                missing.add(customGroup)
            }
        }
        if (!hasSymbolsByIdOrDefault) {
            val symbolsGroup = createSymbolsGroup()
            if (currentGroups.none { it.title.equals(symbolsGroup.title, ignoreCase = true) }) {
                missing.add(symbolsGroup)
            }
        }

        if (missing.isEmpty()) return currentGroups

        val usedSymbolIds = currentGroups.asSequence()
            .flatMap { it.symbols.asSequence() }
            .mapTo(mutableSetOf()) { it.id }
        val reservedIds = (usedSymbolIds + missing.asSequence().flatMap { it.symbols.asSequence() }.map { it.id }).toMutableSet()
        var candidate = 1L

        val sanitizedMissing = missing.map { group ->
            val sanitizedSymbols = group.symbols.map { symbol ->
                if (symbol.id != 0L && usedSymbolIds.add(symbol.id)) {
                    symbol
                } else {
                    while (candidate == 0L || candidate in reservedIds || candidate in usedSymbolIds) {
                        candidate++
                    }
                    val assigned = candidate++
                    usedSymbolIds += assigned
                    symbol.copy(id = assigned)
                }
            }
            group.copy(symbols = sanitizedSymbols)
        }
        return sanitizedMissing + currentGroups
    }
}
