# Sable Observable

A client-side NeoForge 1.21.1 addon that brings Observable profiling to moving Sable sublevels. Find lag by machine or claimed base, compare scans and mark blocks on Xaero’s maps. The server still needs Observable and permission to run a scan. Only the client needs this addon.

[Download the latest release](https://github.com/JamingDE/observable-tools-sable-compat/releases/latest) · [Installation and dependencies](#build)

## Inspect a base

1. Run an Observable scan near the base. Press **F8** for the last local result or click **View report** in chat for the uploaded report.
2. Select **Local**. Individual, Chunks and Aggregate now use loaded positions in the current dimension within the effective render distance. Click Local again after moving to refresh. Full restores the entire report. Traces and Info are report-wide.
3. Read the total per tick and the block and entity breakdown. Ship time is already included. The header covers the selected area even when filtering the table. Click a group to inspect its entries.
4. Choose **Machines** for nearby block clusters sorted by total cost. Expand a machine to inspect its blocks inline. Close the screen to see it highlighted in cyan. Use **Clear glow** to remove the highlight. A new scan or leaving the world also clears it.
5. **Waypoint** saves a static marker. **Xaero** centers the world map without saving a marker and detaches the map camera. Both resolve the current ship position when clicked. The map must be on the current dimension.

Local is a snapshot of recorded server timings, weighted by the fraction of ticks each entry ran. It does not measure FPS, network latency or all server work. Entries use their scan positions with current ship transforms. Unloaded chunks, missing plots, empty block positions and untracked entity IDs are excluded. Use a fresh scan from the same world, especially when ships or entities have moved.

Machine detection is approximate. It grows compact groups around dense cores within each plot, then assigns nearby shafts, belts and other transport blocks to one group each. Long transport runs form separate sections. Closely packed builds may merge and large builds may split. Only profiled blocks contribute.

## Bases

**Bases** groups neighboring profiled chunks, including diagonals, that share the same Open Parties and Claims owner and subclaim. It uses transformed Sable world coordinates. Click a base to inspect its entries. Local limits the list to the selected area. The client can only identify claims the server has shared. Chunks without a known claim are labeled separately. Gaps without any profiled entries can split a base.

## History and comparisons

Press **F8** on the title screen or select **History** in the viewer. The last three completed scans are stored as compressed JSON in `sable-observable/history/` inside the instance. They include scan positions, transformed ship coordinates, the local selection, available claim names and the current Xaero world file. The addon leaves Observable's own exports untouched. Older exports can fill unused slots as read-only reports without reliable world mapping.

- **Open** shows the recorded snapshot. Local uses the loaded area at capture time. Live map navigation and highlighting are disabled for snapshots.
- **Waypoint** on the title screen writes a permanent marker to the saved Xaero world and waypoint set. Only entries with a recorded world destination and resolved coordinates support this. Ship markers use the scan-time position.
- Select **Compare** on the baseline, then **After** on another run. Inspect differences by type, chunk, position or claim name. The largest absolute changes appear first. Positive values mean more time per tick. Entries absent from one run contribute zero on that side. For meaningful comparisons use the same world, coverage and scan settings. Local compares each run's own loaded area.

## Reports and overlays

Enable Observable's overlay for heat boxes and timing labels. The addon draws ship labels in the HUD so solid blocks cannot cover them. The F8 binding can be changed in Controls. The client command `/obsview` also accepts an Observable report URL.

Opening an uploaded report fetches its JSON from observable.tas.sh for diagnostics. F8 uses the in-memory scan. This addon does not upload reports or change Observable's upload settings.

## Build

Use Java 21 and NeoForge 21.1.267. Supply these client mods and their runtime dependencies in game. For compilation place the five jars below in `libs/` or set the `MODS` environment variable to the instance mods folder.

- `observable-5.4.4.jar`
- `open-parties-and-claims-neoforge-1.21.1-0.34.1.jar` (optional at runtime, required for claim names)
- `sable-neoforge-1.21.1-2.0.6.jar`
- `xaerominimap-neoforge-1.21.1-26.6.0.jar`
- `xaeroworldmap-neoforge-1.21.1-1.47.0.jar`

Run `./gradlew build` on Linux or `gradlew.bat build` on Windows. The jar goes into `build/libs/`. Install one version at a time. This release retains the original Observable Lens mod ID.
