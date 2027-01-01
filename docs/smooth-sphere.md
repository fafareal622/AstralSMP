# Smooth sphere effect

The Void star's black hole uses it: `item.vsh` and `item.fsh` in `pack-builder/assets`, and `black_hole` in `art.py`.

The look: a perfectly round ball wrapped in soft, blurry teal and dark blue clouds, brighter towards its edge.

- **Not built in.** Minecraft 26.3's files have no sphere model, texture or shader.
- **How packs get a round edge:** a core shader in the resource pack. The plugin shows a flat square that always
  faces the camera (an item display), and the shader works out for every pixel where the line of sight meets a sphere.
  The clouds are a picture wrapped around it, or noise made in the shader. No mod is needed.
- **Unconfirmed:** how the Bliss SMP and the Wifies/Kane204 videos did it. Nothing public was found.

References, for reading how it works:
- https://github.com/Kosacek/antigravity-resourcepack (26.3, ray-traced shading in `item.vsh` and `item.fsh`, marked by a tint)
- https://github.com/theDevJade/shadr (Apache-2.0, shaders on display entities, Paper 1.21.6 to 26.2)
- https://github.com/Godlander/objmc (MIT, real 3D meshes stored in a texture)

How ours works: the model is a square whose texture is invisible, in a colour nothing else has. The item display turns it
to the camera, the vertex shader recognises the colour, and the fragment shader draws the ball and its clouds. The plain
ball of voxels is inside it, and is what you see if something like an Iris shader pack replaces the item shader.
Both files are copies of Minecraft 26.3's own with parts added, so compare them again with every new Minecraft version.

The ritual beacon's light and circle are drawn the same way, on a box and a flat square. The plugin tells the shader what
the ritual is doing through the tint of the two items (see `RitualLight`), and the movement comes from the game clock.
