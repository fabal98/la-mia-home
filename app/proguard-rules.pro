# The names of classes and the numbers of lines stay as they are in the source, so that a problem report
# (Settings, About) tells where something went wrong. The code is public anyway.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable
# Without this, lines get lost when code is moved together. Measured: the start is just as fast.
-dontoptimize
