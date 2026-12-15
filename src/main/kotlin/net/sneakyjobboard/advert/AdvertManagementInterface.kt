package net.sneakyjobboard.advert

import net.sneakyjobboard.SneakyJobBoard
import net.sneakyjobboard.util.ItemModelUtility
import com.sneakyutils.util.TextUtility
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.inventory.ClickType
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryDragEvent
import com.sneakyutils.util.DisplayOnlyInventoryHolder
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack

/**
 * Interface for managing personal advertisements.
 * Provides options to edit, enable/disable, and delete advertisements.
 *
 * @property player The player managing their advertisements
 */
class AdvertManagementInterface(private val player: Player) : DisplayOnlyInventoryHolder {
    private val inventory: Inventory = createInventory()

    init {
        updateInventory()
    }

    override fun getInventory(): Inventory = inventory

    /**
     * Creates the base inventory for advertisement management.
     * Sizes the inventory based on the number of player's advertisements.
     * @return A new inventory with appropriate size and title
     */
    private fun createInventory(): Inventory {
        //val adverts = SneakyJobBoard.getAdvertManager().getAdvertsForPlayer(player)
        //val rows = ((adverts.size + 8) / 9).coerceIn(1, 6)
        return Bukkit.createInventory(this, 1 * 9, TextUtility.convertToComponent("&6Your Advertisements"))
    }

    /**
     * Updates the inventory with current advertisements.
     * Shows status indicators and available actions for each advertisement.
     */
    private fun updateInventory() {
        inventory.clear()

        // Add UI button
        inventory.setItem(0, ItemStack(Material.JIGSAW).apply {
            itemMeta = itemMeta?.also { meta ->
				ItemModelUtility.applyModel(meta, "lom:jobboard", "manage_ads")
				meta.setHideTooltip(true)
            }
        })

        // Add all adverts belonging to the player
        val adverts = SneakyJobBoard.getAdvertManager().getAdvertsForPlayer(player)
        adverts.take(CONTENT_SLOTS.size).forEachIndexed { index, advert ->
            val slot = CONTENT_SLOTS[index]
            val itemStack = if (advert.enabled) {
                advert.getIconItem().apply {
                    itemMeta = itemMeta?.also { meta ->
                        meta.lore(
                            listOf(
                                TextUtility.convertToComponent("&7Category: &e${advert.category?.name ?: "None"}"),
                                TextUtility.convertToComponent("&7Description:"),
                                *TextUtility.splitIntoLines(advert.description, 30).map {
                                    TextUtility.convertToComponent("&7$it")
                                }.toTypedArray(),
                                TextUtility.convertToComponent(""),
                                TextUtility.convertToComponent("&eClick to disable"),
                                TextUtility.convertToComponent("&ePress Q to delete"),
                                TextUtility.convertToComponent("&ePress F to edit")
                            )
                        )
                        // Store advert ID in persistent data
                        meta.persistentDataContainer.set(
                            SneakyJobBoard.getAdvertManager().IDKEY,
                            org.bukkit.persistence.PersistentDataType.STRING,
                            advert.uuid
                        )
                    }
                }
            } else {
                ItemStack(Material.RED_WOOL).apply {
                    itemMeta = itemMeta?.also { meta ->
                        meta.displayName(TextUtility.convertToComponent("&c${advert.name}"))
                        meta.lore(
                            listOf(
                                TextUtility.convertToComponent("&7Category: &e${advert.category?.name ?: "None"}"),
                                TextUtility.convertToComponent("&7Description:"),
                                *TextUtility.splitIntoLines(advert.description, 30).map {
                                    TextUtility.convertToComponent("&7$it")
                                }.toTypedArray(),
                                TextUtility.convertToComponent(""),
                                TextUtility.convertToComponent("&eClick to enable"),
                                TextUtility.convertToComponent("&ePress Q to delete"),
                                TextUtility.convertToComponent("&ePress F to edit")
                            )
                        )
                        // Store advert ID in persistent data
                        meta.persistentDataContainer.set(
                            SneakyJobBoard.getAdvertManager().IDKEY,
                            org.bukkit.persistence.PersistentDataType.STRING,
                            advert.uuid
                        )
                    }
                }
            }
            inventory.setItem(slot, itemStack)
        }
    }

    companion object {
        private val CONTENT_SLOTS = intArrayOf(4, 3, 5, 2, 6, 1, 7, 8)

        /**
         * Opens the management interface for a player.
         * @param player The player managing their advertisements
         */
        fun open(player: Player) {
            player.openInventory(AdvertManagementInterface(player).inventory)
        }
    }
}

/**
 * Handles inventory interaction events for the advertisement management interface.
 * Processes edit, enable/disable, and delete actions.
 */
class AdvertManagementListener : Listener {

    @EventHandler
    fun onInventoryClick(event: InventoryClickEvent) {
        val holder = event.inventory.holder
        if (holder !is AdvertManagementInterface) return

        event.isCancelled = true

        val clickedItem = event.currentItem ?: return
        val player = event.whoClicked as? Player ?: return

        val uuid = clickedItem.itemMeta?.persistentDataContainer?.get(
            SneakyJobBoard.getAdvertManager().IDKEY, org.bukkit.persistence.PersistentDataType.STRING
        ) ?: return

        val advert = SneakyJobBoard.getAdvertManager().getAdvert(uuid) ?: return
        if (!advert.isOwnedBy(player)) return

        when (event.click) {
            ClickType.LEFT -> {
                // Toggle enabled state
                advert.enabled = !advert.enabled
                SneakyJobBoard.getDatabaseManager().updateAdvert(advert)
                player.closeInventory()
                AdvertManagementInterface.open(player)
            }

            ClickType.DROP -> {
                // Mark as deleted
                SneakyJobBoard.getAdvertManager().unlist(advert)
                player.closeInventory()
                AdvertManagementInterface.open(player)
            }

            ClickType.SWAP_OFFHAND -> {
                // Open edit interface
                player.closeInventory()
                AdvertEditInterface.open(player, advert)
            }

            else -> {}
        }
    }

    @EventHandler
    fun onInventoryDrag(event: InventoryDragEvent) {
        if (event.inventory.holder is AdvertManagementInterface) {
            event.isCancelled = true
        }
    }
}
