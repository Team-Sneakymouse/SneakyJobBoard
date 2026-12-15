package net.sneakyjobboard.util

import me.clip.placeholderapi.PlaceholderAPI
import net.sneakyjobboard.SneakyJobBoard
import org.bukkit.entity.Player

/**
 * The one place that decides which character a player is playing. Team rule: plugin data belongs to the character
 * (`%sneakycharacters_character_uuid%`), not the Minecraft account. Server thread only (PlaceholderAPI).
 */
object Characters {

    private const val PLACEHOLDER = "%sneakycharacters_character_uuid%"

    /** Resolves a player's active character UUID; replaceable in tests. */
    internal var resolver: (Player) -> String? = { player ->
        if (!SneakyJobBoard.isPapiActive()) null
        else PlaceholderAPI.setPlaceholders(player, PLACEHOLDER)
    }

    /**
     * The UUID of the character [player] is playing, or null when it can't be told (no PlaceholderAPI, no
     * SneakyCharacters, or no character loaded).
     */
    fun uuidOf(player: Player): String? =
        resolver(player)?.trim()?.takeIf { it.isNotEmpty() && !it.contains('%') && !it.equals("none", ignoreCase = true) }
}
