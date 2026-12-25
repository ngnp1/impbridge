# Imperial Client — Minecraft 26.4

This is a separate Fabric build for Minecraft 26.4.x. It uses Minecraft's bundled Mojang names and Java 25; do not copy Yarn-mapped source changes here without porting them.

Build and test from the `mod` directory:

```bash
./gradlew -p versions/26.4 clean build
```

The JAR is written to `versions/26.4/build/libs/` and is separate from the 1.21.11 artifact.
