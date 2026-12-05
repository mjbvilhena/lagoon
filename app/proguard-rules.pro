# A release build strips android.util.Log. Data layer MUST.
-keep class com.lambdapioneer.argon2kt.** { *; }
-keep class net.zetetic.database.** { *; }
-keep class com.google.crypto.tink.** { *; }

-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
    public static int wtf(...);
}
