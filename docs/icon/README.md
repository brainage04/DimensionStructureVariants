# DimensionStructureVariants icon

## The icon

`docs/icon/icon.png` is the current icon. Its SHA-256 is `87f1cffb6b744481e4ada2cc38d44de44753eb0a3b93155236c784376dfc0082`.

## Making the icon

The icon is a Pillow crop and Lanczos resize of the shipped capture frame. Its regeneration reads only source-frames/2026-09-16_17.13.25.png. The committed output scene or metadata is kept when the render writes one. Files for rejected candidates, earlier icons, capture harnesses, verification runs and duplicate round-3 copies were removed because this render does not read them.

## Regenerating

```sh
python3 - <<'PY2'
from PIL import Image
raw = Image.open('docs/icon/provenance/source-frames/2026-09-16_17.13.25.png').convert('RGB')
raw.crop((410, 279, 1110, 979)).resize((1024, 1024), Image.Resampling.LANCZOS).save('icon.png')
PY2
```

Compare the regenerated pixels with the committed icon. Blender renders in this repository were run headless on CPU.
