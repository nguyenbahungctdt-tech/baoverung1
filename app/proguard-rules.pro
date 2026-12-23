# Project-specific ProGuard rules for R8 Full Mode optimization.

# --- WebView JavascriptInterface (3D Terrain Bridge) ---
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# --- General Optimizations & Stacktrace Attributes ---
-keepattributes SourceFile,LineNumberTable,Signature,InnerClasses,EnclosingMethod,*Annotation*
-repackageclasses 'o'
-allowaccessmodification

# --- Remove debug/verbose logging in release ---
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# --- JNI & Native Methods (GDAL, PROJ, CAD/DGN) ---
-keepclasseswithmembernames class * {
    native <methods>;
}
-keep class com.baoverung.app.gis.** { *; }
-keepclassmembers class com.baoverung.app.gis.** { *; }
-keep class com.baoverung.app.gis.NativeGdalParser { *; }
-keep class com.baoverung.app.gis.BvrCadDgnNative { *; }
-keep interface com.baoverung.app.gis.BvrDgnV8Visitor { *; }
-keep class com.baoverung.app.gis.DgnV8Visitor { *; }
-keep class * implements com.baoverung.app.gis.BvrDgnV8Visitor { *; }
-keep class com.baoverung.app.gis.DgnParser { *; }
-keep class com.baoverung.app.gis.DgnParser$* { *; }

# --- Data Models used by Moshi / Firestore / JSON reflection ---
-keep class kotlin.Metadata { *; }
-keep class com.baoverung.app.data.model.** { *; }
-keep class com.baoverung.app.repository.ForestTypeInfo { *; }
-keep class com.baoverung.app.repository.LandTypeInfo { *; }
-keep class com.baoverung.app.gis.CoordinateSystem { *; }
-keep class com.baoverung.app.gis.DatumShift { *; }
-keep class com.baoverung.app.gis.Vn2000Metadata { *; }
-keep class com.baoverung.app.gis.CoordinateSystemConverter { *; }
-keepclassmembers class * {
    @com.squareup.moshi.Json *;
}
-keep class * extends com.squareup.moshi.JsonAdapter { *; }

# --- Carto Mobile SDK (JNI callbacks) ---
-keep class com.carto.** { *; }
-dontwarn com.carto.**

# --- Apache POI / OpenXML (DGN V8 POIFS & Word .docx export reflection) ---
-keep class org.apache.poi.** { *; }
-keepclassmembers class org.apache.poi.** { *; }
-keep class org.apache.xmlbeans.** { *; }
-keepclassmembers class org.apache.xmlbeans.** { *; }
-keep class org.apache.logging.** { *; }
-keepclassmembers class org.apache.logging.** { *; }
-keep class org.apache.commons.** { *; }
-keepclassmembers class org.apache.commons.** { *; }
-keep class org.openxmlformats.** { *; }
-keepclassmembers class org.openxmlformats.** { *; }
-keep class schemaorg_apache_xmlbeans.** { *; }
-keep class org.etsi.uri.schema.** { *; }
-keep class com.microsoft.schemas.** { *; }
-keep class schemasDoc.** { *; }

# --- CAD / DWG / DXF native & Kotlin helpers ---
-keep class com.baoverung.app.gis.DxfParser { *; }
-keep class com.baoverung.app.gis.DwgCloudConverter { *; }
-keep class com.baoverung.app.gis.CadCoordinateResolver { *; }

# --- Services, WorkManager Sync, Word/PDF Export & Room Entities ---
-keep class com.baoverung.app.service.** { *; }
-keep class com.baoverung.app.util.WordExportHelper** { *; }
-keep class com.baoverung.app.data.local.entity.** { *; }

# --- DontWarn for Optional Desktop/Server Dependencies ---
-dontwarn com.microsoft.schemas.**
-dontwarn org.etsi.uri.**
-dontwarn org.w3.x2000.**
-dontwarn schemasDoc.**
-dontwarn org.apache.poi.**
-dontwarn org.apache.xmlbeans.**
-dontwarn org.openxmlformats.**
-dontwarn org.apache.commons.**
-dontwarn org.apache.logging.**
-dontwarn javax.xml.**
-dontwarn java.awt.**
-dontwarn aQute.bnd.annotation.spi.**
-dontwarn net.sf.saxon.**
-dontwarn org.osgi.framework.**
-dontwarn com.graphbuilder.**
-dontwarn retrofit2.**
