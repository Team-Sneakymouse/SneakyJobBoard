# SneakyJobBoard

The LoM2 job board backend. Jobs are shown, posted, accepted and taken down only in the **SneakyMobile Job Board app**
(phone), which drives this plugin by reflection. The plugin owns the job data: categories, the live job list with
expiry, PostgreSQL persistence (and through it Discord/phone delivery), startup restoration, dispatch effects and
PlaceholderAPI placeholders. Player **adverts** and invitations also live here and still have their own chest GUIs
until the phone gets an adverts app.

The in-world map boards, the `/jobboard` start screen, `/listjob`, `/unlistjob`, `/jobhistory` (with the job category
picker and job history) and the Dynmap markers were retired on 2026-12-14.

## Commands

| Command | Does |
| --- | --- |
| `/adverts` | Opens the advert board (was `/jobboard people`) |
| `/listadvert` | Posts an advert: icon picker, then a title/description dialog |
| `/manageadverts` | Enable/disable, delete or edit your adverts |
| `/invitations` | Invitations other players sent through your adverts |

Each needs `sneakyjobboard.command.<name>`. From the console the first argument names the player.

Placeholders: `%sneakyjobboard_listed_jobs%`, `%sneakyjobboard_listed_adverts%`.

## Settings

There is no config.yml (team rule). Every setting is hard-coded in
[`JobBoardSettings.kt`](src/main/kotlin/net/sneakyjobboard/JobBoardSettings.kt), seeded from the live config of
2026-12-14: job categories (in order), advert categories, advert icons, advert board buttons, effects (chat, toast,
sound, waypoint per step), the poster/location display strings, the database schema and the invitation expiry. Change
a value there and push; the plugin writes nothing to its data folder.

## Phone contract (do not break)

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

`PhoneContractTest` checks these. Don't add another public method with the same name and argument count as one above.

## Ownership

- **Jobs** are owned by the account: `Job.isOwnedBy` matches the same online player, or a poster name equal to the
  player's account name (restored jobs only know the name).
- **Adverts** are owned by the character that posted them (`%sneakycharacters_character_uuid%`, read in
  `util/Characters.kt`). `posteruuid` stays the account UUID; `"posterCharacterUuid"` (V003) holds the character.
  Only that character sees the advert as its own, manages it and gets its invitations, and the board shows it only
  while the poster plays that character. Adverts from before V003 have a NULL character and belong to every
  character of the account.

## Player feedback (no MagicSpells)

What used to be force-cast spells (`jobboard-listed`, `jobboard-dispatch-self`, `jobboard-dispatch-self-offline`,
`jobboard-dispatch-other`, `jobboard-invitation-received`, `advert-dispatch-other`) is `JobBoardSettings.EFFECTS`,
played by `JobBoardEffects` through SneakyUtils `Toasts` and `Waypoints`.

## PostgreSQL persistence

Requires the **SneakyDB** Paper runtime (`sneakydb-api`, see `build.gradle.kts`). Connection credentials stay in
SneakyDB. Schema changes are SneakyDB migrations in `src/resources/db/migrations/`; see
[the migrations spec](docs/specs/sneakydb-migrations.md) and [the PostgreSQL runbook](docs/postgresql-migration.md).

```text
DatabaseManager (Paper-thread snapshots / fenced callbacks)
  JobBoardRepository (readiness + read-only preflight + ordered parameterized SQL)
    SneakyDB -> lom.lom2_listed_jobs / lom.lom2_adverts
      database triggers -> outbox -> hooks Discord/phone delivery
```

All reads and updates use the **exact nonzero Paper backend listening port**, not the proxy port. Zero/NULL/missing
port records remain unowned. Pre-boot ephemeral jobs and expired persistent jobs are ended during startup
reconciliation; valid persistent jobs restore. Shutdown removes local state without database end writes.

## Build and tests

```sh
./gradlew check
```

`./gradlew postgresTest` applies the migrations to a PostgreSQL in Docker (Testcontainers). Automated tests mock
SneakyDB and Bukkit; they do not establish live database permissions, Paper loading or Discord/phone delivery.
