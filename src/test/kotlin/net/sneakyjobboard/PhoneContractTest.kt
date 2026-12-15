package net.sneakyjobboard

import net.sneakyjobboard.job.Job
import net.sneakyjobboard.job.JobCategoryManager
import net.sneakyjobboard.util.ConfiguredCustomModelData
import org.bukkit.Material
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path

/**
 * SneakyMobile's Job Board app (integration/JobBoards.java) drives this plugin by reflection, matching methods by name
 * and argument count. These checks keep the names it calls in place.
 */
class PhoneContractTest {
    private fun methods(type: Class<*>) = type.methods.map { it.name to it.parameterCount }.toSet()

    @Test fun `reflection entry points SneakyMobile calls still exist`() {
        val companion = SneakyJobBoard::class.java.getField("Companion").type
        assertTrue(methods(companion).containsAll(setOf("getJobManager" to 0, "getJobCategoryManager" to 0, "getDatabaseManager" to 0)))
        assertTrue(methods(JobCategoryManager::class.java).contains("getJobCategories" to 0))
        assertTrue(methods(net.sneakyjobboard.job.JobCategory::class.java).containsAll(setOf(
            "getName" to 0, "getDescription" to 0, "getIconMaterial" to 0, "getIconModel" to 0, "getDurationOverrideMillis" to 0)))
        assertTrue(methods(net.sneakyjobboard.job.JobManager::class.java).containsAll(setOf("getJobs" to 0, "list" to 2, "dispatch" to 2)))
        assertTrue(methods(DatabaseManager::class.java).contains("listJob" to 1))
        assertTrue(methods(Job::class.java).containsAll(setOf(
            "setName" to 1, "setDescription" to 1, "setStartTime" to 1, "getUuid" to 0, "getName" to 0, "getDescription" to 0,
            "getCategory" to 0, "getPosterName" to 0, "getPlayer" to 0, "getIconItem" to 0, "getLocation" to 0,
            "getStartTime" to 0, "getDurationMillis" to 0, "isOwnedBy" to 1, "unlist" to 2)))
        assertTrue(Job::class.java.constructors.any { it.parameterCount == 7 && it.parameterTypes[1] == Player::class.java })
        val utility = Class.forName("net.sneakyjobboard.util.ItemModelUtility")
        assertNotNull(utility.getField("INSTANCE").get(null))
        assertTrue(utility.methods.any { it.name == "applyModel" && it.parameterCount == 3 &&
            it.parameterTypes[1] == net.sneakyjobboard.util.ItemModelDefinition::class.java })
    }

    @Test fun `job categories keep the live order, stamps and overrides`() {
        val categories = JobCategoryManager().getJobCategories()
        assertTrue(categories is LinkedHashMap)
        assertEquals(listOf("quest_request", "tavern", "fishing_spot", "store", "blacksmith", "rare_merchant", "holy_event",
            "demon_gathering", "combat", "birthday", "arcane_event", "dark_event", "earth_event", "fire_event", "light_event",
            "water_event", "mining"), categories.keys.toList())
        val quest = categories.getValue("quest_request")
        assertEquals("Quest Request", quest.name)
        assertEquals(Material.JIGSAW, quest.iconMaterial)
        assertEquals("lom:jobboard", quest.iconModel.itemModel.toString())
        assertEquals(ConfiguredCustomModelData.String("quest"), quest.iconModel.customModelData.first())
        assertEquals(999999999999999999L, categories.getValue("store").durationOverrideMillis)
        assertEquals(1, categories.values.count { it.durationOverrideMillis != null })
        assertTrue(categories.values.all { it.discordEmbedIcon.startsWith("https://") })
    }

    @Test fun `no config file is bundled or read`() {
        assertFalse(Files.exists(Path.of("src/resources/config.yml")))
        val sources = Files.walk(Path.of("src/main/kotlin")).use { paths ->
            paths.filter { it.toString().endsWith(".kt") }.map { Files.readString(it) }.toList()
        }
        for (forbidden in listOf("saveDefaultConfig", "getConfig()", ".config.", "dataFolder", "saveResource"))
            assertTrue(sources.none { it.contains(forbidden) }, forbidden)
    }
}
