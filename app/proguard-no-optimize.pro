# Default release guardrail.
#
# Tool packs are separate DEX files loaded at runtime through DexClassLoader.
# R8 cannot see their subclasses or instantiations, and its closed-world
# optimizations (method finalization, class abstracting/merging) break them
# with VerificationError / InstantiationError. Keep code optimizations off for
# the host unless the whole pack matrix has been validated on a device for the
# exact release being shipped.
#
# Opt in to R8 code optimizations with:
#   ./gradlew assembleFullRelease -Pmp.r8Optimize=true
#
# Local experiment (1.1.4, full flavor): ~1.16 MiB smaller release APK, host UI
# smoke passed, but downloadable packs were not exercised. Off by default so a
# normal release never trades a feature for size.
-dontoptimize
