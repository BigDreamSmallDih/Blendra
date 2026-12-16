# 0004: Landscape-only, Y-up axes, package name

Status: accepted.

- **Landscape only** (`sensorLandscape`, immersive mode): the editor layout (menus, tool bar, side panel,
  viewport) needs the width.
- **Y is up**, as in glTF/GLB, the interchange format we target. Blender is Z-up. The navigation gizmo and grid
  use X red, Y green (up), Z blue. Mapping to Blender's axes would complicate Euler rotation order for little
  gain, so values shown in the properties panel are in this app's own axes.
- **Gizmo** works in world axes; Rotate converts the composed rotation back to the Euler angles shown in the panel.
- **Application id / package:** `com.blendra.app`, app name "Blendra". Installing this build does not replace
  builds that used the earlier id `com.blendra.editor`; uninstall those manually.
