# Myotus

Myotus is an Applied Energistics 2 addon and integration library. It exposes terminal configuration tabs, item-backed terminal upgrade hooks, a shared creative tab, annotation-driven commands, optional-integration metadata, and raw-XP planning/payment helpers.

For players, install the normal Myotus mod JAR together with AE2 and the matching Minecraft loader. The `api` JAR is for compiling addons, not for a `mods` folder.

## Versions in this checkout

These are build inputs from the linked `gradle.properties` files, not a claim that every version is available from a remote Maven repository or a mod download site.

| Module | Minecraft | Loader build | Java | AE2 build | Myotus version |
| --- | --- | --- | --- | --- | --- |
| [forge-1-20-1](forge-1-20-1/gradle.properties) | 1.20.1 | Forge 47.4.17 | 17 | 15.4.10 | [15.2.0](docs/releases/1.20.1-15.2.0.md) |
| [neoforge-1-21-1](neoforge-1-21-1/gradle.properties) | 1.21.1 | NeoForge 21.1.219 | 21 | 19.2.17 | [19.2.0](docs/releases/1.21.1-19.2.0.md) |
| [neoforge-26-1-2](neoforge-26-1-2/gradle.properties) | 26.1.2 | NeoForge 26.1.2.97 | 25 | 26.1.10-beta | [26.2.0](docs/releases/26.1.2-26.2.0.md) |

The root Gradle 8.14 build includes `common`, Forge 1.20.1, NeoForge 1.21.1, and a NeoForge 26.1.2 proxy project. Root `build` builds all three mod versions; 26.1.2 tasks are forwarded to the module's Gradle 9.2.1 wrapper, which selects Java 25. Run the root build itself on Java 17 or 21, not Java 25.

The Forge 1.20.1 and NeoForge 1.21.1 wrappers also work from their module directories: they use the parent settings and select that module's tasks. The 26.1.2 directory remains a native standalone Gradle build; keep it as a separate IntelliJ Gradle link for the real 26.1.2 source model. The root proxy is only a task entry point.

The shared source tree has four roots:

| Path under `common/src` | Contents |
| --- | --- |
| `main/java` | Java 17 logic without Minecraft or AE2 dependencies |
| `main/resources` | Shared assets, guides and data, including both loot table directory names |
| `test/java` | Unit tests for shared logic |
| `gameTest/resources` | Fixtures for the development-only GameTest mod |

Minecraft, AE2 and optional-mod bindings live in each version's `src/main/java`.
Loader resources override shared files at the same path. Resource sync packages
`data/myotus/loot_tables/` on Forge 1.20.1 and `data/myotus/loot_table/` on
NeoForge 1.21.1 and 26.1.2. Forge uses its own scrollbar textures; the two
NeoForge versions share the textures in `common/src/main/resources`.

## Floating GUI API

Use [FloatingPanel and FloatingPanels](docs/floating-gui.md) to attach client-only overlays
to regular container screens. The guide covers fixed and adaptive placement, drag and snap,
per-menu offsets, input, recipe viewer exclusions, and the existing AE2 terminal widget API.

## Experience-fluid conversion

The default `MyotusAPI.experience()` storage/payment overloads use XP-fluid tags and
`myotus-server.toml` (restart the world/server after editing). Forge 1.20.1 stores it
in the world's `serverconfig` directory. These NeoForge versions use `config` by default,
with an existing world-specific `serverconfig` file taking precedence:

```toml
[experience]
defaultFluidMbPerExperience = 20
fluidMbPerExperienceOverrides = ["create_enchantment_industry:experience=1"]
```

Amounts are mB per **raw XP point**, not levels. Sophisticated Core and Mob Grinding
Utils use 20; Create: Enchantment Industry's normal experience fluid uses 1.
An override also recognizes an untagged fluid by exact registry ID. Later duplicate
IDs win; an empty list removes all exceptions. Other modpack-specific rates belong
in this list, not in addon-side hardcoded fluid adapters.

Existing `fluidStorage(matcher, rate)` and `taggedFluidStorage(rate)` retain their
explicit fixed rates. Addons needing an explicit adapter list can obtain a fresh
`configuredFluidStorage()` snapshot. Equal-rate fluids can combine partial amounts;
different-rate fractions are not pooled, and incomplete XP remains in storage.
The new configuration is server-authoritative and synchronized to clients.

Source references: [Sophisticated Core](https://github.com/P3pp3rF1y/SophisticatedCore/blob/1.21.x/src/main/java/net/p3pp3rf1y/sophisticatedcore/util/XpHelper.java),
[Mob Grinding Utils](https://github.com/vadis365/Mob-Grinding-Utils/blob/MC1.20.1-forge/MobGrindingUtils/MobGrindingUtils/src/main/java/mob_grinding_utils/tile/TileEntityXPTap.java),
[Create: Enchantment Industry](https://github.com/DragonsPlusMinecraft/CreateEnchantmentIndustry/blob/1.21.1/6.0.0-dev/src/main/java/plus/dragons/createenchantmentindustry/common/fluids/experience/ExperienceHelper.java).

## Inventory sorting blacklist

Mark a menu class with `@MyoSortBlacklist` to exclude it from supported inventory
sorting mods. An abstract base menu also covers its unannotated subclasses,
including subclasses supplied by other mods:

```java
import me.myogoo.myotus.api.annotation.MyoSortBlacklist;

@MyoSortBlacklist
public abstract class ExampleTerminalMenu extends AbstractContainerMenu {
    // Existing menu implementation.
}
```

This is available on all three version lines and does not require AE2 menu
inheritance. Prefer annotating Minecraft's `AbstractContainerMenu` subclasses:
server integrations check the menu, and client integrations check the screen's
menu as well. You can also annotate a `Screen` subclass for a client-only opt-out.
A screen annotation alone cannot protect against server-side sorting. Interfaces
and composed annotations do not propagate the marker.

- Inventory Tweaks Refoxed (`invtweaks`): Myotus discovers marked menus, screens,
  and their subclasses from mod scan metadata, then sends escaped, exact class-name
  patterns through `blacklist-screen` IMC during mod loading. No target classes
  are loaded, so screen annotations are safe to discover on a dedicated server.
- Inventory Sorter (`inventorysorter`): when a marked menu opens on the server,
  Myotus adds its registered menu-type ID to the sorter's runtime blacklist.
  This covers every menu sharing that type ID and does not modify its config file.
  Menus without a registered type cannot use this integration.
- Inventory Profiles Next (`inventoryprofilesnext`): optional client mixins suppress
  its injected widgets and block normal, row, and column sorting, including hotkeys.
  They check the actual menu and active screen without changing IPN's shared hint
  or menu-class caches. This does not disable unrelated background IPN features.
- Inventory Essentials (`inventoryessentials`): Myotus directly registers discovered
  class names through `InventoryEssentialsIgnores`. This uses its full-screen ignore
  behavior, so other Inventory Essentials actions on that screen are disabled too.

Inventory Sorter integration targets Forge 23.0.11, NeoForge 1.21.1 24.0.20,
and NeoForge 26.1.2 24.0.31. The 1.21.1 build uses an optional accessor mixin
because that release does not expose the blacklist through a public method.

The new client integrations support these minimum versions (when installed):

| Minecraft | Inventory Profiles Next | Inventory Essentials |
|---|---|---|
| 1.20.1 Forge | 1.10.20 | 8.2.19 |
| 1.21.1 NeoForge | 2.2.5 | 21.1.20 |
| 26.1.2 NeoForge | 2.3.8 | 26.1.2.7 |

These are Myotus's verified support baselines, not claims about when the upstream
APIs were first introduced. Older installed versions require an update; the mod
metadata reports that dependency mismatch rather than relying on failing mixins.
None of these sorting mods or their libraries are bundled or required to install
Myotus. Inventory Sorter must have Myotus on the server; IPN and Inventory Essentials
need it on the client. Inventory Tweaks Refoxed needs Myotus on the side running its
checks. Other sorting mods, such as Quark and ClientSort, are not covered.

## Developer documentation

- [Compile against a local build](#compile-against-a-local-build) and [public entry points](#public-entry-points).
- [Floating GUI](docs/floating-gui.md): placement, persistence and client input.
- [Terminal width mode](docs/terminal-width-mode.md): sizing and wide screen styles.
- [Build and verification](#build): wrappers, GameTests and client smoke checks.

## Public entry points

```java
import me.myogoo.myotus.api.MyotusAPI;
import me.myogoo.myotus.api.experience.ExperienceMath;

// Balances and cost are raw vanilla XP points, not levels or mB.
var plan = MyotusAPI.experience().plan(
        75, new ExperienceMath.ExperienceAmounts(30, 40, 50));
boolean payable = plan.canPay(); // true: 30 player + 40 fluid + 5 Applied Experienced
```

| Entry point / package | Purpose |
| --- | --- |
| `MyotusAPI.get()`, `tryGet()`, `isInitialized()` | Access/check the runtime `IMyotusAPI` instance |
| `MyotusAPI.integrations()` | Query registered and active `@MyoMod` integrations |
| `MyotusAPI.configTabs()` | Register client-only `MyoConfigTab` definitions |
| `MyotusAPI.creativeTabs()` | Register item/stack suppliers for the shared creative tab |
| `MyotusAPI.terminalCards()` / `ITerminalCard` | Card queries and server-side menu callbacks |
| `MyotusAPI.terminalUpgrades()` / `ITerminalUpgradeCard` | Deprecated upgrade-card API; retained on all three versions |
| `MyotusAPI.terminalModules()` / `MyotusAPI.Client.registerTerminalModule` | Permanent module slots, client widgets, and recipe-transfer targets |
| `MyotusAPI.experience()` / `api.experience` | XP math, pure plans, powered ME extraction, and server-side payment |
| `me.myogoo.ssec.api.command` / `CommandRegistrar` | SSEC command declarations and argument adapters |
| `api.recipe` / `api.datagen` | Table recipe adapters and loader-specific resource conditions |
| `MyotusAPI.Client.Widgets` | Client-only key-binding button factories |
| `MyotusAPI.network()` / `api.wt.AddTerminalEvent` | Forge 1.20.1-only networking and AE2WTLib registration hooks |

Register runtime contributions after Myotus initialization. `tryGet()` reports current state; it does not defer a callback until initialization. Keep config tabs, widgets, and optional-mod class references in appropriately isolated code.

On all three version lines, commands use the standalone SSEC library.
**Breaking change for command addons:** `MyotusAPI.commands()`, `IMyotusAPI.commands()`,
and the legacy `@MyoCommand`, `@MyoExecute`, `@MyoArgument`, `@MyoAlias`, and
`@MyoPermission` annotations have been removed. Migrate to SSEC and recompile. New declarations use
`me.myogoo.ssec.api.command.SSCommand`, `SSCExecute`, `SSCArgument`, `SSCAlias`,
and `SSCPermission`, with `me.myogoo.ssec.api.command.permission.PermissionLevel`.
Register argument adapters through `me.myogoo.ssec.command.CommandRegistrar`.
The old command helper types and `MyoDebug` are no longer part of the API.

Myotus discovers `@SSCommand` in its own mod file and mod files that declare a
dependency on `myotus` in loader metadata. It does not register commands from
unrelated mods that happen to bundle SSEC. A mod file containing multiple mod
IDs is scanned once if any one of them qualifies.

Source builds resolve `me.myogoo:ssec-commands-<mc>:<mc>+0.1` from Maven Central.
Forge 1.20.1 uses the Mojang-mapped `dev` classifier for development and embeds the SRG main JAR.
Players do not install SSEC separately.
The embedded dependency still accepts `1.0.0` so older mods bundling the same command API can load alongside Myotus.

### Terminal module addons

The module API first ships in 15.2.0 / 19.2.0 / 26.2.0. If you used a development
build, check both your Gradle dependency and your loader's version range. A minimum
of `x.3.x-SNAPSHOT` excludes the corresponding `x.2.0` release.

Recompile the addon and update its Myotus dependency on both sides. Register the card once in
common setup, after item registration. Use the same card in client setup; the context supplies
the actual ME menu and the exact slot semantic from common registration.

```java
// Common setup (enqueueWork)
MyotusAPI.terminalModules().register(gearCard, GEAR_SLOTS, new GearProvider());
MyotusAPI.terminalModules().register(restockCard); // no native slots

// Client setup (enqueueWork)
MyotusAPI.Client.registerTerminalModule(gearCard,
        ctx -> new GearPanel(ctx.menu(), ctx.requireSemantic()));
MyotusAPI.Client.registerTerminalModule(restockCard, ctx -> new RestockPanel(ctx.menu()));
```

- Replace `registerSlots` with `register`. The two-argument widget lambda is for upgrade cards only.
- Native slot order/count must match on both sides even before installation. Defer heavy work
  until the card is bound or the client receives data. Do not add/remove slots at runtime.
- Use `getOrCreateState(menu, card, State.class, State::new)` for one state per card per menu.
  A conflicting type fails before the second factory runs.
- Use `getOrCreateContainer` for 1–256 persistent slots per card. Opening a smaller
  view does not discard items stored beyond its last slot.
- `terminalCards().installedCard(menu, card)` returns a snapshot. On the server, use
  `updateInstalledCard(menu, card, draft -> ...)` to edit data, not the stack type/count.
  Revalidate packet arguments and player permissions. A stale or disallowed edit returns false.

Replace `MyotusAPI.Client.terminalModulePanel(menu, semantic)`
with `MyotusAPI.Client.scrollableSlotPanel(menu, semantic)` and recompile. The two-argument factory uses the
card's built-in position store. If your widget previously took a Forge/NeoForge `ConfigValue`, pass a
`TerminalModulePositionStore` backed by that same config value to retain the player's saved panel position.

This does not remove the general upgrade-card API: `ITerminalUpgradeCard` and `terminalUpgrades()` remain
available. New card integrations should use `ITerminalCard` and `terminalCards()`.

## Compile against a local build

The root modules configure `me.myogoo:myotus:<version>` and an `api` classifier. After running `publishToMavenLocal` for the matching module, a Forge 1.20.1 addon can use:

```gradle
repositories {
    mavenLocal()
    // Keep the repositories required by your own loader and AE2 setup.
}

dependencies {
    compileOnly "me.myogoo:myotus:15.2.0:api"
    runtimeOnly fg.deobf("me.myogoo:myotus:15.2.0")
}
```

For NeoForge use `19.2.0` on 1.21.1 or `26.2.0` on 26.1.2 and plain `runtimeOnly` without `fg.deobf`. Declare Myotus in the addon's loader metadata as well as in Gradle.

The API classifier includes `api/**` and supporting DTO/icon/button types exposed by those signatures. It omits runtime implementation and loader metadata. Prefer `me.myogoo.myotus.api.*`; an implementation class being `public` does not make it a cross-version compatibility promise.

## Build

On Windows, from this repository root with Java 17 or 21:

```powershell
cmd.exe /c "gradlew.bat build --console=plain --no-configuration-cache"
```

To run a specific 26.1.2 forwarded task from the root:

```powershell
cmd.exe /c "gradlew.bat :neoforge-26-1-2:runGameTestServer --console=plain --no-configuration-cache"
```

Compilation and tests do not establish in-game behavior or TPS/FPS. Use the matching module's `runClient`, `runServer` and `runGameTestServer` tasks for the code being changed.

GameTests run from the development-only `gameTest` source set and `myotus_gametest` mod. `runGameTestServer` loads them automatically; normal mod, API, and source JARs do not include their classes or test structures.

Development example recipes and their advancements (`dev_*.json`) also stay out of packaged JARs. Datagen and local development runs keep the examples and their `myotus:dev` condition.

The 1.21.1 widget-dispatch regression runs in a real client and exits after its checks:

```powershell
cmd.exe /c "gradlew.bat :neoforge-1-21-1:runClient -Pwidget_smoke=true --console=plain"
```

It checks transformed AE2 widget dispatch, overlapping modules, consumed clicks, visibility, and per-screen selection. The smoke sources and temporary card registrations are excluded when building without `widget_smoke`. Native child controls retain AE2's input handling; module selection follows visible, in-bounds composite-widget dispatch.

## License

[GNU Lesser General Public License v3.0](LICENSE).
