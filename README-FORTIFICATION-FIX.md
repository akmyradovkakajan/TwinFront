# Lords Of Kings — Fortification construction fix (2026-12-30)

## Behavior
- Workers may construct Wall or Gate from the existing official balance configuration.
- During placement, **R** or **Rotate [R]** cycles world orientation 0, 90, 180, 270 degrees.
  Q/E still rotates the camera. The translucent candidate uses the actual selected
  direction. Existing R camera reset remains available outside fortification placement.
- The server stores the orientation from the BUILD request; finished, unfinished and
  collapsing fortifications retain it. Both types still occupy one grid cell.
- Gate starts closed. Only the owner can open/close a completed gate. Per SRS V1.4,
  an open gate permits either side; a closed gate blocks either side. The server
  rejects closing while a unit occupies the gate. No balance changes.
- Approved gate images are used with a render-only doorway aperture and OPEN indicator.
  This is a discrete open/closed presentation, not a new animated door atlas.
  Byzantine wall views 0/180 are reflected at render time to show the other diagonal.
  No image bytes, hashes, manifest, map, costs or network version changed.

## Shared/network contract (Student 2, 3, 4)
BUILD supports an optional integral `rotationDegrees` field in its payload:
`{"unitId":"23","buildingType":"wall","x":25,"y":26,"rotationDegrees":90}`.
For wall/gate, values 0, 90, 180, 270 are accepted. Missing means 0. Other building
types only accept the default 0. Invalid requests receive BAD_REQUEST.
Both types' building snapshot rows include `rotationDegrees`; older rows without
the field are read as 0. `SET_GATE` keeps its existing
`{"buildingId":"44","open":true}` contract. `gateOpen` is authoritative.
Deploy the updated Shared, Server and Client together; a previous server may reject
the new optional field. Existing non-rotated BUILD requests remain supported.

## 中文接口说明
城墙、城门：施工预览时按 R 连续旋转 0°、90°、180°、270°；Q/E 仍旋转摄像机。
BUILD 新增可选整数字段 rotationDegrees，默认 0；仅城墙和城门支持非零旋转。
服务端保存方向并在建筑快照中同步。沿用 1×1 占地、原有造价与建造时间。
城门默认关闭；仅所属玩家可切换已建成城门。打开双方均可通行，关闭双方
均不可通行；有单位占用时禁止关闭。沿用 SET_GATE 和 gateOpen 协议。
请同时更新 Shared、Server、Client；原正式资源清单及素材保持不变。

## Tests
FortificationRotationTest: authoritative construction and invalid angles, sealed
perimeter and gate passage, adapter validation and snapshots.
FortificationTransportTest: actual local TCP with two peers, replay and ownership.
FortificationVisualTest: orientation/camera mapping, both factions' choices and preview,
both peers' snapshot projection, old snapshot default and all eight door apertures.
Windows GUI: build both factions' wall loops with gates, turn camera, open and close,
cross both ways, reject occupied closing and enemy toggling; visually inspect all views.
