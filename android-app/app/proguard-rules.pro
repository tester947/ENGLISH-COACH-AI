# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.englishcoach.ai.**$$serializer { *; }
-keepclassmembers class com.englishcoach.ai.** { *** Companion; }
-keepclasseswithmembers class com.englishcoach.ai.** { kotlinx.serialization.KSerializer serializer(...); }
# OkHttp
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
# LiteRT-LM on-device LLM: called from native code (JNI) and uses gson/kotlin-reflect, ship no consumer rules.
-keep class com.google.ai.edge.litertlm.** { *; }
-keep class com.google.ai.edge.litert.** { *; }
-keepclasseswithmembernames,includedescriptorclasses class * { native <methods>; }
-keep class kotlin.Metadata { *; }
-keepattributes Signature, RuntimeVisibleAnnotations, AnnotationDefault, EnclosingMethod
-dontwarn com.google.ai.edge.**
# gson
-keep class com.google.gson.** { *; }
-dontwarn com.google.gson.**
