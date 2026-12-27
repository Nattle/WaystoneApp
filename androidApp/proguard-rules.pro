# The native library exports conventional JNI symbols containing the exact Java class and
# native method names. Preserve that boundary while allowing the rest of the class and app
# to be optimized and obfuscated.
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# Tink (via AndroidX Security Crypto) references these static-analysis annotations.
# The no-Google distribution does not inherit Firebase's Error Prone suppression rules.
-dontwarn com.google.errorprone.annotations.CanIgnoreReturnValue
-dontwarn com.google.errorprone.annotations.CheckReturnValue
-dontwarn com.google.errorprone.annotations.Immutable
-dontwarn com.google.errorprone.annotations.RestrictedApi
