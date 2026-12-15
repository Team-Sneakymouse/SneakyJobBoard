package net.sneakyjobboard.advert

import net.sneakyjobboard.SneakyJobBoard
import net.sneakyjobboard.util.ItemModelUtility
import com.sneakyutils.util.TextUtility
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.inventory.InventoryClickEvent
import com.sneakyutils.util.DisplayOnlyInventoryHolder
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.Material

/**
 * Interface for viewing and accepting advertisement invitations.
 * Shows active invitations with their remaining time and location.
 *
 * @property player The player viewing their invitations
 */
class AdvertInvitationInterface(private val player: Player) : DisplayOnlyInventoryHolder {
    private val invitations = SneakyJobBoard.getAdvertManager().getActiveInvitationsForPlayer(player)
    private val inventory: Inventory = createInventory()

    init {
        updateInventory()
    }

    override fun getInventory(): Inventory = inventory

    /**
     * Creates the base inventory for invitation display.
     * Sizes the inventory based on the number of active invitations.
     * @return A new inventory with appropriate size and title
     */
    private fun createInventory(): Inventory {
        // Calculate rows needed (9 slots per row)
        //val rows = ((invitations.size + 8) / 9).coerceIn(1, 6)
        return Bukkit.createInventory(this, 1 * 9, TextUtility.convertToComponent("&6Your Invitations"))
    }

    /**
     * Updates the inventory with current invitations.
     * Each invitation shows sender, location, and remaining time.
     */
    private fun updateInventory() {
        inventory.clear()
        invitations.take(CONTENT_SLOTS.size).forEachIndexed { index, invitation ->
            inventory.setItem(CONTENT_SLOTS[index], invitation.createDisplayItem())
        }

		// Add UI button
		inventory.setItem(0, ItemStack(Material.JIGSAW).apply {
			itemMeta = itemMeta?.also { meta ->
				ItemModelUtility.applyModel(meta, "lom:jobboard", "invitations")
				meta.setHideTooltip(true)
			}
		})
    }

    companion object {
        private val CONTENT_SLOTS = intArrayOf(4, 3, 5, 2, 6, 1, 7, 8)

        /**
         * Opens the invitation interface for a player.
         * @param player The player to show invitations to
         */
        fun open(player: Player) {
            val ui = AdvertInvitationInterface(player)
            player.openInventory(ui.inventory)
        }
    }
}

/**
 * Handles inventory interaction events for the invitation interface.
 * Processes invitation acceptance and prevents inventory manipulation.
 */
class AdvertInvitationListener : Listener {

    @EventHandler
    fun onInventoryClick(event: InventoryClickEvent) {
        val holder = event.inventory.holder
        if (holder !is AdvertInvitationInterface) return

        event.isCancelled = true

        val clickedItem = event.currentItem ?: return
        val player = event.whoClicked as? Player ?: return

        val invitationId = clickedItem.itemMeta?.persistentDataContainer?.get(
            SneakyJobBoard.getAdvertManager().INVITATION_IDKEY, PersistentDataType.STRING
        ) ?: return

        val invitation = SneakyJobBoard.getAdvertManager().getInvitation(invitationId) ?: return
        if (!invitation.advert.isOwnedBy(player)) return

        player.closeInventory()

        SneakyJobBoard.getAdvertManager().dispatch(invitation)
    }

}
