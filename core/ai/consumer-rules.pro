# LiteRT-LM 0.19.1 ships no consumer rules. Its JNI code resolves configuration
# getters, input types, constructors and callbacks by their Java names. R8 cannot
# see those native references; stripping/renaming them causes an ART SIGABRT.
# Keep the small Java/Kotlin runtime wrapper, not Petu's own AI/domain code.
-keep class com.google.ai.edge.litertlm.** { *; }
