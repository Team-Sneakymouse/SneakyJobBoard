package net.sneakyjobboard.advert

import net.sneakyjobboard.JobBoardSettings
import net.sneakyjobboard.SneakyJobBoard
import net.sneakyjobboard.util.Characters
import net.sneakyjobboard.util.DisplayStrings
import net.sneakyjobboard.JobBoardEffects
import net.sneakyjobboard.ToastIcon
import net.sneakyjobboard.util.ItemModelUtility
import com.sneakyutils.util.TextUtility
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.ItemMeta
import org.bukkit.persistence.PersistentDataType
import java.util.*

/**
 * Manages the lifecycle and operations of advertisements in the job board system.
 * This class handles listing, unlisting, and dispatching of advertisements, as well as
 * managing invitations between players.
 */
class AdvertManager : Listener {

    val IDKEY: NamespacedKey = NamespacedKey(SneakyJobBoard.getInstance(), "id")
    val INVITATION_IDKEY: NamespacedKey = NamespacedKey(SneakyJobBoard.getInstance(), "invitation_id")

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
     * Unlists an advertisement from the system.
     * @param advert The advertisement to unlist
     */
    fun unlist(advert: Advert) {
        advert.deleted = true
        SneakyJobBoard.getDatabaseManager().updateAdvert(advert)
        adverts.remove(advert.uuid)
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
     * Gets all active invitations for a player.
     * @param player The player to get invitations for
     * @return List of active invitations
     */
    fun getActiveInvitationsForPlayer(player: Player): List<Invitation> {
        cleanupExpiredInvitations()
        return invitations.values.filter {
            it.advert.isOwnedBy(player)
        }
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
     * Dispatches a player to the specified advertisement.
     * @param invitation The invitation to dispatch to.
     * @param pl The player to be dispatched.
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
}

/**
 * Represents an invitation from a player responding to an advertisement.
 */
data class Invitation(
    val advert: Advert, val inviter: Player, val location: Location
) {
    val id: String = UUID.randomUUID().toString()
    val startTime: Long = System.currentTimeMillis()
    private val posterString = DisplayStrings.poster(inviter, inviter.name)
    private val displayStringLocation = DisplayStrings.location(inviter, location)

    /**
     * Creates an ItemStack representing this invitation in the UI.
     * @return The ItemStack for this invitation
     */
    fun createDisplayItem(): ItemStack {
        val itemStack = ItemStack(advert.iconMaterial ?: advert.category?.iconMaterial ?: Material.PAPER)
        val meta = itemStack.itemMeta

        advert.applyIconModel(meta)

        meta.displayName(TextUtility.convertToComponent("&a${advert.name}"))

        val lore = mutableListOf<String>()
        lore.add(posterString)
        lore.add("&eLocation: &b${displayStringLocation}")

        // Calculate time remaining
        val now = System.currentTimeMillis()
        val expireDuration = JobBoardSettings.INVITATION_EXPIRE_MILLIS
        val progress = (now - startTime).toDouble() / expireDuration.toDouble()
        val barLength = 10
        val filledBars = (barLength * (1.0 - progress)).toInt().coerceIn(0, barLength)
        val progressBar = "&a" + "█".repeat(filledBars) + "&7" + "█".repeat(barLength - filledBars)
        lore.add("&eTime remaining:")
        lore.add(progressBar)

        meta.lore(lore.map { TextUtility.convertToComponent(it) })

        // Set persistent data
        val container = meta.persistentDataContainer
        container.set(
            SneakyJobBoard.getAdvertManager().INVITATION_IDKEY, PersistentDataType.STRING, id
        )

        itemStack.itemMeta = meta
        return itemStack
    }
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

    /**
     * Returns the ItemStack that represents this advertisement, including metadata.
     * @return The item representing this advertisement.
     */
    fun getIconItem(): ItemStack {
        val itemStack = ItemStack(iconMaterial ?: category?.iconMaterial ?: Material.BARRIER)
        val meta = itemStack.itemMeta ?: return itemStack

        // Set item model, display name, and lore.
        applyIconModel(meta)

        meta.displayName(TextUtility.convertToComponent("&a${name}"))

        val lore = mutableListOf<String>()

        // Split the description into lines of a maximum length
        val descriptionLines = TextUtility.splitIntoLines(description, 30)

        // Add each line of the description to the lore
        for (line in descriptionLines) {
            lore.add("&e$line")
        }

        lore.add(posterString)
        lore.add("&7Click to send an invitation!")

        meta.lore(lore.map { TextUtility.convertToComponent(it) })

        // Set persistent data.
        val persistentData = meta.persistentDataContainer
        persistentData.set(SneakyJobBoard.getAdvertManager().IDKEY, PersistentDataType.STRING, uuid)

        itemStack.itemMeta = meta
        return itemStack
    }

    /**
     * Whether [viewer] may see this advert as their own and manage it: the same account, playing the character that
     * posted it. Legacy adverts without a character belong to every character of the account.
     */
    fun isOwnedBy(viewer: Player): Boolean =
        viewer.uniqueId == player.uniqueId && (characterUuid == null || characterUuid == Characters.uuidOf(viewer))

    /** Whether the poster is currently playing the character that posted this advert (always true for legacy ones). */
    fun isPostedByActiveCharacter(): Boolean = characterUuid == null || characterUuid == Characters.uuidOf(player)

    /** Applies the advert's own item model, or the category icon model when none was chosen. */
    internal fun applyIconModel(meta: ItemMeta) {
        val own = iconItemModel
        if (own != null) meta.setItemModel(own)
        else category?.iconModel?.let { ItemModelUtility.applyModel(meta, it, player) }
    }

    /** The advert's toast icon: material + item model, resolved like [getIconItem]. */
    internal fun toastIcon(): ToastIcon = ToastIcon(
        iconMaterial ?: category?.iconMaterial ?: Material.BARRIER,
        iconItemModel ?: category?.iconModel?.itemModel
    )
}
