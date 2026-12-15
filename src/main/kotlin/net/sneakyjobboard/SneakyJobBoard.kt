package net.sneakyjobboard

import net.sneakyjobboard.dialog.TextInputDialogs
import net.sneakyjobboard.commands.*
import net.sneakyjobboard.job.JobCategoryManager
import net.sneakyjobboard.job.JobManager
import net.sneakyjobboard.advert.AdvertCategoryManager
import net.sneakyjobboard.advert.AdvertManager
import net.sneakyjobboard.advert.AdvertBoardListener
import net.sneakyjobboard.advert.AdvertIconSelectorListener
import net.sneakyjobboard.advert.AdvertInvitationListener
import net.sneakyjobboard.advert.AdvertManagementListener
import net.sneakyjobboard.advert.AdvertEditListener
import com.sneakydb.SneakyDBProvider
import org.bukkit.Bukkit
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.server.PluginDisableEvent
import org.bukkit.permissions.Permission
import org.bukkit.plugin.java.JavaPlugin

/**
 * Main plugin class for SneakyJobBoard.
 * Jobs are shown and posted only through the SneakyMobile Job Board app, which reaches this plugin by reflection through
 * the companion's getters (see README "Phone contract"). Settings are hard-coded in [JobBoardSettings]; the plugin
 * writes nothing to its data folder.
 */
class SneakyJobBoard : JavaPlugin(), Listener {

    private lateinit var jobCategoryManager: JobCategoryManager
    private lateinit var jobManager: JobManager
    private lateinit var databaseManager: DatabaseManager
    private lateinit var advertCategoryManager: AdvertCategoryManager
    private lateinit var advertManager: AdvertManager
    var papiActive = false

    /**
     * Initializes the plugin instance during server load.
     */
    override fun onLoad() {
        instance = this
    }

    /**
     * Performs plugin setup on enable:
     * - Initializes managers and starts the database migration
     * - Registers the advert commands and listeners
     * - Sets up permissions
     * - Integrates with PlaceholderAPI if available
     */
    override fun onEnable() {
        jobCategoryManager = JobCategoryManager()
        jobManager = JobManager()
        val migration = try {
            SneakyDBProvider.getApi().migrate(IDENTIFIER, SneakyJobBoard::class.java)
        } catch (e: RuntimeException) {
            java.util.concurrent.CompletableFuture.failedFuture(e)
        }
        migration.whenComplete { _: Int?, failure: Throwable? ->
            if (failure != null) {
                val cause = failure.cause ?: failure
                logger.warning(
                    "SneakyJobBoard migrations failed (${cause.message ?: cause}); persistence and delivery are unavailable until fixed.",
                )
            }
        }
        databaseManager = DatabaseManager(migration)
        advertCategoryManager = AdvertCategoryManager()
        advertManager = AdvertManager()

        server.commandMap.register(IDENTIFIER, CommandAdverts())
        server.commandMap.register(IDENTIFIER, CommandListAdvert())
        server.commandMap.register(IDENTIFIER, CommandInvitations())
        server.commandMap.register(IDENTIFIER, CommandManageAdverts())

        server.pluginManager.registerEvents(jobManager, this)
        server.pluginManager.registerEvents(PluginListener(this), this)
        server.pluginManager.registerEvents(AdvertBoardListener(), this)
        server.pluginManager.registerEvents(AdvertIconSelectorListener(), this)
        server.pluginManager.registerEvents(AdvertInvitationListener(), this)
        server.pluginManager.registerEvents(advertManager, this)
        server.pluginManager.registerEvents(AdvertManagementListener(), this)
        server.pluginManager.registerEvents(AdvertEditListener(), this)
        server.pluginManager.registerEvents(TextInputDialogs, this)

        server.pluginManager.addPermission(Permission("$IDENTIFIER.*"))
        server.pluginManager.addPermission(Permission("$IDENTIFIER.admin"))
        server.pluginManager.addPermission(Permission("$IDENTIFIER.command.*"))

        val papiPlugin = Bukkit.getServer().pluginManager.getPlugin("PlaceholderAPI")
        if (papiPlugin != null && papiPlugin.isEnabled) {
            papiActive = true
            Placeholders().register()
        }
    }

    companion object {
        const val IDENTIFIER = "sneakyjobboard"
        const val AUTHORS = "Team Sneakymouse"
        const val VERSION = "1.0.0"
        private lateinit var instance: SneakyJobBoard

        /**
         * Logs a message to the plugin's logger.
         * @param msg The message to log
         */
        fun log(msg: String) {
            instance.logger.info(msg)
        }

        /**
         * Gets the plugin instance.
         * @return The SneakyJobBoard plugin instance
         */
        fun getInstance(): SneakyJobBoard {
            return instance
        }

        fun getJobCategoryManager(): JobCategoryManager {
            return instance.jobCategoryManager
        }

        fun getJobManager(): JobManager {
            return instance.jobManager
        }

        fun getDatabaseManager(): DatabaseManager {
            return instance.databaseManager
        }

        fun getAdvertCategoryManager(): AdvertCategoryManager {
            return instance.advertCategoryManager
        }

        fun getAdvertManager(): AdvertManager {
            return instance.advertManager
        }

        fun isPapiActive(): Boolean {
            return instance.papiActive
        }
    }
}

/**
 * Listener for handling plugin lifecycle events.
 * @property instance The SneakyJobBoard plugin instance
 */
class PluginListener(private val instance: SneakyJobBoard) : Listener {

    /**
     * Handles cleanup when the plugin is disabled.
     * @param event The plugin disable event
     */
    @EventHandler
    fun onPluginDisable(event: PluginDisableEvent) {
        if (event.plugin == instance) {
            SneakyJobBoard.getDatabaseManager().close()
            SneakyJobBoard.getJobManager().cleanup()
        }
    }

}