# Project-specific ProGuard rules for R8 optimization.

# --- General Optimizations & Annotations ---
-keepattributes SourceFile,LineNumberTable,Signature,InnerClasses,EnclosingMethod,*Annotation*

# --- Keep All Android Components (Activities, Services, Receivers, Providers) ---
-keep class * extends android.app.Activity { *; }
-keep class * extends android.app.Service { *; }
-keep class * extends android.content.BroadcastReceiver { *; }
-keep class * extends android.content.ContentProvider { *; }

# --- R8 Optimization & Code Shrinking Enhancements (>25% DEX optimization threshold) ---
-repackageclasses ''
-allowaccessmodification
-optimizationpasses 5

# --- Keep Specific Data Models, JNI & SQLite Reflection Only ---
-keep class com.baoverung.app.data.model.** { *; }
-keepclassmembers class com.baoverung.app.data.model.** { *; }
-keep class com.baoverung.app.gis.NativeGdalParser { *; }
-keepclassmembers class com.baoverung.app.gis.NativeGdalParser { native <methods>; }
-keep class com.baoverung.app.gis.BvrCadDgnNative { *; }
-keepclassmembers class com.baoverung.app.gis.BvrCadDgnNative { *; }
-keep interface com.baoverung.app.gis.BvrDgnV8Visitor { *; }
-keepclassmembers interface com.baoverung.app.gis.BvrDgnV8Visitor { *; }
-keep class com.baoverung.app.gis.DgnV8Visitor { *; }
-keepclassmembers class com.baoverung.app.gis.DgnV8Visitor {
    public <init>(...);
    public boolean onElement(java.lang.String);
    public boolean onModelStart(java.lang.String);
    public void onModelEnd();
    *;
}
-keep class * implements com.baoverung.app.gis.BvrDgnV8Visitor { *; }
-keepclassmembers class * implements com.baoverung.app.gis.BvrDgnV8Visitor {
    public boolean onElement(java.lang.String);
    public boolean onModelStart(java.lang.String);
    public void onModelEnd();
}
-keep class com.baoverung.app.gis.** { *; }
-keepclassmembers class com.baoverung.app.gis.** { *; }
-keep class com.example.gis.** { *; }
-keepclassmembers class com.example.gis.** { *; }

# --- JNI & Native Methods ---
-keepclasseswithmembernames class * {
    native <methods>;
}

# --- Carto Mobile SDK Rules ---
-keep class com.carto.** { *; }
-keepclassmembers class com.carto.** { *; }
-dontwarn com.carto.**

# --- Moshi & Gson Rules ---
-keep class com.squareup.moshi.** { *; }
-keep interface com.squareup.moshi.** { *; }
-keepclassmembers class * {
    @com.squareup.moshi.Json *;
}
-keep class *JsonAdapter { *; }
-keepclassmembers class *JsonAdapter { *; }
-keep class com.google.gson.** { *; }

# --- Room Rules ---
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao class * { *; }
-keep @androidx.room.Database class * { *; }
-keep class com.baoverung.app.data.local.AppDatabase_Impl { *; }
-keep class com.baoverung.app.data.local.dao.** { *; }
-keep class com.example.data.local.AppDatabase_Impl { *; }
-keep class com.example.data.local.dao.** { *; }
-keep class com.example.data.local.** { *; }
-keepclassmembers class com.example.data.local.** { *; }
-keep class com.example.data.model.** { *; }
-keepclassmembers class com.example.data.model.** { *; }

# --- Firebase & Play Services Rules ---
-keep class com.google.firebase.** { *; }
-keep interface com.google.firebase.** { *; }
-keep class com.google.android.gms.** { *; }

# --- WorkManager Rules ---
-keep class androidx.work.** { *; }

# --- Apache POI & OpenXML (Word Export) Comprehensive Rules ---
-keep class org.apache.poi.** { *; }
-keepclassmembers class org.apache.poi.** { *; }

-keep class org.apache.xmlbeans.** { *; }
-keepclassmembers class org.apache.xmlbeans.** { *; }

-keep class org.openxmlformats.** { *; }
-keepclassmembers class org.openxmlformats.** { *; }


# --- Apache Logging Log4j (Required by Apache POI 5.x & POIFS) ---
-keep class org.apache.logging.** { *; }
-keepclassmembers class org.apache.logging.** { *; }
-dontwarn org.apache.logging.**

# --- Apache Commons (Required by Apache POI & POIFS DGN Engine) ---
-keep class org.apache.commons.** { *; }
-keepclassmembers class org.apache.commons.** { *; }
-dontwarn org.apache.commons.**

-keep class org.etsi.uri.schema.** { *; }
-keep class com.microsoft.schemas.** { *; }
-keep class schemasDoc.** { *; }
-keep class javax.xml.** { *; }
-keep class java.awt.** { *; }

# --- DontWarn for Optional Dependencies & POI Schemas ---
-dontwarn com.microsoft.schemas.**
-dontwarn org.etsi.uri.schema.**
-dontwarn schemasDoc.**
-dontwarn org.apache.poi.**
-dontwarn org.apache.xmlbeans.**
-dontwarn org.openxmlformats.**
-dontwarn org.apache.commons.compress.**
-dontwarn javax.xml.**
-dontwarn java.awt.**
-dontwarn aQute.bnd.annotation.spi.**
-dontwarn java.awt.Shape
-dontwarn javax.xml.stream.**
-dontwarn net.sf.saxon.**
-dontwarn org.osgi.framework.**
-dontwarn org.apache.logging.log4j.**
-dontwarn com.graphbuilder.**

# --- Retrofit Rules ---
-keep class retrofit2.** { *; }
-keep interface retrofit2.** { *; }
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}

# --- Forestry Report Helpers, Word & Zip Exporters ---
-keep class com.baoverung.app.util.** { *; }
-keepclassmembers class com.baoverung.app.util.** { *; }
-keep class com.example.util.** { *; }
-keepclassmembers class com.example.util.** { *; }
-keep class com.baoverung.app.gis.ZipExporter { *; }
-keep class com.baoverung.app.gis.GpxExporter { *; }
-keep class com.example.gis.ZipExporter { *; }
-keep class com.example.gis.GpxExporter { *; }
-keep class com.baoverung.app.repository.** { *; }
-keepclassmembers class com.baoverung.app.repository.** { *; }
-keep class com.example.repository.** { *; }
-keepclassmembers class com.example.repository.** { *; }

