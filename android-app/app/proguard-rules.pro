# Keep Firestore models and enums intact for reflection deserialization
-keepattributes Signature
-keepattributes *Annotation*
-keep class ba.dhairstudio.salonmanager.data.model.** { *; }
-keepclassmembers class ba.dhairstudio.salonmanager.data.model.** { *; }
