package net.sneakyjobboard

import net.sneakyjobboard.advert.Advert
import net.sneakyjobboard.advert.AdvertManager
import net.sneakyjobboard.advert.AdvertCategoryManager
import net.sneakyjobboard.job.*
import net.sneakyjobboard.jobboard.JobBoardManager
import org.bukkit.*
import org.bukkit.entity.Player
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.inventory.Inventory
import org.bukkit.scheduler.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.mockito.ArgumentMatchers.*
import org.mockito.Mockito.*
import java.lang.management.ManagementFactory
import java.util.UUID
import java.util.concurrent.CompletableFuture

@Suppress("UNCHECKED_CAST")
class DatabaseRegressionTest {
    private fun <T> equal(value: T): T = org.mockito.ArgumentMatchers.eq(value) ?: value
    private class Fixture(val plugin: SneakyJobBoard, val store: JobBoardRepository, val database: DatabaseManager,
        val player: Player, val tasks: MutableList<Runnable>, val jobs: JobManager, val adverts: AdvertManager) {
        fun drain() { val copy = tasks.toList(); tasks.clear(); copy.forEach { it.run() } }
    }
    private fun fixture(port: Int = 25565, test: (Fixture) -> Unit) {
        val plugin = mock(SneakyJobBoard::class.java)
        `when`(plugin.config).thenReturn(YamlConfiguration())
        `when`(plugin.namespace()).thenReturn("sneakyjobboard")
        `when`(plugin.logger).thenReturn(java.util.logging.Logger.getAnonymousLogger())
        val field = SneakyJobBoard::class.java.getDeclaredField("instance").apply { isAccessible = true }
        val previous = field.get(null); field.set(null, plugin)
        val player = mock(Player::class.java, RETURNS_DEEP_STUBS)
        val playerId = UUID.randomUUID()
        `when`(player.uniqueId).thenReturn(playerId); `when`(player.name).thenReturn("Poster")
        `when`(player.isOnline).thenReturn(true); `when`(player.location).thenReturn(Location(null, 1.0, 2.0, 3.0))
        `when`(player.playerProfile.textures.skin).thenReturn(null)
        val store = mock(JobBoardRepository::class.java)
        `when`(store.port).thenReturn(port)
        `when`(store.whenReady()).thenReturn(CompletableFuture.completedFuture(null))
        `when`(store.reconcile(anyLong())).thenReturn(CompletableFuture.completedFuture(emptyList()))
        `when`(store.history(anyString())).thenReturn(CompletableFuture.completedFuture(emptyList()))
        `when`(store.adverts(anyString())).thenReturn(CompletableFuture.completedFuture(emptyList()))
        `when`(store.update(anyString(), anyString(), anyMap<String, Any>())).thenReturn(CompletableFuture.completedFuture(1))
        `when`(store.insert(anyString(), anyString(), anyMap<String, Any>(), nullable(CompletableFuture::class.java) as CompletableFuture<String>?)).thenReturn(CompletableFuture.completedFuture(emptyList()))
        val category = mock(JobCategory::class.java)
        `when`(category.name).thenReturn("category"); `when`(category.description).thenReturn("description")
        `when`(category.discordEmbedIcon).thenReturn("https://example.com/icon.png")
        val categories = mock(JobCategoryManager::class.java)
        `when`(categories.getJobCategories()).thenReturn(mutableMapOf("category" to category))
        val boards = mock(JobBoardManager::class.java)
        `when`(boards.jobBoards).thenReturn(mutableListOf())
        val jobs = JobManager(); val adverts = AdvertManager()
        for ((name, value) in listOf("jobCategoryManager" to categories, "jobManager" to jobs, "jobBoardManager" to boards, "advertManager" to adverts, "advertCategoryManager" to mock(AdvertCategoryManager::class.java))) {
            SneakyJobBoard::class.java.getDeclaredField(name).apply { isAccessible = true }.set(plugin, value)
        }
        val tasks = mutableListOf<Runnable>(); val scheduler = mock(BukkitScheduler::class.java)
        `when`(scheduler.runTask(equal(plugin), any(Runnable::class.java))).thenAnswer { tasks.add(it.getArgument(1)); mock(BukkitTask::class.java) }
        try {
            mockStatic(Bukkit::class.java).use { bukkit ->
                bukkit.`when`<Int> { Bukkit.getPort() }.thenReturn(port)
                bukkit.`when`<BukkitScheduler> { Bukkit.getScheduler() }.thenReturn(scheduler)
                bukkit.`when`<Player> { Bukkit.getPlayer(playerId) }.thenReturn(player)
                bukkit.`when`<World> { Bukkit.getWorld("world") }.thenReturn(mock(World::class.java))
                bukkit.`when`<Collection<Player>> { Bukkit.getOnlinePlayers() }.thenReturn(emptyList())
                val manager = DatabaseManager(store)
                SneakyJobBoard::class.java.getDeclaredField("databaseManager").apply { isAccessible = true }.set(plugin, manager)
                tasks.clear()
                test(Fixture(plugin, store, manager, player, tasks, jobs, adverts))
            }
        } finally { field.set(null, previous) }
    }
    private fun persistent(id: String, start: Long, port: Int, category: String = "category", location: String = "Location{world=CraftWorld{name=world},x=1.0,y=2.0,z=3.0}") = mapOf<String, Any?>(
        "id" to id, "uuid" to "uuid-$id", "serverPort" to port, "persist" to true, "tracking" to false, "startTime" to start, "durationMillis" to 86400000L, "category" to category, "location" to location, "poster" to "Poster")

    @ParameterizedTest @ValueSource(ints = [25565, 25642])
    fun `persistent restore and owned invalid cleanup remain separate from boot ending`(port: Int) = fixture(port) { f ->
        val boot = ManagementFactory.getRuntimeMXBean().startTime
        val rows = listOf(persistent("old", boot - 1, port), persistent("current", boot, port), persistent("expired", 0, port),
            persistent("bad", boot - 1, port, "missing"), persistent("location", boot - 1, port, location = "invalid"),
            persistent("current-bad", boot, port, "missing"), persistent("current-location", boot, port, location = "invalid"))
        `when`(f.store.reconcile(anyLong())).thenReturn(CompletableFuture.completedFuture(rows))
        f.database.reconcileOpenJobs()
        assertTrue(f.jobs.jobs.isEmpty(), "All Bukkit job construction/restoration must wait for main thread")
        f.drain()
        assertEquals(setOf("old", "current"), f.jobs.jobs.values.map { it.recordID }.toSet())
        verify(f.store).update(equal(JobBoardRepository.JOBS), equal("expired"), argThat<Map<String, Any>> { it["endReason"] == "expired" } ?: emptyMap())
        for (id in listOf("bad", "location")) verify(f.store).update(equal(JobBoardRepository.JOBS), equal(id), argThat<Map<String, Any>> { it["endReason"] == "restart" } ?: emptyMap())
        verify(f.store, times(3)).update(anyString(), anyString(), anyMap<String, Any>())
    }

    @ParameterizedTest @ValueSource(ints = [25565, 25642])
    fun `foreign persistent rows do not restore expire or trigger invalid cleanup`(port: Int) = fixture(port) { f ->
        val foreign = if (port == 25565) 25642 else 25565
        val boot = ManagementFactory.getRuntimeMXBean().startTime
        val rows = listOf(persistent("old", boot - 1, foreign), persistent("current", boot, foreign), persistent("expired", 0, foreign), persistent("bad", 0, foreign, "missing"), persistent("location", 0, foreign, location = "invalid"))
        `when`(f.store.reconcile(anyLong())).thenReturn(CompletableFuture.completedFuture(rows))
        f.database.reconcileOpenJobs(); f.drain()
        assertTrue(f.jobs.jobs.isEmpty()); verify(f.store, never()).update(anyString(), anyString(), anyMap<String, Any>())
    }

    @Test fun `queued restoration never replaces an already listed UUID`() = fixture { f ->
        val boot = ManagementFactory.getRuntimeMXBean().startTime
        `when`(f.store.reconcile(anyLong())).thenReturn(CompletableFuture.completedFuture(listOf(persistent("current", boot, 25565))))
        f.database.reconcileOpenJobs()
        val active = mock(Job::class.java); `when`(active.uuid).thenReturn("uuid-current")
        f.jobs.jobs["uuid-current"] = active; f.drain()
        assertSame(active, f.jobs.jobs["uuid-current"])
    }

    @ParameterizedTest @ValueSource(ints = [25565, 25642])
    fun `history excludes foreign rows before deduplication and the nine unique limit`(port: Int) = fixture(port) { f ->
        fun row(name: String, owner: Number) = mapOf<String, Any?>("serverPort" to owner, "category" to "category", "name" to name, "description" to "description", "tracking" to true)
        val rows = listOf(mapOf<String, Any?>("serverPort" to 0), emptyMap(), row("shared", 1), row("fractional", port + 0.5)) +
            (1..12).map { row("foreign-$it", 1) } + listOf(row("shared", port), row("shared", port)) + (1..10).map { row("owned-$it", port) }
        `when`(f.store.history("Poster")).thenReturn(CompletableFuture.completedFuture(rows))
        val displayed = mutableListOf<Job>()
        val inventory = mock(Inventory::class.java)
        mockConstruction(JobHistoryInventoryHolder::class.java) { holder, context ->
            @Suppress("UNCHECKED_CAST") displayed.addAll(context.arguments()[0] as List<Job>)
            `when`(holder.inventory).thenReturn(inventory)
        }.use {
            f.database.getJobHistory(f.player, 123456L)
            assertTrue(displayed.isEmpty()); f.drain()
            assertEquals(listOf("shared") + (1..8).map { "owned-$it" }, displayed.map { it.name })
            assertTrue(displayed.all { it.durationMillis == 123456L && it.tracking && !it.persist && it.recordID.isEmpty() })
            verify(f.player).openInventory(inventory)
        }
    }

    @Test fun `history callbacks cannot reopen inventory after logout or shutdown`() = fixture { f ->
        f.database.getJobHistory(f.player, 1L)
        `when`(f.player.isOnline).thenReturn(false)
        f.drain(); verify(f.player, never()).openInventory(any(Inventory::class.java))
        `when`(f.player.isOnline).thenReturn(true)
        f.database.getJobHistory(f.player, 1L); f.database.close(); f.drain()
        verify(f.player, never()).openInventory(any(Inventory::class.java))
    }

    @ParameterizedTest @ValueSource(ints = [25565, 25642])
    fun `adverts retain ownership enabled icon and soft deletion features`(port: Int) = fixture(port) { f ->
        val uuid = f.player.uniqueId.toString()
        fun row(id: String, owner: Number, deleted: Boolean = false) = mapOf<String, Any?>("id" to id, "uuid" to id, "serverPort" to owner, "posteruuid" to uuid, "name" to id, "category" to "", "description" to "description", "posterDisplayString" to "poster", "iconMaterial" to "PAPER", "iconItemModel" to "lom:icons/stored", "iconCustomModelData" to java.math.BigDecimal("3.5"), "enabled" to true, "deleted" to deleted)
        val rows = listOf(mapOf<String, Any?>("serverPort" to 0), emptyMap(), row("foreign", 1), row("fractional", port + 0.5), row("deleted", port, true), row("owned", port))
        `when`(f.store.adverts(uuid)).thenReturn(CompletableFuture.completedFuture(rows))
        f.database.getAdvertHistory(uuid)
        assertNull(f.adverts.getAdvert("owned")); f.drain()
        val advert = requireNotNull(f.adverts.getAdvert("owned"))
        assertNull(f.adverts.getAdvert("foreign")); assertNull(f.adverts.getAdvert("deleted"))
        assertEquals(Material.PAPER, advert.iconMaterial); assertEquals(NamespacedKey("lom", "icons/stored"), advert.iconItemModel); assertTrue(advert.enabled)
        // A stored item model needs no migration write.
        verify(f.store, never()).update(anyString(), anyString(), anyMap<String, Any>())
        advert.deleted = true; advert.enabled = false; f.database.updateAdvert(advert)
        verify(f.store).update(equal(JobBoardRepository.ADVERTS), equal("owned"), argThat<Map<String, Any>> {
            it["deleted"] == true && it["enabled"] == false && it["posteruuid"] == uuid &&
                it["iconItemModel"] == "lom:icons/stored" && !it.containsKey("iconCustomModelData")
        } ?: emptyMap())
    }

    private fun legacyAdvertRow(id: String, uuid: String, port: Int, material: String, legacy: Any?, model: String? = null) = mapOf<String, Any?>(
        "id" to id, "uuid" to id, "serverPort" to port, "posteruuid" to uuid, "name" to id, "category" to "", "description" to id,
        "posterDisplayString" to "poster", "iconMaterial" to material, "iconCustomModelData" to legacy, "iconItemModel" to model, "enabled" to true, "deleted" to false)

    @Test fun `legacy integer advert icons are converted with the stored carrier and written back once`() = fixture { f ->
        val uuid = f.player.uniqueId.toString()
        `when`(f.store.hasAdvertItemModelColumn()).thenReturn(true)
        val rows = listOf(
            legacyAdvertRow("glass", uuid, 25565, "RED_STAINED_GLASS_PANE", java.math.BigDecimal("2002")),
            legacyAdvertRow("fraction", uuid, 25565, "JIGSAW", java.math.BigDecimal("1.5")),
            legacyAdvertRow("empty-model", uuid, 25565, "JIGSAW", 3, ""),
            legacyAdvertRow("none", uuid, 25565, "JIGSAW", 0),
            legacyAdvertRow("unmapped", uuid, 25565, "STONE", 99999),
            legacyAdvertRow("stored", uuid, 25565, "JIGSAW", 3, "lom:icons/stored"))
        `when`(f.store.adverts(uuid)).thenReturn(CompletableFuture.completedFuture(rows))
        f.database.getAdvertHistory(uuid); f.drain()
        fun model(id: String) = f.adverts.getAdvert(id)?.iconItemModel
        assertEquals(NamespacedKey("lom", "icons/jobboard/blueharp"), model("glass"))
        assertEquals(NamespacedKey("lom", "icons/grayscale/1111"), model("fraction"))
        assertEquals(NamespacedKey("lom", "icons/grayscale/agilecowpoke"), model("empty-model"))
        assertNull(model("none")); assertNull(model("unmapped"))
        assertEquals(NamespacedKey("lom", "icons/stored"), model("stored"))
        for ((id, converted) in listOf("glass" to "lom:icons/jobboard/blueharp", "fraction" to "lom:icons/grayscale/1111", "empty-model" to "lom:icons/grayscale/agilecowpoke"))
            verify(f.store).update(equal(JobBoardRepository.ADVERTS), equal(id), equal(mapOf<String, Any>("iconItemModel" to converted)))
        verify(f.store, times(3)).update(anyString(), anyString(), anyMap<String, Any>())
    }

    @Test fun `legacy advert icons still display but are not written back before the operator adds the column`() = fixture { f ->
        val uuid = f.player.uniqueId.toString()
        `when`(f.store.hasAdvertItemModelColumn()).thenReturn(false)
        `when`(f.store.adverts(uuid)).thenReturn(CompletableFuture.completedFuture(listOf(legacyAdvertRow("glass", uuid, 25565, "RED_STAINED_GLASS_PANE", 2002))))
        f.database.getAdvertHistory(uuid); f.drain()
        assertEquals(NamespacedKey("lom", "icons/jobboard/blueharp"), f.adverts.getAdvert("glass")?.iconItemModel)
        verify(f.store, never()).update(anyString(), anyString(), anyMap<String, Any>())
    }

    @Test fun `new advert persists its item model id and never the integer column`() = fixture { f ->
        val advert = Advert(null, f.player).apply { iconMaterial = Material.RED_STAINED_GLASS_PANE; iconItemModel = NamespacedKey("lom", "icons/jobboard/bluefist") }
        f.database.listAdvert(advert)
        verify(f.store).insert(equal(JobBoardRepository.ADVERTS), equal(advert.recordID), argThat<Map<String, Any>> {
            it["iconItemModel"] == "lom:icons/jobboard/bluefist" && it["iconMaterial"] == "RED_STAINED_GLASS_PANE" && !it.containsKey("iconCustomModelData")
        } ?: emptyMap(), nullable(CompletableFuture::class.java) as CompletableFuture<String>?)
    }

    @Test fun `new job ID is assigned before persistence and end captures same ID`() = fixture { f ->
        val category = SneakyJobBoard.getJobCategoryManager().getJobCategories().values.first()
        val job = Job(category, f.player, f.player.location, 60000L, false)
        f.database.listJob(job)
        assertTrue(job.recordID.matches(Regex("[a-z0-9]{15}")))
        val id = job.recordID
        f.database.unlistJob(job, "unlisted")
        verify(f.store).insert(equal(JobBoardRepository.JOBS), equal(id), argThat<Map<String, Any>> { it["poster"] == "Poster" && it["uuid"] == job.uuid } ?: emptyMap(), any(CompletableFuture::class.java) as CompletableFuture<String>?)
        verify(f.store).update(equal(JobBoardRepository.JOBS), equal(id), argThat<Map<String, Any>> { it["endReason"] == "unlisted" } ?: emptyMap())
    }

    @Test fun `an end while reconciliation waits cannot resurrect a stale persistent row`() = fixture { f ->
        val boot = ManagementFactory.getRuntimeMXBean().startTime
        `when`(f.store.reconcile(anyLong())).thenReturn(CompletableFuture.completedFuture(listOf(persistent("current", boot, 25565))))
        f.database.reconcileOpenJobs()
        val job = mock(Job::class.java); `when`(job.recordID).thenReturn("current")
        f.database.unlistJob(job, "unlisted")
        f.drain()
        assertTrue(f.jobs.jobs.isEmpty(), "An ended local job must not be restored from an earlier SELECT snapshot")
    }

    @Test fun `editing one advert while history waits does not drop other persisted adverts`() = fixture { f ->
        val poster = f.player.uniqueId.toString()
        fun row(id: String) = mapOf<String, Any?>("id" to id, "uuid" to id, "serverPort" to 25565, "posteruuid" to poster, "name" to id, "category" to "", "description" to "desc", "enabled" to true, "deleted" to false)
        `when`(f.store.adverts(poster)).thenReturn(CompletableFuture.completedFuture(listOf(row("changed"), row("other"))))
        f.database.getAdvertHistory(poster)
        val changed = Advert(null, f.player).apply { recordID = "changed"; uuid = "changed"; deleted = true }
        f.database.updateAdvert(changed)
        f.drain()
        assertNull(f.adverts.getAdvert("changed"), "Stale history cannot resurrect a locally deleted advert")
        assertNotNull(f.adverts.getAdvert("other"), "Unrelated adverts must still restore")
    }

    @Test fun `decimal and scientific millisecond values restore without destructive fallback`() = fixture { f ->
        val boot = ManagementFactory.getRuntimeMXBean().startTime
        val decimal = persistent("decimal", boot, 25565).toMutableMap().apply { put("startTime", "$boot.0"); put("durationMillis", "86400000.0") }
        val scientific = persistent("scientific", boot, 25565).toMutableMap().apply { put("startTime", java.math.BigDecimal(boot).toEngineeringString()); put("durationMillis", "8.64E+7") }
        val invalid = persistent("invalid", boot, 25565).toMutableMap().apply { put("durationMillis", "not-a-number") }
        val fractional = persistent("fractional", boot, 25565).toMutableMap().apply { put("durationMillis", "2.5") }
        val missingStart = persistent("missing-start", boot, 25565).toMutableMap().apply { remove("startTime") }
        `when`(f.store.reconcile(anyLong())).thenReturn(CompletableFuture.completedFuture(listOf(decimal, scientific, invalid, fractional, missingStart)))
        f.database.reconcileOpenJobs(); f.drain()
        assertEquals(setOf("decimal", "scientific"), f.jobs.jobs.values.map { it.recordID }.toSet())
        verify(f.store, never()).update(anyString(), anyString(), anyMap<String, Any>())
    }

    @Test fun `history stops converting rows after nine unique entries`() = fixture { f ->
        val rows = (1..9).map { mapOf<String, Any?>("serverPort" to 25565, "category" to "category", "name" to "job$it", "description" to "desc", "tracking" to false) } +
            object : AbstractMap<String, Any?>() { override val entries: Set<Map.Entry<String, Any?>> get() = error("Old history must not be converted on the game thread") }
        `when`(f.store.history("Poster")).thenReturn(CompletableFuture.completedFuture(rows))
        mockConstruction(JobHistoryInventoryHolder::class.java) { holder, _ -> `when`(holder.inventory).thenReturn(mock(Inventory::class.java)) }.use {
            f.database.getJobHistory(f.player, 1L); f.drain()
            verify(f.player).openInventory(any(Inventory::class.java))
        }
    }

    @Test fun `shutdown cleanup remains local for ephemeral and persistent jobs`() = fixture { f ->
        val ephemeral = mock(Job::class.java); val persistent = mock(Job::class.java)
        `when`(persistent.persist).thenReturn(true)
        f.jobs.jobs["a"] = ephemeral; f.jobs.jobs["b"] = persistent
        f.jobs.cleanup()
        verify(ephemeral).unlist("restart", false); verify(persistent).unlist("restart", false)
        verify(f.store, never()).update(anyString(), anyString(), anyMap<String, Any>())
    }

    private fun characterAdvertRow(id: String, account: String, character: String?) = mapOf<String, Any?>(
        "id" to id, "uuid" to id, "serverPort" to 25565, "posteruuid" to account, "name" to id, "category" to "",
        "description" to id, "posterDisplayString" to "poster", "iconMaterial" to "PAPER", "iconItemModel" to "lom:icons/x",
        "enabled" to true, "deleted" to false, JobBoardRepository.ADVERT_CHARACTER to character)

    /** Runs [test] with the player's active character set by the returned setter. */
    private fun withCharacter(test: ((String?) -> Unit) -> Unit) {
        var active: String? = "character-a"
        val previous = net.sneakyjobboard.util.Characters.resolver
        net.sneakyjobboard.util.Characters.resolver = { active }
        try { test { active = it } } finally { net.sneakyjobboard.util.Characters.resolver = previous }
    }

    @Test fun `adverts belong to the posting character and legacy NULL rows to every character of the account`() = fixture { f ->
        withCharacter { play ->
            val account = f.player.uniqueId.toString()
            `when`(f.store.adverts(account)).thenReturn(CompletableFuture.completedFuture(listOf(
                characterAdvertRow("mine", account, "character-a"),
                characterAdvertRow("alt", account, "character-b"),
                characterAdvertRow("legacy", account, null))))
            f.database.getAdvertHistory(account); f.drain()
            assertEquals(setOf("mine", "legacy"), f.adverts.getAdvertsForPlayer(f.player).map { it.uuid }.toSet())
            assertEquals(setOf("mine", "legacy"), f.adverts.getAdverts().map { it.uuid }.toSet(), "Only the active character's adverts are on the board")
            val alt = requireNotNull(f.adverts.getAdvert("alt"))
            assertFalse(alt.isOwnedBy(f.player))
            play("character-b")
            assertEquals(setOf("alt", "legacy"), f.adverts.getAdvertsForPlayer(f.player).map { it.uuid }.toSet())
            assertTrue(requireNotNull(f.adverts.getAdvert("legacy")).isOwnedBy(f.player))
            assertFalse(requireNotNull(f.adverts.getAdvert("mine")).isOwnedBy(f.player))
            // Another account never owns them, whatever character it plays.
            val other = mock(Player::class.java); `when`(other.uniqueId).thenReturn(UUID.randomUUID())
            assertFalse(alt.isOwnedBy(other))
        }
    }

    @Test fun `a second character on the same account cannot manage another character's advert`() = fixture { f ->
        withCharacter { play ->
            val advert = Advert(null, f.player).apply { recordID = "mine"; uuid = "mine" }
            assertEquals("character-a", advert.characterUuid)
            f.adverts.list(advert, false)
            play("character-b")
            fun click(target: Advert, type: org.bukkit.event.inventory.ClickType) {
                val holder = mock(net.sneakyjobboard.advert.AdvertManagementInterface::class.java)
                val inventory = mock(org.bukkit.inventory.Inventory::class.java); `when`(inventory.holder).thenReturn(holder)
                val item = mock(org.bukkit.inventory.ItemStack::class.java, RETURNS_DEEP_STUBS)
                `when`(item.itemMeta.persistentDataContainer.get(f.adverts.IDKEY, org.bukkit.persistence.PersistentDataType.STRING)).thenReturn(target.uuid)
                val event = mock(org.bukkit.event.inventory.InventoryClickEvent::class.java)
                `when`(event.inventory).thenReturn(inventory); `when`(event.whoClicked).thenReturn(f.player)
                `when`(event.currentItem).thenReturn(item); `when`(event.click).thenReturn(type)
                mockConstruction(net.sneakyjobboard.advert.AdvertManagementInterface::class.java) { ui, _ ->
                    `when`(ui.inventory).thenReturn(mock(org.bukkit.inventory.Inventory::class.java))
                }.use { net.sneakyjobboard.advert.AdvertManagementListener().onInventoryClick(event) }
            }
            click(advert, org.bukkit.event.inventory.ClickType.LEFT)
            click(advert, org.bukkit.event.inventory.ClickType.DROP)
            assertTrue(advert.enabled); assertFalse(advert.deleted)
            assertSame(advert, f.adverts.getAdvert("mine"))
            assertTrue(f.adverts.getAdvertsForPlayer(f.player).isEmpty())
            verify(f.store, never()).update(anyString(), anyString(), anyMap<String, Any>())
            // A legacy advert (no character) stays manageable by this character.
            val legacy = Advert(null, f.player).apply { recordID = "legacy"; uuid = "legacy"; characterUuid = null }
            f.adverts.list(legacy, false)
            click(legacy, org.bukkit.event.inventory.ClickType.LEFT)
            assertFalse(legacy.enabled)
            verify(f.store).update(equal(JobBoardRepository.ADVERTS), equal("legacy"), argThat<Map<String, Any>> {
                it["enabled"] == false && !it.containsKey(JobBoardRepository.ADVERT_CHARACTER)
            } ?: emptyMap())
        }
    }

    @Test fun `new adverts store the account and the character`() = fixture { f ->
        withCharacter { _ ->
            val advert = Advert(null, f.player)
            f.database.listAdvert(advert)
            verify(f.store).insert(equal(JobBoardRepository.ADVERTS), equal(advert.recordID), argThat<Map<String, Any>> {
                it["posteruuid"] == f.player.uniqueId.toString() && it[JobBoardRepository.ADVERT_CHARACTER] == "character-a"
            } ?: emptyMap(), nullable(CompletableFuture::class.java) as CompletableFuture<String>?)
        }
    }

    @Test fun `phone actions refuse another character's advert`() = fixture { f ->
        withCharacter { play ->
            f.adverts.list(Advert(null, f.player).apply { recordID = "mine"; uuid = "mine" }, false)
            play("character-b")
            assertNotNull(f.adverts.setEnabled(f.player, "mine", false))
            assertNotNull(f.adverts.delete(f.player, "mine"))
            assertNotNull(f.adverts.edit(f.player, "mine", "Name", "Text"))
            assertNotNull(f.adverts.setIcon(f.player, "mine", 0))
            verify(f.store, never()).update(anyString(), anyString(), anyMap<String, Any>())
            play("character-a")
            assertNull(f.adverts.setEnabled(f.player, "mine", false))
            assertFalse(requireNotNull(f.adverts.getAdvert("mine")).enabled)
        }
    }

    @Test fun `phone posting checks text, icon and the per-character limit and refuses self invitations`() = fixture { f ->
        `when`(f.plugin.config).thenReturn(YamlConfiguration().apply { load(java.io.File("src/resources/config.yml")) })
        val limit = AdvertManager.MAX_ADVERTS
        withCharacter { play ->
            assertEquals(24, f.adverts.getIcons().size)
            assertNotNull(f.adverts.post(f.player, null, 0, " ", "Text"))
            assertNotNull(f.adverts.post(f.player, null, 0, "a\nb", "Text"))
            assertNotNull(f.adverts.post(f.player, null, -1, "Name", "Text"))
            assertTrue(f.adverts.getAdvertsForPlayer(f.player).isEmpty())
            repeat(limit) { assertNull(f.adverts.post(f.player, null, it, "Name $it", "Text")) }
            assertNotNull(f.adverts.post(f.player, null, 0, "One too many", "Text"))
            val mine = f.adverts.getAdvertsForPlayer(f.player)
            assertEquals(limit, mine.size)
            assertTrue(mine.all { it.characterUuid == "character-a" && it.iconModelId!!.startsWith("lom:icons/jobboard/") })
            // The account can't answer its own adverts, from any character.
            play("character-b")
            assertTrue(f.adverts.getAdvertsForPlayer(f.player).isEmpty())
            assertNotNull(f.adverts.invite(f.player, mine.first().uuid))
            assertNotNull(f.adverts.accept(f.player, "no-such-invitation"))
            // The other character has its own limit.
            assertNull(f.adverts.post(f.player, null, 0, "Alt", "Text"))
        }
    }

    @Test fun `a job listed the way the phone does it appears on the map boards`() = fixture { f ->
        val board = mock(net.sneakyjobboard.jobboard.JobBoard::class.java, RETURNS_DEEP_STUBS)
        `when`(board.mapLocation.chunk.isLoaded).thenReturn(true)
        val boards = SneakyJobBoard.getJobBoardManager()
        `when`(boards.jobBoards).thenReturn(mutableListOf(board))
        val category = SneakyJobBoard.getJobCategoryManager().getJobCategories().values.first()
        val job = Job(category, f.player, f.player.location, 60000L, false, true, "Poster")
        job.name = "Phone job"; job.startTime = System.currentTimeMillis()
        f.jobs.list(job, false)
        verify(board).spawnIcons(job)
        assertTrue(f.jobs.getJobs().contains(job))
    }
}
