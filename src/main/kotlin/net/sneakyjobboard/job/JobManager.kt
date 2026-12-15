package net.sneakyjobboard.job

import net.sneakyjobboard.SneakyJobBoard
import net.sneakyjobboard.JobBoardEffects
import net.sneakyjobboard.util.DisplayStrings
import net.sneakyjobboard.util.ItemModelUtility
import com.sneakyutils.util.TextUtility
import org.bukkit.Bukkit
import org.bukkit.NamespacedKey
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.Location
import java.util.*

/**
 * Manages the lifecycle of listed jobs. Jobs are shown and posted through the SneakyMobile Job Board app, which calls
 * this class by reflection (see README "Phone contract"): keep public names and signatures stable.
 */
class JobManager : Listener {

    val IDKEY: NamespacedKey = NamespacedKey(SneakyJobBoard.getInstance(), "job_id")

    val jobs = mutableMapOf<String, Job>()

    /**
     * Lists a job and schedules its expiry.
     *
     * @param job The job to be listed
     * @param sendToDatabase Whether to create a new PostgreSQL record and play the "job listed" toast (false when
     * restoring, and when the phone already wrote the record itself)
     */
    fun list(job: Job, sendToDatabase: Boolean = true) {
        if (sendToDatabase) {
            job.category.durationOverrideMillis?.let { job.durationMillis = it }
            job.startTime = System.currentTimeMillis()
            if (job.player != null) SneakyJobBoard.getDatabaseManager().listJob(job)
        }
        jobs[job.uuid] = job

        // Play toast on all players (skip when restoring from PostgreSQL)
        val poster = job.player
        if (sendToDatabase && poster != null) {
            val vars = mapOf("category" to job.category.name, "location" to DisplayStrings.location(poster, job.location))
            for (player in job.location.world.players) {
                JobBoardEffects.play(JobBoardEffects.JOB_LISTED, player, vars, job.category.toastIcon)
            }
        }

        val remainingMillis = (job.startTime + job.durationMillis) - System.currentTimeMillis()
        if (remainingMillis <= 0) {
            job.unlist("expired")
            return
        }

        // Schedule unlisting for remaining duration
        Bukkit.getScheduler().runTaskLater(
            SneakyJobBoard.getInstance(), Runnable { job.unlist("expired") }, 20 * remainingMillis / 1000
        )
    }

    /**
     * Gets the collection of currently listed jobs.
     * @return A mutable collection of active jobs
     */
    fun getJobs(): MutableCollection<Job> {
        return jobs.values
    }

    /**
     * Rebinds restored jobs to their poster when they join.
     */
    @EventHandler
    fun onPlayerJoin(event: PlayerJoinEvent) {
        for (job in jobs.values) {
            if (job.player == null && job.posterName.equals(event.player.name, ignoreCase = true)) {
                job.player = event.player
            }
        }
    }

    /**
     * Removes all listed jobs locally. Called during plugin shutdown or reload.
     * PostgreSQL reconciliation handles old records on the next server boot;
     * shutdown/reload cleanup must not send API requests.
     */
    fun cleanup() {
        jobs.values.toList().forEach { job ->
            job.unlist("restart", syncToDatabase = false)
        }
    }

    /**
     * Dispatches a player to a job's location.
     * Handles both online and offline job posters.
     *
     * @param uuid The UUID of the job to dispatch to
     * @param player The player to dispatch
     */
    fun dispatch(uuid: String, player: Player) {
        val job = jobs[uuid] ?: return
        val poster = job.player

        if (poster != null) {
            val step = if (poster.isOnline) JobBoardEffects.DISPATCHED_SELF else JobBoardEffects.DISPATCHED_SELF_OFFLINE
            JobBoardEffects.play(step, player, target = job.location)
            JobBoardEffects.play(
                JobBoardEffects.JOB_DISPATCHED_OTHER, poster, mapOf("accepter" to player.name), job.category.toastIcon
            )
        } else {
            JobBoardEffects.play(JobBoardEffects.DISPATCHED_SELF, player, target = job.location)
        }
    }
}

/**
 * Represents a job listing in the system. SneakyMobile constructs it by reflection through the 7-argument constructor
 * `(category, player, location, durationMillis, tracking, persist, posterName)`.
 *
 * @property category The category this job belongs to
 * @property player The online player who created the job, when available
 * @property posterName The poster's name, used for ownership when player is offline at restore
 * @property durationMillis How long the job should remain listed (in milliseconds)
 * @property tracking Stored with the job record; jobs no longer follow their poster (that was a map board feature)
 * @property persist Whether the job should be restored after a server restart
 */
data class Job(
    val category: JobCategory,
    var player: Player?,
    var location: Location,
    var durationMillis: Long,
    val tracking: Boolean,
    val persist: Boolean = false,
    val posterName: String? = player?.name
) {
    var uuid = UUID.randomUUID().toString()
    var recordID = ""
    var startTime = 0L

    /** The name of the job. */
    var name: String = category.name

    /** The description of the job. */
    var description: String = category.description

    private val posterString =
        if (player == null && posterName == null) "&eFrom: &6The Grand Paladin Order"
        else DisplayStrings.poster(player, posterName ?: player?.name ?: "Moonwell Pass")

    /**
     * Whether this job was listed by the given player: the same online player, or a poster name equal to the player's
     * account name (restored jobs only know the name).
     */
    fun isOwnedBy(player: Player): Boolean {
        return this.player == player || posterName.equals(player.name, ignoreCase = true)
    }

    /**
     * Gets the remaining duration of this job in milliseconds.
     * @return The time remaining before the job expires
     */
    private fun remainingDurationMillis(): Long {
        return ((startTime + durationMillis) - System.currentTimeMillis())
    }

    /**
     * Checks if this job has expired.
     * @return true if the job's duration has elapsed, false otherwise
     */
    fun isExpired(): Boolean {
        return remainingDurationMillis() < 0L
    }

    /**
     * Unlists this job.
     * @param endReason The reason for unlisting ("expired", "unlisted", "deleted", or "restart")
     * @param syncToDatabase Whether to patch the PostgreSQL record with an end time
     */
    fun unlist(endReason: String, syncToDatabase: Boolean = true) {
        if (!SneakyJobBoard.getJobManager().jobs.values.contains(this)) return

        if (syncToDatabase) SneakyJobBoard.getDatabaseManager().unlistJob(this, endReason)
        SneakyJobBoard.getJobManager().jobs.remove(uuid)
    }

    /**
     * Creates an ItemStack representing this job (the phone shows it as the job's pin).
     * @return The item representing this job
     */
    fun getIconItem(): ItemStack {
        val itemStack = ItemStack(category.iconMaterial)

        val meta = itemStack.itemMeta

        // Set custom model data, display name, and lore.
        ItemModelUtility.applyModel(meta, category.iconModel, player)
        meta.displayName(TextUtility.convertToComponent("&a${name}"))

        val lore = mutableListOf<String>()

        // Split the description into lines of a maximum length
        for (line in TextUtility.splitIntoLines(description, 30)) {
            lore.add("&e$line")
        }

        lore.add(posterString)

        meta.lore(lore.map { TextUtility.convertToComponent(it) })

        // Set persistent data.
        meta.persistentDataContainer.set(SneakyJobBoard.getJobManager().IDKEY, PersistentDataType.STRING, uuid)

        meta.setEnchantmentGlintOverride(true)

        itemStack.itemMeta = meta
        return itemStack
    }
}
