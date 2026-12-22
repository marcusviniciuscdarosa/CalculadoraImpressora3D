-keepattributes *Annotation*, InnerClasses
-keep,includedescriptorclasses class com.calc3d.app.**$$serializer { *; }
-keepclassmembers class com.calc3d.app.** { *** Companion; }
-keepclasseswithmembers class com.calc3d.app.** { kotlinx.serialization.KSerializer serializer(...); }
-keep class com.calc3d.app.data.** { *; }
# PDFBox: decodificador JPEG2000 opcional, não usado (só lemos o texto da DANFE)
-dontwarn com.gemalto.jp2.**
