package net.sneakyjobboard.advert

import net.sneakyjobboard.AdvertCategorySpec
import net.sneakyjobboard.JobBoardSettings
import net.sneakyjobboard.util.ItemModelDefinition
import net.sneakyjobboard.util.ItemModelUtility
import org.bukkit.Material

/** Provides the advert categories from [JobBoardSettings.ADVERT_CATEGORIES], in their declared order. */
class AdvertCategoryManager(specs: List<AdvertCategorySpec> = JobBoardSettings.ADVERT_CATEGORIES) {
    private val advertCategories: LinkedHashMap<String, AdvertCategory> = LinkedHashMap<String, AdvertCategory>().apply {
        for (spec in specs) {
            put(spec.id, AdvertCategory(
                spec.id,
                spec.name,
                spec.description,
                spec.iconMaterial,
                ItemModelDefinition(
                    spec.iconItemModel?.let { ItemModelUtility.parseItemModel(it, "advert category ${spec.id}") },
                    emptyList()
                )
            ))
        }
    }

    /**
     * Retrieves a read-only map of advert categories.
     * @return A map where the key is the advert category ID and the value is the AdvertCategory object.
     */
    fun getAdvertCategories(): Map<String, AdvertCategory> {
        return advertCategories
    }

    fun getCategory(id: String): AdvertCategory? = advertCategories[id]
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
