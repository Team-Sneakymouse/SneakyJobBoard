package net.sneakyjobboard.advert

import me.clip.placeholderapi.PlaceholderAPI
import net.sneakyjobboard.SneakyJobBoard
import net.sneakyjobboard.util.Characters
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
 *
 * The SneakyMobile Yellow Pages app calls the public methods below by reflection, next to the chest menus (README
 * "Phone contract"; `PhoneContractTest` guards the names). Every phone action takes the acting [Player] and returns
 * null when it was done, or a short reason shown on the phone when it wasn't. Server thread only.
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

    /** The icons an advert can have (`advert-icons`), in config order; phone actions pick one by index. */
    fun getIcons(): List<AdvertIconSelector.IconData> = AdvertIconSelector.configuredIcons()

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
        val expireDuration = invitationExpireMillis()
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

    // ------------------------------------------------------------------ phone actions (Yellow Pages)

    /** The advert [uuid] if [player]'s current character owns it and it is still listed. */
    private fun owned(player: Player, uuid: String): Advert? =
        adverts[uuid]?.takeIf { it.isOwnedBy(player) && !it.deleted }

    /**
     * Posts a new advert for [player]'s current character, in category [categoryId] (null or unknown: no category),
     * with icon [iconIndex] of [getIcons]. Refused past [MAX_ADVERTS] adverts.
     */
    fun post(player: Player, categoryId: String?, iconIndex: Int, name: String, description: String): String? {
        if (!player.isOnline) return "You're not online"
        if (getAdvertsForPlayer(player).size >= MAX_ADVERTS)
            return "You can only have ${MAX_ADVERTS} adverts"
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
     * poster can accept for `invitation-expire-duration`. Not to an advert of their own account.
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
        /** How many adverts one character may have (enabled or not). */
        const val MAX_ADVERTS = 8

        /** How long an invitation stays open (`invitation-expire-duration`), in milliseconds. */
        internal fun invitationExpireMillis(): Long =
            SneakyJobBoard.getInstance().config.getLong("invitation-expire-duration", 300000)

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
    /** Who sent it (`poster-string` for the inviter's character, at the time). */
    val inviterString: String = if (SneakyJobBoard.isPapiActive()) PlaceholderAPI.setPlaceholders(
        inviter,
        SneakyJobBoard.getInstance().getConfig().getString("poster-string") ?: "&eFrom: &b[playerName]"
    ).replace("[playerName]", inviter.name) else (SneakyJobBoard.getInstance().getConfig().getString("poster-string")
        ?: "&eFrom: &b[playerName]").replace("[playerName]", inviter.name)
    /** Where the inviter stood (`database-location`, e.g. the district). */
    val locationName: String =
        (SneakyJobBoard.getInstance().getConfig().getString("database-location") ?: "[x],[y],[z]").replace(
            "[x]", location.blockX.toString()
        ).replace("[y]", location.blockY.toString()).replace("[z]", location.blockZ.toString()).let {
            if (SneakyJobBoard.isPapiActive()) PlaceholderAPI.setPlaceholders(inviter, it).replace("none", "Moonwell Pass") else it
        }
    /** Milliseconds until it expires (`invitation-expire-duration` after it was sent). */
    val leftMillis: Long get() = startTime + AdvertManager.invitationExpireMillis() - System.currentTimeMillis()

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
        lore.add(inviterString)
        lore.add("&eLocation: &b${locationName}")

        // Calculate time remaining
        val now = System.currentTimeMillis()
        val expireDuration = AdvertManager.invitationExpireMillis()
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
    var posterString: String = if (SneakyJobBoard.isPapiActive()) PlaceholderAPI.setPlaceholders(
        player,
        SneakyJobBoard.getInstance().getConfig().getString("poster-string") ?: "&eFrom: &b[playerName]"
    ).replace("[playerName]", player.name) else (SneakyJobBoard.getInstance().getConfig().getString("poster-string")
        ?: "&eFrom: &b[playerName]").replace("[playerName]", player.name)
    var iconMaterial: Material? = null
    /** Item model shown on [iconMaterial]; null falls back to the category's icon model. */
    var iconItemModel: NamespacedKey? = null
    var enabled: Boolean = true
    var deleted: Boolean = false

    /** The item model the advert shows: its own, else its category's, or null. */
    val iconModelId: String? get() = (iconItemModel ?: category?.iconModel?.itemModel)?.toString()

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
