package net.sneakyjobboard.advert

import net.sneakyjobboard.JobBoardSettings
import net.sneakyjobboard.SneakyJobBoard
import net.sneakyjobboard.util.ItemModelUtility
import net.sneakyjobboard.util.LegacyItemModels
import org.bukkit.Material
import org.bukkit.NamespacedKey

/**
 * The icons a player can give an advert ([JobBoardSettings.ADVERT_ICONS]), in order. The SneakyMobile Yellow Pages app
 * offers them by index (see [AdvertManager.getIcons]).
 */
object AdvertIcons {

    /** `5` or `2001-2024`: the integer forms `advert-icons` used before item models. */
    private val LEGACY_INTEGER_ENTRY = Regex("\\d{1,9}(-\\d{1,9})?")

    /** The hard-coded icon list, read once. */
    val all: List<IconData> by lazy { readIcons(JobBoardSettings.ADVERT_ICONS) }

    /**
     * Reads the advert icon table: each carrier material maps to item-model ids shown on it.
     * Legacy integer entries (`5`, `"2001-2024"`) are still accepted and converted to the item model that
     * replaced them on that carrier.
     */
    internal fun readIcons(
        table: Map<Material, List<String>>,
        legacy: LegacyItemModels = LegacyItemModels.bundled
    ): List<IconData> {
        val icons = mutableListOf<IconData>()
        for ((material, entries) in table) {
            val source = "advert icons ${material.name.lowercase()}"

            for (entry in entries) {
                val models = if (LEGACY_INTEGER_ENTRY.matches(entry)) {
                    val bounds = entry.split("-").map(String::toInt)
                    legacy.resolveRange(material, bounds.first(), bounds.last()).also {
                        if (it.isEmpty()) SneakyJobBoard.log("Legacy integer icon '$entry' at $source has no item model")
                    }
                } else {
                    listOfNotNull(ItemModelUtility.parseItemModel(entry, source))
                }
                models.mapTo(icons) { IconData(material, it) }
            }
        }
        return icons
    }
}

/** An icon option: the carrier material and the item model shown on it. */
data class IconData(val material: Material, val itemModel: NamespacedKey)
