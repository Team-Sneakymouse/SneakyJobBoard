# SneakyJobBoard

A Paper plugin for the LoM2 job board, persistent jobs, job history, adverts and invitations.

## Player feedback (no MagicSpells)

SneakyJobBoard casts no MagicSpells spells. What used to be force-cast spells is now native:

| Was (forced cast) | Now |
| --- | --- |
| `jobboard-menu-default` (MenuSpell) | `JobBoardMenu`: the `lom:jobboard` start screen; left half opens places, right half people, bottom-right slot closes. Open sound is `effects.menu-open`, title is `menu-title` |
| `jobboard-listed`, `jobboard-dispatch-self`, `jobboard-dispatch-self-offline`, `jobboard-dispatch-other`, `jobboard-invitation-received`, `advert-dispatch-other` | `effects.<step>` in config.yml (chat message, toast with the job/advert icon, sounds, waypoint), played by `JobBoardEffects`. Toasts and waypoints go through SneakyUtils `Toasts` and `Waypoints` |
| `item-jobListing-menu-30/60/90` (category picker) | `JobCategoryPicker`, opened by `/listjob` without a category (point the "Post New Job" button at `listjob [playerName]`). Layout, icons, duration and the history button are `job-category-picker` in config.yml |
| `jobboard-history-listing` (item cost) | Removed: listing a job no longer costs anything |

## Phone contract (do not break)

The SneakyMobile Job Board and Yellow Pages apps work on the same jobs and adverts as the map boards, `/jobboard` and the
advert menus: a job or advert posted in one place shows in the other. They drive this plugin by reflection.
SneakyMobile's `integration/JobBoards.java` finds methods by **name and argument count**. Keep these names and shapes:

- `SneakyJobBoard.Companion`: `getJobManager()`, `getJobCategoryManager()`, `getDatabaseManager()`
- `JobCategoryManager.getJobCategories()`: a `LinkedHashMap` in declared order
- `JobCategory`: `getName`, `getDescription`, `getIconMaterial`, `getIconModel` (its `getCustomModelData()` values; the
  first string is the stamp, e.g. `quest`), `getDurationOverrideMillis`
- `Job`: the public 7-argument constructor `(category, player: Player, location, durationMillis, tracking, persist,
  posterName)`, `setName`, `setDescription`, `setStartTime`, `getUuid`, `getName`, `getDescription`, `getCategory`,
  `getPosterName`, `getPlayer`, `getIconItem`, `getLocation`, `getStartTime`, `getDurationMillis`, `isOwnedBy(Player)`,
  `unlist(String, Boolean)`
- `JobManager`: `getJobs()`, `list(job, Boolean)`, `dispatch(String, Player)`; `DatabaseManager.listJob(job)`
- `util.ItemModelUtility` (Kotlin object, `INSTANCE`): `applyModel(meta, ItemModelDefinition, Player?)`

Yellow Pages (`integration/YellowPages.java`) uses, the same way:

- `SneakyJobBoard.Companion`: `getAdvertManager()`, `getAdvertCategoryManager()`
- `AdvertCategoryManager.getAdvertCategories()` (declared order); `AdvertCategory`: `getId`, `getName`, `getDescription`,
  `getIconModel` (`ItemModelDefinition.getItemModel`)
- `AdvertManager`: `getAdverts()` (what the advert board shows), `getAdvertsForPlayer(Player)` (the character's own),
  `getIcons()` (`IconData.getItemModel`), `getActiveInvitationsForPlayer(Player)`, and the actions, each returning null
  when done or a reason to show: `post(player, categoryId?, iconIndex, name, description)`, `edit(player, uuid, name,
  description)`, `setIcon(player, uuid, iconIndex)`, `setCategory(player, uuid, categoryId?)`, `setEnabled(player, uuid,
  Boolean)`, `delete(player, uuid)`, `invite(player, uuid)`, `accept(player, invitationId)`
- `Advert`: `getUuid`, `getName`, `getDescription`, `getCategory`, `getPosterString`, `getIconModelId`, `getEnabled`,
  `isOwnedBy(Player)`; `Invitation`: `getId`, `getAdvert`, `getInviterString`, `getLocationName`, `getLeftMillis`

`PhoneContractTest` checks these. Don't add another public method with the same name and argument count as one above.

## Ownership

- **Jobs** are owned by the account: `Job.isOwnedBy` matches the same online player, or a poster name equal to the
  player's account name (restored jobs only know the name).
- **Adverts** are owned by the character that posted them (`%sneakycharacters_character_uuid%`, read in
  `util/Characters.kt`). `posteruuid` stays the account UUID; `"posterCharacterUuid"` (V003) holds the character.
  Only that character sees the advert as its own, manages it and gets its invitations, and the board shows it only
  while the poster plays that character. Adverts from before V003 have a NULL character and belong to every
  character of the account.

## PostgreSQL persistence

Requires the **SneakyDB** Paper runtime and published API `2026.10.26-fd4e29e90ad0`. Connection credentials stay in SneakyDB. The consumer JAR does not bundle its API, PostgreSQL driver or connection pool.

See [the PostgreSQL migration/runbook](docs/postgresql-migration.md) before cutover, including operator-owned DDL/imports, trigger-based Discord/phone delivery, configuration migration, failure behavior and the in-game checklist. This repository does not execute a live migration or deploy services.

```text
DatabaseManager (Paper-thread snapshots / fenced UI callbacks)
  JobBoardRepository (readiness + read-only preflight + ordered parameterized SQL)
    SneakyDB -> lom.lom2_listed_jobs / lom.lom2_adverts
      operator-installed database triggers -> hooks durable delivery
```

All reads and updates use the **exact nonzero Paper backend listening port**, not the proxy port. A defensive numeric ownership check precedes job restoration, history deduplication/limits and advert loading. Zero/NULL/missing-port legacy records remain unowned. Legacy adverts require explicit operator backend assignment before becoming visible. Shared backends must have distinct listening ports.

Pre-boot ephemeral jobs and expired persistent jobs are ended during startup reconciliation; valid persistent jobs can restore on the current JVM boot as well. Shutdown removes local state without database end writes. History keeps the nine newest unique owned listings as fresh relisting templates. Adverts preserve categories, icons, edit/enable/soft-delete, invitations and dispatch, with the same ownership fencing as jobs.

## Build and tests

```sh
./gradlew build --max-workers=1 -Dorg.gradle.jvmargs='-Xmx512m -XX:ActiveProcessorCount=2' -Pkotlin.compiler.execution.strategy=in-process
```

Automated tests mock SneakyDB and Bukkit boundaries and exercise real repository SQL and manager/UI logic. They do not establish live database permissions, Paper loading or Discord/phone delivery.
