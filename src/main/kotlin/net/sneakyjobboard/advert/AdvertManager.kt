package net.sneakyjobboard.advert

import net.sneakyjobboard.JobBoardSettings
import net.sneakyjobboard.SneakyJobBoard
import net.sneakyjobboard.util.Characters
import net.sneakyjobboard.util.DisplayStrings
import net.sneakyjobboard.JobBoardEffects
import net.sneakyjobboard.ToastIcon
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import java.util.*

/**
 * Manages the lifecycle and operations of advertisements: listing, unlisting, invitations and their dispatch.
 *
 * Players reach adverts only through the SneakyMobile **Yellow Pages** app, which calls the public methods below by
 * reflection (README "Phone contract"; `PhoneContractTest` guards the names). Every phone action takes the acting
 * [Player] and returns null when it was done, or a short reason shown on the phone when it wasn't. Server thread only.
 */
class AdvertManager : Listener {

    private val adverts = mutableMapOf<String, Advert>()
    private val invitations = mutableMapOf<String, Invitation>()

    /**
     * Lists a new advertisement in the system.
     * @param advert The advertisement to be listed
     * @param sendToDatabase Whether to persist the advertisement to PostgreSQL storage
     */
    fun list(advert: Advert, sendToDatabase: Boolean = true) {
        adverts[advert.uuid] = advert
        if (sendToDatabase) SneakyJobBoard.getDatabaseManager().listAdvert(advert)
    }

    /**
     * Unlists an advertisement from the system (soft delete in the database).
     * @param advert The advertisement to unlist
     */
    fun unlist(advert: Advert) {
        advert.deleted = true
        SneakyJobBoard.getDatabaseManager().updateAdvert(advert)
        adverts.remove(advert.uuid)
        invitations.values.removeIf { it.advert === advert }
    }

    /**
     * Gets an advertisement by its UUID.
     * @param uuid The UUID of the advertisement.
     * @return The advertisement if found, null otherwise.
     */
    fun getAdvert(uuid: String): Advert? = adverts[uuid]

    /**
     * Gets the enabled advertisements on the board: those of online players whose poster is playing the character that
     * posted them (adverts from before character keying show for any character of their account).
     * @return A mutable collection of advertisements.
     */
    fun getAdverts(): MutableCollection<Advert> {
        return adverts.values.filter { it.player.isOnline && it.enabled && it.isPostedByActiveCharacter() }.toMutableList()
    }

    /**
     * Gets the advertisements the player's current character owns (see [Advert.isOwnedBy]).
     * @param player The player to get advertisements for.
     * @return A mutable collection of advertisements.
     */
    fun getAdvertsForPlayer(player: Player): MutableCollection<Advert> {
        return adverts.values.filter { it.isOwnedBy(player) }.toMutableList()
    }

    /** The icons an advert can have ([JobBoardSettings.ADVERT_ICONS]), in order; phone actions pick one by index. */
    fun getIcons(): List<IconData> = AdvertIcons.all

    /**
     * Creates a new invitation for an advertisement.
     * @param advert The advertisement being responded to
     * @param inviter The player creating the invitation
     * @return The created invitation
     */
    fun createInvitation(advert: Advert, inviter: Player): Invitation {
        val invitation = Invitation(
            advert = advert, inviter = inviter, location = inviter.location
        )
        invitations[invitation.id] = invitation

        JobBoardEffects.play(JobBoardEffects.INVITATION_RECEIVED, advert.player, icon = advert.toastIcon())

        return invitation
    }

    /**
     * Gets an invitation by its ID.
     * @param id The ID of the invitation
     * @return The invitation if found, null otherwise
     */
    fun getInvitation(id: String): Invitation? = invitations[id]

    /**
     * Gets all active (unexpired) invitations to the adverts the player's current character owns.
     * @param player The player to get invitations for
     * @return List of active invitations, oldest first
     */
    fun getActiveInvitationsForPlayer(player: Player): List<Invitation> {
        cleanupExpiredInvitations()
        return invitations.values.filter {
            it.advert.isOwnedBy(player)
        }.sortedBy { it.startTime }
    }

    /**
     * Removes expired invitations.
     */
    private fun cleanupExpiredInvitations() {
        val now = System.currentTimeMillis()
        val expireDuration = JobBoardSettings.INVITATION_EXPIRE_MILLIS
        invitations.values.removeIf { (now - it.startTime) >= expireDuration }
    }

    /**
     * Removes all advertisements for a specific player.
     * @param player The player whose advertisements should be removed
     */
    private fun removePlayerAdverts(player: Player) {
        adverts.values.removeIf { it.player == player }
    }

    @EventHandler
    fun onPlayerJoin(event: PlayerJoinEvent) {
        // Load the account's adverts from PostgreSQL; which character owns which is filtered in memory.
        SneakyJobBoard.getDatabaseManager().getAdvertHistory(event.player.uniqueId.toString())
    }

    @EventHandler
    fun onPlayerQuit(event: PlayerQuitEvent) {
        // Clean up player's advertisements
        removePlayerAdverts(event.player)
    }

    /**
     * Dispatches the advertiser to the invitation: a waypoint to where the inviter stood, and the inviter told.
     * @param invitation The invitation to dispatch to.
     */
    fun dispatch(invitation: Invitation) {
        val advertiser = invitation.advert.player
        if (invitation.inviter.isOnline) {
            JobBoardEffects.play(JobBoardEffects.DISPATCHED_SELF, advertiser, target = invitation.location)
            JobBoardEffects.play(
                JobBoardEffects.ADVERT_DISPATCHED_OTHER, invitation.inviter,
                mapOf("advertiser" to advertiser.name), invitation.advert.toastIcon()
            )
        } else {
            JobBoardEffects.play(JobBoardEffects.DISPATCHED_SELF_OFFLINE, advertiser, target = invitation.location)
        }
    }

    // ------------------------------------------------------------------ phone actions (Yellow Pages)

    /** The advert [uuid] if [player]'s current character owns it and it is still listed. */
    private fun owned(player: Player, uuid: String): Advert? =
        adverts[uuid]?.takeIf { it.isOwnedBy(player) && !it.deleted }

    /**
     * Posts a new advert for [player]'s current character, in category [categoryId] (null or unknown: no category),
     * with icon [iconIndex] of [getIcons]. Refused past [JobBoardSettings.MAX_ADVERTS] adverts.
     */
    fun post(player: Player, categoryId: String?, iconIndex: Int, name: String, description: String): String? {
        if (!player.isOnline) return "You're not online"
        if (getAdvertsForPlayer(player).size >= JobBoardSettings.MAX_ADVERTS)
            return "You can only have ${JobBoardSettings.MAX_ADVERTS} adverts"
        textProblem(name, description)?.let { return it }
        val icon = getIcons().getOrNull(iconIndex) ?: return "Pick an icon"
        val advert = Advert(categoryId?.let { SneakyJobBoard.getAdvertCategoryManager().getCategory(it) }, player)
        advert.iconMaterial = icon.material
        advert.iconItemModel = icon.itemModel
        advert.name = name
        advert.description = description
        list(advert)
        return null
    }

    /** Changes the name and description of [player]'s advert [uuid]. */
    fun edit(player: Player, uuid: String, name: String, description: String): String? {
        val advert = owned(player, uuid) ?: return GONE
        textProblem(name, description)?.let { return it }
        advert.name = name
        advert.description = description
        SneakyJobBoard.getDatabaseManager().updateAdvert(advert)
        return null
    }

    /** Gives [player]'s advert [uuid] icon [iconIndex] of [getIcons]. */
    fun setIcon(player: Player, uuid: String, iconIndex: Int): String? {
        val advert = owned(player, uuid) ?: return GONE
        val icon = getIcons().getOrNull(iconIndex) ?: return "Pick an icon"
        advert.iconMaterial = icon.material
        advert.iconItemModel = icon.itemModel
        SneakyJobBoard.getDatabaseManager().updateAdvert(advert)
        return null
    }

    /** Moves [player]'s advert [uuid] to category [categoryId] (null or unknown: no category). */
    fun setCategory(player: Player, uuid: String, categoryId: String?): String? {
        val advert = owned(player, uuid) ?: return GONE
        advert.category = categoryId?.let { SneakyJobBoard.getAdvertCategoryManager().getCategory(it) }
        SneakyJobBoard.getDatabaseManager().updateAdvert(advert)
        return null
    }

    /** Shows ([enabled]) or hides [player]'s advert [uuid] on the board. */
    fun setEnabled(player: Player, uuid: String, enabled: Boolean): String? {
        val advert = owned(player, uuid) ?: return GONE
        advert.enabled = enabled
        SneakyJobBoard.getDatabaseManager().updateAdvert(advert)
        return null
    }

    /** Deletes [player]'s advert [uuid] (soft delete, as before). */
    fun delete(player: Player, uuid: String): String? {
        val advert = owned(player, uuid) ?: return GONE
        unlist(advert)
        return null
    }

    /**
     * [player] answers advert [uuid] on the board: an invitation to its poster from where [player] stands, which the
     * poster can accept for [JobBoardSettings.INVITATION_EXPIRE_MILLIS]. Not to an advert of their own account.
     */
    fun invite(player: Player, uuid: String): String? {
        val advert = getAdverts().find { it.uuid == uuid } ?: return GONE
        if (advert.player.uniqueId == player.uniqueId) return "You cannot invite yourself!"
        createInvitation(advert, player)
        return null
    }

    /** [player] accepts invitation [invitationId] to one of their character's adverts: [dispatch]. */
    fun accept(player: Player, invitationId: String): String? {
        cleanupExpiredInvitations()
        val invitation = invitations[invitationId] ?: return "That invitation has expired"
        if (!invitation.advert.isOwnedBy(player)) return "That invitation isn't yours"
        dispatch(invitation)
        return null
    }

    companion object {
        private const val GONE = "That advert is gone"

        /** Why an advert's text can't be used, or null: title 1-128 letters on one line, description 1-4096. */
        fun textProblem(name: String?, description: String?): String? {
            if (name == null || description == null || name.isBlank() || description.isBlank() ||
                name.length > 128 || description.length > 4096 || name.any { it == '\n' || it == '\r' } ||
                (name + description).any { it.isISOControl() && it != '\n' && it != '\t' }
            ) return "Enter a title (1-128 letters) and a description (1-4096)"
            return null
        }
    }
}

/**
 * Represents an invitation from a player responding to an advertisement.
 */
data class Invitation(
    val advert: Advert, val inviter: Player, val location: Location
) {
    val id: String = UUID.randomUUID().toString()
    val startTime: Long = System.currentTimeMillis()
    /** Who sent it ([JobBoardSettings.POSTER_STRING] for the inviter's character, at the time). */
    val inviterString: String = DisplayStrings.poster(inviter, inviter.name)
    /** Where the inviter stood ([JobBoardSettings.DATABASE_LOCATION], e.g. the district). */
    val locationName: String = DisplayStrings.location(inviter, location)

    /** Milliseconds until it expires ([JobBoardSettings.INVITATION_EXPIRE_MILLIS] after it was sent). */
    val leftMillis: Long get() = startTime + JobBoardSettings.INVITATION_EXPIRE_MILLIS - System.currentTimeMillis()
}

/**
 * A player's advert. [player] is the posting account's online player; [characterUuid] is the character that posted it
 * (null for adverts posted before adverts were keyed on characters, which every character of the account may manage).
 */
class Advert(
    var category: AdvertCategory?, val player: Player
) {
    var uuid: String = UUID.randomUUID().toString()
    var characterUuid: String? = Characters.uuidOf(player)
    var recordID = ""
    var name: String = category?.name ?: ""
    var description: String = category?.description ?: ""
    var posterString: String = DisplayStrings.poster(player, player.name)
    var iconMaterial: Material? = null
    /** Item model shown on [iconMaterial]; null falls back to the category's icon model. */
    var iconItemModel: NamespacedKey? = null
    var enabled: Boolean = true
    var deleted: Boolean = false

    /** The item model the advert shows: its own, else its category's (e.g. `lom:icons/jobboard/bluefist`), or null. */
    val iconModelId: String? get() = (iconItemModel ?: category?.iconModel?.itemModel)?.toString()

    /**
     * Whether [viewer] may see this advert as their own and manage it: the same account, playing the character that
     * posted it. Legacy adverts without a character belong to every character of the account.
     */
    fun isOwnedBy(viewer: Player): Boolean =
        viewer.uniqueId == player.uniqueId && (characterUuid == null || characterUuid == Characters.uuidOf(viewer))

    /** Whether the poster is currently playing the character that posted this advert (always true for legacy ones). */
    fun isPostedByActiveCharacter(): Boolean = characterUuid == null || characterUuid == Characters.uuidOf(player)

    /** The advert's toast icon: its material + item model, else the category's. */
    internal fun toastIcon(): ToastIcon = ToastIcon(
        iconMaterial ?: category?.iconMaterial ?: Material.BARRIER,
        iconItemModel ?: category?.iconModel?.itemModel
    )
}
