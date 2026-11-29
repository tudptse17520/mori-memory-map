# Mori release R8 rules (UI17 K). The libraries ship their own consumer rules (Firebase Auth/Firestore, MapLibre,
# CameraX, Credential Manager / Google ID); this file only adds what Mori itself needs.

# Readable stack traces in a crash report without shipping original file names.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Credential Manager finds the Play Services provider by reflection (documented rule).
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** { *; }
