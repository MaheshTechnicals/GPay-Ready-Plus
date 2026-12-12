# Full-mode R8 is on (AGP default). The app uses no reflection or serialization, and every
# component is kept automatically by AGP's manifest-derived rules, so nothing extra is needed.

# Drop all logging in release (Log.d/v/i); keep w/e for diagnosing field issues.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Aggressive optimization passes + repackage everything into one package.
-optimizationpasses 5
-allowaccessmodification
-repackageclasses ''

# No stack-trace line info / source names needed (shrinks dex). Keep if you want readable crashes:
#   -keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute ''
