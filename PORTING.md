# Create Fly — Fabric 26.2 → NeoForge 26.2

Port of [ZurrTum/Create-Fly](https://github.com/ZurrTum/Create-Fly) (branch `26.2`, commit
`3a9fe3e`, Create 6.0.9) from Fabric to NeoForge, same Minecraft version.

> **Status:** builds, passes the bytecode audit of every mixin, boots a dedicated server and a
> headless client to the title screen, and takes over a world saved by Create: Adapted (blocks,
> block entity contents, contraptions) -- all checked in CI on every push. See
> [Running it](#1c-running-it-what-neoforges-patches-changed-under-the-mixins) and
> [Taking over a Create: Adapted world](#1d-taking-over-a-create-adapted-world).
> Still unchecked: real play on a client (rendering, GUIs, JEI screens); CC: Tweaked is off.

---

## 1. Why this port is smaller than the line count suggests

391,000 lines across 3,728 files sounds like a multi-month project. It is not, and the reasons are
worth stating because they decide where the remaining effort goes.

**It is loader-glue, not a version lift.** Source and target are both Minecraft 26.2 and both use
mojmap. Everything expensive about 26.2 — the retained-mode GUI rewrite (`GuiGraphics` →
`GuiGraphicsExtractor`), the in-world submit render pipeline, `CompoundTag` → `ValueInput`/
`ValueOutput` — ZurrTum already did. None of it is touched here. Mappings matching also means the
**185 mixins carry over unchanged**, and no refmap is needed on either side.

**Create Fly barely uses Fabric.** 71 of 3,728 files imported anything from `net.fabricmc`, and
between them they referenced only **56 distinct symbols**. Create's item logistics runs on vanilla
`Container`, extended by an injected `ContainerExtension` interface whose implementations live in a
mixin on `Container` itself. Its fluids run on Create's own `FluidInventory`. Neither touches Fabric.

**Fabric API was already optional.** The upstream build declares it `compileOnly`, and both
`MixinPlugin` classes branch on which Fabric modules are present — selecting a **self-contained
vanilla path** when they are absent. On NeoForge every such check answers "absent", so the mod
already chooses a path that ZurrTum wrote and maintains. This is the single biggest reason the
client side was tractable: *there is no Fabric Renderer API to reimplement, because a vanilla
rendering path already ships.*

**Registration is not loader-bound.** Create's content registers from `BuiltInRegistriesMixin` at
`BuiltInRegistries.freeze()`, i.e. from vanilla's own bootstrap rather than a loader hook.

Result: **3,393 files compile as-is; 175 are excluded as unreachable on this loader; 0 compiled
files still reference `net.fabricmc`.**

---

## 1b. The transfer layer, and the API that caught me out

The adapters were first written against NeoForge's `IItemHandler` / `IFluidHandler`. That is right
for 1.21.x and wrong for 26.2, which CI proved immediately: `Capabilities.ItemHandler` does not
exist. 26.2 replaced both with a unified resource API under `net.neoforged.neoforge.transfer`:

```java
Capabilities.Item.BLOCK   // BlockCapability<ResourceHandler<ItemResource>,  @Nullable Direction>
Capabilities.Fluid.BLOCK  // BlockCapability<ResourceHandler<FluidResource>, @Nullable Direction>
Capabilities.Fluid.ITEM   // ItemCapability<ResourceHandler<FluidResource>, ItemAccess>

public interface ResourceHandler<T extends Resource> {
    int  size();
    T    getResource(int index);
    long getAmountAsLong(int index);
    long getCapacityAsLong(int index, T resource);
    boolean isValid(int index, T resource);
    int  insert(int index, T resource, int amount, TransactionContext transaction);
    int  extract(int index, T resource, int amount, TransactionContext transaction);
}
```

Note the `TransactionContext`. 26.2 adopted a transaction model and immutable resource values, which
is Fabric's Transfer API design. So upstream's 4,000 lines of Fabric adapters were not dead weight
but the right starting point, and the layer is now a **port of them** rather than a rewrite.

**`ResourceView` is the hinge.** Fabric models a storage as a collection of `StorageView` objects;
NeoForge's handler is flat and takes an `int index`. Semantically identical, addressed differently.
`ResourceView` is a two-field record over (handler, index) that re-creates the view, so upstream's
call sites port by renaming types instead of being restructured around an index parameter.

`tools/codemod_transfer_api.py` does the rename pass and is re-runnable:

| Fabric | NeoForge 26.2 |
|---|---|
| `Storage` / `SlottedStorage` | `ResourceHandler` |
| `StorageView` / `SingleSlotStorage` | `ResourceView` (consuming) or a one-slot `ResourceHandler` (implementing) |
| `ItemVariant` / `FluidVariant` | `ItemResource` / `FluidResource` |
| `Transaction.openOuter()` | `Transaction.openRoot()` |
| `transaction.abort()` | nothing — close without commit rolls back |
| `SnapshotParticipant` | `SnapshotJournal` (`readSnapshot` → `revertToSnapshot`) |
| `StoragePreconditions` | `TransferPreconditions` |
| `ContainerStorage.of(c, null)` / `(c, side)` | `VanillaContainerWrapper.of(c)` / `new WorldlyContainerWrapper(c, side)` |
| `ContainerItemContext` | `ItemAccess` (`ItemAccess.forStack`) |
| `BlockApiCache` | `BlockCapabilityCache` |
| `*.SIDED.registerForBlockEntity` | `RegisterCapabilitiesEvent.registerBlockEntity` |
| amounts are `long` | amounts are `int` |

Four things needed judgement rather than a rename:

- **The `Direct`/`Slotted` split is gone.** It existed because Fabric's `Storage` came in an opaque
  iterable shape and an indexed one; `ResourceHandler` is always indexed, so `Direct` would have
  been unreachable code pretending to handle a case that no longer exists.
- **`Filter` is unreachable.** `ResourceHandler` exposes no insert/extract capability query to
  branch on, and its contract is that a refused operation returns 0. The 25
  `supportsInsertion`/`supportsExtraction` call sites route through two documented helpers on
  `ResourceView` so the assumption sits in one place.
- **A class that *implements* a one-slot storage cannot implement `ResourceView`,** which is a
  record. Those become `ResourceHandler` with `size() == 1` and an ignored index. The blanket
  `SingleSlotStorage` → `ResourceView` rename is right in a consuming position and wrong in an
  implementing one — this was the first pass's mistake.
- **`CombinedResourceHandler` cannot stand in for Fabric's `CombinedStorage`.** Its children are
  final and its javadoc says the wrapper must be recreated to follow a size change; Create's fluid
  inventories resize at runtime. Both impls hold their own part list, and the delegation lives in
  the `FluidInventoryStorage` interface as defaults.

**The units do change at this boundary.** `FluidType.BUCKET_VOLUME` is 1000 against Create's 81000,
and the first version of this layer passed amounts through as they were: a tank of another mod
holding 16,000 mB gave Create 16,000 droplets, 197 mB, and those 197 mB came back out of Create as
16,000 mB. Nothing threw. Both sides now convert, each in one place:

- `SingleFluidStackStorage`, what others see of Create's tanks, reports and moves whole millibuckets
  and leaves the rest of a millibucket in the stack;
- `DropletHandler` wraps a handler of another mod before `FluidInventoryWrapper` or
  `FluidItemInventoryWrapper` does, so that Create reads droplets. Create asks for amounts which are
  not whole millibuckets; an extraction rounds the request up and may only return what was asked, so
  ask for multiples of 81 (Create's pumps do) when moving fluid between mods.

Checked in game, both ways, against the barrels, pipes, canisters and cells of NTM NEXT: 16,000 mB
leave, 16,000 mB arrive, at every step in between, also shared between three tanks.

**What other mods could not find.** Create asks the block for an inventory (`ItemInventoryProvider`,
`FluidInventoryProvider`) before it asks for a capability, so a block missing from
`AllTransfer.register()` works between Create's machines and is invisible to everyone else. That was
the case of the item vault, the stock ticker, the creative fluid tank and the tank of the item drain.
`SmartBlockEntity.resetTransferCache()` now also tells NeoForge that the capability has changed
(`invalidateCapabilities`), and vaults and tanks call it when they grow or shrink: a pipe or a crane
of another mod which kept the handler of a lone block saw one block of a tank of eighteen.

The same goes for addons: Diesel Generators only implements the two provider interfaces, so its engines,
barrels and tanks took fuel from Create's pipes and from no other. `ProvidedCapabilities` registers a
capability for every block with a provider and none of its own, whatever mod it comes from. It runs at the
lowest priority, after the addons which register theirs, and its handler asks the block at every use, since
an addon does not tell NeoForge when a tank has grown. Checked with diesel of NTM NEXT, through its pipes, in
seven blocks of Diesel Generators.

**Two kinds of water.** The size of a tank travels on its fluid stack as a component
(`fluid_max_capacity`), and `SingleFluidStackStorage.getResource` showed it to other mods: Applied
Energistics listed the water of a tank of Create apart from all other water. The component stays inside.

**The hand of a deployer is not a player.** `FakePlayerEntity` has a connection without a channel. NeoForge
looks on that channel before it sends a payload, for instance when an event handler of a mod reads data
which it keeps on players and synchronizes: a deployer which breaks a block took the server down.
`FakePlayerNetworkHandler.hasChannel` answers no, as the one of NeoForge's `FakePlayer` does, and
`isFakePlayer()` answers yes.

**Custom ingredients look alike.** `Ingredient.values` is empty for a custom ingredient, so
`ItemHelper.matchIngredients` found any two of them equal, and a shapeless recipe of four or nine
different ones was taken for a compacting recipe: the press claimed it and the mixer never saw it.
Custom ingredients are now compared with `equals`.

**Every screen of Create threw its player out.** `OpenScreenPacket` names the menu by its number in the
`create:menu_type` registry, and NeoForge refuses to send the number of an entry of a registry which it does
not synchronize: `Cannot use ID syncing for non-synced built-in registry`. The server failed to encode the
packet and closed the connection, for the filters, the toolbox, the schematicannon, the stock keeper and the menus
of the addons. The attributes of a filter and the targets of a frogport go through the same check. The registries
of `CreateRegistries` are now built with `RegistryBuilder.sync(true)`. Checked with a real client on a dedicated
server: the three filters, the schematicannon, the schematic table, and the entity filter of Diesel Generators.

**One reader of tanks for two threads.** `FluidItemInventoryWrapper` and `AllFluidItemInventory` recycle their
readers through an `ArrayDeque`. The integrated server and the client share those classes, and the game builds the
tooltips of every item on worker threads, for the search of the creative menu: an addon which reads the fluid of an
item in its tooltip got a reader which another thread had just closed (`"this.val$handler" is null`). The search
tree then fails, and the search with it. Both pools are now a `ConcurrentLinkedDeque`.

### Two lessons worth keeping

**A falling error count can be a lie.** A regex that matched `DebugMessages.forGlobalPos(...)` up to
the first closing paren mangled a nested call. javac aborted on the syntax error and reported
`1 error` — down from 315, and meaningless. Always read what the remaining error *is*.

**`extendable` in an access widener strips `final`.** Translating it as a plain `public` access
transformer line applies cleanly and then fails far away: ten errors, including every
`cannot override` on `moveOrInterpolateTo`, `isLocalInstanceAuthoritative`,
`AbstractWidget.extractRenderState` and `Screen.init`, plus `cannot inherit from final Ingredient`.
NeoForge spells it `public-f`. Separately, an access widener implicitly opens the owning class when
a member is widened and an access transformer does not, so each member line needs one for its owner.
Both rules are documented in `tools/aw2at.py`.

## 1c. Running it: what NeoForge's patches changed under the mixins

Same Minecraft version, same mappings — and still most of the runtime work so far has been here.
Create Fly's mixins target *vanilla*; NeoForge runs a *patched* Minecraft, and its patches move,
rename or delete exactly the call sites Create hooks. Each mismatch compiles fine and is fatal only
when Mixin applies that class, so the server boot reported them one per launch.

### How they are found now

`tools/audit_mixin_targets.py` runs in CI right after compile. It reads the patched jar
ModDevGradle builds (`build/moddev/artifacts/minecraft-patched-<ver>.jar`) with `javap` and checks,
for every mixin a config or plugin activates: the target class, each injector's method, every
`INVOKE`/`FIELD`/`NEW` target (with ordinal and opcode), and `@Shadow`/`@Accessor`/`@Invoker`
members. It covers **client mixins too**, which a server boot never applies, and lists the
candidates when a method is missing (that is how the renumbered lambda below was retargeted without
another round trip). Its first run found 13 real problems at once; it is clean now.

The older `tools/audit_mixins_vs_patches.py` reads NeoForge's source patches and runs offline. It
cannot see `if (false)` guards — NeoForge disables some vanilla blocks that way; javac drops every
call inside, and the patch still shows those lines as unchanged context, often past the end of the
hunk. Two `LivingEntity.baseTick` targets died like that.

### The rule that keeps coming back: prefer the native hook

Most of Create Fly's injectors exist to call a Create interface from a vanilla method. NeoForge
patches many of those same methods to call **its own** extension hook instead — so the fix is
usually to implement that hook, not to re-aim the injector. Re-aiming would often *apply* and still
be wrong (the `FuelValues` case below), or erase NeoForge behaviour other mods rely on.

| Upstream mixin target | NeoForge replacement used |
|---|---|
| sound, friction, bounce, explosion resistance, weak power, scaffolding (`*ControlBlock` checks in `Entity`, `LivingEntity`, `Leashable`, boats, orbs, items, `ExplosionDamageCalculator`, `SignalGetter`) | the `*ControlBlock` interface extends `IBlockExtension` and overrides the hook (`getSoundType`, `getFriction`, `getBounceRestitution`, `getExplosionResistance`, `shouldCheckWeakPower`, `isScaffolding`) |
| `LivingEntity.baseTick` breathing (`isEyeInFluid`, `hasWaterBreathing`) | `LivingBreatheEvent` — `platform/BreathingHooks` |
| `ItemStack.useOn` (glue, symmetry) | one wrap around `CommonHooks.onPlaceItemIntoWorld`, the server-side path NeoForge routes through |
| `FuelValues.vanillaBurnTimes` | the `neoforge:furnace_fuels` data map (`data/neoforge/data_maps/item/furnace_fuels.json`), kept in step with `AllFuelTimes` by `tools/check_fuels.py` in CI. Retargeting the mixin would have applied and done nothing: on NeoForge that method only feeds datagen |
| `StructureTemplate.placeEntities` | `StructureProcessor.processEntity`, overridden by `EntityControlStructureProcessor` |
| `ReloadableServerResources.listeners()`, client `registerReloadListener` | `AddServerReloadListenersEvent` / `AddClientReloadListenersEvent` (`platform/CreateReloadListeners`, `client/platform/CreateClientReloadListeners`). NeoForge rejects listeners added any other way, fatally on the server |
| `GuiRenderer` PiP renderer map | `RegisterPictureInPictureRenderersEvent` — `client/platform/CreatePictureInPictureRenderers`; renderers sharing a static texture cache keep their scale static too (1h) |
| `Hud` train overlay | a GUI layer before the contextual bar that cancels the bar while it draws — `client/platform/TrainHudLayer` |
| `ModelBlockRenderer.tesselateBlock` (`@Overwrite`) | not overwritten: that would erase NeoForge's renderer patches for every block. `VanillinModelLayerMixin` keeps the one Vanillin call; `WrapperBlockStateModel` overrides the level-aware `collectParts`; enhanced AO is NeoForge's `EnhancedBlockModelLighter` |
| pages of creative tabs (`CreativeModeTab`, `CreativeModeTabs.buildAllTabContents`, `CreativeModeInventoryScreen`) | NeoForge's own pages, `CreativeTabsScreenPage`. With both, a tab only showed when the two agreed on its page, and turning NeoForge's pages gave empty ones. `CreativeModeTabsValidateMixin` keeps skipping `CreativeModeTabs.validate`, which runs right after `BuiltInRegistriesMixin` has registered Create's tabs |
| packs (`BuiltInPackSource`, `ClientPackSource`) | `AddPackFindersEvent` — `client/platform/CreatePackFinders` |
| OBJ models (`LoadBlockModelMixin`, `CuboidModelMixin`) | NeoForge's `neoforge:obj` loader |

Where no native hook exists the injector is re-aimed, with a `Port note` beside it saying why:
`StructureTemplate.addEntitiesToWorld`, `EntityFluidInteraction.update(Entity, Predicate)`,
`LevelExtractor.extractVisibleBlockEntities(..., Frustum)`, `BlockItem.getPlaceSound`,
`ServerPlayerGameMode.removeBlock`, and `lambda$startDestroyBlock$1`, whose captures NeoForge
changed. Upstream files whose mixin is fully replaced stay in the tree, excluded in `build.gradle`,
so upstream-sync PRs still show upstream's changes to them.

### Two more things the boot taught

**Nothing loader-related in a static initialiser.** `ModList.get()` is null while the `@Mod` class is
being constructed. The first boot died in `Create.<clinit>` reading the mod version.

**A config plugin's `getMixins()` applies on every side.** Fabric loads the whole client config on
the client only; NeoForge has no per-config environment, so the client `MixinPlugin` checks
`FMLEnvironment.getDist()` itself.

### Behaviour worth a second look

- Upstream's `SchematicProcessor.skip` returns `true` — drop — for entities that are creatable and
  not op-only, which is the set Create itself *keeps* on NeoForge. Kept as-is for parity; it looks
  like an inversion upstream and should be reported there before being "fixed" here.
- Copycat blocks on the flat (non-AO) render path now take light from their own state, not the
  material's. Emission is unaffected; only an emissive-rendering material would look different.

---

## 1d. Taking over a Create: Adapted world

The world this port is meant for was played with Create: Adapted (a NeoForge port of the original
Create 6.0.10). Registry ids are the same apart from two renames, aliased in `LegacyCreateIds`
(`create:simple_kinetic` block entity, `create:copper_nugget` item). The saved data is not: Create
Fly rewrote nearly all of Create's serialization, so the original layout read as garbage or, worse,
threw -- a mechanical crafter, chain conveyor or brass tunnel failed to load, a stock ticker could
no longer be saved, and every contraption (windmill, bearing, piston...) vanished with its blocks.

Two converters rewrite the original layout into Fly's before anything reads it:

- `LegacyBlockEntityData`, on `BlockEntity.loadStatic` (chunks, schematics, contraption
  disassembly);
- `LegacyEntityData`, on `Entity.load` for `create:` entities (through the tag behind the
  `TagValueInput`).

What they translate: `{X,Y,Z}` positions and `asLong()` positions, string UUIDs, int and
upper-case directions, JSON names, **millibuckets to droplets** (x81), NeoForge `ItemStackHandler`
inventories (Create: Adapted nests the stack: `{Slot, Stack:{...}}`) and Create `ItemSlots`
inventories into Fly's stack lists, nested LerpedFloat tank levels, pipe open ends, maps stored as
entry lists, `[{Pos}]` position lists, glue boxes. Each rewrite keys on a shape only the original
layout has, so a world Fly saved passes through untouched. Upper-case enum names are read by
`LegacyEnumCodec` instead. Three Fly readers that threw on bad input now report it and carry on.

`tools/migration-test.sh` (CI job `migration-test`) is the check: a production NeoForge server runs
Create: Adapted, places every Create block, fills the ones that hold things (hoppers, merged
fluids, a drain emptying a bucket), builds a bearing contraption with a glued chest, a powered shaft
line, a belt with items and a chest of Create items with data components, and saves; then the same
world boots with this jar and every block, block entity, item and fluid stack is compared. Current
result: nothing lost, no load or save error.

Known losses, all small:

- an item part-way through a **sequenced assembly** keeps its item but loses its progress (Fly
  tracks the sequence differently; `create:sequenced_assembly` is dropped);
- `create:shadow_steel` and `create:refined_radiance` do not exist in Create Fly and disappear;
- **trains** (graphs, signals, schedules in `create_tracks.dat`) are not covered by the test; the
  world this is for has no railway data;
- `TargetSpeed` of a speed controller (a ComputerCraft field) and items in flight from a weighted
  ejector are not carried over.

---

## 1e. Alongside the survival server's other mods

`tools/server-mods.txt` lists the server's mods; the Diesel Generators CI downloads them
(`fetch_server_mods.py`: Modrinth by exact file name, or a direct URL), sets aside those whose
dependencies are missing (`prune_mods.py`), and boots them with Create Fly and the Diesel
Generators port in place of the two Adapted mods: a production server (`modlist-boot-test.sh`,
which also places and ticks a few machines) and the headless client to the title screen.

Last result, 35 of the 52 mods: both reach the end with no mixin failure, no missing dependency, no
model or texture error. Among them Lithium, FerriteCore, EntityCulling, Particle Core, CrankShaft
(standalone Flywheel), AE2 with its wireless terminals, JEI and Jade. The other 17 are not on
Modrinth under the file name the server uses (several look private): arc, berskar, capturenet,
cupboard, day-counter, elytraslot, enchantmenttransfer, eplus, farsight, foxified-classtweaker,
hbm, hbmspace, itemrestrictions, netschematic, tabbylib, uilib, yamlconfig. A URL after a tab in
`server-mods.txt` brings one into the test. Without hbm and hbmspace, CrankShaft has no visual to
warm up, which is why the clash in 1f did not show here.

## 1f. Two Flywheels in one client: CrankShaft, and why the embedded one is `create_flywheel`

Create Fly carries its own Flywheel (1.0.6, `com.zurrtum.create.client.flywheel`), and upstream
keeps its shaders, textures and lang under `assets/flywheel/`. CrankShaft, the standalone Flywheel
(1.6.0), keeps its shaders there too -- and NTM NEXT and NTM Space declare CrankShaft as a required
client dependency, so the survival server's clients run both. On NeoForge every mod's resources
share one pack: 55 shader files have the same path in both jars, 27 of them differ, and each path
resolves to one jar's copy. The client stops before the title screen:

```
Warming CrankShaft shaders
ShaderException$Compile: Failed to compile culling/uber18.glsl:
error: 13:75(14): error: syntax error, unexpected NEW_IDENTIFIER, expecting ',' or ';'
```

The embedded Flywheel now has its own namespace, `create_flywheel` (`tools/relocate_flywheel.py`):
the resource directory moves, the 67 `flywheel:` references in the shaders (Create's and Vanillin's
included) are rewritten, and so are the five Java strings that name the namespace --
`Flywheel.MOD_ID` first, which `ResourceUtil.rl`, the config file (now
`config/create_flywheel-client.json`) and the loggers follow. Each shader loader still lists every
`*/flywheel/` folder, so each Flywheel also reads the other's files; that is harmless, because every
include names its namespace.

Checked in CI with this port, the Diesel Generators port, NTM NEXT 1.0.3, NTM Space 1.0.0, CrankShaft
1.6.0 and the server's own mod: CrankShaft's warm-up completes (18 instance types, 86 material
variants), and Create's motor, shafts and cogwheels render next to a chest, a bell, a shulker box
and a minecart. Not checked: whether a vanilla block entity is now drawn twice -- this port's
Vanillin and CrankShaft's Vanillate both visualise chests, bells, shulker boxes and minecarts.
Nothing looked doubled on screen.

The upstream sync undoes the relocation before applying upstream's diff and redoes it after (both
directions of the script are exact and idempotent), so upstream's shader changes keep applying.

---

## 1g. Recipe viewers: Create's recipe types are sent to clients

Since 1.21.2 a client receives only the recipe types something asks the loader to send. Upstream
asks through Fabric API's `RecipeSynchronization` (`compat/fabric/RecipeCommonPlugin`, excluded
here), and nothing asked on NeoForge: in JEI, every Create category built on Create's own recipes
(crushing, milling, mixing, pressing, deploying, sequenced assembly...) was empty, single player
included -- 967 recipes of those sixteen types, counted in CI with the server's mod list and JEI
30.39. Only the categories made from vanilla recipes (automatic packing and shapeless, bulk
blasting and smoking) and mystery conversion had any. `platform/RecipeSync` asks for the same
sixteen types on every datapack sync.

With the recipes there, JEI's draining category built its recipes from every item stack JEI knows
and stopped on the first one that drains into nothing (`ItemStackTemplate.fromNonEmptyStack` on an
empty container): JEI drops the rest of a plugin's `registerRecipes`, so spout filling and block
cutting were empty too. `DrainingCategory` now leaves such an item out, as `SpoutFillingCategory`
already did for an empty result.

With draining through, spout filling stopped the plugin the same way on another mod's item: both
categories try every item stack JEI knows through its fluid handler, and NTM's chemical thrower
throws from its handler when emptied. An item whose handler throws is now left out of the category,
with one line in the log (`JeiPlatform.leftOut`), and what JEI registers after spout filling -- toolbox
dyeing, block cutting -- is back with it.

## 1h. Picture-in-picture renderers: one texture cache, several renderers

Ten of Create's GUI renderers keep their textures in a static cache (`TEXTURES`, by element id or
key) and close the whole cache when the GUI scale changes: the deployer, press, spout, drain and
manual-application ones under `foundation/gui/render`, catnip's item, block, partial and entity-block
elements, and the ponder scene. Upstream kept the last scale in an instance field, which was the
same thing there: Fabric builds one renderer per state class.

NeoForge pools them instead (`PictureInPictureRendererPool`): a frame that draws three deployers
gets three renderers, made by the factory registered in `CreatePictureInPictureRenderers`. Each new
one started at scale 0, so it closed every cached texture, including the one the previous renderer
had just queued for drawing, and the frame crashed with `Texture view Sampler0 (...) has been
closed!` -- the first JEI page with two deployer recipes did it. The scale now sits next to the cache
(`texturesScale`, static), as does the allocation count of the drain and manual-application
renderers, which belongs to their shared ring of textures. Renderers built on `GuiBlockRenderer`'s own
per-instance texture (basin, mixer, millstone, saw...) are what the pool expects and are unchanged.

## 1i. Fluid types: every `FlowableFluid` gets one

NeoForge asks a fluid for its `FluidType` wherever the fluid meets the game: every entity touching
it, each tick (`EntityFluidInteraction`, `Fluid.entityInside`), a bucket being emptied
(`BucketItem`), a fluid stack's name (`FluidStack.getHoverName`). The default `getFluidType()` knows
vanilla's fluids only and throws `Mod fluids must override getFluidType` for any other. Fabric has no
fluid types, so upstream's fluids have none, and on NeoForge:

- an entity, player or item walking into placed honey or chocolate threw from its tick, which stops
  a server;
- a honey or chocolate bucket could not be emptied;
- JEI listed none of the fluids: 27 "broken ingredients" with Diesel Generators installed, whose
  fluids are `FlowableFluid`s too -- Create's potion, tea, milk, honey and chocolate, its six fuels
  and oils and sixteen cements.

`platform/FlowableFluidTypes` registers one type per family (still and flowing) when NeoForge
registers fluid types, which is after `FluidsMixin` has registered Create's and its addons' fluids.
Each is named after the still fluid's id, takes the lang key the fluid already has
(`fluid.<namespace>.<path>`), NeoForge's default properties and the water bucket sounds;
`FlowableFluid.getFluidType()` returns it. A `FlowableFluid` added to the registry later than that
gets water's type and one warning in the log. NeoForge's defaults let entities swim in these fluids
and be pushed by their current; viscosity and density, which only inform other mods, keep NeoForge's
defaults too.

---

## 1j. What a sweep of every block and entity found (build 5)

Every block of a server's pack was placed, saved, read again and broken, and every entity spawned,
ticked, hurt, saved and read again. In Create Fly:

- **The owner of a machine was forgotten at each restart**, and with it the advancements the machine
  earns. `AdvancementBehaviour` is only made when a player places the block; its saved `Owner` had
  nobody to read it back. `SmartBlockEntity` makes the behaviour when there is an owner in the data.
- **An `ejector_item` without an ejector stopped the server** from its tick, and could not be saved:
  it is now a common item. A `potato_projectile` without an item, and a `crafting_blueprint` without
  a side, both made by a command, threw as well.
- **A `package` without its box disconnected every player around**: one made by a command, or saved with a box
  whose mod is gone. Its spawn packet took a box for granted, and the one of `ejector_item` an ejector.
- **The potato cannon had no ammunition at all**, on a vehicle or in hand. NeoForge reads the elements of a mod's
  registry in `data/<pack>/<mod>/<registry>`, the game (and Fabric) in `data/<pack>/<registry>`: the 25
  `create:potato_projectile/type` were never found. They are in `data/create/create/potato_projectile/type` now, as in
  the official mod, and the folder of Fabric is read too (`ResourceManagerRegistryLoadTaskMixin`), for the paint
  pitchers of Steam 'n' Rails.
- **A toolbox duplicated items**: to complete a stack from several slots of a compartment, `takeFromCompartment` counted the
  second and third slots without emptying them. Clicking its hidden slots looked past the last one, too.
- **Trains burned what their vaults carry**, portable interfaces filled the dispensers of a contraption, and the
  controls of a train stayed closed: the same for the tags of Create's own registries, now in `tags/create/…`.
- **`Train.disassemble` without a player** threw at its last line, after the train was already gone:
  a computer of CC: Tweaked disassembles a train without anybody. It asks the level for the server.

---

## 1k. What Create's own game tests found (build 5)

The 67 scenes of the official mod's `gametest` suite (MIT code, run from its repository, not copied here) and
random insert/extract/count tests over every container and tank of a pack. 37 scenes passed at first, 66 do now;
the last, `fluids/thresholdSwitch`, stores its thresholds in millibuckets where this build counts droplets.

**Items and fluids made or lost**

- `CombinedInvWrapper.preciseExtract`, `ContainerMixin.preciseInsert(List)` and `extract(List)` duplicated or lost items
  of a request spread over several slots; container limits below 64 were ignored.
- The tanks behind a smart observer or a combined wrapper counted emptied tanks, and lost their capacity mark: endless
  fluid. `FluidInventory`, `SidedFluidInventory` and `CombinedTankWrapper` count and mark like the item side.
- The caches of neighbouring inventories were shared by position and outlived their block: two machines on one chest went
  on filling a chest broken since. `InventoryCache` and `FluidInventoryCache` look Create's and the game's blocks up each
  time, and keep NeoForge's capability cache for the others, as the official mod does.
- A chute under a belt took nothing. A deployer could not be saved once it had an owner.

**Crashes**: a spout which filled the last bucket of a stack on a belt; `fluidHandler(EMPTY)`, which NeoForge refuses.

**Old data**: schematics and structures of the official mod (1.20–1.21) keep their items, fluids, glue, display links and
nixie texts: `StructureTemplateLegacyDataMixin`, `platform/LegacyBlockEntityData`, `platform/LegacyEntityData`.

**Redstone wire** did not turn towards links, nixie tubes, observers and diodes: `RedStoneWireBlockMixin` answers
`shouldConnectTo`, which NeoForge no longer calls. `RedStoneConnectBlock` answers NeoForge's `canConnectRedstone` as well.
(A list of every injection of a mod into a method without callers left found no other.)

**Experience** of ores and spawners broken by drills was lost: NeoForge gives it through `BlockDropsEvent`.

**Missing from Create Fly**, now there: water running along water wheels, eggs and water bottles thrown at blaze burners,
putting an item in a hatch while sneaking, reaching a passenger of the same contraption, the pickup and attack boxes of
passengers, bees which leave deployers alone, deployers punching note blocks and using tools with a first use, no enchantment a
backtank cannot take from the smithing table, mobs avoiding tracks, belts and seats, cardboard which burns, the wait after punching a package.

**Fixed in the official mod after 6.0.9**, and now here (its numbers): #9621, #9808, #9891, #9294, #10151, #10026, #10141,
#10351, #10395, #10400, #10426, #10456, #10471, #10696, #10740, #10741, #10742, #10843, #10844, #8734, #8160, #8535.
Schematics cannot print a filter or a clipboard with components of their choice any more.

A basin turned over by a bearing threw its items ten times too far (0.5 for 0.05).

**What NeoForge does another way** (each of these had a mixin which applied and did nothing, or none at all):

- *Drops of the dead*: NeoForge keeps them aside until `LivingDropsEvent`. The loot of a deployer lay on the ground, the one
  of crushing wheels flew sideways, and they had no Looting II (`platform/LivingDropsHooks`, `EnchantedCountIncreaseFunctionMixin`).
- *Cart assembler*: NeoForge asks `canMakeSlopes` where upstream guards `RailState`. Upstream's guard missed one of the two
  places: an assembler put at the foot of a slope **crashed the server**.
- *Sand paper*: scrapes copper with NeoForge's tool actions. It stripped logs, and did nothing on copper.
- *Copycats*: light through the chunk's auxiliary light manager (the server's light thread cannot see block entities, so a
  copied glowstone gave no light there); enchanting power, tool needed, landing particles of the imitated block.
- *Bottles* are not filled with water in chocolate or honey (`content/fluids/FluidBottleItemHook`).
- *Deployers* keep what a block gives when they use it: berries, combs (`BlockMixin`).
- *Spouts* pour into the casting tables and basins of Tinkers' Construct (`compat/tconstruct/SpoutCasting`).

- *Ores*: zinc and the striated ores come from NeoForge's biome modifiers, in every biome of the overworld and the nether.
  Upstream adds them to the biomes the two dimensions knew of when the server was made: 141 of 207 in the pack, none of those
  of Biomes O' Plenty.
- *Recipes* of Create for NeoForge which were missing: quartz from diorite, and the milling of Biomes O' Plenty and Tinkers'
  Construct (names checked against the 26.2 versions).

Of upstream itself: nobody was hidden in cardboard armor (the wrong entity was asked), the last block of a stack did not wear
the extendo grip, the cardboard sword wore out, `allowShapedSquareInPress` was not read.

**Broken blocks**: the game now removes a block entity before it calls the block's `affectNeighborsAfterRemoval`. What was
done there with the block entity was lost: the items, cover and connections of a mechanical crafter, the brackets of
shafts and pipes, the signal of an analog lever. It is in `preRemoveSideEffects` and the behaviours' `destroy()` now. What
a saw held stayed marked as a stack of one when the saw was broken.

**Registries of an addon in the Fabric folder** (the paint pitcher of Steam 'n' Rails): the element is sent whole to the
clients. Announced as part of a known pack, it is read in the client's own jar at the vanilla place, where it is not: the
client was refused (`ResourceManagerRegistryLoadTaskMixin`).

**Every screen, every recipe page and every Ponder scene of a pack, opened one after the other** (438 machines, 722 items,
882 pages of JEI, 276 scenes, 4208 states of blocks with a block entity) found two more:

- a track coupler of Steam 'n' Rails which gets a signal once its track is broken stopped the server:
  `TrackTargetingBehaviour.determineGraphLocation` asked a block for its track without looking whether it is one;
- the Ponder scene of the crushing wheels stopped the client: `CrushingWheelControllerBlockEntity.findRecipe` took any level for the
  server's.

**What is taller than its block** (tanks, belts, ropes, arms, lasers, flames) vanished as soon as its first block left the screen, on the
vehicles of Aeronautics with Sodium, everywhere without it. NeoForge asks each renderer for the box it fills, one block by default, and Fabric
has no such question: `BlockEntityRendererExtensionMixin` answers with the box the block entities already know.

## 1l. Build 6: a contraption with a nearly full chest, and a teleport

- **Items made out of nothing.** `MovementBehaviour.collectOrDropItem` put what it could in the storage of the contraption, then dropped
  the whole stack instead of what was left of it (`stack.setCount(count)` for `count - insert`): a drill, a saw or a harvester with room for
  2 of 4 items stored 2 and dropped 4.
- **A client which closed on a teleport**: « Invalid block entity create:chute ... state at ». 26.2 checks the state given to a block
  entity (`BlockEntity.setBlockState`). `SmartBlockEntity.refreshBlockState` reads it back from the level in the first tick of chutes, tanks,
  stations, blaze burners...: when the chunk has just been dropped, that is void air. A state which is not of the block is left alone now.

---

## 1m. Build 7: shader packs, and four bytes written outside of their block

**Iris.** `IrisCompat` answered « no shader pack » and `IrisPipelinesMixin` was left out, as Iris was thought to be a Fabric mod.
Under a shader pack every moving part of Create (shafts, cogs, belts, fans, tanks) went into a picture the pack covers, and the
instanced ones left their depth behind: chests and cogs showed only the faces the depth did not hide. Both are the upstream files
again, compiled against the NeoForge build of Iris (1.11.4). Under a pack, as upstream, the engine of Flywheel is off and the block
entity renderers draw.

**Four bytes too many, on every frame, with or without a pack.**

`LevelUniforms` of the Flywheel inside Create reserved 112 bytes and wrote 116: the number of the dimension went over
the first four bytes of whatever the allocator had placed next. With CrankShaft installed that was, more often than not,
the list of buffers of its culling pass: mobs, chests and dropped items were not drawn at all, always with a shader pack
of Iris, whose shadow pass fills that list before Create's turn. Without CrankShaft the four bytes belonged to anything.

Found by watching the overwritten address from every GL call and every method of the indirect engine. The other four
uniform buffers were counted by hand: `Frame` 860 of 864, `Player` 76 of 80, `Options` 56 of 64, `Fog` 32 of 32.

## 2. What changed

### Build and metadata

| Fabric | NeoForge |
|---|---|
| `fabric-loom` | ModDevGradle (`net.neoforged.moddev`) |
| `fabric.mod.json` | `META-INF/neoforge.mods.toml` |
| `create.classtweaker` (access widener, 283 lines) | `META-INF/accesstransformer.cfg` (281 lines), generated by `tools/aw2at.py` |
| `transitive-inject-interface` ×2 | `interface-injection.json` + ModDevGradle `interfaceInjectionData` |
| split `main` / `client` source sets | one source set; `@Mod(dist = Dist.CLIENT)` separates the client |
| no `pack.mcmeta` (loader synthesises one) | still none. An early version of this port added one with a bare `pack_format`; 26.x rejects that shape for formats past 81 (it wants `min_format`/`max_format`), and NeoForge, like the MDK, generates the metadata itself |

The access-widener converter is re-runnable: `python3 -I tools/aw2at.py <in.classtweaker> <out.cfg>`.
Re-run it if you rebase on upstream. `validateAccessTransformers = true` is on deliberately — a
stale AT line is otherwise a silent runtime failure.

### Entry points

`ModInitializer` / `ClientModInitializer` → two `@Mod` classes, both for mod id `create`, the client
one carrying `dist = Dist.CLIENT`. `Create.register()` is **not** called from the constructor: it
still runs from `BuiltInRegistriesMixin`, and calling it in both places would register everything
twice.

The `create_plugin` Fabric entrypoint became a **`ServiceLoader` service**
(`META-INF/services/com.zurrtum.create.api.registry.CreateRegisterPlugin`). This is the one piece of
Create's addon surface whose *declaration* differs between loaders; the interface is unchanged.

### The loader seam

Everything loader-specific is now in five small classes, and nothing else in the mod imports
`net.neoforged.fml`:

- `platform/Platform` — the 6 things the mod asked `FabricLoader` for, across 22 files.
- `platform/EarlyModDetection` — the same question from a mixin config plugin, where `ModList` does
  not exist yet. Reflective, fails to `false`. **Never use it for a hard dependency.**
- `platform/FluidUnits` — droplets ↔ millibuckets (see below).
- `platform/FluidRendering` — fluid tint colour.
- `client/platform/CreatePackFinders` — the optional built-in resource packs.

### Item and fluid transfer — the actual engineering

> The table and the reasoning in this subsection describe what was built against `IItemHandler`.
> **Section 1b supersedes it**: 26.2 uses `ResourceHandler`, and the conclusion about transactions
> disappearing is wrong for this version. The line counts are kept because they still show where
> the work is concentrated.

Create's core never spoke Fabric; a 13-file adapter layer in `infrastructure/transfer/` did. That
layer is replaced:

| Fabric original | lines | NeoForge replacement | lines |
|---|---|---|---|
| `InventoryWrapper` | 1991 | `ItemHandlerContainer` | ~190 |
| `FluidInventoryWrapper` | 1244 | `FluidHandlerInventory` | ~175 |
| `FluidItemInventoryWrapper` + `FluidItemContext` | 263 | `FluidHandlerItemInventory` | ~35 |
| `FluidInventoryStorage*` (3 files) | 236 | `FluidInventoryHandler` | ~120 |
| slot wrappers (3 files) | 291 | folded into the above | — |
| — | — | `ContainerItemHandler` (outbound, new) | ~140 |

**4,025 lines become about 660**, and not by cutting corners. Most of the original was Fabric
`Transaction` bookkeeping: Fabric's `Storage` mutates inside a transaction that may be rolled back,
so every wrapper had to snapshot and replay. NeoForge's handlers take a `simulate` flag
(`FluidAction.SIMULATE` for fluids), so a dry run is one call and the whole snapshot apparatus has
no counterpart.

The originals are kept, uncompiled, in `reference/fabric-transfer/` for behaviour comparison.

`AllTransfer` keeps **every public signature unchanged** — that is what lets several hundred call
sites compile untouched. Internally:

| Fabric | NeoForge |
|---|---|
| `ItemStorage.SIDED.find(...)` | `level.getCapability(Capabilities.ItemHandler.BLOCK, ...)` |
| `FluidStorage.SIDED.find(...)` | `Capabilities.FluidHandler.BLOCK` |
| `FluidStorage.ITEM.find(stack, ctx)` | `stack.getCapability(Capabilities.FluidHandler.ITEM)` |
| `BlockApiCache.create(...)` | `BlockCapabilityCache.create(...)` |
| `*.registerForBlockEntity(fn, type)` | `RegisterCapabilitiesEvent.registerBlockEntity(cap, type, fn)` |

Registration is two-phase. `register()` keeps its original early call site and only *records* what
to expose; `registerCapabilities(RegisterCapabilitiesEvent)`, wired on the mod event bus in
`Create`'s constructor, replays it when NeoForge is ready. This preserves Create's initialisation
order, which other registrations depend on.

### ⚠ Fluid units — the bug that will not announce itself

Create counts **droplets** (81,000 per bucket, the Fabric unit; the constant appears 20 times
upstream). NeoForge counts **millibuckets** (1,000 per bucket). The ratio is exactly 81.

Get this wrong and nothing throws — every fluid amount in the game is silently multiplied or divided
by 81, which presents as duplication or as tanks draining instantly, and is miserable to trace. All
conversion therefore goes through `FluidUnits` and nowhere else. The rules:

- Reporting Create's contents outward: round **down**. 1,040 droplets advertises as 12 mB.
- Accepting an amount inward: mB → droplets is exact.
- Giving fluid away: remove the droplet equivalent of the mB the receiver **actually took**, never
  the amount offered. Offer 1,040 droplets, receiver takes 12 mB, remove 972 — not 1,040. This is
  the rule that leaks fluid if ignored.
- Sub-millibucket amounts are refused rather than rounded up: rounding up creates fluid.

---

## 3. First build

Work in this order. Each stage is blind to what the next one catches.

1. **Versions are settled.** `moddev_version` (2.0.148) and `neoforge_version` (26.2.0.95) come
   from the official [MDK-26.2-ModDevGradle](https://github.com/NeoForgeMDKs/MDK-26.2-ModDevGradle)
   template, and CI confirmed ModDevGradle resolves and reaches
   `:createMinecraftArtifacts`. An earlier guess of `2.0.78` resolved too but ran its NeoForm step
   under Java 21, which 26.2 does not accept — so if that task fails again, the plugin version is
   the first thing to check, not the code.
2. **`./gradlew clean compileJava`.** Always `clean`: javac short-circuits per file, so unresolved
   imports hide body errors and a shrinking error count is not progress. Measure by a green compile,
   not by the error number going down.
3. The compile is green. Expect any new wave, after a rebase on upstream, in the **new code only** — the five `platform` classes, the five transfer
   adapters, `AllTransfer`, the three `Cached*InventoryBehaviour`s, the two entry points, the two
   `MixinPlugin`s. Everything else was already loader-neutral. Specific things to check against the
   pinned NeoForge build, because they move between versions:
   - `AddPackFindersEvent.addPackFinders(...)` parameters (`CreatePackFinders`)
   - `FMLLoader.isProduction()` vs `FMLEnvironment.production` (`Platform`)
   - `ModList.getSortedMods()` return type (`Platform`)
   - `IModInfo.getModProperties()` value types (`VanillinConfig`)
   - `IClientFluidTypeExtensions.getTintColor` signature (`FluidRendering`)
   - NeoForge `FluidStack` constructor: `Fluid` vs `Holder<Fluid>` (`FluidHandlerInventory`)
5. **Boot a dedicated server to `Done`.** This is the authoritative common-mixin check. Then grep
   the log for `FAILED during APPLY`, `was not applied`, `Found a remappable @Shadow` — **after every
   fix**, because mixin faults surface in waves, each hiding the next.
6. **Client mixins are invisible to a server boot.** A dedicated server never loads the `client`
   array. Launch a real client.
7. **Bake gate.** Resolve blockstate → model → parent → texture across the whole resource view.
   Anything purple or invisible is a bake failure, not a render bug.
8. **In-world QA.** Place every block, run fluid through pipes into and out of a foreign tank, push
   items through a hopper into a Create inventory and back. The fluid-unit rules above are what this
   is really testing.

---

## 4. Known gaps

Ordered by how likely they are to bite.

1. **Fluid data components are dropped at the boundary.** `FluidHandlerInventory.toNeoForge` carries
   fluid and amount but not components; the two sides use different component registries for
   fluid-specific data, so a faithful mapping needs a per-component table. Plain fluids are fine. A
   potion or other component-bearing fluid loses its components crossing into or out of Create.
2. **Convention tags.** Upstream bundles a frozen copy of `fabric-convention-tags-v2` and mounts it
   when Fabric API is absent. That is dropped — NeoForge supplies `c:` tags itself and the bundled
   copy would shadow them. **But the two projects do not agree on every tag name**, and a missing
   tag is a silently uncraftable recipe: no build error, no boot error. The `data/fabric/`
   directory still ships in the jar, unmounted, so a gap can be patched by mounting that
   subdirectory. Audit this against NeoForge's tag set.
3. **`getFluidInventory(ItemStack)` lifecycle.** On Fabric the result held a context that had to be
   closed to write the change back to the item; on NeoForge the capability owns a stack copy and the
   caller reads it back via `getContainer()`. `close()` is now a no-op. Call sites that *relied* on
   close() committing need review.
4. **`ContainerExtension` methods not overridden in `ItemHandlerContainer`.** The hot paths
   (`insert`, `extract`, `count`, `countSpace`, `extractAny`, `countAny`, `preciseInsert`,
   `preciseExtract`) delegate to `insertItem`/`extractItem`. The rest inherit the mixin defaults,
   which work by rewriting slots and so bypass a foreign handler's `getSlotLimit` and `isItemValid`.
   Override more as real misbehaviour shows up — not speculatively.
5. **Registration timing.** `BuiltInRegistriesMixin` calls `Create.register()` at
   `BuiltInRegistries.freeze()`. On Fabric that ordering is known-good. On NeoForge, confirm
   `freeze()` is reached after Create's classes are loadable; if not, move the call to
   `FMLConstructModEvent`.
6. **Two dropped Fabric-patching mixins.** `MenuProviderMixin` (patched
   `fabric-networking-api-v1`) and `ReloadListenerMixin` (patched `fabric-resource-loader-v1`).
   Nothing to patch here, but menu opening and resource reload are the two behaviours to watch. If
   either misbehaves, write a NeoForge equivalent — do not re-add these.
7. **JEI** is on. Its fluid ingredient is NeoForge's `FluidStack` in millibuckets, so fluid amounts
   cross through `JeiPlatform.toJei` / `fromJei`; Fabric's custom-ingredient calls are NeoForge's
   `Ingredient.getCustomIngredient()` / `DataComponentIngredient`. Checked by compiling and by the
   full-mod-list client boot (Diesel Generators CI); the recipe screens want a look in game.
8. **CC: Tweaked is off** (`enable_cct = false`).
9. **Sodium.** `QuadRenderHelperMixin` targets Fabric Sodium and is excluded. Iris is supported since build 7
   (section 1m), by the upstream mixin as it was.
10. **Vanillin addon overrides** now read `neoforge.mods.toml` mod properties instead of
    `fabric.mod.json` custom values, so an addon declares them differently. An un-updated addon
    contributes no overrides and degrades quietly.

---

## 5. Repo layout

```
build.gradle                     ModDevGradle; also the exclusion list with a reason per entry
gradle.properties                versions, matching the official 26.2 MDK
interface-injection.json         the 2 interfaces the access widener injected
src/main/resources/META-INF/
  neoforge.mods.toml             mod metadata, mixin configs, AT declaration
  accesstransformer.cfg          generated — do not hand-edit
  services/...CreateRegisterPlugin   replaces the create_plugin entrypoint
src/main/java/com/zurrtum/create/
  platform/                      the loader seam and native-hook listeners
  client/platform/               the same, client side
  infrastructure/transfer/       the capability bridge (5 classes)
reference/fabric-transfer/       the Fabric adapters this replaced; NOT compiled
tools/aw2at.py                   access widener → access transformer
tools/relocate_flywheel.py       embedded Flywheel → create_flywheel namespace (1f); --undo
tools/codemod_fabric_imports.py  re-runnable import codemod
tools/audit_mixin_targets.py     every mixin target vs the patched bytecode (CI)
tools/audit_mixins_vs_patches.py same, from source patches; offline, weaker
tools/check_fuels.py             furnace_fuels data map vs AllFuelTimes (CI)
tools/parse-check.sh             syntax-only javac pass, no Minecraft needed
tools/boot-test.sh               dedicated-server boot to `Done` (CI)
```

Both tools are idempotent — safe to re-run after rebasing on upstream.

---

## 6. Licensing

Upstream is CC0-1.0 (`LICENSE`) and ships third-party licences in `licenses/` (Create, Fabric,
Flywheel, NeoForge, Ponder); both are carried over unchanged. Note that upstream's CC0 declaration
covers ZurrTum's porting work — Create's own assets are bundled here under
`licenses/Create-LICENSE`, and that is the licence to read before redistributing a build.
