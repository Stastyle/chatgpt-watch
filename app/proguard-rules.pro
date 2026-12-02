# R8 is on for release builds. OkHttp ships its own consumer rules; nothing here is reflective.
-keepattributes *Annotation*, InnerClasses
-dontwarn org.slf4j.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
