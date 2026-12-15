package net.sneakyjobboard.util

import me.clip.placeholderapi.PlaceholderAPI
import net.sneakyjobboard.JobBoardSettings
import net.sneakyjobboard.SneakyJobBoard
import org.bukkit.Location
import org.bukkit.entity.Player

/** Fills the poster and location templates from [JobBoardSettings]. Server thread only (PlaceholderAPI). */
object DisplayStrings {

    /** [JobBoardSettings.POSTER_STRING] for [player], with `[playerName]` replaced by [name]. */
    fun poster(player: Player?, name: String): String =
        placeholders(player, JobBoardSettings.POSTER_STRING).replace("[playerName]", name)

    /** [JobBoardSettings.DATABASE_POSTER] for [player]. */
    fun databasePoster(player: Player): String =
        placeholders(player, JobBoardSettings.DATABASE_POSTER.replace("[playerName]", player.name))

    /**
     * [JobBoardSettings.DATABASE_LOCATION] for [location], resolved for [player]. An unnamed district (`none`) reads
     * as Moonwell Pass, as the job listing has always shown it.
     */
    fun location(player: Player?, location: Location): String {
        val text = JobBoardSettings.DATABASE_LOCATION
            .replace("[x]", location.blockX.toString())
            .replace("[y]", location.blockY.toString())
            .replace("[z]", location.blockZ.toString())
        if (!SneakyJobBoard.isPapiActive()) return text
        return PlaceholderAPI.setPlaceholders(player, text).replace("none", "Moonwell Pass")
    }

    private fun placeholders(player: Player?, text: String): String =
        if (SneakyJobBoard.isPapiActive()) PlaceholderAPI.setPlaceholders(player, text) else text
}
