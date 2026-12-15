package net.sneakyjobboard

import net.sneakyjobboard.job.Job
import net.sneakyjobboard.job.JobCategoryManager
import net.sneakyjobboard.util.ConfiguredCustomModelData
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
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

    /** SneakyMobile's Yellow Pages app (integration/YellowPages.java) drives the adverts the same way. */
    @Test fun `reflection entry points the Yellow Pages app calls still exist`() {
        val companion = SneakyJobBoard::class.java.getField("Companion").type
        assertTrue(methods(companion).containsAll(setOf("getAdvertManager" to 0, "getAdvertCategoryManager" to 0)))
        assertTrue(methods(net.sneakyjobboard.advert.AdvertCategoryManager::class.java).contains("getAdvertCategories" to 0))
        assertTrue(methods(net.sneakyjobboard.advert.AdvertCategory::class.java).containsAll(setOf(
            "getId" to 0, "getName" to 0, "getDescription" to 0, "getIconModel" to 0)))
        assertTrue(methods(net.sneakyjobboard.util.ItemModelDefinition::class.java).contains("getItemModel" to 0))
        val manager = methods(net.sneakyjobboard.advert.AdvertManager::class.java)
        assertTrue(manager.containsAll(setOf("getAdverts" to 0, "getAdvertsForPlayer" to 1, "getIcons" to 0,
            "getActiveInvitationsForPlayer" to 1, "post" to 5, "edit" to 4, "setIcon" to 3, "setCategory" to 3,
            "setEnabled" to 3, "delete" to 2, "invite" to 2, "accept" to 2)))
        // matched by name and argument count only: no overloads with the same count
        for (name in listOf("post", "edit", "setIcon", "setCategory", "setEnabled", "delete", "invite", "accept"))
            assertEquals(1, net.sneakyjobboard.advert.AdvertManager::class.java.methods.count { it.name == name }, name)
        for ((name, types) in mapOf(
            "post" to listOf(Player::class.java, String::class.java, Int::class.javaPrimitiveType, String::class.java, String::class.java),
            "setEnabled" to listOf(Player::class.java, String::class.java, Boolean::class.javaPrimitiveType),
            "setIcon" to listOf(Player::class.java, String::class.java, Int::class.javaPrimitiveType)))
            assertEquals(types, net.sneakyjobboard.advert.AdvertManager::class.java.methods.single { it.name == name }.parameterTypes.toList(), name)
        assertTrue(methods(net.sneakyjobboard.advert.Advert::class.java).containsAll(setOf(
            "getUuid" to 0, "getName" to 0, "getDescription" to 0, "getCategory" to 0, "getPosterString" to 0,
            "getIconModelId" to 0, "getEnabled" to 0, "isOwnedBy" to 1)))
        assertTrue(methods(net.sneakyjobboard.advert.AdvertIconSelector.IconData::class.java).contains("getItemModel" to 0))
        assertTrue(methods(net.sneakyjobboard.advert.Invitation::class.java).containsAll(setOf(
            "getId" to 0, "getAdvert" to 0, "getInviterString" to 0, "getLocationName" to 0, "getLeftMillis" to 0)))
    }

    @Test fun `job categories keep the config order, stamps and overrides`(@TempDir data: Path) {
        Files.writeString(data.resolve("config.yml"), """
            job-categories:
                quest_request:
                    name: "Quest Request"
                    icon-material: "jigsaw"
                    icon-item-model: "lom:jobboard"
                    icon-custom-model-data: "quest"
                store:
                    icon-material: "jigsaw"
                    duration-override: 999999999999999999
                arcane_event:
                    icon-material: "jigsaw"
        """.trimIndent())
        val plugin = mock(SneakyJobBoard::class.java)
        `when`(plugin.dataFolder).thenReturn(data.toFile())
        `when`(plugin.logger).thenReturn(java.util.logging.Logger.getAnonymousLogger())
        val instance = SneakyJobBoard::class.java.getDeclaredField("instance").apply { isAccessible = true }
        val previous = instance.get(null); instance.set(null, plugin)
        try {
            val categories = JobCategoryManager().getJobCategories()
            assertTrue(categories is LinkedHashMap)
            assertEquals(listOf("quest_request", "store", "arcane_event"), categories.keys.toList())
            val quest = categories.getValue("quest_request")
            assertEquals("Quest Request", quest.name)
            assertEquals("lom:jobboard", quest.iconModel.itemModel.toString())
            assertEquals(ConfiguredCustomModelData.String("quest"), quest.iconModel.customModelData.first())
            assertEquals(listOf(null, 999999999999999999L, null), categories.values.map { it.durationOverrideMillis })
        } finally { instance.set(null, previous) }
    }
}
