# Keep all enum fields and values from being obfuscated or removed
-keepclassmembers class * extends java.lang.Enum {
    **[] $VALUES;
    public *;
}

-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keepclassmembers class * {
    @com.google.firebase.firestore.PropertyName <fields>;
    <init>();
}

-keep class com.davidkirsch.snapreturn.domain.model.** { *; }
-keep class com.davidkirsch.snapreturn.data.model.** { *; }
-keep class com.davidkirsch.snapreturn.data.local.entities.** { *; }
-keep class com.davidkirsch.snapreturn.data.local.dao.GeminiReceiptParser$* { *; }
-keepclassmembers class com.davidkirsch.snapreturn.data.local.dao.GeminiReceiptParser$* { *; }

# Moshi JSON serialization rules
-keep @com.squareup.moshi.JsonClass class * { *; }
-keep class *JsonAdapter { *; }
-keep class com.davidkirsch.snapreturn.data.local.dao.** { *; }
-keepclassmembers class * {
    @com.squareup.moshi.Json *;
}
-keep public class * implements com.squareup.moshi.JsonAdapter
-keep public class * implements com.squareup.moshi.JsonAdapter$Factory

-keep class com.google.firebase.firestore.** { *; }
-keep class com.google.firebase.auth.** { *; }
-keep class com.google.firebase.storage.** { *; }
-keep class com.google.firebase.messaging.** { *; }