# ==============================================================================
# CozyDesk Release R8 / ProGuard Rules (Phase 5 - v1.0.0-beta)
# ==============================================================================

# 保留行号与源文件信息，便于排查线上崩溃堆栈
-keepattributes SourceFile,LineNumberTable
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,AnnotationDefault

# ------------------------------------------------------------------------------
# 1. Kotlinx Serialization (网易云 JSON 解析与 Cookie 序列化)
# ------------------------------------------------------------------------------
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.cozydesk.app.**$$serializer { *; }
-keepclassmembers class com.cozydesk.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.cozydesk.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}

# ------------------------------------------------------------------------------
# 2. Netease DTOs & Domain Models
# ------------------------------------------------------------------------------
-keep class com.cozydesk.app.data.remote.netease.** { *; }
-keep class com.cozydesk.app.domain.model.** { *; }

# ------------------------------------------------------------------------------
# 3. AndroidX Room (实体、DAO 与数据库实现类)
# ------------------------------------------------------------------------------
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keep class com.cozydesk.app.data.local.CozyDeskDatabase_Impl { *; }
-keep class com.cozydesk.app.data.local.dao.*_Impl { *; }
-dontwarn androidx.room.paging.**

# ------------------------------------------------------------------------------
# 4. OkHttp & Okio (直连网易云网络栈)
# ------------------------------------------------------------------------------
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-keepnames class okhttp3.internal.publicsuffix.PublicSuffixDatabase

# ------------------------------------------------------------------------------
# 5. AndroidX Media3 (ExoPlayer & MediaSessionService)
# ------------------------------------------------------------------------------
-keep class androidx.media3.exoplayer.** { *; }
-keep class androidx.media3.session.** { *; }
-keep class androidx.media3.common.** { *; }
-keep class com.cozydesk.app.core.audio.MusicPlaybackService { *; }
-keep class com.cozydesk.app.core.audio.WhiteNoiseForegroundService { *; }
-keep class com.cozydesk.app.core.timer.PomodoroForegroundService { *; }

# ------------------------------------------------------------------------------
# 6. Coil & ZXing (本地封面加载与二维码离线渲染)
# ------------------------------------------------------------------------------
-dontwarn coil.**
-dontwarn com.google.zxing.**

# ------------------------------------------------------------------------------
# 7. AndroidX DataStore Preferences & Coroutines
# ------------------------------------------------------------------------------
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite {
    <fields>;
}
-dontwarn kotlinx.coroutines.debug.**
