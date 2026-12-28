# Original art source
Portable Blender Python generator; no external models or textures. The original project remains 2D JavaFX: Blender is only a tool to render flat transparent sprite PNGs. Use Blender 4.x Workbench, Python 3 with Pillow, NumPy and SciPy for packing. From this folder:
```sh
blender -b -P render_units.py
blender -b -P render_units.py -- --death-only
blender -b -P render_units.py -- --idle-only
python pack_atlases.py
python pack_idle.py
```
Raw sheets are written to raw/; generated files are written to package/client/...; do not commit the large raw sheets. Minor antialias differences across Blender builds are expected. Exact PNG files supplied in Stage08B are ready to use without running Blender. Camera positions, arm/leg posing, colors and crew pose are editable in render_units.py.
