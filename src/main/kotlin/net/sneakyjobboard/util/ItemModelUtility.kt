package net.sneakyjobboard.util

import me.clip.placeholderapi.PlaceholderAPI
import net.sneakyjobboard.SneakyJobBoard
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.inventory.meta.ItemMeta

data class ItemModelDefinition(
    val itemModel: NamespacedKey?,
    val customModelData: List<ConfiguredCustomModelData>
)

sealed interface ConfiguredCustomModelData {
    data class Number(val value: Float) : ConfiguredCustomModelData
    data class String(val value: kotlin.String) : ConfiguredCustomModelData
}

object ItemModelUtility {

    /** Applies an item model with one string custom-model-data value. */
    fun applyModel(meta: ItemMeta, itemModel: String, customModelData: String) {
        applyModel(
            meta,
            ItemModelDefinition(
                parseItemModel(itemModel, "internal item"),
                listOf(ConfiguredCustomModelData.String(customModelData))
            ),
            null
        )
    }

    /** Applies a previously parsed item model, resolving placeholders for the supplied player. */
    fun applyModel(meta: ItemMeta, definition: ItemModelDefinition, player: Player?) {
        definition.itemModel?.let(meta::setItemModel)

        val floats = mutableListOf<Float>()
        val strings = mutableListOf<String>()

        definition.customModelData.forEach { configuredValue ->
            when (configuredValue) {
                is ConfiguredCustomModelData.Number -> floats.add(configuredValue.value)
                is ConfiguredCustomModelData.String -> {
                    val containsPlaceholder = PLACEHOLDER_PATTERN.containsMatchIn(configuredValue.value)
                    val resolvedValue = if (SneakyJobBoard.isPapiActive()) {
                        PlaceholderAPI.setPlaceholders(player, configuredValue.value)
                    } else {
                        configuredValue.value
                    }

                    val resolvedNumber = if (containsPlaceholder) resolvedValue.toFloatOrNull() else null
                    if (resolvedNumber == null) {
                        strings.add(resolvedValue)
                    } else {
                        floats.add(resolvedNumber)
                    }
                }
            }
        }

        if (floats.isNotEmpty() || strings.isNotEmpty()) {
            val component = meta.customModelDataComponent
            component.setFloats(floats)
            component.setStrings(strings)
            meta.setCustomModelDataComponent(component)
        }
    }

    /**
     * For a definition that only carries a legacy integer (`icon-custom-model-data: 5`), swaps the integer for the item
     * model that replaced it on [carrier]. Definitions that already name an item model, or whose integer has no
     * mapping, are returned unchanged.
     */
    fun migrateLegacyInteger(
        definition: ItemModelDefinition,
        carrier: Material,
        legacy: LegacyItemModels = LegacyItemModels.bundled
    ): ItemModelDefinition {
        if (definition.itemModel != null) return definition
        val integer = definition.customModelData.filterIsInstance<ConfiguredCustomModelData.Number>().firstOrNull()
            ?: return definition
        val model = legacy.resolve(carrier, integer.value) ?: return definition
        return ItemModelDefinition(model, definition.customModelData.filter { it !== integer })
    }

    /** Parses a namespaced item-model id, logging (with [source]) and returning null when it is invalid. */
    fun parseItemModel(configuredItemModel: String, source: String): NamespacedKey? {
        val itemModel = runCatching { NamespacedKey.fromString(configuredItemModel) }.getOrNull()
        if (itemModel == null) {
            SneakyJobBoard.log("Invalid item model '$configuredItemModel' at $source")
        }
        return itemModel
    }

    private val PLACEHOLDER_PATTERN = Regex("%[^%]+%")
}
