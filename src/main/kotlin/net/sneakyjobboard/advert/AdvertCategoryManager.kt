package net.sneakyjobboard.advert

import net.sneakyjobboard.SneakyJobBoard
import net.sneakyjobboard.util.ItemModelDefinition
import net.sneakyjobboard.util.ItemModelUtility
import org.bukkit.Material
import org.bukkit.configuration.file.YamlConfiguration

/**
 * Manages advert categories and their configurations, loading them from a configuration file.
 */
class AdvertCategoryManager {
    private val advertCategories = mutableMapOf<String, AdvertCategory>()

    /** Initializes the manager by loading advert categories from the configuration file. */
    init {
        parseConfig()
    }

    /**
     * Loads advert categories from the configuration file.
     * Throws an IllegalStateException if the configuration file is not found.
     */
    private fun parseConfig() {
        try {
            val configFile = SneakyJobBoard.getConfigFile()
            if (!configFile.exists()) {
                throw IllegalStateException("config.yml not found")
            }

            val config = YamlConfiguration.loadConfiguration(configFile)
            val advertCategoriesSection = config.getConfigurationSection("advert-categories") ?: return

            advertCategories.clear()

            for (key in advertCategoriesSection.getKeys(false)) {
                val name = advertCategoriesSection.getString("$key.name") ?: key
                val description = advertCategoriesSection.getString("$key.description") ?: key
                val iconMaterialString = advertCategoriesSection.getString("$key.icon-material") ?: ""

                val iconMaterial = Material.matchMaterial(iconMaterialString) ?: Material.MUSIC_DISC_CAT
                // icon-item-model is the supported key; a legacy integer icon-custom-model-data is converted to the
                // item model that replaced it for this carrier material instead of being applied as an integer.
                val iconModel = ItemModelUtility.migrateLegacyInteger(
                    ItemModelUtility.readConfiguredModel(advertCategoriesSection, key), iconMaterial
                )

                advertCategories[key] = AdvertCategory(
                    id = key,
                    name,
                    description,
                    iconMaterial,
                    iconModel
                )
            }
        } catch (e: IllegalStateException) {
            SneakyJobBoard.log("Error: ${e.message}")
        } catch (e: Exception) {
            SneakyJobBoard.log(
                "An unexpected error occurred while loading advert categories: ${e.message}"
            )
        }
    }

    /**
     * Retrieves a read-only map of advert categories.
     * @return A map where the key is the advert category ID and the value is the AdvertCategory object.
     */
    fun getAdvertCategories(): Map<String, AdvertCategory> {
        return advertCategories
    }

    /**
     * The category with this id. Stored adverts carry the category's display name, so a name matches too (case
     * ignored); without that, a categorised advert came back uncategorised after a relog.
     */
    fun getCategory(id: String): AdvertCategory? =
        advertCategories[id] ?: advertCategories.values.find { it.name.equals(id, ignoreCase = true) }
}

/**
 * Represents an advert category with associated properties for display and functionality.
 * @property name The display name of the advert category.
 * @property description A brief description of the advert category.
 * @property iconMaterial The material used for the icon representation.
 * @property iconModel Item model (and optional custom-model-data floats/strings) for the icon.
 */
data class AdvertCategory(
    val id: String,
    val name: String,
    val description: String,
    val iconMaterial: Material,
    val iconModel: ItemModelDefinition
) 