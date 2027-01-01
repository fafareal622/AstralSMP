# Smooth sphere effect (idea, not in the plugin yet)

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

For this plugin: change `item.vsh` and `item.fsh` the way `pack-builder/assets/text.*` already is, mark the square with
a tint nothing else uses, and draw our own clouds. First candidate: the Void star's `black_hole`, now made of voxels.
Shaders like these have to be checked again with every Minecraft version, and may not show with Iris shader packs.
