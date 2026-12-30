## 1.3.0-beta.5 — Changes since 1.2.0

- Redesigned the F8 dashboard with report previews, a Start Scan button and a progress bar for the current scan.
- Added interactive 3D pie charts for items, chunks, types, machines, bases and report comparisons. Click a slice to inspect its entries.
- Added Advanced view for technical IDs, tick counts, timing shares, traces and scan details.
- Added machine grouping settings for distance, density, radius and how shafts, belts and pipes connect machines.
- New waypoints use a dedicated Observable Sable Tools set in Xaero. Clear Waypoints removes tracked markers across worlds after confirmation. Older waypoints are preserved.
- Added a TPS graph with 30-second, 2-minute and 10-minute views. Markers show player joins and departures, deaths, respawns, dimension changes and scans.

### Experimental features

Enable these under F8 → Settings → Experimental.

- Live mode repeats scans lasting 1–60 seconds. It hides scan notices locally, preserves saved history and stops when the block overlay is disabled. Repeated scans can increase server load and trigger Observable uploads.
- The OS button in Xaero’s World Map displays a lag heatmap over a dimmed map. Adjust cell size from 128 blocks down to one block. Requires a scan in the current session and dimension within the last 10 minutes.

### Known issue

Multiplayer TPS estimates can be inaccurate. Use the graph as a rough indicator.
