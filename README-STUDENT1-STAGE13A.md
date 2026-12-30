# Stage13A — Interactive minimap / 小地图

Live multiplayer battlefield: a fixed-north/world-axis, full-map minimap at the bottom of the existing right sidebar. It renders the existing official terrain, resource nodes, current buildings and living on-map units from the authoritative snapshot. A gold border identifies keeps; diamonds identify commanders; the gold polygon shows the actual isometric viewport. Green = self; red = opponent (ownership slot, not faction). Left click or drag moves the camera only, including after viewing the final battlefield.

The terrain raster is created once; dynamic repaint is skipped when snapshot, selection, camera and viewport are unchanged. Existing graphics, asset manifest, map configuration and server rules are not modified. Hidden garrisoned commanders and depleted resources are not shown. This is a live-match feature; offline preview is unchanged. There is no new fog-of-war rule or data.

Acceptance:
1. Start two official multiplayer clients and inspect both sides (also same-faction players).
2. Click/drag different minimap regions, rotate the camera with Q/E and zoom using the wheel on the main map. The viewport polygon must track the camera and remain clipped to map edges.
3. Move/select/train units, construct/destroy buildings and deplete a resource. Markers must follow server data, with no accidental gameplay command when using the minimap.
4. Resize both windows and check sidebar controls remain accessible by scrolling.
5. Re-run the 400-unit performance test on the actual Windows client before claiming the new UI passes NFR-001.

Automated headless checks: MinimapGeometryTest (4 cases). Full JavaFX visual/platform and performance acceptance requires the Windows machine.

## Layout correction (Stage13A-Fix01)

Fixed a reported Windows multiplayer issue where the minimap progressively shifted right and disappeared. Its non-resizable canvas no longer binds its width to the containing VBox's changing layout bounds. A fixed 192 × 192 logical-pixel canvas lives in an independent fixed-size holder; the sidebar retains its original 260 logical-pixel width. No camera input or game state is changed.

Windows verification: start both clients, leave the minimap untouched for at least 60 seconds, resize/maximize/restore each window and repeat camera/marker tests. The display must remain visible and stationary in the right sidebar. The visual issue must be confirmed on the original Windows machine.
