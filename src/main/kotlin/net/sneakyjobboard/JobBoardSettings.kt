package net.sneakyjobboard

import org.bukkit.Material

/**
 * Every SneakyJobBoard setting, hard-coded (team rule: no config.yml in our plugins). The values are the live server's
 * former `plugins/SneakyJobBoard/config.yml` as of 2026-12-14 (dev was identical), in the same order. Settings that only
 * the retired map boards, `/jobboard` menu, job category picker and Dynmap markers used were dropped with them.
 *
 * Change a value here, then commit and push: that is how it reaches the servers.
 */
object JobBoardSettings {

    /** Poster line under a job or advert. PlaceholderAPI is applied for the poster; `[playerName]` works without it. */
    const val POSTER_STRING = "&eFrom: &b%sneakycharacters_character_name_noformat%"

    /** How long an advert invitation stays open, in milliseconds. */
    const val INVITATION_EXPIRE_MILLIS = 300000L

    /** PostgreSQL schema holding the job board tables (operator-provisioned; see docs/postgresql-migration.md). */
    const val DATABASE_SCHEMA = "lom"

    /** Poster display string stored with a job. PlaceholderAPI is applied; `[playerName]` works without it. */
    const val DATABASE_POSTER = "From: %sneakycharacters_character_name_noformat%"

    /**
     * Location display string stored with a job and shown in the "job listed" message and on invitations.
     * PlaceholderAPI is applied; `[x]`, `[y]`, `[z]` work without it.
     */
    const val DATABASE_LOCATION = "%sneakyplots_district_name%"

    /**
     * Job categories, in order (the phone's category picker keeps this order). `customModelData` strings are applied
     * on top of the item model; SneakyMobile reads the first string as the category's stamp (quest, beer, ...).
     */
    val JOB_CATEGORIES: List<JobCategorySpec> = listOf(
        JobCategorySpec(
            "quest_request", "Quest Request",
            "A fellow citizens requires assistance and is willing to pay!",
            Material.JIGSAW, "lom:jobboard", listOf("quest"),
            "https://github.com/Team-Sneakymouse/resourcepacks/blob/main/lom/assets/lom/textures/item/icons/map/map-quest.png?raw=true"
        ),
        JobCategorySpec(
            "tavern", "Tavern Open",
            "Settle down with a hydrating beverage or a nice meal.",
            Material.JIGSAW, "lom:jobboard", listOf("beer"),
            "https://raw.githubusercontent.com/Team-Sneakymouse/resourcepacks/refs/heads/main/lom/assets/lom/textures/item/icons/map/map-beer.png"
        ),
        JobCategorySpec(
            "fishing_spot", "Fishing Spot",
            "Calling all fisherman!",
            Material.JIGSAW, "lom:jobboard", listOf("fishing"),
            "https://raw.githubusercontent.com/Team-Sneakymouse/resourcepacks/refs/heads/main/lom/assets/lom/textures/item/icons/map/map-fishing.png"
        ),
        JobCategorySpec(
            "store", "Shop Open",
            "An exciting store is open for business.",
            Material.JIGSAW, "lom:jobboard", listOf("chest"),
            "https://raw.githubusercontent.com/Team-Sneakymouse/resourcepacks/refs/heads/main/lom/assets/lom/textures/item/icons/map/chest_icon.png",
            durationOverrideMillis = 999999999999999999L
        ),
        JobCategorySpec(
            "blacksmith", "Blacksmith for Hire",
            "A local blacksmith is looking for work.",
            Material.JIGSAW, "lom:jobboard", listOf("hammer"),
            "https://raw.githubusercontent.com/Team-Sneakymouse/resourcepacks/refs/heads/main/lom/assets/lom/textures/item/icons/map/hammer_icon.png"
        ),
        JobCategorySpec(
            "rare_merchant", "Rare Merchant",
            "A merchant who is selling rare items is around.",
            Material.JIGSAW, "lom:jobboard", listOf("jewels"),
            "https://raw.githubusercontent.com/Team-Sneakymouse/resourcepacks/refs/heads/main/lom/assets/lom/textures/item/icons/map/jewels_icon.png"
        ),
        JobCategorySpec(
            "holy_event", "Holy Event",
            "A holy or Grand Paladin Order event is taking place.",
            Material.JIGSAW, "lom:jobboard", listOf("holy"),
            "https://raw.githubusercontent.com/Team-Sneakymouse/resourcepacks/refs/heads/main/lom/assets/lom/textures/item/icons/map/map-holy.png"
        ),
        JobCategorySpec(
            "demon_gathering", "Demonic Gathering",
            "A demonic gathering is currently underway.",
            Material.JIGSAW, "lom:jobboard", listOf("demon"),
            "https://raw.githubusercontent.com/Team-Sneakymouse/resourcepacks/refs/heads/main/lom/assets/lom/textures/item/icons/map/map-demon.png"
        ),
        JobCategorySpec(
            "combat", "Combat Training",
            "Squires and Knights have gathered for some training.",
            Material.JIGSAW, "lom:jobboard", listOf("combat"),
            "https://raw.githubusercontent.com/Team-Sneakymouse/resourcepacks/refs/heads/main/lom/assets/lom/textures/item/icons/map/map-combat.png"
        ),
        JobCategorySpec(
            "birthday", "Birthday Party",
            "A birthday celebration is underway!",
            Material.JIGSAW, "lom:jobboard", listOf("birthday"),
            "https://raw.githubusercontent.com/Team-Sneakymouse/resourcepacks/refs/heads/main/lom/assets/lom/textures/item/icons/map/map-birthday.png"
        ),
        JobCategorySpec(
            "arcane_event", "Arcane Event",
            "An arcane magical event is occuring in the area!",
            Material.JIGSAW, "lom:jobboard", listOf("arcane"),
            "https://raw.githubusercontent.com/Team-Sneakymouse/resourcepacks/refs/heads/main/lom/assets/lom/textures/item/icons/map/arcane_icon.png"
        ),
        JobCategorySpec(
            "dark_event", "Darkness Ritual",
            "An darkness magical event is occuring in the area!",
            Material.JIGSAW, "lom:jobboard", listOf("dark"),
            "https://raw.githubusercontent.com/Team-Sneakymouse/resourcepacks/refs/heads/main/lom/assets/lom/textures/item/icons/map/dark_icon.png"
        ),
        JobCategorySpec(
            "earth_event", "Earthen Ritual",
            "An earthen ritual is occuring in the area!",
            Material.JIGSAW, "lom:jobboard", listOf("earth"),
            "https://raw.githubusercontent.com/Team-Sneakymouse/resourcepacks/refs/heads/main/lom/assets/lom/textures/item/icons/map/earth_icon.png"
        ),
        JobCategorySpec(
            "fire_event", "Fire Gathering",
            "An firey magical event is occuring in the area!",
            Material.JIGSAW, "lom:jobboard", listOf("fire"),
            "https://raw.githubusercontent.com/Team-Sneakymouse/resourcepacks/refs/heads/main/lom/assets/lom/textures/item/icons/map/fire_icon.png"
        ),
        JobCategorySpec(
            "light_event", "Light Event",
            "A gathering of light worshiping is occuring in the area!",
            Material.JIGSAW, "lom:jobboard", listOf("light"),
            "https://raw.githubusercontent.com/Team-Sneakymouse/resourcepacks/refs/heads/main/lom/assets/lom/textures/item/icons/map/light_icon.png"
        ),
        JobCategorySpec(
            "water_event", "Water Event",
            "A gathering of water worshiping is occuring in the area!",
            Material.JIGSAW, "lom:jobboard", listOf("water"),
            "https://raw.githubusercontent.com/Team-Sneakymouse/resourcepacks/refs/heads/main/lom/assets/lom/textures/item/icons/map/water_icon.png"
        ),
        JobCategorySpec(
            "mining", "Mining Job",
            "A prospector is looking to hire more miners.",
            Material.JIGSAW, "lom:jobboard", listOf("pickaxe"),
            "https://raw.githubusercontent.com/Team-Sneakymouse/resourcepacks/refs/heads/main/lom/assets/lom/textures/item/icons/map/pickaxe_icon.png"
        ),
    )

    /** Advert categories, in order. */
    val ADVERT_CATEGORIES: List<AdvertCategorySpec> = listOf(
        AdvertCategorySpec("medical", "Medical", "Physical and mental health services.", Material.JIGSAW, "lom:icons/grayscale/1111"),
    )

    /** Icons offered when posting an advert: carrier material -> item models shown on it, in order. */
    val ADVERT_ICONS: Map<Material, List<String>> = linkedMapOf(
        Material.RED_STAINED_GLASS_PANE to listOf(
            "lom:icons/jobboard/bluefist",
            "lom:icons/jobboard/blueharp",
            "lom:icons/jobboard/bluemagic",
            "lom:icons/jobboard/bluestaff",
            "lom:icons/jobboard/blueswords",
            "lom:icons/jobboard/goldswords",
            "lom:icons/jobboard/grayaxe",
            "lom:icons/jobboard/graygear",
            "lom:icons/jobboard/greenarchery",
            "lom:icons/jobboard/greendemon",
            "lom:icons/jobboard/greenharp",
            "lom:icons/jobboard/greenheal",
            "lom:icons/jobboard/greenstaff",
            "lom:icons/jobboard/pinkflower",
            "lom:icons/jobboard/purplefist",
            "lom:icons/jobboard/purplemagic",
            "lom:icons/jobboard/redaxe",
            "lom:icons/jobboard/reddemon",
            "lom:icons/jobboard/redflower",
            "lom:icons/jobboard/redgear",
            "lom:icons/jobboard/wingedhelmet",
            "lom:icons/jobboard/yellowarchery",
            "lom:icons/jobboard/yellowheal",
            "lom:icons/jobboard/yellowswords",
        ),
    )

    /**
     * Extra buttons on the advert board. `consoleCommand` runs as the console with `[playerName]` replaced by the
     * clicker's name; a button with an empty name has no tooltip.
     */
    val ADVERT_BOARD_BUTTONS: List<AdvertBoardButtonSpec> = listOf(
        AdvertBoardButtonSpec(
            "gui", slot = 0, name = "", description = "", material = Material.JIGSAW,
            itemModel = "lom:jobboard", customModelData = listOf("people"), consoleCommand = null
        ),
        AdvertBoardButtonSpec(
            "manage-adverts", slot = 6, name = "&aManage Adverts", description = "&eManage your service adverts.", material = Material.ANVIL,
            itemModel = null, customModelData = emptyList(), consoleCommand = "manageadverts [playerName]"
        ),
        AdvertBoardButtonSpec(
            "invitations", slot = 7, name = "&aInvitations", description = "&eView your received invitations.", material = Material.PAPER,
            itemModel = null, customModelData = emptyList(), consoleCommand = "invitations [playerName]"
        ),
        AdvertBoardButtonSpec(
            "list-advert", slot = 8, name = "&aPost New Advert", description = "&ePost a new service advert.", material = Material.RABBIT_FOOT,
            itemModel = "lom:items/scroll3", customModelData = emptyList(), consoleCommand = "listadvert [playerName]"
        ),
    )

    /**
     * What a player sees at each step (see [JobBoardEffects]). A step can have a chat `message`, a `toast` (keep player
     * names out of toast text: each distinct text is one hidden advancement), `sounds` and a SneakyUtils `waypoint`
     * path style. Every step gets `%player%`.
     */
    val EFFECTS: Map<String, EffectSpec> = mapOf(
        JobBoardEffects.JOB_LISTED to EffectSpec(
            message = "&eA &3%category% &ewas listed in &3%location%&e.",
            toast = "&eA &3%category% &ewas listed in &3%location%&e."
        ),
        JobBoardEffects.DISPATCHED_SELF to EffectSpec(
            message = "&eJob accepted. Navigation started. &3`/cancelpath`&e to cancel.",
            waypoint = "paladin"
        ),
        JobBoardEffects.DISPATCHED_SELF_OFFLINE to EffectSpec(
            message = "&4The navigation was started, but the player that listed this job is currently offline. &3`/cancelpath`&4 to cancel.",
            waypoint = "paladin"
        ),
        JobBoardEffects.JOB_DISPATCHED_OTHER to EffectSpec(
            message = "&eA player has accepted your job listing.",
            toast = "&eA player has accepted your job listing."
        ),
        JobBoardEffects.INVITATION_RECEIVED to EffectSpec(
            message = "&eYou have received an invitation. Use &3`/invitations`&e to check.",
            toast = "&eYou have received an invitation."
        ),
        JobBoardEffects.ADVERT_DISPATCHED_OTHER to EffectSpec(
            message = "&eA player has accepted your advert invitation.",
            toast = "&eA player has accepted your advert invitation."
        ),
    )
}

/** A job category as configured; [net.sneakyjobboard.job.JobCategoryManager] turns it into a [net.sneakyjobboard.job.JobCategory]. */
data class JobCategorySpec(
    val id: String,
    val name: String,
    val description: String,
    val iconMaterial: Material,
    val iconItemModel: String?,
    val iconCustomModelData: List<String>,
    val discordEmbedIcon: String,
    /** When set, jobs in this category always list for this many milliseconds. */
    val durationOverrideMillis: Long? = null,
)

/** An advert category as configured. */
data class AdvertCategorySpec(
    val id: String,
    val name: String,
    val description: String,
    val iconMaterial: Material,
    val iconItemModel: String?,
)

/** An extra advert board button. */
data class AdvertBoardButtonSpec(
    val id: String,
    val slot: Int,
    val name: String,
    val description: String,
    val material: Material,
    val itemModel: String?,
    val customModelData: List<String>,
    val consoleCommand: String?,
)

/** One effects step. */
data class EffectSpec(
    val message: String? = null,
    val toast: String? = null,
    val sounds: List<SoundSpec> = emptyList(),
    val waypoint: String? = null,
)

/** A sound only the effect's player hears. */
data class SoundSpec(val sound: String, val volume: Float = 1f, val pitch: Float = 1f)
