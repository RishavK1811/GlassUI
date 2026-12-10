# Keep AppWidgetProvider subclasses intact for launcher & AppWidgetManager reflection
-keep public class * extends android.appwidget.AppWidgetProvider {
    public <init>();
}

# Strip all android.util.Log calls in release builds
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
    public static int wtf(...);
}
