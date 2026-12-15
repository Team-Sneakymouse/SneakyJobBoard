package net.sneakyjobboard

import net.sneakyjobboard.advert.AdvertIconSelector
import net.sneakyjobboard.job.JobCategory
import net.sneakyjobboard.util.ConfiguredCustomModelData
import net.sneakyjobboard.util.ItemModelDefinition
import net.sneakyjobboard.util.ItemModelUtility
import net.sneakyjobboard.util.LegacyItemModels
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class LegacyItemModelsTest {
    private fun key(id: String) = NamespacedKey.fromString(id)!!

    @Test fun `bundled mapping resolves carrier and integer like the pack`() {
        val legacy = LegacyItemModels.bundled
        assertEquals(key("lom:icons/grayscale/1111"), legacy.resolve(Material.JIGSAW, 1))
        assertEquals(key("lom:icons/grayscale/aerialdodge"), legacy.resolve("minecraft:jigsaw", 2.9f))
        assertEquals(key("lom:icons/jobboard/bluefist"), legacy.resolve(Material.RED_STAINED_GLASS_PANE, 2001))
        assertEquals(key("lom:icons/jobboard/yellowswords"), legacy.resolve(Material.RED_STAINED_GLASS_PANE, 2024))
        // Open-ended final route: every integer at or above the last threshold keeps rendering that model.
        assertEquals(key("lom:tools/manastone5"), legacy.resolve(Material.AMETHYST_CLUSTER, 500))
        assertNull(legacy.resolve(Material.JIGSAW, 0))
        assertNull(legacy.resolve(Material.JIGSAW, -3))
        assertNull(legacy.resolve(Material.STONE, 1))
    }

    @Test fun `bundled mapping is the live advert-icons list for the live carrier`() {
        val configured = JobBoardSettings.ADVERT_ICONS.getValue(Material.RED_STAINED_GLASS_PANE).map(::key)
        assertEquals(24, configured.size)
        assertEquals(configured, LegacyItemModels.bundled.resolveRange(Material.RED_STAINED_GLASS_PANE, 2001, 2024))
    }

    @Test fun `hard-coded advert settings carry item models, never integers`() {
        for (category in JobBoardSettings.ADVERT_CATEGORIES) assertTrue(category.iconItemModel!!.contains(":"))
        for (entries in JobBoardSettings.ADVERT_ICONS.values) entries.forEach { assertTrue(it.contains(":"), it) }
    }

    @Test fun `legacy integer category definition is swapped for its item model`() {
        val legacy = ItemModelDefinition(null, listOf(ConfiguredCustomModelData.Number(1f), ConfiguredCustomModelData.String("keep")))
        val migrated = ItemModelUtility.migrateLegacyInteger(legacy, Material.JIGSAW)
        assertEquals(key("lom:icons/grayscale/1111"), migrated.itemModel)
        assertEquals(listOf<ConfiguredCustomModelData>(ConfiguredCustomModelData.String("keep")), migrated.customModelData)
    }

    @Test fun `category definitions that already name a model or have no mapping are untouched`() {
        val named = ItemModelDefinition(key("lom:x"), listOf(ConfiguredCustomModelData.Number(1f)))
        assertSame(named, ItemModelUtility.migrateLegacyInteger(named, Material.JIGSAW))
        val unmapped = ItemModelDefinition(null, listOf(ConfiguredCustomModelData.Number(1f)))
        assertSame(unmapped, ItemModelUtility.migrateLegacyInteger(unmapped, Material.STONE))
        val empty = ItemModelDefinition(null, emptyList())
        assertSame(empty, ItemModelUtility.migrateLegacyInteger(empty, Material.JIGSAW))
    }

    @Test fun `category toast icon uses the item model and resolves a legacy integer`() {
        fun category(model: ItemModelDefinition) = JobCategory("n", "d", Material.JIGSAW, model, "")
        assertEquals(ToastIcon(Material.JIGSAW, key("lom:x")), category(ItemModelDefinition(key("lom:x"), emptyList())).toastIcon)
        assertEquals(ToastIcon(Material.JIGSAW, key("lom:icons/grayscale/1111")), category(ItemModelDefinition(null, listOf(ConfiguredCustomModelData.Number(1f)))).toastIcon)
        assertEquals(ToastIcon(Material.JIGSAW, null), category(ItemModelDefinition(null, emptyList())).toastIcon)
    }

    @Test fun `advert-icons reads item-model lists and still converts legacy integer ranges`() {
        val table = linkedMapOf(
            Material.RED_STAINED_GLASS_PANE to listOf("lom:icons/jobboard/bluefist", "2002-2003"),
            Material.JIGSAW to listOf("1", "lom:icons/grayscale/airtime"),
        )
        val icons = AdvertIconSelector.readIcons(table)
        assertEquals(
            listOf(
                AdvertIconSelector.IconData(Material.RED_STAINED_GLASS_PANE, key("lom:icons/jobboard/bluefist")),
                AdvertIconSelector.IconData(Material.RED_STAINED_GLASS_PANE, key("lom:icons/jobboard/blueharp")),
                AdvertIconSelector.IconData(Material.RED_STAINED_GLASS_PANE, key("lom:icons/jobboard/bluemagic")),
                AdvertIconSelector.IconData(Material.JIGSAW, key("lom:icons/grayscale/1111")),
                AdvertIconSelector.IconData(Material.JIGSAW, key("lom:icons/grayscale/airtime"))
            ),
            icons
        )
    }
}
