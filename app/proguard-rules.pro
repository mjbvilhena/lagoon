# A release build strips android.util.Log. Data layer MUST.
-keep class com.lambdapioneer.argon2kt.** { *; }
-keep class net.zetetic.database.** { *; }
-keep class com.google.crypto.tink.** { *; }
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_text_bundled_common.** { *; }
-keep class com.tom_roush.pdfbox.** { *; }
-keep class androidx.work.** { *; }
-dontwarn com.gemalto.jp2.**
-dontwarn org.bouncycastle.asn1.cms.**
-dontwarn org.bouncycastle.cert.**
-dontwarn org.bouncycastle.cms.**

-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
    public static int wtf(...);
}
