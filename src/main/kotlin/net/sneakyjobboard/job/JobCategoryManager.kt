package net.sneakyjobboard.job

import net.sneakyjobboard.JobBoardSettings
import net.sneakyjobboard.JobCategorySpec
import net.sneakyjobboard.ToastIcon
import net.sneakyjobboard.util.ConfiguredCustomModelData
import net.sneakyjobboard.util.ItemModelDefinition
import net.sneakyjobboard.util.ItemModelUtility
import org.bukkit.Material

/**
 * Provides the job categories from [JobBoardSettings.JOB_CATEGORIES]. SneakyMobile reads them by reflection through
 * [getJobCategories] and the [JobCategory] getters.
 */
class JobCategoryManager(specs: List<JobCategorySpec> = JobBoardSettings.JOB_CATEGORIES) {

    private val jobCategories: LinkedHashMap<String, JobCategory> = LinkedHashMap<String, JobCategory>().apply {
        for (spec in specs) put(spec.id, JobCategory.from(spec))
    }

    /**
     * Gets all job categories in their declared order.
     * @return Category ids to categories (a [LinkedHashMap], so iteration keeps the declared order)
     */
    fun getJobCategories(): Map<String, JobCategory> {
        return jobCategories
    }
}

/**
 * Represents a job category.
 *
 * @property name Display name of the category
 * @property description Brief description of the category
 * @property iconMaterial Material used for category icons
 * @property iconModel Item model and custom model data for the icon
 * @property discordEmbedIcon Icon used in Discord embeds
 * @property durationOverrideMillis When non-null, jobs in this category always list for this many milliseconds
 */
data class JobCategory(
    val name: String,
    val description: String,
    val iconMaterial: Material,
    val iconModel: ItemModelDefinition,
    val discordEmbedIcon: String,
    val durationOverrideMillis: Long? = null
) {
    /**
     * The category's toast icon. A category configured with only a legacy integer resolves it through the bundled
     * legacy mapping so its toast still shows an icon.
     */
    val toastIcon: ToastIcon
        get() = ToastIcon(iconMaterial, ItemModelUtility.migrateLegacyInteger(iconModel, iconMaterial).itemModel)

    companion object {
        fun from(spec: JobCategorySpec) = JobCategory(
            spec.name,
            spec.description,
            spec.iconMaterial,
            ItemModelDefinition(
                spec.iconItemModel?.let { ItemModelUtility.parseItemModel(it, "job category ${spec.id}") },
                spec.iconCustomModelData.map { ConfiguredCustomModelData.String(it) }
            ),
            spec.discordEmbedIcon,
            spec.durationOverrideMillis
        )
    }
}
